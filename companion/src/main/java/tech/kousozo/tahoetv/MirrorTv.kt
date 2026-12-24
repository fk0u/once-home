package tech.kousozo.tahoetv

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.IOException
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.Mirror
import tech.kousozo.tahoetv.core.TvShow

/** "Screen mirroring" as the page sees it; [MirrorService] does the work. Main thread only. */
object MirrorTv {
    enum class At { OFF, CONNECTING, ASKING, LIVE }
    var at by mutableStateOf(At.OFF); internal set
    /** An [I18n] key to tell the viewer, "" for none. */
    var note by mutableStateOf(""); internal set
    /** From this screen to the TV's in ms, measured; -1: not known yet. */
    var delayMs by mutableIntStateOf(-1); internal set
    var weak by mutableStateOf(false); internal set
    val on get() = at != At.OFF

    /** [consent]: Android's own answer to "Start sharing your screen?", good for one time. */
    fun start(c: Context, consent: Intent, sound: Boolean) {
        at = At.CONNECTING; note = ""; delayMs = -1; weak = false
        try { androidx.core.content.ContextCompat.startForegroundService(c, Intent(c, MirrorService::class.java).putExtra("consent", consent).putExtra("sound", sound)) }
        catch (e: IllegalStateException) { at = At.OFF; note = "mirror.err" }
    }

    fun stop() { MirrorService.live?.end("") ?: run { at = At.OFF } }
}

/** Sends this phone's screen (and, from Android 10, what its apps play) to the TV until either side stops. Nothing is captured
 *  before the TV has said yes. */
