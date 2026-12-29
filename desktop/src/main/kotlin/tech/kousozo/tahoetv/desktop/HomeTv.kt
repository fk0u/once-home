package tech.kousozo.tahoetv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.InstallProblem
import tech.kousozo.tahoetv.core.Installer
import tech.kousozo.tahoetv.core.Scan
import tech.kousozo.tahoetv.core.TvAdb

private fun t(key: String, vararg a: Any) = I18n.get(Settings.lang, key, *a)

/** Install on a TV from this computer: the same installer as the phone. It lives outside the screen, so switching to
 *  another page (or watching TV) while it works doesn't stop it. */
internal object TvSetup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val found = mutableStateListOf<Scan.Found>()
    var scanning by mutableStateOf(false)
    var host by mutableStateOf(Settings.tvHost)
    var connecting by mutableStateOf(false)
    /** Waiting for this TV's debugging port to open. */
    var waitingFor by mutableStateOf<String?>(null)
    var problem by mutableStateOf<InstallProblem?>(null)

    var installed by mutableStateOf<Set<String>?>(null)
    var version by mutableStateOf<String?>(null)
    var free by mutableStateOf(-1L)
    var apps by mutableStateOf<List<String>>(emptyList())
    val pick = mutableStateMapOf<String, Boolean>()
    var disableStock by mutableStateOf(true)

    var busy by mutableStateOf(false)
    var restoring by mutableStateOf(false)
    var result by mutableStateOf<Installer.Result?>(null)
    val stages = mutableStateMapOf<Installer.Stage, Installer.State>()
    var sent by mutableStateOf(0f)
    val log = mutableStateListOf<String>()
    private var wait: Job? = null

    fun scan() {
        if (scanning) return
        found.clear(); scanning = true
        scope.launch { Scan.run(Scan.localAddress()) { f -> scope.launch { found += f; found.sortBy { it.rank } } }; scanning = false }
    }

    fun choose(f: Scan.Found) { if (f.kind == Scan.Kind.AndroidTv) if (f.adb) connect(f.ip) else waitFor(f.ip) }

    fun waitFor(h: String) {
        host = h; problem = null; waitingFor = h; wait?.cancel()
        wait = scope.launch { while (!withContext(Dispatchers.IO) { Scan.open(h) }) delay(2000); connect(h) }
    }
    fun stopWaiting() { wait?.cancel(); waitingFor = null }

    fun connect(h: String) {
        if (connecting) return
        host = h; Settings.tvHost = h; connecting = true; problem = null; waitingFor = null; wait?.cancel()
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Session.tv?.close(); Installer.connect(h, Settings.adbDir).also(::read) } }
            connecting = false
            r.onSuccess { Session.tv = it; clearRun() }.onFailure { e -> val p = InstallProblem.of(e); if (p == InstallProblem.DebugOff) waitFor(h) else problem = p }
        }
    }

    /** What is on the TV: runs off the main thread, state objects take the values. */
    fun read(tv: TvAdb) {
        val inst = tv.packages(); val off = tv.disabled(); val v = tv.installedVersion(); val f = tv.freeBytes(); val a = tv.tvApps()
        scope.launch {
            pick.clear()
            TvAdb.CATALOG.filter { it.pkg in inst && it.pkg !in off && !TvAdb.protectedPkg(it.pkg) }.forEach { pick[it.pkg] = it.default }
            version = v; free = f; apps = a; installed = inst
        }
    }

    private fun clearRun() { stages.clear(); log.clear(); sent = 0f; result = null; problem = null; restoring = false }
    private fun say(s: String) { scope.launch { log += s } }

    fun install() {
        val tv = Session.tv ?: return
        if (busy) return
        clearRun(); busy = true
        val disable = pick.filterValues { it }.keys.toList()
        val dock = DOCK.filter { it in apps }
        val cfg = buildMap {
            Settings.name.takeIf { it.isNotBlank() }?.let { put("user_name", it) }
            put("city", Settings.city); put("province", Settings.province); put("latitude", "${Settings.lat}"); put("longitude", "${Settings.lon}")
            if (version == null && dock.isNotEmpty()) put("dock", dock.joinToString(",")) // an update keeps the Dock as it is on the TV
            Settings.gemini.takeIf { it.isNotBlank() }?.let { put("gemini_key", it) }
            Settings.youtube.takeIf { it.isNotBlank() }?.let { put("youtube_key", it) }
            Settings.tmdb.takeIf { it.isNotBlank() }?.let { put("tmdb_key", it) }
        }
        val events = object : Installer.Events {
            override fun stage(stage: Installer.Stage, state: Installer.State, progress: Float?) { scope.launch { stages[stage] = state; progress?.let { sent = it } } }
            override fun log(line: String) = say(line)
        }
        scope.launch(Dispatchers.IO) {
            val r = runCatching { Installer(tv, { Installer.connect(tv.host, Settings.adbDir).also { n -> scope.launch { Session.tv = n } } }, events).run(Installer.Plan(bundledApk(), disable, disableStock, cfg)) }
            r.onSuccess { runCatching { read(it.tv) } }
            withContext(Dispatchers.Main) {
                r.onSuccess { Session.tv = it.tv; result = it }.onFailure { say("✗ ${it.message}"); problem = InstallProblem.of(it) }
                busy = false
            }
        }
    }

    fun restore() {
        val tv = Session.tv ?: return
        if (busy) return
        clearRun(); busy = true; restoring = true
        scope.launch(Dispatchers.IO) {
            val r = runCatching { Installer.restore(tv, TvAdb.CATALOG.map { it.pkg }.toSet(), ::say); read(tv) }
            withContext(Dispatchers.Main) { r.onFailure { problem = InstallProblem.of(it) }; busy = false }
        }
    }

    fun leave(debuggingOff: Boolean = false) {
        val tv = Session.tv; Session.tv = null; installed = null; clearRun()
        scope.launch(Dispatchers.IO) { runCatching { if (debuggingOff) tv?.sh("settings put global adb_enabled 0") }; tv?.close() }
        scan()
    }

    private val DOCK = listOf("com.google.android.youtube.tv", "com.netflix.ninja", "com.live_streaming_tv.online_tv", "com.spotify.tv.android", "com.tiktok.tv", "com.vidio.android.tv")

    private fun bundledApk(): File = File.createTempFile("once", ".apk").apply {
        deleteOnExit()
        listOf("/ONCE-Android-TV.apk", "/ONCE-App-for-TV-and-Phone.apk", "/tahoe-launcher.apk").firstNotNullOf { Session::class.java.getResourceAsStream(it) }
            .use { input -> outputStream().use { input.copyTo(it) } }
    }
}

