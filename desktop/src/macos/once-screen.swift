// This Mac's screen for ScreenRelay, without a browser: macOS asks what to show with its own picker, so ONCE needs no
// screen recording permission. Says the same to the relay as assets/cast.html does; see ScreenRelay.kt for the messages.
//
// Its first line on stdin is {"at": "ws://127.0.0.1:…/key", "origin": "http://127.0.0.1:…"}; it ends when stdin does.
// Exit codes: 0 over, 3 nothing was chosen, 4 it can't work here (ONCE opens the browser instead).
// With --pattern it sends a drawn picture and a tone: a test of everything but the picker.
import AppKit
import AVFoundation
import ScreenCaptureKit
import VideoToolbox

setvbuf(stdout, nil, _IONBF, 0)
func log(_ s: String) { FileHandle.standardError.write((s + "\n").data(using: .utf8)!) }
func now() -> Double { CMClockGetTime(CMClockGetHostTimeClock()).seconds }

let queue = DispatchQueue(label: "once-screen", qos: .userInteractive) // everything below happens here

/// The line to ONCE.
final class Line {
    private let task: URLSessionWebSocketTask
    private(set) var waiting = 0
    var heard: ([String: Any]) -> Void = { _ in }

    init(_ at: URL, _ origin: String) {
        var r = URLRequest(url: at); r.setValue(origin, forHTTPHeaderField: "Origin")
        task = URLSession(configuration: .ephemeral).webSocketTask(with: r)
        task.resume(); listen()
    }
    private func listen() {
        task.receive { [weak self] r in queue.async {
            guard let self else { return }
            guard case .success(let m) = r else { exit(0) } // ONCE closed it
            if case .string(let s) = m, let o = try? JSONSerialization.jsonObject(with: Data(s.utf8)) as? [String: Any] { self.heard(o) }
            self.listen()
        } }
    }
    func say(_ o: [String: Any], then: @escaping () -> Void = {}) {
        let s = String(data: try! JSONSerialization.data(withJSONObject: o), encoding: .utf8)!
        task.send(.string(s)) { _ in queue.async(execute: then) }
    }
    func send(_ d: Data) { waiting += 1; task.send(.data(d)) { _ in queue.async { self.waiting -= 1 } } }
}

/// Pictures in, H.264 with start codes out.
final class Encoder {
    private var session: VTCompressionSession!
    private(set) var inside = 0
    let w: Int, h: Int

    init?(_ w: Int, _ h: Int, fps: Int, rate: Int) {
        self.w = w; self.h = h
        for spec in [[kVTVideoEncoderSpecification_EnableLowLatencyRateControl: true] as CFDictionary, nil] { // an older Mac may not have the first
            if VTCompressionSessionCreate(allocator: nil, width: Int32(w), height: Int32(h), codecType: kCMVideoCodecType_H264, encoderSpecification: spec,
                imageBufferAttributes: nil, compressedDataAllocator: nil, outputCallback: nil, refcon: nil, compressionSessionOut: &session) == noErr { break }
            session = nil
        }
        if session == nil { return nil }
        set(kVTCompressionPropertyKey_RealTime, true); set(kVTCompressionPropertyKey_AllowFrameReordering, false)
        set(kVTCompressionPropertyKey_ProfileLevel, kVTProfileLevel_H264_High_AutoLevel)
        set(kVTCompressionPropertyKey_ExpectedFrameRate, fps); set(kVTCompressionPropertyKey_MaxKeyFrameInterval, 36_000) // whole ones when the TV asks
        self.rate(rate)
        VTCompressionSessionPrepareToEncodeFrames(session)
    }
    private func set(_ k: CFString, _ v: Any) { VTSessionSetProperty(session, key: k, value: v as CFTypeRef) }
    func rate(_ r: Int) { set(kVTCompressionPropertyKey_AverageBitRate, r) }