class MirrorService : Service() {
    companion object {
        internal var live: MirrorService? = null
        private const val CH = "once_mirror"
        private const val STOP = "stop"
        private const val QUIET_MS = 8000L

        /** At the start of the app: gives the phone its volume back in case Android ended us while it was off. */
        fun unhush(c: Context) { if (live == null) loud(c) }

        private fun loud(c: Context) {
            val p = c.getSharedPreferences("mirror", 0); val v = p.getInt("volume", 0)
            if (v == 0) return
            p.edit().remove("volume").apply()
            val am = c.getSystemService(AudioManager::class.java)
            if (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) }
        }
    }

    private val ui = Handler(Looper.getMainLooper())
    private val queue = Mirror.Queue()
    private val pace = Mirror.Pace()
    private var link: Mirror.Link? = null
    private var consent: Intent? = null
    private var sound = false
    private var projection: MediaProjection? = null
    private var screen: ScreenFeed? = null
    private var ears: SoundFeed? = null
    private var wifi: WifiManager.WifiLock? = null
    private var cpu: PowerManager.WakeLock? = null
    private var ended = false
    @Volatile private var heard = 0L
    @Volatile private var way = Long.MAX_VALUE // µs there and back at best: what a message needs when nothing is in front of it

    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); live = this }

    @Suppress("DEPRECATION")
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i == null || i.action == STOP) { end(""); return START_NOT_STICKY }
        if (consent != null) return START_NOT_STICKY // already at it
        consent = i.getParcelableExtra("consent"); sound = i.getBooleanExtra("sound", false)
        val dev = Sync.devices(this).active()
        try { foreground(dev?.name.orEmpty().ifBlank { "ONCE" }) } catch (e: RuntimeException) { android.util.Log.w("ONCE", "mirror", e); end("mirror.err"); return START_NOT_STICKY }
        if (dev == null || consent == null) { end(if (dev == null) "photo.no_tv" else "mirror.err"); return START_NOT_STICKY }
        awake()
        val size = realSize(this)
        Thread({ talk(Mirror.Link(dev.host, dev.token, Build.MODEL.orEmpty()), size) }, "once-mirror-net").start()
        return START_NOT_STICKY
    }

    /** Asks the TV, then sends whatever is in [queue] until it is over. */
    private fun talk(l: Mirror.Link, size: Point) {
        try {
            val ask = l.ask(size.x, size.y)
            ui.post { if (ended) l.close() else { link = l; if (ask) MirrorTv.at = MirrorTv.At.ASKING; ready(l.fps) } }
            heard = SystemClock.elapsedRealtime()
            l.connect(::on)
        } catch (e: IOException) { ui.post { end((e as? TvShow.Refused)?.code ?: "mirror.lan") }; return }
        ui.post(::beat)
        while (true) {
            val i = queue.take(SystemClock::elapsedRealtime) ?: break
            l.send(i.type, i.time, i.data)
            if (i.type == Mirror.BYE) break
        }
        l.close()
    }

    /** Twice a second: tells the TV that we are here, and fits the picture to what the Wi-Fi takes. */
    private fun beat() {
        if (ended) return
        val now = SystemClock.elapsedRealtime()
        if (now - heard > QUIET_MS) { end("mirror.lost"); return }
        put(Mirror.PING, micros())
        if (projection != null && pace.tick(queue.waited(now), now)) { screen?.bitrate(pace.bitrate); MirrorTv.weak = pace.weak }
        // Chrome and some others don't let their sound be taken. Then it has to come from the phone, or nobody hears it.
        ears?.let { if (now - it.last > 1500 && getSystemService(AudioManager::class.java).isMusicActive) loud(this) }
        cpu?.acquire(60_000)
        ui.postDelayed(::beat, 500)
    }

    private fun micros() = System.nanoTime() / 1000
    private fun put(type: Char, time: Long, data: ByteArray = ByteArray(0)) = queue.put(type, time, data, SystemClock.elapsedRealtime())

    /** From the TV, on the network's thread. */
    private fun on(m: Mirror.Message?) {
        val t = micros(); heard = SystemClock.elapsedRealtime()
        when (m?.type) {
            null -> ui.post { end("mirror.lost") }
            Mirror.READY -> ui.post(::show)
            Mirror.WANT_KEY -> { queue.restart(); ui.post { screen?.whole() } }
            Mirror.PONG -> { way = minOf(way, t - m.time); queue.answered(m.time) }
            Mirror.SHOWN -> if (way != Long.MAX_VALUE) {
                val ms = ((t - m.time - way / 2) / 1000).coerceIn(0, 60_000).toInt()
                ui.post { if (!ended) { MirrorTv.at = MirrorTv.At.LIVE; MirrorTv.delayMs = if (MirrorTv.delayMs < 0) ms else (MirrorTv.delayMs * 3 + ms) / 4 } }
            }
            Mirror.BYE -> { val why = "mirror." + m.text().ifEmpty { "tv_stopped" }; ui.post { end(if (why in I18n.table("en")) why else "mirror.lost") } } // a newer TV may have more reasons
        }
    }

    /** Everything but the capture itself, while the TV opens its screen or asks: the picture is there sooner. */
    private fun ready(fps: Int) {
        screen = ScreenFeed(this, fps, pace.bitrate, { shape -> put(Mirror.SHAPE, micros(), shape.put("rate", SoundFeed.RATE).toString().toByteArray()) }, ::put) { ui.post { end("mirror.err") } }.also { it.prepare() }
    }

    /** The TV said yes. */
    private fun show() {
        val ok = consent; val s = screen; if (ended || projection != null || ok == null || s == null) return
        try {
            val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, ok) ?: throw IllegalStateException("no projection")
            projection = p
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() = end("") // from the status bar, or because the phone was locked
                override fun onCapturedContentResize(w: Int, h: Int) = s.content(w, h)
            }, ui)
            s.start(p)
            if (sound && Build.VERSION.SDK_INT >= 29) ears = SoundFeed.open(p, { put(Mirror.SOUND, micros(), it) }) { ui.post { if (!ended) hush() } }?.also { it.start() }
        } catch (e: RuntimeException) { android.util.Log.w("ONCE", "mirror", e); end("mirror.err") }
    }

    /** The sound comes out of the TV now: from the phone too it would be an echo. What apps play is taken before the volume. [beat] undoes it. */
    private fun hush() {
        val am = getSystemService(AudioManager::class.java); val v = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (v == 0 || am.isVolumeFixed) return
        getSharedPreferences("mirror", 0).edit().putInt("volume", v).commit()
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
    }

    /** Over. [note]: why, when it was not this phone's own choice. */
    fun end(note: String) {
        if (ended) return
        ended = true
        ui.removeCallbacksAndMessages(null)
        MirrorTv.at = MirrorTv.At.OFF; MirrorTv.note = note; MirrorTv.delayMs = -1; MirrorTv.weak = false
        ears?.close(); screen?.close()
        queue.restart(); put(Mirror.BYE, 0) // the sending thread closes the connection after this
        val l = link; Thread { SystemClock.sleep(1500); queue.close(); l?.close() }.start() // or, when it is stuck, this one
        runCatching { projection?.stop() }
        androidx.core.app.ServiceCompat.stopForeground(this, androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        end("")
        if (wifi?.isHeld == true) wifi?.release()
        if (cpu?.isHeld == true) cpu?.release()
        if (live === this) live = null
        loud(this)
        super.onDestroy()
    }

    private fun awake() {
        val app = applicationContext
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        wifi = (app.getSystemService(Context.WIFI_SERVICE) as WifiManager).createWifiLock(mode, "once:mirror").apply { setReferenceCounted(false); acquire() }
        cpu = (app.getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "once:mirror").apply { setReferenceCounted(false); acquire(60_000) } // beat() renews it
    }

    private fun foreground(tv: String) {
        val lang = PhoneRegion.language
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CH, I18n.get(lang, "mirror.title"), NotificationManager.IMPORTANCE_LOW))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val stop = PendingIntent.getService(this, 44, Intent(this, MirrorService::class.java).setAction(STOP), flags)
        val n = androidx.core.app.NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle(I18n.get(lang, "mirror.live")).setContentText(tv).setContentIntent(PendingIntent.getActivity(this, 43, Shortcuts.intent(this, "mirror"), flags))
            .setOngoing(true).addAction(0, I18n.get(lang, "mirror.stop"), stop).build()
        androidx.core.app.ServiceCompat.startForeground(this, 43, n, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0)
    }
}

