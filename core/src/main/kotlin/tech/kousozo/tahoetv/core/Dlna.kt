package tech.kousozo.tahoetv.core

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** ONCE as a screen that other apps can play to (a DLNA / UPnP AV "media renderer"): video, music and photo apps on Android, iPhone,
 *  Mac and Windows find it by themselves on the same Wi-Fi. They hand over an address, the TV fetches and plays it; nothing is
 *  installed or paired. Only addresses of the home network are answered. [player] is called on this class's own threads. */
class Dlna(id: String, private val name: () -> String, private val player: Player, private val port: Int = PORT, private val ssdp: Int = SSDP) {
    /** What is to be played. [kind]: "video", "audio" or "image". */
    class Item(@JvmField val url: String, @JvmField val title: String, @JvmField val artist: String, @JvmField val kind: String, @JvmField val mime: String, @JvmField val art: String)

    enum class Now { NOTHING, LOADING, PLAYING, PAUSED }
    class State(@JvmField val now: Now, @JvmField val pos: Long, @JvmField val dur: Long)

    interface Player {
        /** False: not now (the kids profile). */
        fun open(i: Item): Boolean
        fun play(); fun pause(); fun end(); fun seek(ms: Long)
        /** Of what [open] started; NOTHING once it is over or something else is on the screen. */
        fun state(): State
        /** 0 to 100. */
        fun volume(): Int
        fun volume(v: Int)
        fun muted(): Boolean
        fun mute(on: Boolean)
    }

    private val udn = "uuid:$id"
    private val kinds = listOf("upnp:rootdevice", udn, DEVICE) + SERVICES.keys.map { "urn:schemas-upnp-org:service:$it:1" }
    @Volatile private var http: ServerSocket? = null
    @Volatile private var udp: MulticastSocket? = null
    @Volatile private var item: Item? = null
    @Volatile private var waiting = false // set, but "play" has not come yet
    private val pool = ThreadPoolExecutor(0, 6, 20, TimeUnit.SECONDS, java.util.concurrent.SynchronousQueue<Runnable>(), ThreadPoolExecutor.DiscardPolicy())
    private val tell = ThreadPoolExecutor(1, 1, 20, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>(64), ThreadPoolExecutor.DiscardPolicy()).apply { allowCoreThreadTimeOut(true) }

    /** The port the TV answers on, 0 while it is off. */
    val at: Int get() = http?.localPort ?: 0

    /** False when no port could be opened. */
    @Synchronized fun start(): Boolean {
        if (http != null) return true
        val s = open(port) ?: open(0) ?: return false
        http = s
        thread("dlna") { while (!s.isClosed) try { val c = s.accept(); pool.execute { serve(c) } } catch (e: IOException) { if (s.isClosed) break } }
        val u = try { MulticastSocket(null as java.net.SocketAddress?).apply { reuseAddress = true; bind(InetSocketAddress(ssdp)); timeToLive = 4 } } catch (e: IOException) { null }
        udp = u
        if (u != null) thread("ssdp") { listen(u) }
        return true
    }

    @Synchronized fun stop() {
        val u = udp; udp = null
        if (u != null) { thread("ssdp-bye") { announce(u, false); u.close() }.join(500); u.close() }
        runCatching { http?.close() }; http = null
        subs.clear(); item = null; waiting = false
        pool.shutdownNow(); tell.shutdownNow()
    }