    func draw(_ p: CVPixelBuffer, whole: Bool, _ out: @escaping (Data) -> Void) {
        inside += 1
        let how = whole ? [kVTEncodeFrameOptionKey_ForceKeyFrame: true] as CFDictionary : nil
        let e = VTCompressionSessionEncodeFrame(session, imageBuffer: p, presentationTimeStamp: CMClockGetTime(CMClockGetHostTimeClock()), duration: .invalid, frameProperties: how, infoFlagsOut: nil) { status, _, s in
            let d = status == noErr ? s.flatMap(Encoder.bytes) : nil
            queue.async { self.inside -= 1; if let d { out(d) } }
        }
        if e != noErr { inside -= 1; log("encode \(e)") }
    }
    func close() { VTCompressionSessionInvalidate(session) }

    private static let start = Data([0, 0, 0, 1])
    /// 'K' (with its settings) or 'P', then the picture.
    private static func bytes(_ s: CMSampleBuffer) -> Data? {
        guard let block = CMSampleBufferGetDataBuffer(s), let form = CMSampleBufferGetFormatDescription(s) else { return nil }
        let about = (CMSampleBufferGetSampleAttachmentsArray(s, createIfNecessary: false) as? [[CFString: Any]])?.first
        let key = about?[kCMSampleAttachmentKey_NotSync] as? Bool != true
        var d = Data([key ? 75 : 80]), count = 0, size: Int32 = 4
        CMVideoFormatDescriptionGetH264ParameterSetAtIndex(form, parameterSetIndex: 0, parameterSetPointerOut: nil, parameterSetSizeOut: nil, parameterSetCountOut: &count, nalUnitHeaderLengthOut: &size)
        if key { for i in 0..<count {
            var p: UnsafePointer<UInt8>?, n = 0
            guard CMVideoFormatDescriptionGetH264ParameterSetAtIndex(form, parameterSetIndex: i, parameterSetPointerOut: &p, parameterSetSizeOut: &n, parameterSetCountOut: nil, nalUnitHeaderLengthOut: nil) == noErr, let p else { return nil }
            d += start; d.append(p, count: n)
        } }
        guard let raw = try? block.dataBytes() else { return nil }
        var i = 0; let len = Int(size)
        while i + len <= raw.count {
            let n = raw[i..<i + len].reduce(0) { $0 << 8 | Int($1) }; i += len
            guard n > 0, i + n <= raw.count else { return nil }
            d += start; d += raw[i..<i + n]; i += n
        }
        return d
    }
}

/// What is shown, on its way to the TV.
final class Show {
    private let line: Line
    private var enc: Encoder?, last: CVPixelBuffer?, tick: DispatchSourceTimer?
    private var fps = 30, rate = 3_000_000, live = false, whole = true, met = false, taken = 0.0, drawn = 0.0
    private var sound = Data([65])
    var ready: (Int) -> Void = { _ in }

    init(_ line: Line) {
        self.line = line
        line.heard = { [unowned self] m in
            switch m["t"] as? String {
            case "go": fps = m["fps"] as? Int ?? 30; rate = m["bitrate"] as? Int ?? rate; enc?.close(); enc = nil; live = true; whole = true; ready(fps); again()
            case "key": whole = true
            case "rate": rate = m["bitrate"] as? Int ?? rate; enc?.rate(rate)
            case "end": exit(0)
            default: break
            }
        }
        // a screen that stands still brings no pictures: draw the last one again when the TV asks for a whole one
        tick = DispatchSource.makeTimerSource(queue: queue); tick!.schedule(deadline: .now(), repeating: 0.2)
        tick!.setEventHandler { [unowned self] in if whole && now() - drawn > 0.15 { again() } }; tick!.resume()
    }

    /// The first choice asks the TV; a later one only changes the picture.
    func begin(_ w: Int, _ h: Int) { if !met { met = true; line.say(["t": "hi", "w": w, "h": h]) } }