/** The whole screen as it is held now. */
@Suppress("DEPRECATION")
private fun realSize(c: Context): Point = Point().also { c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(it) }

/** The screen as H.264: a picture each time something on it changes. All on a thread of its own, except the constructor.
 *  [shape] gets {w, h, config} before the first picture of each size; [put] says false when only a whole picture is of use now. */
private class ScreenFeed(
    private val c: Context, private val fps: Int, private var bitrate: Int,
    private val shape: (org.json.JSONObject) -> Unit, private val put: (Char, Long, ByteArray) -> Boolean, private val failed: () -> Unit,
) {
    private val thread = HandlerThread("once-mirror", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val h = Handler(thread.looper)
    private val screens = c.getSystemService(DisplayManager::class.java)
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var codec: MediaCodec? = null
    private var input: Surface? = null
    private var full = Point() // the screen, or the part of it that is shared
    private var w = 0; private var ht = 0 // what is sent of it
    /** Long side and pictures a second: a phone whose encoder can't keep up goes one further, because a softer picture beats a late one. */
    private val steps = listOf(1280 to fps, 1280 to 30, 960 to 24, 640 to 15).distinct()
    private var step = 0
    private var late = 0; private var since = 0L // pictures in a row that came out late, and from when
    private var early: org.json.JSONObject? = null // a shape from an encoder that has one before its first picture
    private var told = false // onCapturedContentResize knows better than the display how big the picture is (one app, half a screen)
    private var faults = 0
    private var last = 0L // the time of the picture before, µs
    private var redrawn = 0L // when [redraw] asked for a picture that has not come yet
    private var asked = 0L
    private var closed = false

    private val turned = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) { if (id == Display.DEFAULT_DISPLAY && !told) realSize(c).let { size(it.x, it.y) } }
    }

    fun prepare() = h.post { realSize(c).let { size(it.x, it.y) } }
    fun start(p: MediaProjection) = h.post {
        if (closed) return@post
        projection = p; screens.registerDisplayListener(turned, h)
        if (!told) realSize(c).let { size(it.x, it.y) }
        early?.let(shape); early = null
        if (display == null) try { attach() } catch (e: RuntimeException) { fail(e) }
    }
    fun content(w: Int, h: Int) { this.h.post { told = true; size(w, h) } }
    fun bitrate(b: Int) { h.post { bitrate = b; tell(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, b) } }
    /** The TV needs a whole picture. */
    fun whole() { h.post { key() } }

    fun close() {
        h.post {
            closed = true
            screens.unregisterDisplayListener(turned)
            runCatching { display?.release() }; drop(codec, input)
            thread.quitSafely()
        }
    }

    private fun size(rawW: Int, rawH: Int) {
        if (closed || rawW <= 0 || rawH <= 0) return
        full = Point(rawW, rawH)
        if (Mirror.fit(rawW, rawH, steps[step].first) != w to ht) build()
    }

    /** A new encoder for the size as it is now. What waited in the old one is dropped with it. */
    private fun build() {
        val oldCodec = codec; val oldInput = input
        Mirror.fit(full.x, full.y, steps[step].first).let { (a, b) -> w = a; ht = b }
        late = 0; early = null
        try {
            val k = runCatching { encoder(true) }.getOrElse { encoder(false) } // not every phone takes the finer settings
            codec = k; input = k.createInputSurface(); k.start()
            attach()
        } catch (e: RuntimeException) { fail(e) } catch (e: IOException) { fail(e) }
        drop(oldCodec, oldInput)
    }

    /** The capture: from here on what is on the screen goes into the encoder. */
    private fun attach() {
        val p = projection ?: return; val d = display; val dpi = c.resources.displayMetrics.densityDpi
        if (d == null) display = p.createVirtualDisplay("ONCE", w, ht, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, input, null, h)
        else { d.resize(w, ht, dpi); d.surface = input }
    }

    private fun fail(e: Exception) { android.util.Log.w("ONCE", "mirror", e); if (!closed) failed() }
    private fun drop(k: MediaCodec?, s: Surface?) { runCatching { k?.stop() }; runCatching { k?.release() }; runCatching { s?.release() } }

    private fun encoder(fine: Boolean): MediaCodec {
        val k = MediaCodec.createEncoderByType(AVC)
        try {
            val can = k.codecInfo.getCapabilitiesForType(AVC)
            val rate = steps[step].second.let { if (it > 30 && !can.videoCapabilities.areSizeAndRateSupported(w, ht, it.toDouble())) 30 else it }
            val f = MediaFormat.createVideoFormat(AVC, w, ht)
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            f.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            f.setInteger(MediaFormat.KEY_FRAME_RATE, rate)
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 10) // the TV asks when it needs one sooner
            f.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, REPEAT_US) // on a still screen: sharper, and it pushes the last picture through the TV's decoder
            if (fine) {
                f.setFloat("max-fps-to-encoder", rate.toFloat())
                f.setInteger(MediaFormat.KEY_PRIORITY, 0)
                f.setInteger(MediaFormat.KEY_LATENCY, 1)
                if (can.encoderCapabilities.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)) f.setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
            }
            k.setCallback(out, h)
            k.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            return k
        } catch (e: RuntimeException) { k.release(); throw e }
    }

    private val out = object : MediaCodec.Callback() {
        override fun onInputBufferAvailable(k: MediaCodec, i: Int) {}
        override fun onOutputFormatChanged(k: MediaCodec, f: MediaFormat) {
            if (k !== codec) return
            val config = listOf("csd-0", "csd-1").mapNotNull { f.getByteBuffer(it) }.map { b -> ByteArray(b.remaining()).also { b.duplicate().get(it) } }
            val s = org.json.JSONObject().put("w", w).put("h", ht).put("config", Mirror.hex(config.fold(ByteArray(0)) { a, b -> a + b }))
            if (projection == null) early = s else shape(s)
        }
        override fun onOutputBufferAvailable(k: MediaCodec, i: Int, info: MediaCodec.BufferInfo) {
            if (k !== codec) return
            val b = k.getOutputBuffer(i)
            val data = if (b == null || info.size == 0 || info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) null
                else ByteArray(info.size).also { b.position(info.offset); b.get(it) }
            k.releaseOutputBuffer(i, false)
            if (data == null) return
            val key = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
            if (key) h.removeCallbacks(nothing)
            if (!put(if (key) Mirror.KEY else Mirror.PICTURE, info.presentationTimeUs, data)) key() else if (key) h.removeCallbacks(again)
            faults = 0
            // The repeats of a still screen come [REPEAT_US] after the one before, never sooner. Any other is new: a change, or what [redraw] asked for.
            if (info.presentationTimeUs - last - REPEAT_US !in -1000..15_000) {
                if (redrawn != 0L && info.presentationTimeUs / 1000 >= redrawn) redrawn = 0 else { h.removeCallbacks(settle); h.postDelayed(settle, 200) }
            }
            last = info.presentationTimeUs
            val now = SystemClock.uptimeMillis()
            if (now - info.presentationTimeUs / 1000 < LATE_MS) late = 0 else if (late++ == 0) since = now
            if (late > 4 && now - since > 1000 && step < steps.lastIndex) { step++; build() }
        }
        override fun onError(k: MediaCodec, e: MediaCodec.CodecException) { if (k === codec && !closed) { if (++faults > 3) fail(e) else build() } }
    }

    private fun key() {
        val t = SystemClock.uptimeMillis()
        if (closed) return
        h.removeCallbacks(again)
        if (t - asked < 250) { h.postDelayed(again, 250 - (t - asked)); return }
        asked = t
        tell(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
        h.removeCallbacks(nothing); h.postDelayed(nothing, 120)
    }

    private fun tell(what: String, v: Int) { runCatching { codec?.setParameters(Bundle().apply { putInt(what, v) }) } }

    private val again = Runnable { key() }
    /** Asked for a whole picture but the screen stands still, so there is nothing to make one from. */
    private val nothing = Runnable { redraw() }
    /** The last change may have come too soon after the one before to get a picture of its own: once the screen rests, one more. */
    private val settle = Runnable { redraw() }
    private fun redraw() { val d = display; if (closed || d == null) return; redrawn = SystemClock.uptimeMillis(); d.surface = null; d.surface = input }

    private companion object { const val AVC = "video/avc"; const val REPEAT_US = 100_000L; const val LATE_MS = 300 }
}

