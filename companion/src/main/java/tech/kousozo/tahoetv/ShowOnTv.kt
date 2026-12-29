package tech.kousozo.tahoetv

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.ShareServer
import tech.kousozo.tahoetv.core.TvShow

/** One photo or video chosen to be shown. */
class Shown(val uri: Uri, val video: Boolean)

/** "Show on TV" as the screen sees it; [ShowService] does the work. Main thread only. */
object ShowOnTv {
    var items by mutableStateOf<List<Shown>>(emptyList()); internal set
    var tv by mutableStateOf<TvShow.State?>(null); internal set
    /** An [I18n] key to tell the viewer, "" for none. */
    var note by mutableStateOf(""); internal set
    val on get() = items.isNotEmpty()
    /** The page is open: ask the TV more often. */
    @Volatile var watching = false

    fun start(c: Context, uris: List<Uri>) {
        val list = uris.distinct().take(TvShow.MAX).mapNotNull { u ->
            val t = c.contentResolver.getType(u).orEmpty()
            when { t.startsWith("video/") -> Shown(u, true); t.startsWith("image/") -> Shown(u, false); else -> null }
        }
        if (list.isEmpty()) { note = "show.err_open"; return }
        items = list; tv = null; note = ""
        // the files' read permission belongs to the screen that got them: hand it to the service, which outlives that screen
        val clip = ClipData.newRawUri("", list[0].uri).apply { list.drop(1).forEach { addItem(ClipData.Item(it.uri)) } }
        val i = Intent(c, ShowService::class.java).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = clip }
        try { androidx.core.content.ContextCompat.startForegroundService(c, i) }
        catch (e: SecurityException) { items = emptyList(); note = "show.err_open" }
        catch (e: IllegalStateException) { items = emptyList(); note = "photo.err_failed" } // Android 12+: not from the background
    }

    fun control(action: String, posMs: Long = 0) { ShowService.live?.control(action, posMs) }
}

/** Keeps the chosen files readable for the TV while it shows them, also with the phone locked, and ends by itself when
 *  the TV stops or can't be reached for a minute. */