/** Left: where we are and the main button, always in view. Right: what there is to choose or read. */
@Composable
fun HomeTvScreen(onRemote: () -> Unit) {
    val tv = Session.tv
    // connected from the Remote screen: this page hasn't looked at the TV yet
    LaunchedEffect(tv) { if (tv != null && TvSetup.installed == null) withContext(Dispatchers.IO) { runCatching { TvSetup.read(tv) }.onFailure { tv.close() } }
        .onFailure { TvSetup.host = tv.host; TvSetup.problem = InstallProblem.of(it); Session.tv = null } } // back to the list, with the reason and "try again"
    if (tv == null) FindTv() else ManageTv(tv, onRemote)
}

@Composable
internal fun TwoPane(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) = Row(
    Modifier.fillMaxSize().padding(start = 12.dp, end = 28.dp, top = 12.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp),
) {
    Column(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp), content = left)
    Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp), content = right)
}

@Composable
internal fun FindTv() = TwoPane(left = {
    LaunchedEffect(Unit) { if (TvSetup.found.isEmpty()) TvSetup.scan() }
    Title(t("setup.scan_title"), t("setup.scan_sub"))
    val p = TvSetup.problem
    when {
        TvSetup.connecting -> Glass(Modifier.fillMaxWidth()) {
            Busy(t("setup.connecting_to", TvSetup.host))
            Text(t("setup.connect_step_sub"), color = Tahoe.Text, fontSize = 15.sp, lineHeight = 22.sp)
            Text(t("setup.connect_note"), color = Tahoe.Dim, fontSize = 13.sp, lineHeight = 19.sp)
        }
        TvSetup.waitingFor != null -> Glass(Modifier.fillMaxWidth()) {
            Busy(t("setup.guide_wait")); Text("${TvSetup.waitingFor}", color = Tahoe.Dim, fontSize = 13.sp)
            GhostButton(t("common.cancel"), Icons.Rounded.Close) { TvSetup.stopWaiting() }
        }
        p != null -> { Trouble(p); PrimaryButton(t("common.retry"), Icons.Rounded.Refresh) { TvSetup.connect(TvSetup.host) } }
    }
    Glass(Modifier.fillMaxWidth()) {
        Text(t("setup.or_ip"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Field(TvSetup.host, { TvSetup.host = it }, t("setup.ip_field"), Modifier.fillMaxWidth().onEnter { if (TvSetup.host.isNotBlank()) TvSetup.connect(TvSetup.host.trim()) })
        GhostButton(t("setup.connect_btn"), Icons.Rounded.Link) { if (TvSetup.host.isNotBlank()) TvSetup.connect(TvSetup.host.trim()) }
    }
}, right = {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Section(t(if (TvSetup.found.isNotEmpty()) "setup.pick_tv" else if (TvSetup.scanning) "setup.scanning" else "setup.none_found"))
        Spacer(Modifier.weight(1f))
        IconAction(Icons.Rounded.Refresh, t("setup.rescan"), enabled = !TvSetup.scanning) { TvSetup.scan() }
    }
    if (TvSetup.scanning) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Tahoe.Accent, trackColor = Tahoe.Glass)
    TvSetup.found.forEach { f ->
        val tv = f.kind == Scan.Kind.AndroidTv
        Glass(Modifier.fillMaxWidth(), onClick = if (tv) ({ TvSetup.choose(f) }) else null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (f.adb) Tahoe.Accent.copy(alpha = 0.18f) else Tahoe.Glass), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Tv, null, tint = if (f.adb) Tahoe.Accent else Tahoe.Dim)
                }
                Column(Modifier.weight(1f)) {
                    Text(f.label(Settings.lang), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(f.status(Settings.lang), color = Tahoe.Dim, fontSize = 13.sp)
                }
                if (tv) Icon(Icons.Rounded.ChevronRight, null, tint = Tahoe.Faint)
            }
        }
    }
    GuideCard()
})