/** What the phone's apps play, 20 ms at a time. Silence is not sent; an app that keeps its sound to itself is silence too.
 *  [begins]: sound after silence. */
private class SoundFeed(private val rec: AudioRecord, private val put: (ByteArray) -> Unit, private val begins: () -> Unit) {
    @Volatile private var closed = false
    /** When there was sound. */
    @Volatile var last = 0L; private set

    fun start() = Thread({
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        val b = ByteArray(RATE / 50 * 4); var still = STILL
        try {
            rec.startRecording()
            while (!closed) {
                val n = rec.read(b, 0, b.size)
                if (n <= 0) break
                if (b.any { it != 0.toByte() }) { if (still >= STILL) begins(); still = 0; last = SystemClock.elapsedRealtime() } else still++
                if (still < STILL) put(b.copyOf(n))
            }
        } catch (e: IllegalStateException) { android.util.Log.w("ONCE", "mirror", e) } finally { rec.release() }
    }, "once-mirror-sound").start()

    fun close() { closed = true }

    companion object {
        const val RATE = 48_000
        private const val STILL = 15 // pieces of silence that still go out, so that a short pause does not empty the TV's buffer

        /** Null when this phone won't: then the picture goes alone. */
        @SuppressLint("MissingPermission") @RequiresApi(29)
        fun open(p: MediaProjection, put: (ByteArray) -> Unit, begins: () -> Unit): SoundFeed? = try {
            val from = AudioPlaybackCaptureConfiguration.Builder(p).addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME).addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build()
            val f = AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
            val r = AudioRecord.Builder().setAudioPlaybackCaptureConfig(from).setAudioFormat(f).setBufferSizeInBytes(maxOf(RATE * 4 / 10, AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT))).build()
            if (r.state == AudioRecord.STATE_INITIALIZED) SoundFeed(r, put, begins) else { r.release(); null }
        } catch (e: RuntimeException) { android.util.Log.w("ONCE", "mirror", e); null }
    }
}