    func picture(_ p: CVPixelBuffer) {
        last = p; let t = now()
        guard live, t - taken >= 0.8 / Double(fps), (enc?.inside ?? 0) <= 2, line.waiting <= 8 else { return } // late is worse than fewer
        taken = t; again()
    }
    private func again() {
        guard live, let p = last else { return }
        let w = CVPixelBufferGetWidth(p), h = CVPixelBufferGetHeight(p)
        if enc == nil || enc!.w != w || enc!.h != h {
            enc?.close(); enc = Encoder(w, h, fps: fps, rate: rate); whole = true
            if enc == nil { log("no encoder"); quit(4); return }
            line.say(["t": "size", "w": w, "h": h])
        }
        let e = enc!; e.draw(p, whole: whole) { [unowned self] d in if e === enc { line.send(d) } }
        whole = false; drawn = now()
    }

    /// 48,000 a second, left and right: sent as 16 bit in pieces of 20 ms.
    func hear(_ l: UnsafePointer<Float>, _ r: UnsafePointer<Float>, _ n: Int, step: Int = 1) {
        guard live else { return }
        for i in 0..<n {
            for x in [l[i * step], r[i * step]] { let v = UInt16(bitPattern: Int16(max(-1, min(1, x)) * 32767)); sound.append(UInt8(v & 255)); sound.append(UInt8(v >> 8)) }
            if sound.count == 1 + 960 * 4 { line.send(sound); sound = Data([65]) }
        }
    }
    func quit(_ code: Int32) { queue.asyncAfter(deadline: .now() + 1) { exit(code) }; line.say(["t": "stop"]) { exit(code) } }
}

/// macOS's own picker, and the stream of what was chosen in it.
@available(macOS 14.0, *)
final class Pick: NSObject, SCContentSharingPickerObserver, SCStreamOutput, SCStreamDelegate {
    private let show: Show
    private var stream: SCStream?, filter: SCContentFilter?, fps = 60

    init(_ show: Show) {
        self.show = show; super.init()
        show.ready = { [unowned self] f in fps = f; if let filter { stream?.updateConfiguration(config(filter)) { _ in } } }
        let p = SCContentSharingPicker.shared
        var c = SCContentSharingPickerConfiguration(); c.allowedPickerModes = [.singleDisplay, .singleWindow, .singleApplication]
        p.defaultConfiguration = c; p.add(self); p.isActive = true
        NSApp.activate(ignoringOtherApps: true); p.present()
    }

    private func config(_ f: SCContentFilter) -> SCStreamConfiguration {
        let k = CGFloat(f.pointPixelScale), a = f.contentRect.width * k, b = f.contentRect.height * k
        // its own shape, not larger than a TV's decoder takes, in steps of 16
        let fit = min(1, 1920 / a, 1088 / b), s = { (v: CGFloat) in max(16, Int((v * fit / 16).rounded()) * 16) }
        let c = SCStreamConfiguration()
        c.width = s(a); c.height = s(b); c.scalesToFit = true; c.preservesAspectRatio = f.style == .window // a window may change its shape
        c.minimumFrameInterval = CMTime(value: 1, timescale: CMTimeScale(fps)); c.queueDepth = 6
        c.pixelFormat = kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange; c.colorSpaceName = CGColorSpace.itur_709; c.colorMatrix = kCVImageBufferYCbCrMatrix_ITU_R_709_2
        c.showsCursor = true; c.capturesAudio = true; c.sampleRate = 48_000; c.channelCount = 2; c.excludesCurrentProcessAudio = true
        return c
    }