    private fun open(p: Int) = try { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(p), 16) } } catch (e: IOException) { null }
    private fun thread(n: String, run: () -> Unit) = Thread(run, n).apply { isDaemon = true; start() }

    // ------------------------------------------------------------------ being found

    private fun nets(): List<Pair<NetworkInterface, InetAddress>> = try {
        NetworkInterface.getNetworkInterfaces().toList().filter { runCatching { it.isUp && !it.isLoopback && it.supportsMulticast() }.getOrDefault(false) }
            .mapNotNull { n -> n.inetAddresses.toList().firstOrNull { it is Inet4Address && PairRequests.isLocal(it.hostAddress) }?.let { n to it } }
    } catch (e: IOException) { emptyList() }

    private fun listen(u: MulticastSocket) {
        val group = InetSocketAddress(InetAddress.getByName(GROUP), ssdp)
        var joined = emptySet<String>(); var said = 0L
        val b = ByteArray(2048)
        u.soTimeout = 20_000
        while (!u.isClosed) {
            val now = nets(); val names = now.mapTo(HashSet()) { it.first.name + it.second.hostAddress }
            if (names != joined) { // the Wi-Fi came up later than ONCE, or the address changed
                for ((n, _) in now) runCatching { u.joinGroup(group, n) } // already in: fine
                joined = names; said = 0
            }
            if (System.nanoTime() / 1_000_000 - said > AGE * 1000L / 3 || said == 0L) { announce(u, true); said = System.nanoTime() / 1_000_000 }
            val p = DatagramPacket(b, b.size)
            try { u.receive(p) } catch (e: SocketTimeoutException) { continue } catch (e: IOException) { if (u.isClosed) return; Thread.sleep(500); continue }
            runCatching { answer(u, String(p.data, 0, p.length, Charsets.ISO_8859_1), p.address, p.port) }
        }
    }

    private fun answer(u: DatagramSocket, m: String, from: InetAddress, port: Int) {
        if (!m.startsWith("M-SEARCH", true) || !PairRequests.isLocal(from.hostAddress)) return
        val st = header(m, "ST") ?: return
        val hit = if (st == "ssdp:all") kinds else kinds.filter { it.equals(st, true) }
        if (hit.isEmpty()) return
        val here = DatagramSocket().use { it.connect(from, port); it.localAddress.hostAddress } // the address the asker can reach
        for (k in hit) {
            val r = "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=$AGE\r\nEXT:\r\nLOCATION: http://$here:$at/dlna.xml\r\nSERVER: $SERVER\r\nST: $k\r\nUSN: ${usn(k)}\r\n\r\n".toByteArray()
            u.send(DatagramPacket(r, r.size, from, port))
        }
    }

    private fun announce(u: MulticastSocket, here: Boolean) {
        val group = InetAddress.getByName(GROUP)
        for ((n, a) in nets()) runCatching {
            u.networkInterface = n
            repeat(2) { for (k in kinds) {
                val r = ("NOTIFY * HTTP/1.1\r\nHOST: $GROUP:$ssdp\r\nNT: $k\r\nUSN: ${usn(k)}\r\n" + (if (here)
                    "NTS: ssdp:alive\r\nCACHE-CONTROL: max-age=$AGE\r\nLOCATION: http://${a.hostAddress}:$at/dlna.xml\r\nSERVER: $SERVER\r\n" else "NTS: ssdp:byebye\r\n") + "\r\n").toByteArray()
                u.send(DatagramPacket(r, r.size, group, ssdp))
            } }
        }
    }

    private fun usn(k: String) = if (k == udn) udn else "$udn::$k"

    // ------------------------------------------------------------------ requests

    private class Request(val method: String, val path: String, val head: String, val body: String, val from: InetAddress)

    private fun serve(c: Socket) {
        try { c.use {
            c.soTimeout = 5000
            if (!PairRequests.isLocal(c.inetAddress.hostAddress)) return
            val r = read(BufferedInputStream(c.getInputStream()), c.inetAddress) ?: return
            var after: (() -> Unit)? = null
            val out = try { handle(r) { after = it } } catch (e: Fault) { reply(500, XML, fault(e.code, e.message.orEmpty())) }
            c.getOutputStream().apply { write(out); flush() }
            after?.invoke()
        } } catch (e: IOException) { /* it hung up */ } catch (e: RuntimeException) { DiagLog.add("dlna", "${e.javaClass.simpleName} ${e.message}") }
    }

    private fun read(i: InputStream, from: InetAddress): Request? {
        val h = ByteArrayOutputStream()
        var last = 0
        while (true) { val b = i.read(); if (b < 0 || h.size() > 16_384) return null; h.write(b); last = last shl 8 or b; if (last == 0x0D0A0D0A) break }
        val head = h.toString("ISO-8859-1"); val first = head.substringBefore("\r\n").split(' ')
        if (first.size < 2) return null
        val n = header(head, "Content-Length")?.toIntOrNull()
        val body = when {
            n != null -> { if (n !in 0..65_536) return null; val b = ByteArray(n); var at = 0; while (at < n) { val k = i.read(b, at, n - at); if (k < 0) return null; at += k }; b }
            header(head, "Transfer-Encoding")?.contains("chunked", true) == true -> chunks(i) ?: return null
            else -> ByteArray(0)
        }
        return Request(first[0].uppercase(), first[1].substringBefore('?'), head, String(body, Charsets.UTF_8), from)
    }

    private fun chunks(i: InputStream): ByteArray? {
        val o = ByteArrayOutputStream()
        fun line(): String { val s = StringBuilder(); while (true) { val b = i.read(); if (b < 0 || s.length > 200) return ""; if (b == 10) return s.toString().trim(); s.append(b.toChar()) } }
        while (true) {
            val n = line().substringBefore(';').toIntOrNull(16) ?: return null
            if (n == 0) { line(); return o.toByteArray() }
            if (n < 0 || o.size() + n > 65_536) return null
            repeat(n) { val b = i.read(); if (b < 0) return null; o.write(b) }
            line()
        }
    }

    private fun reply(code: Int, type: String = "", body: String = "", more: String = ""): ByteArray {
        val b = body.toByteArray(Charsets.UTF_8)
        val word = when (code) { 200 -> "OK"; 404 -> "Not Found"; 412 -> "Precondition Failed"; 503 -> "Service Unavailable"; else -> "Internal Server Error" }
        return ("HTTP/1.1 $code $word\r\nSERVER: $SERVER\r\nEXT:\r\nConnection: close\r\nContent-Length: ${b.size}\r\n" + (if (type.isEmpty()) "" else "Content-Type: $type\r\n") + more + "\r\n").toByteArray(Charsets.ISO_8859_1) + b
    }

    private fun handle(r: Request, then: (() -> Unit) -> Unit): ByteArray {
        val part = r.path.trim('/').split('/'); val service = part.getOrNull(1).orEmpty()
        return when {
            r.method == "GET" && r.path == "/dlna.xml" -> reply(200, XML, device())
            r.method == "GET" && part[0] == "scpd" && service in SERVICES -> reply(200, XML, scpd(service))
            r.method == "POST" && part[0] == "do" && service in SERVICES -> {
                // the header can't be sent by a web page of someone else: this is no form that a browser would post for it
                val a = header(r.head, "SOAPACTION")?.trim('"').orEmpty()
                if (!a.startsWith("urn:schemas-upnp-org:service:$service:") || '#' !in a) throw Fault(401, "Invalid Action")
                val name = a.substringAfter('#')
                val args = act(service, name, r.body) { player.takeIf { http != null } ?: throw Fault(501, "Off") }
                reply(200, XML, envelope("<u:${name}Response xmlns:u=\"${a.substringBefore('#')}\">" + args.entries.joinToString("") { (k, v) -> "<$k>${esc(v)}</$k>" } + "</u:${name}Response>"))
            }
            r.method == "SUBSCRIBE" && part[0] == "on" && service in SERVICES -> subscribe(r, service, then)
            r.method == "UNSUBSCRIBE" && part[0] == "on" -> { subs.remove(header(r.head, "SID")); reply(200) }
            else -> reply(404)
        }
    }

    // ------------------------------------------------------------------ what can be asked

    private class Fault(val code: Int, m: String) : Exception(m)

    private fun act(service: String, name: String, body: String, p: () -> Player): Map<String, String> {
        if (SERVICES.getValue(service).none { it.startsWith("$name ") }) throw Fault(401, "Invalid Action")
        if (service != "ConnectionManager" && (arg(body, "InstanceID") ?: "0") != "0") throw Fault(if (service == "AVTransport") 718 else 702, "Invalid InstanceID")
        return when (name) {
            "SetAVTransportURI" -> {
                val i = item(arg(body, "CurrentURI").orEmpty(), arg(body, "CurrentURIMetaData").orEmpty()) ?: throw Fault(716, "Resource not found")
                val on = item != null && !waiting && p().state().now.let { it == Now.PLAYING || it == Now.LOADING }
                item = i; waiting = true
                if (on) begin(p(), i) // the next one of a list, while the last is still running
                changed(); emptyMap()
            }
            "Play" -> {
                val i = item ?: throw Fault(701, "Transition not available")
                if (waiting || p().state().now == Now.NOTHING) begin(p(), i) else p().play()
                changed(); emptyMap()
            }
            "Pause" -> { p().pause(); changed(); emptyMap() }
            "Stop" -> { if (item != null && !waiting) p().end(); waiting = item != null; changed(); emptyMap() }
            "Seek" -> {
                if (arg(body, "Unit") !in setOf("REL_TIME", "ABS_TIME")) throw Fault(710, "Seek mode not supported")
                p().seek(millis(arg(body, "Target").orEmpty()) ?: throw Fault(711, "Illegal seek target")); emptyMap()
            }
            "Next", "Previous", "SetPlayMode" -> emptyMap()
            "GetTransportInfo" -> mapOf("CurrentTransportState" to transport(), "CurrentTransportStatus" to "OK", "CurrentSpeed" to "1")
            "GetPositionInfo" -> { val s = state(); val t = clock(s.pos)
                mapOf("Track" to if (item == null) "0" else "1", "TrackDuration" to clock(s.dur), "TrackMetaData" to "", "TrackURI" to item?.url.orEmpty(),
                    "RelTime" to t, "AbsTime" to t, "RelCount" to "2147483647", "AbsCount" to "2147483647") }
            "GetMediaInfo" -> mapOf("NrTracks" to if (item == null) "0" else "1", "MediaDuration" to clock(state().dur), "CurrentURI" to item?.url.orEmpty(), "CurrentURIMetaData" to "",
                "NextURI" to "", "NextURIMetaData" to "", "PlayMedium" to "NETWORK", "RecordMedium" to "NOT_IMPLEMENTED", "WriteStatus" to "NOT_IMPLEMENTED")
            "GetDeviceCapabilities" -> mapOf("PlayMedia" to "NETWORK", "RecMedia" to "NOT_IMPLEMENTED", "RecQualityModes" to "NOT_IMPLEMENTED")
            "GetTransportSettings" -> mapOf("PlayMode" to "NORMAL", "RecQualityMode" to "NOT_IMPLEMENTED")
            "GetCurrentTransportActions" -> mapOf("Actions" to actions())
            "GetVolume" -> mapOf("CurrentVolume" to p().volume().coerceIn(0, 100).toString())
            "SetVolume" -> { p().volume((arg(body, "DesiredVolume")?.trim()?.toIntOrNull() ?: throw Fault(402, "Invalid Args")).coerceIn(0, 100)); changed(); emptyMap() }
            "GetMute" -> mapOf("CurrentMute" to if (p().muted()) "1" else "0")
            "SetMute" -> { p().mute(arg(body, "DesiredMute")?.trim()?.lowercase() in setOf("1", "true", "yes")); changed(); emptyMap() }
            "ListPresets" -> mapOf("CurrentPresetNameList" to "FactoryDefaults")
            "SelectPreset" -> emptyMap()
            "GetProtocolInfo" -> mapOf("Source" to "", "Sink" to SINK)
            "GetCurrentConnectionIDs" -> mapOf("ConnectionIDs" to "0")
            "GetCurrentConnectionInfo" -> mapOf("RcsID" to "0", "AVTransportID" to "0", "ProtocolInfo" to "", "PeerConnectionManager" to "", "PeerConnectionID" to "-1", "Direction" to "Input", "Status" to "OK")
            else -> throw Fault(401, "Invalid Action")
        }
    }

    private fun begin(p: Player, i: Item) { if (!p.open(i)) throw Fault(701, "Transition not available"); waiting = false }

    private fun state() = if (item == null || waiting) State(Now.NOTHING, 0, 0) else player.state()
    private fun transport() = if (item == null) "NO_MEDIA_PRESENT" else when (state().now) { Now.NOTHING -> "STOPPED"; Now.LOADING -> "TRANSITIONING"; Now.PLAYING -> "PLAYING"; Now.PAUSED -> "PAUSED_PLAYBACK" }
    private fun actions() = when (transport()) { "NO_MEDIA_PRESENT" -> ""; "PLAYING" -> "Pause,Stop,Seek"; "PAUSED_PLAYBACK" -> "Play,Stop,Seek"; "TRANSITIONING" -> "Stop"; else -> "Play" }

    // ------------------------------------------------------------------ telling the apps that asked to be told

    private class Sub(val service: String, val to: URI, @Volatile var until: Long) { var n = 0L; var last = "" }
    private val subs = ConcurrentHashMap<String, Sub>()

    private fun subscribe(r: Request, service: String, then: (() -> Unit) -> Unit): ByteArray {
        val now = System.nanoTime() / 1_000_000_000
        subs.values.removeAll { it.until < now }
        val sid = header(r.head, "SID") ?: "uuid:${UUID.randomUUID()}"
        val old = subs[sid]
        if (old != null) old.until = now + AGE
        else {
            val to = header(r.head, "CALLBACK")?.let { Regex("<([^>]+)>").find(it) }?.let { runCatching { URI(it.groupValues[1]) }.getOrNull() }
            // only back to whoever asks: nobody can make the TV knock at another door
            if (header(r.head, "SID") != null || to == null || to.scheme != "http" || to.host == null || runCatching { InetAddress.getByName(to.host) }.getOrNull() != r.from) return reply(412)
            if (subs.size >= 12) return reply(503)
            val s = Sub(service, to, now + AGE); subs[sid] = s
            then { tell.execute { send(sid, s) } }
        }
        return reply(200, more = "SID: $sid\r\nTIMEOUT: Second-$AGE\r\n")
    }

    /** Something started, stopped or was paused, here or at the TV: call it as often as you like. */
    fun changed() { if (subs.isNotEmpty()) for ((id, s) in subs) try { tell.execute { send(id, s) } } catch (e: java.util.concurrent.RejectedExecutionException) { return } }

    private fun send(sid: String, s: Sub) {
        if (subs[sid] !== s) return
        val say = when (s.service) {
            "AVTransport" -> "<LastChange>" + esc("<Event xmlns=\"urn:schemas-upnp-org:metadata-1-0/AVT/\"><InstanceID val=\"0\"><TransportState val=\"${transport()}\"/><TransportStatus val=\"OK\"/>" +
                "<CurrentTransportActions val=\"${actions()}\"/><AVTransportURI val=\"${esc(item?.url.orEmpty())}\"/><CurrentTrackURI val=\"${esc(item?.url.orEmpty())}\"/><CurrentTrackDuration val=\"${clock(state().dur)}\"/></InstanceID></Event>") + "</LastChange>"
            "RenderingControl" -> "<LastChange>" + esc("<Event xmlns=\"urn:schemas-upnp-org:metadata-1-0/RCS/\"><InstanceID val=\"0\"><Volume channel=\"Master\" val=\"${player.volume().coerceIn(0, 100)}\"/><Mute channel=\"Master\" val=\"${if (player.muted()) 1 else 0}\"/></InstanceID></Event>") + "</LastChange>"
            else -> "<SourceProtocolInfo></SourceProtocolInfo><SinkProtocolInfo>${esc(SINK)}</SinkProtocolInfo><CurrentConnectionIDs>0</CurrentConnectionIDs>"
        }
        if (say == s.last) return
        val body = ("<?xml version=\"1.0\"?><e:propertyset xmlns:e=\"urn:schemas-upnp-org:event-1-0\">" + Regex("<(\\w+)>.*?</\\1>").findAll(say).joinToString("") { "<e:property>${it.value}</e:property>" } + "</e:propertyset>").toByteArray()
        val port = if (s.to.port > 0) s.to.port else 80
        try {
            Socket().use { c ->
                c.connect(InetSocketAddress(s.to.host, port), 2000); c.soTimeout = 2000
                c.getOutputStream().apply {
                    write(("NOTIFY ${s.to.rawPath.ifEmpty { "/" }}${s.to.rawQuery?.let { "?$it" }.orEmpty()} HTTP/1.1\r\nHOST: ${s.to.host}:$port\r\nCONTENT-TYPE: $XML\r\nNT: upnp:event\r\nNTS: upnp:propchange\r\n" +
                        "SID: $sid\r\nSEQ: ${s.n++}\r\nConnection: close\r\nCONTENT-LENGTH: ${body.size}\r\n\r\n").toByteArray() + body); flush()
                }
                c.getInputStream().read()
            }
            s.last = say
        } catch (e: SocketTimeoutException) { s.last = say } // heard, but too busy to say so
        catch (e: IOException) { subs.remove(sid, s) } // the app was closed
    }

    // ------------------------------------------------------------------ the papers

    private fun device() = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<root xmlns=\"urn:schemas-upnp-org:device-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion><device>" +
        "<deviceType>$DEVICE</deviceType><friendlyName>${esc(name())}</friendlyName><manufacturer>ONCE</manufacturer><modelName>ONCE</modelName><modelDescription>ONCE</modelDescription><UDN>$udn</UDN>" +
        "<dlna:X_DLNADOC xmlns:dlna=\"urn:schemas-dlna-org:device-1-0\">DMR-1.50</dlna:X_DLNADOC><serviceList>" +
        SERVICES.keys.joinToString("") { "<service><serviceType>urn:schemas-upnp-org:service:$it:1</serviceType><serviceId>urn:upnp-org:serviceId:$it</serviceId><SCPDURL>/scpd/$it</SCPDURL><controlURL>/do/$it</controlURL><eventSubURL>/on/$it</eventSubURL></service>" } +
        "</serviceList></device></root>"

    companion object {
        const val PORT = 8766
        const val SSDP = 1900
        private const val GROUP = "239.255.255.250"
        private const val AGE = 1800
        private const val DEVICE = "urn:schemas-upnp-org:device:MediaRenderer:1"
        private const val SERVER = "Linux/4 UPnP/1.0 ONCE/1"
        private const val XML = "text/xml; charset=\"utf-8\""

        /** Every action: its name, what goes in, and after "=" what comes out; each as argument:state variable. */
        private val SERVICES = linkedMapOf(
            "AVTransport" to listOf(
                "SetAVTransportURI InstanceID:A_ARG_TYPE_InstanceID CurrentURI:AVTransportURI CurrentURIMetaData:AVTransportURIMetaData =",
                "GetMediaInfo InstanceID:A_ARG_TYPE_InstanceID = NrTracks:NumberOfTracks MediaDuration:CurrentMediaDuration CurrentURI:AVTransportURI CurrentURIMetaData:AVTransportURIMetaData NextURI:NextAVTransportURI NextURIMetaData:NextAVTransportURIMetaData PlayMedium:PlaybackStorageMedium RecordMedium:RecordStorageMedium WriteStatus:RecordMediumWriteStatus",
                "GetTransportInfo InstanceID:A_ARG_TYPE_InstanceID = CurrentTransportState:TransportState CurrentTransportStatus:TransportStatus CurrentSpeed:TransportPlaySpeed",
                "GetPositionInfo InstanceID:A_ARG_TYPE_InstanceID = Track:CurrentTrack TrackDuration:CurrentTrackDuration TrackMetaData:CurrentTrackMetaData TrackURI:CurrentTrackURI RelTime:RelativeTimePosition AbsTime:AbsoluteTimePosition RelCount:RelativeCounterPosition AbsCount:AbsoluteCounterPosition",
                "GetDeviceCapabilities InstanceID:A_ARG_TYPE_InstanceID = PlayMedia:PossiblePlaybackStorageMedia RecMedia:PossibleRecordStorageMedia RecQualityModes:PossibleRecordQualityModes",
                "GetTransportSettings InstanceID:A_ARG_TYPE_InstanceID = PlayMode:CurrentPlayMode RecQualityMode:CurrentRecordQualityMode",
                "GetCurrentTransportActions InstanceID:A_ARG_TYPE_InstanceID = Actions:CurrentTransportActions",
                "Stop InstanceID:A_ARG_TYPE_InstanceID =", "Play InstanceID:A_ARG_TYPE_InstanceID Speed:TransportPlaySpeed =", "Pause InstanceID:A_ARG_TYPE_InstanceID =",
                "Seek InstanceID:A_ARG_TYPE_InstanceID Unit:A_ARG_TYPE_SeekMode Target:A_ARG_TYPE_SeekTarget =", "Next InstanceID:A_ARG_TYPE_InstanceID =", "Previous InstanceID:A_ARG_TYPE_InstanceID =",
                "SetPlayMode InstanceID:A_ARG_TYPE_InstanceID NewPlayMode:CurrentPlayMode ="),
            "RenderingControl" to listOf(
                "ListPresets InstanceID:A_ARG_TYPE_InstanceID = CurrentPresetNameList:PresetNameList", "SelectPreset InstanceID:A_ARG_TYPE_InstanceID PresetName:A_ARG_TYPE_PresetName =",
                "GetMute InstanceID:A_ARG_TYPE_InstanceID Channel:A_ARG_TYPE_Channel = CurrentMute:Mute", "SetMute InstanceID:A_ARG_TYPE_InstanceID Channel:A_ARG_TYPE_Channel DesiredMute:Mute =",
                "GetVolume InstanceID:A_ARG_TYPE_InstanceID Channel:A_ARG_TYPE_Channel = CurrentVolume:Volume", "SetVolume InstanceID:A_ARG_TYPE_InstanceID Channel:A_ARG_TYPE_Channel DesiredVolume:Volume ="),
            "ConnectionManager" to listOf(
                "GetProtocolInfo = Source:SourceProtocolInfo Sink:SinkProtocolInfo", "GetCurrentConnectionIDs = ConnectionIDs:CurrentConnectionIDs",
                "GetCurrentConnectionInfo ConnectionID:A_ARG_TYPE_ConnectionID = RcsID:A_ARG_TYPE_RcsID AVTransportID:A_ARG_TYPE_AVTransportID ProtocolInfo:A_ARG_TYPE_ProtocolInfo PeerConnectionManager:A_ARG_TYPE_ConnectionManager PeerConnectionID:A_ARG_TYPE_ConnectionID Direction:A_ARG_TYPE_Direction Status:A_ARG_TYPE_ConnectionStatus"),
        )
        private val VALUES = mapOf(
            "TransportState" to "STOPPED PLAYING TRANSITIONING PAUSED_PLAYBACK NO_MEDIA_PRESENT", "TransportStatus" to "OK ERROR_OCCURRED", "TransportPlaySpeed" to "1", "CurrentPlayMode" to "NORMAL",
            "A_ARG_TYPE_SeekMode" to "REL_TIME ABS_TIME", "A_ARG_TYPE_Channel" to "Master", "A_ARG_TYPE_PresetName" to "FactoryDefaults", "A_ARG_TYPE_Direction" to "Input Output",
            "A_ARG_TYPE_ConnectionStatus" to "OK ContentFormatMismatch InsufficientBandwidth UnreliableChannel Unknown")
        private val NUMBERS = mapOf("A_ARG_TYPE_InstanceID" to "ui4", "NumberOfTracks" to "ui4", "CurrentTrack" to "ui4", "RelativeCounterPosition" to "i4", "AbsoluteCounterPosition" to "i4", "Volume" to "ui2", "Mute" to "boolean",
            "A_ARG_TYPE_ConnectionID" to "i4", "A_ARG_TYPE_RcsID" to "i4", "A_ARG_TYPE_AVTransportID" to "i4")
        private val EVENTED = setOf("LastChange", "SourceProtocolInfo", "SinkProtocolInfo", "CurrentConnectionIDs")

        /** What the TV can play: a sender picks one of these. */
        internal val SINK = (listOf("video/mp4", "video/x-matroska", "video/webm", "video/mpeg", "video/mp2t", "video/vnd.dlna.mpeg-tts", "video/quicktime", "video/3gpp", "video/x-m4v", "application/vnd.apple.mpegurl", "application/x-mpegURL", "application/dash+xml",
            "audio/mpeg", "audio/mp4", "audio/x-m4a", "audio/aac", "audio/flac", "audio/x-flac", "audio/ogg", "audio/wav", "audio/x-wav", "audio/L16", "image/jpeg", "image/png", "image/webp", "image/gif").map { "http-get:*:$it:*" } +
            listOf("JPEG_SM", "JPEG_MED", "JPEG_LRG").map { "http-get:*:image/jpeg:DLNA.ORG_PN=$it" } + "http-get:*:video/mp4:DLNA.ORG_PN=AVC_MP4_BL_L31_HD_AAC" + "http-get:*:audio/mpeg:DLNA.ORG_PN=MP3").joinToString(",")

        internal fun scpd(service: String): String {
            val vars = LinkedHashSet<String>()
            val acts = SERVICES.getValue(service).joinToString("") { a ->
                val (left, right) = a.split("=").map { it.trim() }; val l = left.split(' ')
                fun args(s: List<String>, d: String) = s.filter { it.isNotEmpty() }.joinToString("") { val (n, v) = it.split(':'); vars += v; "<argument><name>$n</name><direction>$d</direction><relatedStateVariable>$v</relatedStateVariable></argument>" }
                "<action><name>${l[0]}</name><argumentList>${args(l.drop(1), "in")}${args(right.split(' '), "out")}</argumentList></action>"
            }
            if (service != "ConnectionManager") vars += "LastChange"
            return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<scpd xmlns=\"urn:schemas-upnp-org:service-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion><actionList>$acts</actionList><serviceStateTable>" +
                vars.joinToString("") { v -> "<stateVariable sendEvents=\"${if (v in EVENTED) "yes" else "no"}\"><name>$v</name><dataType>${NUMBERS[v] ?: "string"}</dataType>" +
                    (VALUES[v]?.let { "<allowedValueList>" + it.split(' ').joinToString("") { x -> "<allowedValue>$x</allowedValue>" } + "</allowedValueList>" } ?: "") +
                    (if (v == "Volume") "<allowedValueRange><minimum>0</minimum><maximum>100</maximum><step>1</step></allowedValueRange>" else "") + "</stateVariable>" } + "</serviceStateTable></scpd>"
        }

        private fun envelope(s: String) = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body>$s</s:Body></s:Envelope>"
        private fun fault(code: Int, m: String) = envelope("<s:Fault><faultcode>s:Client</faultcode><faultstring>UPnPError</faultstring><detail><UPnPError xmlns=\"urn:schemas-upnp-org:control-1-0\"><errorCode>$code</errorCode><errorDescription>${esc(m)}</errorDescription></UPnPError></detail></s:Fault>")

        internal fun header(m: String, name: String): String? = m.lineSequence().drop(1).firstOrNull { it.substringBefore(':', "").trim().equals(name, true) }?.substringAfter(':')?.trim()

        internal fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        internal fun plain(s: String): String = Regex("&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|lt|gt|quot|apos|amp);").replace(s) { m ->
            when (val e = m.groupValues[1]) { "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"; "amp" -> "&"
                else -> (if (e[1] == 'x') e.drop(2).toInt(16) else e.drop(1).toInt()).let { n -> if (Character.isValidCodePoint(n) && n >= 32) String(Character.toChars(n)) else "" } } }

        /** Read by hand, not with an XML parser: nothing in such a message can make the TV open a file. */
        internal fun arg(xml: String, name: String): String? {
            val m = Regex("<(?:[\\w.-]+:)?${Regex.escape(name)}(?:\\s[^>]*)?(?:/>|>(.*?)</(?:[\\w.-]+:)?${Regex.escape(name)}\\s*>)", RegexOption.DOT_MATCHES_ALL).find(xml) ?: return null
            val v = m.groups[1]?.value.orEmpty().trim()
            return if (v.startsWith("<![CDATA[")) v.removePrefix("<![CDATA[").removeSuffix("]]>") else plain(v)
        }

        /** Null: no address the TV can fetch. [about] is the sender's description of it (DIDL-Lite), often empty. */
        internal fun item(address: String, about: String): Item? {
            val url = address.trim()
            val u = runCatching { URI(url.replace(" ", "%20")) }.getOrNull()
            if (url.length > 4000 || u?.host == null || u.scheme?.lowercase() !in setOf("http", "https")) return null
            val res = Regex("<res\\b[^>]*protocolInfo=[\"']([^\"']*)", RegexOption.IGNORE_CASE).find(about)?.groupValues?.get(1).orEmpty().split(':')
            val end = u.path.orEmpty().substringAfterLast('/').substringAfterLast('.', "").lowercase()
            val mime = res.getOrElse(2) { "" }.lowercase().takeIf { '/' in it && '*' !in it } ?: MIME[end].orEmpty()
            val c = arg(about, "class").orEmpty().lowercase()
            val kind = when {
                "image" in c || "photo" in c || mime.startsWith("image/") -> "image"
                "audio" in c || "music" in c || mime.startsWith("audio/") && "mpegurl" !in mime -> "audio"
                else -> "video"
            }
            val file = runCatching { java.net.URLDecoder.decode(u.rawPath.orEmpty().substringAfterLast('/'), "UTF-8") }.getOrDefault("").substringBeforeLast('.')
            return Item(u.toString(), (arg(about, "title")?.trim().orEmpty().ifEmpty { if (file.any { it == ' ' || it == '-' }) file else "" }).take(200), (arg(about, "artist") ?: arg(about, "creator")).orEmpty().trim().take(200), kind, mime,
                arg(about, "albumArtURI").orEmpty().trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }.orEmpty())
        }
        /** The first web address in what someone shared ("Look at this: https://…"). Its [Item.mime] is empty when it is a page, not a file to play. */
        @JvmStatic fun shared(text: String): Item? {
            val u = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE).find(text)?.value?.trimEnd('.', ',', ')', ']', '!', '?', ';', '\'') ?: Regex("^[\\w-]+(\\.[\\w-]+)+(/\\S*)?$").find(text.trim())?.value?.let { "https://$it" } ?: return null
            return item(u, "")
        }

        private val MIME = mapOf("mp4" to "video/mp4", "m4v" to "video/mp4", "mkv" to "video/x-matroska", "webm" to "video/webm", "mov" to "video/quicktime", "ts" to "video/mp2t", "3gp" to "video/3gpp", "avi" to "video/x-msvideo",
            "m3u8" to "application/vnd.apple.mpegurl", "mpd" to "application/dash+xml", "mp3" to "audio/mpeg", "m4a" to "audio/mp4", "aac" to "audio/aac", "flac" to "audio/flac", "ogg" to "audio/ogg", "opus" to "audio/ogg", "wav" to "audio/wav",
            "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "webp" to "image/webp", "gif" to "image/gif", "heic" to "image/heic")

        internal fun clock(ms: Long): String { val s = maxOf(0, ms) / 1000; return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) }
        internal fun millis(t: String): Long? {
            val p = t.trim().split(':'); if (p.size != 3) return null
            val h = p[0].toLongOrNull() ?: return null; val m = p[1].toLongOrNull() ?: return null; val s = p[2].toDoubleOrNull() ?: return null
            return if (h < 0 || m !in 0..59 || s < 0 || s >= 60 || s.isNaN()) null else (h * 3600 + m * 60) * 1000 + Math.round(s * 1000)
        }
    }
}