/** "Screen mirroring": what will be seen, then one button; while it runs, how it goes. */
@Composable
fun MirrorPage() {
    val c = LocalContext.current
    val lang = PhoneRegion.language
    fun t(k: String, vararg a: Any?) = I18n.get(lang, k, *a)
    val dev = remember(Pairing.tick) { Sync.devices(c).active() }
    val prefs = remember { c.getSharedPreferences("mirror", 0) }
    val canHear = Build.VERSION.SDK_INT >= 29
    var sound by remember { mutableStateOf(canHear && prefs.getBoolean("sound", true)) }
    val share = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.takeIf { r.resultCode == Activity.RESULT_OK }?.let { MirrorTv.start(c, it, sound) } }
    fun ask() = c.getSystemService(MediaProjectionManager::class.java).let { m ->
        share.launch(if (Build.VERSION.SDK_INT >= 34) m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()) else m.createScreenCaptureIntent()) // one question, not also "one app or everything?"
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) sound = false; ask() }
    fun mayHear() = c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun go() { if (sound && !mayHear()) mic.launch(Manifest.permission.RECORD_AUDIO) else ask() }
    DisposableEffect(Unit) { onDispose { if (!MirrorTv.on) MirrorTv.note = "" } }

    val at = MirrorTv.at
    PageScaffold(t("mirror.title"), if (dev == null) t("photo.no_tv") else dev.name.ifBlank { "ONCE" }, trailing = { BetaPill() }) {
        MirrorArt(at)
        if (MirrorTv.note.isNotEmpty()) Text(t(MirrorTv.note), color = if (MirrorTv.note == "mirror.tv_stopped") Tahoe.Dim else Tahoe.Bad, fontSize = TypeScale.Body,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (dev == null) { PrimaryButton(t("profile.connect_tv"), icon = Icons.Rounded.Tv) { Nav.page = "connect" }; return@PageScaffold }
        if (at == MirrorTv.At.OFF) {
            Text(t("mirror.sub"), color = Tahoe.Dim, fontSize = TypeScale.Body)
            GlassCard {
                if (canHear) SwitchRow(t("mirror.sound"), sound) { sound = it; prefs.edit().putBoolean("sound", it).apply() }
                val about = if (!canHear) t("mirror.sound_old") else if (!sound) "" else if (mayHear()) t("mirror.sound_sub") else t("mirror.sound_sub") + " " + t("mirror.sound_why") // why: until Android has asked
                if (about.isNotEmpty()) Text(about, color = Tahoe.Dim, fontSize = TypeScale.Label)
            }
            PrimaryButton(t("mirror.start"), icon = Icons.Rounded.ScreenShare) { go() }
            Fact(Icons.Rounded.Visibility, t("mirror.warn")); Fact(Icons.Rounded.VisibilityOff, t("mirror.black")); Fact(Icons.Rounded.Lock, t("mirror.safe"))
            return@PageScaffold
        }
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t(when (at) { MirrorTv.At.LIVE -> "mirror.live"; MirrorTv.At.ASKING -> "mirror.ask"; else -> "mirror.connecting" }), color = Tahoe.Text, fontSize = TypeScale.Headline, fontWeight = FontWeight.SemiBold)
            if (at == MirrorTv.At.LIVE) Text(t("mirror.live_sub"), color = Tahoe.Dim, fontSize = TypeScale.Body)
        }
        if (at == MirrorTv.At.LIVE && MirrorTv.delayMs >= 0) Fact(Icons.Rounded.Speed, t("mirror.delay", (MirrorTv.delayMs + 5) / 10 * 10)) // outside the live region: it changes twice a second
        if (MirrorTv.weak) Fact(Icons.Rounded.NetworkWifi, t("mirror.weak"))
        SecondaryButton(t("mirror.stop"), Icons.Rounded.StopScreenShare, Tahoe.Bad) { MirrorTv.stop() }
    }
}