@Composable
private fun GuideCard() = Glass(Modifier.fillMaxWidth()) {
    var google by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("setup.guide_title"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        listOf("Android TV" to false, "Google TV" to true).forEach { (label, g) ->
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (google == g) Tahoe.OnAccent else Tahoe.Text,
                modifier = Modifier.clip(CircleShape).background(if (google == g) Tahoe.Accent else Tahoe.Glass).clickable { google = g }.padding(horizontal = 14.dp, vertical = 7.dp))
        }
    }
    Text(t("setup.guide_sub"), color = Tahoe.Dim, fontSize = 14.sp, lineHeight = 20.sp)
    listOf(t(if (google) "setup.guide_gtv1" else "setup.guide_atv1"), t("setup.guide_2"), t("setup.guide_3")).forEachIndexed { i, s ->
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(Tahoe.Accent), contentAlignment = Alignment.Center) { Text("${i + 1}", color = Tahoe.OnAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            Text(s, fontSize = 15.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
private fun ManageTv(tv: TvAdb, onRemote: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    val s = TvSetup
    val ran = s.stages.isNotEmpty()
    TwoPane(left = {
        Title(tv.model, listOfNotNull("Android ${tv.release}", if (tv.lowRam) t("setup.low_ram") else null,
            if (s.free >= 0) t("setup.free", "%.1f GB".format(s.free / 1e9)) else null, s.version?.let { t("setup.installed_note", it) }).joinToString(" · "))
        if (s.installed == null) { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Tahoe.Accent, trackColor = Tahoe.Glass); return@TwoPane }
        if (tv.sdk < TvAdb.MIN_SDK) Text(t("setup.sdk_low"), color = Tahoe.Warm, fontSize = 14.sp, lineHeight = 20.sp)
        PrimaryButton(t(if (s.problem != null && ran) "common.retry" else if (s.version != null) "setup.quick_update" else "setup.quick_btn"), Icons.Rounded.Download, enabled = !s.busy) { s.install() }
        Text(t(if (s.busy) "setup.installing_sub" else "setup.quick_sub"), color = Tahoe.Dim, fontSize = 13.sp, lineHeight = 19.sp)
        if (ran) Glass(Modifier.fillMaxWidth()) { Installer.Stage.entries.forEach { StageLine(it) } }
        if (s.restoring && s.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Tahoe.Accent, trackColor = Tahoe.Glass)
        s.problem?.let { Trouble(it) }
        s.result?.let { r ->
            Glass(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(if (r.home) Icons.Rounded.CheckCircle else Icons.Rounded.Info, null, tint = if (r.home) Tahoe.Good else Tahoe.Warm)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(t(if (r.home) "setup.ready_title" else "setup.done_label"), fontWeight = FontWeight.SemiBold)
                        if (tv.sdk >= TvAdb.MIN_SDK) Text(t(if (r.home) "setup.done_sub" else if (r.stockReturned) "setup.stock_back" else "setup.not_home"), color = Tahoe.Dim, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconAction(Icons.Rounded.SettingsRemote, t("nav.remote"), onClick = onRemote)
            IconAction(Icons.Rounded.AddToQueue, t("setup.another_tv"), enabled = !s.busy) { s.leave() }
            IconAction(Icons.Rounded.Shield, t("setup.usb_off_btn"), enabled = !s.busy) { s.leave(debuggingOff = true) }
            if (s.version != null || ran) IconAction(Icons.Rounded.Restore, t("setup.restore_btn"), color = Tahoe.Bad, enabled = !s.busy) { confirm = true }
        }
    }, right = {
        if (s.installed == null) return@TwoPane
        Glass(Modifier.fillMaxWidth()) {
            Text(t("setup.debloat_title"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            val items = TvAdb.CATALOG.filter { it.pkg in s.pick }
            Text(t(if (items.isEmpty()) "setup.debloat_none" else "setup.debloat_sub"), color = Tahoe.Dim, fontSize = 13.sp)
            items.forEach { b ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = !s.busy) { s.pick[b.pkg] = s.pick[b.pkg] != true }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(s.pick[b.pkg] == true, { s.pick[b.pkg] = it }, enabled = !s.busy, colors = CheckboxDefaults.colors(checkedColor = Tahoe.Accent, checkmarkColor = Tahoe.Bg))
                    Column { Text(b.what(Settings.lang), fontSize = 14.sp); Text(b.pkg, fontSize = 11.sp, color = Tahoe.Faint) }
                }
            }
        }
        Glass(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("setup.disable_stock"), fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(s.disableStock, { s.disableStock = it }, enabled = !s.busy, colors = SwitchDefaults.colors(checkedTrackColor = Tahoe.Good))
            }
        }
        if (s.log.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            Glass(Modifier.fillMaxWidth(), onClick = { open = !open }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("setup.details"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Tahoe.Faint)
                }
                if (open) s.log.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = if (it.startsWith("✗")) Tahoe.Bad else Tahoe.Dim) }
            }
        }
    })
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(t("setup.restore_title")) }, text = { Text(t("setup.restore_body")) },
        confirmButton = { TextButton({ confirm = false; s.restore() }) { Text(t("setup.restore_confirm"), color = Tahoe.Bad) } },
        dismissButton = { TextButton({ confirm = false }) { Text(t("common.cancel")) } },
    )
}