    func contentSharingPicker(_ p: SCContentSharingPicker, didUpdateWith f: SCContentFilter, for s: SCStream?) { queue.async { [self] in
        guard f.contentRect.width >= 16, f.contentRect.height >= 16 else { return }
        filter = f; let c = config(f)
        if let stream { stream.updateContentFilter(f) { _ in }; stream.updateConfiguration(c) { _ in }; return }
        let n = SCStream(filter: f, configuration: c, delegate: self); stream = n
        do { try n.addStreamOutput(self, type: .screen, sampleHandlerQueue: queue); try n.addStreamOutput(self, type: .audio, sampleHandlerQueue: queue) } catch { log("\(error)"); show.quit(4); return }
        n.startCapture { e in queue.async { if let e { log("\(e)"); self.show.quit(4) } else { self.show.begin(c.width, c.height) } } }
    } }
    func contentSharingPicker(_ p: SCContentSharingPicker, didCancelFor s: SCStream?) { queue.async { if self.stream == nil { self.show.quit(3) } } }
    func contentSharingPickerStartDidFailWithError(_ e: Error) { log("\(e)"); queue.async { self.show.quit(4) } }
    func stream(_ s: SCStream, didStopWithError e: Error) { log("\(e)"); queue.async { self.show.quit(0) } } // stopped from the menu bar, or the window is gone

    func stream(_ s: SCStream, didOutputSampleBuffer b: CMSampleBuffer, of type: SCStreamOutputType) {
        guard b.isValid else { return }
        if type == .screen {
            let about = (CMSampleBufferGetSampleAttachmentsArray(b, createIfNecessary: false) as? [[SCStreamFrameInfo: Any]])?.first
            if about?[.status] as? Int == SCFrameStatus.complete.rawValue, let p = b.imageBuffer { show.picture(p) }
        } else if type == .audio {
            try? b.withAudioBufferList { list, _ in
                guard let l = list[0].mData?.assumingMemoryBound(to: Float.self) else { return }
                let joined = list.count == 1 ? Int(list[0].mNumberChannels) : 1 // one buffer for both, or one each
                let r = list.count > 1 ? list[1].mData?.assumingMemoryBound(to: Float.self) ?? l : l + (joined > 1 ? 1 : 0)
                show.hear(l, r, b.numSamples, step: joined)
            }
        }
    }
}

/// A bar that moves over grey, and a quiet tone.
func pattern(_ show: Show) -> DispatchSourceTimer {
    let w = 1280, h = 720; var n = 0, tone = [Float](repeating: 0, count: 1600)
    show.begin(w, h)
    let t = DispatchSource.makeTimerSource(queue: queue); t.schedule(deadline: .now(), repeating: 1.0 / 30)
    t.setEventHandler {
        var p: CVPixelBuffer?
        CVPixelBufferCreate(nil, w, h, kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange, [kCVPixelBufferIOSurfacePropertiesKey: [:]] as CFDictionary, &p)
        CVPixelBufferLockBaseAddress(p!, [])
        let y = CVPixelBufferGetBaseAddressOfPlane(p!, 0)!, row = CVPixelBufferGetBytesPerRowOfPlane(p!, 0)
        for i in 0..<h { memset(y + i * row, 90, w); memset(y + i * row + (n * 8) % (w - 80), 220, 80) }
        memset(CVPixelBufferGetBaseAddressOfPlane(p!, 1)!, 128, CVPixelBufferGetBytesPerRowOfPlane(p!, 1) * h / 2)
        CVPixelBufferUnlockBaseAddress(p!, []); show.picture(p!)
        for i in 0..<1600 { tone[i] = sin(Float((n * 1600 + i) % 48_000) * 2 * .pi * 440 / 48_000) * 0.1 }
        show.hear(tone, tone, 1600); n += 1
    }
    t.resume(); return t
}

guard let first = readLine(), let o = try? JSONSerialization.jsonObject(with: Data(first.utf8)) as? [String: String], let at = o["at"].flatMap(URL.init), let origin = o["origin"] else { exit(4) }
Thread.detachNewThread { while readLine() != nil {}; exit(0) }
let show = queue.sync { Show(Line(at, origin)) }
var kept: Any?
if CommandLine.arguments.contains("--pattern") { kept = queue.sync { pattern(show) }; dispatchMain() }
guard #available(macOS 14.0, *) else { exit(4) }
NSApplication.shared.setActivationPolicy(.accessory)
DispatchQueue.main.async { if #available(macOS 14.0, *) { kept = Pick(show) } }
NSApp.run()