@Composable
private fun BetaPill() = Text("Beta", color = Tahoe.Accent, fontSize = TypeScale.Label, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.clip(RoundedCornerShape(50)).background(Tahoe.Accent.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 5.dp))

@Composable
private fun Fact(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Icon(icon, null, tint = Tahoe.Dim, modifier = Modifier.size(20.dp))
    Text(text, color = Tahoe.Dim, fontSize = TypeScale.Body)
}

/** A phone and a TV: dots run from one to the other while connecting, and the phone appears on the TV once it is there. */
@Composable
private fun MirrorArt(at: MirrorTv.At) {
    val lit by animateFloatAsState(if (at == MirrorTv.At.LIVE) 1f else 0f, tween(if (ThemePrefs.reduceMotion) 0 else 700, easing = FastOutSlowInEasing), label = "lit")
    val moving = MirrorTv.on && at != MirrorTv.At.LIVE && !ThemePrefs.reduceMotion // once it is live, each movement here would be sent to the TV
    val run = if (!moving) 0f else rememberInfiniteTransition(label = "dots").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "run").value
    val accent = Tahoe.Accent; val warm = Tahoe.Warm; val lake = Tahoe.Lake
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600 // lower there, so that the button below stays in view
    KeepLtr {
        Canvas(Modifier.fillMaxWidth().widthIn(max = 720.dp).aspectRatio(if (wide) 3f else 16f / 9f).clip(RoundedCornerShape(24.dp)).background(Tahoe.Stage)) {
            val u = size.height; val sw = minOf(size.width, u * 16 / 9) // the scene, in the middle of a wide one
            fun x(at: Float) = (size.width - sw) / 2 + sw * at
            // the light behind each of them
            drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.42f), Color.Transparent), Offset(x(0.2f), u * 0.5f), u * 0.75f))
            drawRect(Brush.radialGradient(listOf(lake.copy(alpha = 0.18f + 0.34f * lit), Color.Transparent), Offset(x(0.7f), u * 0.5f), u * 0.95f))
            phone(Offset(x(0.2f), u * 0.5f), u * 0.6f, 1f, accent, warm)
            val tvW = sw * 0.46f; val tvH = tvW * 9 / 16; val tv = Offset(x(0.7f), u * 0.47f)
            val r = CornerRadius(u * 0.03f)
            drawRoundRect(Color(0xFF16181D), Offset(tv.x - tvW / 2, tv.y - tvH / 2), Size(tvW, tvH), r)
            if (lit > 0) drawRoundRect(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.5f * lit), warm.copy(alpha = 0.4f * lit)), tv.x - tvW / 2, tv.x + tvW / 2), Offset(tv.x - tvW / 2, tv.y - tvH / 2), Size(tvW, tvH), r)
            drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(tv.x - tvW / 2, tv.y - tvH / 2), Size(tvW, tvH), r, Stroke(u * 0.012f))
            drawRoundRect(Color.White.copy(alpha = 0.4f), Offset(tv.x - tvW * 0.14f, tv.y + tvH / 2 + u * 0.05f), Size(tvW * 0.28f, u * 0.014f), CornerRadius(u * 0.01f))
            if (lit > 0) phone(tv, tvH * 0.84f * (0.8f + 0.2f * lit), lit, accent, warm)
            // from the phone's edge to the TV's
            val from = x(0.2f) + u * 0.2f; val to = tv.x - tvW / 2 - u * 0.06f
            for (n in 0 until 4) {
                val p = if (moving) (run + n / 4f) % 1f else (n + 0.5f) / 4f
                val a = if (moving) kotlin.math.sin(p * Math.PI).toFloat() else 0.35f
                drawCircle(Color.White.copy(alpha = a.coerceIn(0f, 1f)), u * 0.014f, Offset(from + (to - from) * p, u * 0.5f))
            }
        }
    }
}