class ShowService : Service() {
    companion object { internal var live: ShowService? = null; private const val CH = "once_show"; private const val STOP = "stop" }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var server: ShareServer? = null
    private var show: TvShow? = null
    private var run: Job? = null
    private var wifi: WifiManager.WifiLock? = null
    private var cpu: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() { super.onCreate(); live = this }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        foreground()
        if (i?.action == STOP) { control("stop"); end(); return START_NOT_STICKY }
        val items = ShowOnTv.items; val dev = Sync.devices(this).active()
        if (items.isEmpty() || dev == null) { ShowOnTv.note = if (dev == null) "photo.no_tv" else ""; end(); return START_NOT_STICKY }
        run?.cancel(); server?.close()
        val s = try { ShareServer(items.map(::item)) } catch (e: IOException) { ShowOnTv.note = "photo.err_failed"; end(); return START_NOT_STICKY }
        val t = TvShow(dev.host, dev.token)
        server = s; show = t; awake()
        run = scope.launch {
            try { withContext(Dispatchers.IO) { t.start(s, items.map { it.video }) } }
            catch (e: IOException) { ShowOnTv.note = (e as? TvShow.Refused)?.code ?: "photo.lan"; end(); return@launch }
            follow(s.key, t)
        }
        return START_NOT_STICKY
    }

    /** Asks the TV what it shows until it shows something else, or nothing. */
    private suspend fun follow(key: String, t: TvShow) {
        val started = System.currentTimeMillis(); var heard = started; var seen = false
        while (true) {
            delay(if (ShowOnTv.watching || !seen) 1000 else 4000)
            val st = withContext(Dispatchers.IO) { runCatching { t.state() }.getOrNull() }
            val now = System.currentTimeMillis()
            if (st == null) { if (now - heard > 60_000) { ShowOnTv.note = "photo.lan"; break }; continue }
            heard = now; cpu?.acquire(10 * 60_000L)
            if (st.active && st.key == key) { seen = true; ShowOnTv.tv = st }
            else if (seen || now - started > 12_000) { ShowOnTv.note = if (seen) "show.ended" else "photo.err_failed"; break }
        }
        end()
    }

    fun control(action: String, posMs: Long = 0) {
        val t = show ?: return
        // its own scope: "stop" must still reach the TV while this service goes away
        CoroutineScope(Dispatchers.IO).launch { runCatching { t.control(action, posMs) } }
        if (action == "stop") { ShowOnTv.note = ""; end() }
    }

    private fun item(s: Shown) = ShareServer.Item { if (s.video) film(s.uri) else photo(s.uri) }

    private fun film(u: Uri): ShareServer.Body {
        val size = contentResolver.openAssetFileDescriptor(u, "r")?.use { it.length } ?: -1
        if (size <= 0) throw IOException("size unknown") // a cloud file that is not on this phone
        return ShareServer.Body(size, contentResolver.getType(u) ?: "video/mp4") { from ->
            val fd = contentResolver.openAssetFileDescriptor(u, "r") ?: throw IOException("gone")
            try {
                // not fd.createInputStream(): that one keeps its own position, and closes the file when it is garbage collected
                val f = FileInputStream(fd.fileDescriptor)
                f.channel.position(fd.startOffset + from)
                object : java.io.FilterInputStream(f) { override fun close() { fd.close() } }
            } catch (e: IOException) { fd.close(); throw e }
        }
    }

    /** The photo upright at TV size as a new JPEG: any format this phone can open works, and its GPS place stays here. */
    @Synchronized private fun photo(u: Uri): ShareServer.Body {
        val jpeg = last?.takeIf { it.first == u }?.second ?: run {
            val b = try { Photos.load(this, u, 1920) } catch (e: RuntimeException) { throw IOException(e) }
            ByteArrayOutputStream().also { fitted(b).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        }
        last = u to jpeg
        return ShareServer.Body(jpeg.size.toLong(), "image/jpeg") { from -> jpeg.inputStream().apply { skip(from) } }
    }
    private var last: Pair<Uri, ByteArray>? = null

    private fun fitted(b: Bitmap): Bitmap {
        val k = minOf(1f, 1920f / b.width, 1920f / b.height)
        val s = if (k == 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
        if (!s.hasAlpha()) return s
        return Bitmap.createBitmap(s.width, s.height, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.BLACK); android.graphics.Canvas(it).drawBitmap(s, 0f, 0f, null) }
    }

    private fun awake() {
        val app = applicationContext
        @Suppress("DEPRECATION")
        if (wifi == null) wifi = (app.getSystemService(Context.WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "once:show").apply { setReferenceCounted(false) }
        if (cpu == null) cpu = (app.getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "once:show").apply { setReferenceCounted(false) }
        wifi?.acquire(); cpu?.acquire(10 * 60_000L) // follow() renews it
    }

    private fun foreground() {
        val lang = PhoneRegion.language
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, I18n.get(lang, "show.channel"), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 41, Intent(this, MainActivity::class.java).putExtra("open_show", true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 42, Intent(this, ShowService::class.java).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = androidx.core.app.NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle(I18n.get(lang, "show.channel")).setContentText(Sync.devices(this).active()?.name?.ifBlank { "ONCE" } ?: "ONCE")
            .setContentIntent(open).setOngoing(true).addAction(0, I18n.get(lang, "show.stop"), stop).build()
        androidx.core.app.ServiceCompat.startForeground(this, 41, n, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
    }

    private fun end() {
        ShowOnTv.items = emptyList(); ShowOnTv.tv = null
        androidx.core.app.ServiceCompat.stopForeground(this, androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel(); server?.close(); server = null; last = null
        if (wifi?.isHeld == true) wifi?.release()
        if (cpu?.isHeld == true) cpu?.release()
        if (live === this) live = null
        super.onDestroy()
    }
}

/** A small picture of what is on the TV now. */
private fun thumb(c: Context, s: Shown): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 29) c.contentResolver.loadThumbnail(s.uri, android.util.Size(960, 960), null)
    else if (!s.video) Photos.load(c, s.uri, 960)
    else android.media.MediaMetadataRetriever().run { try { setDataSource(c, s.uri); getFrameAtTime(0) } finally { release() } }
}.getOrNull()

private fun clock(ms: Long): String = (ms / 1000).let { s -> if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

/** A link shared from another app, or typed here: the TV plays it, or opens it in its own app. */
object LinkToTv {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    fun send(c: Context, text: String) {
        val app = c.applicationContext; val dev = Sync.devices(app).active()
        if (dev == null) { ShowOnTv.note = "photo.no_tv"; return }
        Thread {
            val k = try { if (TvShow(dev.host, dev.token).link(text)) "send.link_on" else "send.link_app" } catch (e: TvShow.Refused) { e.code } catch (e: java.io.IOException) { "photo.lan" }
            main.post { android.widget.Toast.makeText(app, I18n.get(PhoneRegion.language, k), android.widget.Toast.LENGTH_LONG).show() }
        }.start()
    }
}

/** "Show on TV": choose photos and videos, then steer them from here. */
@Composable
fun ShowOnTvPage() {
    val c = LocalContext.current
    val lang = PhoneRegion.language
    fun t(k: String, vararg a: Any?) = I18n.get(lang, k, *a)
    val dev = remember(Pairing.tick) { Sync.devices(c).active() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(TvShow.MAX)) { if (it.isNotEmpty()) ShowOnTv.start(c, it) }
    fun choose() = pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    DisposableEffect(Unit) { ShowOnTv.watching = true; onDispose { ShowOnTv.watching = false; if (!ShowOnTv.on) ShowOnTv.note = "" } }

    val items = ShowOnTv.items; val st = ShowOnTv.tv
    PageScaffold(t("show.title"), if (dev == null) t("photo.no_tv") else dev.name.ifBlank { "ONCE" }) {
        if (ShowOnTv.note.isNotEmpty()) Text(t(ShowOnTv.note), color = if (ShowOnTv.note == "show.ended") Tahoe.Dim else Tahoe.Bad, fontSize = TypeScale.Body,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (dev == null) { PrimaryButton(t("profile.connect_tv"), icon = Icons.Rounded.Tv) { Nav.page = "connect" }; return@PageScaffold }
        if (items.isEmpty()) {
            Text(t("show.sub"), color = Tahoe.Dim, fontSize = TypeScale.Body)
            PrimaryButton(t("show.pick"), icon = Icons.Rounded.PhotoLibrary) { choose() }
            SecondaryButton(t("mirror.title"), Icons.Rounded.ScreenShare) { Nav.page = "mirror" }
            var link by remember { mutableStateOf("") }
            fun go() { if (link.isNotBlank()) { LinkToTv.send(c, link.trim()); link = "" } }
            Field(link, { link = it }, t("send.link"), keyboard = androidx.compose.ui.text.input.KeyboardType.Uri, send = ::go, trailing = {
                androidx.compose.material3.IconButton(::go) { Icon(Icons.AutoMirrored.Rounded.Send, t("common.send"), tint = Tahoe.Accent) }
            })
            return@PageScaffold
        }
        val at = (st?.index ?: 0).coerceIn(items.indices); val now = items[at]
        val pic by produceState<Bitmap?>(null, now) { value = null; value = withContext(Dispatchers.IO) { thumb(c, now) } }
        Box(Modifier.fillMaxWidth().widthIn(max = 720.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(24.dp)).background(androidx.compose.ui.graphics.Color.Black), contentAlignment = Alignment.Center) {
            pic?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                ?: Icon(if (now.video) Icons.Rounded.Movie else Icons.Rounded.Image, null, tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f), modifier = Modifier.size(40.dp))
        }
        val err = st?.error.orEmpty()
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(t(when { st == null -> "show.starting"; err.isNotEmpty() -> "show.err_$err"; else -> "show.now" }), color = if (err.isEmpty()) Tahoe.Text else Tahoe.Bad, fontSize = TypeScale.Body)
            if (items.size > 1) Text(t("show.count", at + 1, items.size), color = Tahoe.Dim, fontSize = TypeScale.Label)
        }
        if (now.video && st != null && st.durMs > 0) {
            var drag by remember(at) { mutableStateOf<Float?>(null) }
            // after a jump the TV's old position still arrives once or twice: hold the thumb where the finger left it
            LaunchedEffect(drag, st) { if (drag != null && kotlin.math.abs(drag!! - st.posMs) < 2500) drag = null }
            KeepLtr {
                Column {
                    Slider((drag ?: st.posMs.toFloat()).coerceIn(0f, st.durMs.toFloat()), { drag = it }, valueRange = 0f..st.durMs.toFloat(),
                        onValueChangeFinished = { drag?.let { ShowOnTv.control("seek", it.toLong()) } },
                        modifier = Modifier.semantics { contentDescription = t("show.seek") },
                        colors = SliderDefaults.colors(thumbColor = Tahoe.Accent, activeTrackColor = Tahoe.Accent))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(clock((drag ?: st.posMs.toFloat()).toLong()), color = Tahoe.Dim, fontSize = TypeScale.Label); Text(clock(st.durMs), color = Tahoe.Dim, fontSize = TypeScale.Label)
                    }
                }
            }
        }
        if (st != null) KeepLtr {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                if (items.size > 1) RoundGlass(Icons.Rounded.SkipPrevious, t("show.prev"), 56.dp, enabled = at > 0) { ShowOnTv.control("prev") }
                if (now.video) RoundGlass(if (st.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, t(if (st.playing) "show.pause" else "show.play"), 72.dp, filled = true) { ShowOnTv.control("toggle") }
                if (items.size > 1) RoundGlass(Icons.Rounded.SkipNext, t("show.next"), 56.dp, enabled = at < items.lastIndex) { ShowOnTv.control("next") }
            }
        }
        Text(t("show.keep"), color = Tahoe.Dim, fontSize = TypeScale.Label)
        SecondaryButton(t("show.more"), Icons.Rounded.PhotoLibrary) { choose() }
        SecondaryButton(t("show.stop"), Icons.Rounded.Stop, Tahoe.Bad) { ShowOnTv.control("stop") }
    }
}