@Composable
private fun StageLine(stage: Installer.Stage) {
    val st = TvSetup.stages[stage] ?: Installer.State.Waiting
    val sending = stage == Installer.Stage.Send && st == Installer.State.Running
    Row(Modifier.heightIn(min = 30.dp).semantics(mergeDescendants = true) { if (st == Installer.State.Running) liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            when (st) {
                Installer.State.Running -> CircularProgressIndicator(Modifier.size(18.dp), color = Tahoe.Accent, strokeWidth = 2.dp)
                Installer.State.Done -> Icon(Icons.Rounded.CheckCircle, null, tint = Tahoe.Good)
                Installer.State.Warn -> Icon(Icons.Rounded.Info, null, tint = Tahoe.Warm)
                Installer.State.Failed -> Icon(Icons.Rounded.Cancel, null, tint = Tahoe.Bad)
                Installer.State.Skipped -> Icon(Icons.Rounded.RemoveCircleOutline, null, tint = Tahoe.Faint)
                Installer.State.Waiting -> Box(Modifier.size(9.dp).border(2.dp, Tahoe.Faint, CircleShape))
            }
        }
        Text(t("setup.stage_" + stage.name.lowercase()), fontSize = 14.sp, modifier = Modifier.weight(1f),
            color = if (st == Installer.State.Waiting || st == Installer.State.Skipped) Tahoe.Dim else Tahoe.Text,
            fontWeight = if (st == Installer.State.Running) FontWeight.SemiBold else FontWeight.Medium)
        if (sending) Text("${(TvSetup.sent * 100).toInt()}%", color = Tahoe.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
    if (sending) LinearProgressIndicator({ TvSetup.sent }, Modifier.fillMaxWidth(), color = Tahoe.Accent, trackColor = Tahoe.Glass)
}

@Composable
internal fun Busy(text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    CircularProgressIndicator(Modifier.size(20.dp), color = Tahoe.Accent, strokeWidth = 2.5.dp)
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Trouble(p: InstallProblem) = Glass(Modifier.fillMaxWidth()) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.ErrorOutline, null, tint = Tahoe.Bad)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(p.title(Settings.lang), fontWeight = FontWeight.SemiBold)
            Text(p.todo(Settings.lang), color = Tahoe.Dim, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}