private fun DrawScope.phone(at: Offset, h: Float, alpha: Float, a: Color, b: Color) {
    val w = h * 0.48f; val o = Offset(at.x - w / 2, at.y - h / 2); val r = w * 0.17f
    drawRoundRect(Color.Black.copy(alpha = alpha), o, Size(w, h), CornerRadius(r))
    val e = w * 0.055f
    drawRoundRect(Brush.verticalGradient(listOf(a.copy(alpha = alpha), b.copy(alpha = alpha)), o.y, o.y + h), Offset(o.x + e, o.y + e), Size(w - 2 * e, h - 2 * e), CornerRadius(r - e))
    val ink = Color.White.copy(alpha = 0.85f * alpha)
    drawRoundRect(ink, Offset(o.x + w * 0.18f, o.y + h * 0.16f), Size(w * 0.42f, h * 0.035f), CornerRadius(h * 0.02f))
    drawRoundRect(ink.copy(alpha = 0.45f * alpha), Offset(o.x + w * 0.18f, o.y + h * 0.24f), Size(w * 0.64f, h * 0.24f), CornerRadius(w * 0.08f))
    for (n in 0..1) drawRoundRect(ink.copy(alpha = 0.45f * alpha), Offset(o.x + w * (0.18f + 0.34f * n), o.y + h * 0.53f), Size(w * 0.3f, h * 0.15f), CornerRadius(w * 0.08f))
    drawRoundRect(Color.White.copy(alpha = 0.6f * alpha), o, Size(w, h), CornerRadius(r), Stroke(w * 0.03f))
}
