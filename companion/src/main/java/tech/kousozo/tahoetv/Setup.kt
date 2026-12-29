package tech.kousozo.tahoetv

import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.Installer
import tech.kousozo.tahoetv.core.Scan
import tech.kousozo.tahoetv.core.Tidy
import tech.kousozo.tahoetv.core.TvAdb

// ==================================================================== install on a TV
private fun t(key: String, vararg a: Any) = I18n.get(PhoneRegion.language, key, *a)

private val INSTALL = listOf("setup.nav_find", "setup.nav_connect", "setup.nav_choose", "setup.nav_install")
private val TIDY = listOf("setup.nav_find", "setup.nav_connect", "tidy.title")
private val LocalSteps = staticCompositionLocalOf { INSTALL }
private val STEPS @Composable get() = LocalSteps.current

/** Phone: one scrolling page with the main button always under the thumb. From 840 dp: the TV and the steps stay on the
 *  left, the current step is on the right. */
@Composable
internal fun Frame(
    index: Int, scene: TvScene, title: String, sub: String?, progress: Float = 0f, onBack: (() -> Unit)?,
    action: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp >= 840
    val short = cfg.screenHeightDp < 480
    val scroll = rememberScrollState()
    LaunchedEffect(title) { scroll.scrollTo(0) }
    val head: @Composable ColumnScope.() -> Unit = {
        Text(title, color = Tahoe.Text, fontSize = TypeScale.Display, lineHeight = 38.sp, fontWeight = FontWeight.Bold, modifier = Modifier.a11yHeading())
        sub?.let { Text(it, color = Tahoe.Dim, fontSize = TypeScale.Body, lineHeight = 22.sp, modifier = Modifier.padding(bottom = 4.dp)) }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        if (wide) Row(Modifier.weight(1f)) {
            Column(
                Modifier.width(380.dp).fillMaxHeight().background(Tahoe.Surface.copy(alpha = 0.6f)).verticalScroll(rememberScrollState()).padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                if (onBack != null) BackCircle(t("common.back"), onClick = onBack) else Spacer(Modifier.height(48.dp))
                TvArt(scene, progress, Modifier.align(Alignment.CenterHorizontally), 300.dp)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { STEPS.forEachIndexed { i, k -> StepLine(i, index, t(k)) } }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.weight(1f).widthIn(max = 680.dp).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 32.dp, vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { head(); content() }
                action?.let { Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 32.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = it) }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) BackCircle(t("common.back"), onClick = onBack) else Spacer(Modifier.size(48.dp))
                StepBar(index, Modifier.weight(1f).padding(horizontal = 12.dp)); Spacer(Modifier.size(48.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!short) TvArt(scene, progress, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp), 240.dp)
                head(); content()
            }
            action?.let {
                Column(Modifier.fillMaxWidth().background(Tahoe.Bg).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = it)
            }
        }
    }
}

@Composable
private fun StepBar(index: Int, modifier: Modifier, steps: List<String> = STEPS) = Row(
    modifier.semantics(mergeDescendants = true) { contentDescription = index.coerceAtMost(steps.lastIndex).let { "${it + 1}/${steps.size} ${t(steps[it])}" } }, horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    steps.forEachIndexed { i, k ->
        Column(Modifier.weight(1f).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(if (i <= index) Tahoe.Accent else Tahoe.Stroke))
            Text(t(k), color = if (i == index) Tahoe.Text else Tahoe.Faint, fontSize = TypeScale.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (i == index) FontWeight.SemiBold else FontWeight.Medium)
        }
    }
}

@Composable
private fun StepLine(i: Int, index: Int, label: String) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (i == index) Tahoe.Glass else Color.Transparent).padding(12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Box(Modifier.size(28.dp).clip(CircleShape).background(if (i <= index) Tahoe.Accent else Tahoe.Glass), contentAlignment = Alignment.Center) {
        if (i < index) Icon(Icons.Rounded.Check, null, tint = Tahoe.OnAccent, modifier = Modifier.size(16.dp))
        else Text("${i + 1}", color = if (i == index) Tahoe.OnAccent else Tahoe.Dim, fontSize = TypeScale.Label, fontWeight = FontWeight.Bold)
    }
    Text(label, color = if (i <= index) Tahoe.Text else Tahoe.Dim, fontSize = TypeScale.Body, fontWeight = if (i == index) FontWeight.SemiBold else FontWeight.Medium)
}

/** A card row that leads somewhere: icon, two lines, arrow. */
@Composable
internal fun LinkRow(icon: ImageVector, title: String, sub: String? = null, tint: Color = Tahoe.Accent, trailing: ImageVector = Icons.Rounded.ChevronRight, onClick: () -> Unit) = GlassCard(onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Tahoe.Text, fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold)
            sub?.let { Text(it, color = Tahoe.Dim, fontSize = TypeScale.Label, lineHeight = 18.sp) }
        }
        Icon(trailing, null, tint = Tahoe.Faint)
    }
}

@Composable
private fun Trouble(p: tech.kousozo.tahoetv.core.InstallProblem) = GlassCard {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(Icons.Rounded.ErrorOutline, null, tint = Tahoe.Bad, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(p.title(PhoneRegion.language), color = Tahoe.Text, fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold)
            Text(p.todo(PhoneRegion.language), color = Tahoe.Dim, fontSize = TypeScale.Body, lineHeight = 21.sp)
        }
    }
}

@Composable
fun SetupScreen(onExit: () -> Unit, tidy: Boolean = false, m: SetupModel = viewModel()) {
    val c = LocalContext.current
    LaunchedEffect(tidy) { if (tidy && !m.tidying) m.openTidy() else if (!tidy && m.tidying) m.leaveTidy() }
    val exit = { if (tidy) m.leaveTidy() else m.scan(); onExit() } // next visit starts fresh
    val back: () -> Unit = {
        when (m.step) {
            SetupModel.Step.Scan, SetupModel.Step.Done, SetupModel.Step.Restore -> if (!m.busy) exit()
            SetupModel.Step.Apply -> if (!m.busy) m.review() // while it works, leaving would hide the result
            SetupModel.Step.Tidy -> if (m.tidyBusy == null) exit()
            else -> m.back()
        }
    }
    BackHandler(onBack = back)
    // a dimmed phone drops its Wi-Fi to save power: keep the screen on while something is being sent
    val view = LocalView.current
    DisposableEffect(m.busy) { view.keepScreenOn = m.busy; onDispose { view.keepScreenOn = false } }
    if (tidy != m.tidying) return // one frame, while the page switches purpose
    CompositionLocalProvider(LocalSteps provides if (tidy) TIDY else INSTALL) { when (m.step) {
        SetupModel.Step.Scan -> Find(m, exit)
        SetupModel.Step.Guide -> Guide(m, back)
        SetupModel.Step.Other -> OtherTvGuide(m) { if (!m.busy) m.back() }
        SetupModel.Step.Connect -> Connect(m, back)
        SetupModel.Step.Info -> Choose(m, back)
        SetupModel.Step.Personal -> Personal(m, back)
        SetupModel.Step.Apply, SetupModel.Step.Restore -> Work(m, back)
        SetupModel.Step.Done -> Finished(m, exit) {
            Toast.makeText(c, t("setup.usb_off_toast"), Toast.LENGTH_SHORT).show()
        }
        SetupModel.Step.Tidy -> TidyUp(m, back) { Toast.makeText(c, t("setup.usb_off_toast"), Toast.LENGTH_SHORT).show(); exit() }
    } }
}

@Composable
private fun Find(m: SetupModel, exit: () -> Unit) {
    var typing by remember { mutableStateOf(false) }
    Frame(0, TvScene.Searching, t("setup.scan_title"), t("setup.scan_sub"), onBack = exit, action = {
        // one main button at a time: typing an address makes "Connect" the main one
        if (typing) SecondaryButton(t("setup.rescan"), Icons.Rounded.Refresh) { m.scan() }
        else PrimaryButton(t("setup.rescan"), enabled = !m.scanning, icon = Icons.Rounded.Refresh) { m.scan() }
    }) {
        Section(when {
            m.noWifi -> t("setup.no_wifi")
            m.found.isNotEmpty() -> t("setup.pick_tv")
            m.scanning -> t("setup.scanning")
            else -> t("setup.none_found")
        })
        if (m.scanning) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Tahoe.Accent, trackColor = Tahoe.Glass)
        m.found.forEach { f ->
            val tv = f.kind == Scan.Kind.AndroidTv
            GlassCard(onClick = { if (!tv) m.other(f.kind, f.ip) else if (f.adb) m.connect(f.ip) else m.guide(f.ip) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (f.adb) Tahoe.Accent.copy(alpha = 0.18f) else Tahoe.Glass), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Tv, null, tint = if (f.adb) Tahoe.Accent else Tahoe.Dim)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(f.name?.takeIf { it != f.ip }?.replace(Regex("\\.(lan|local|home)$"), "") ?: if (tv) "Android TV" else t("scan.device"), color = Tahoe.Text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(f.status(PhoneRegion.language), color = Tahoe.Dim, fontSize = TypeScale.Label, lineHeight = 18.sp)
                        Text(f.ip, color = Tahoe.Faint, fontSize = TypeScale.Label)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = Tahoe.Faint)
                }
            }
        }
        if (!m.scanning && m.found.isEmpty() && !m.noWifi) Text(t("setup.type_ip_hint"), color = Tahoe.Dim, fontSize = TypeScale.Body, lineHeight = 21.sp)
        LinkRow(Icons.Rounded.HelpOutline, t("setup.guide_help")) { m.guide() }
        if (!m.tidying) {
            LinkRow(Icons.Rounded.Tv, "LG webOS", t("lg.link")) { m.other(Scan.Kind.Lg) }
            LinkRow(Icons.Rounded.Tv, "Samsung Tizen (alpha)", t("tz.link")) { m.other(Scan.Kind.Samsung) }
        }
        LinkRow(Icons.Rounded.Dialpad, t("setup.or_ip"), trailing = if (typing) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore) { typing = !typing }
        AnimatedVisibility(typing) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(m.host, { m.host = it }, t("setup.ip_field"), KeyboardType.Uri, send = { m.connect() }) // the keyboard covers the button below
                PrimaryButton(t("setup.connect_btn"), enabled = m.host.isNotBlank()) { m.connect() }
            }
        }
    }
}

@Composable
private fun Guide(m: SetupModel, back: () -> Unit) {
    var google by remember { mutableStateOf(false) }
    val waiting = m.waiting
    Frame(1, TvScene.Guide, t("setup.guide_title"), t("setup.guide_sub"), onBack = back, action = {
        // opened as plain help: no TV to watch yet, so look for it again once debugging is on
        if (!waiting) PrimaryButton(t("setup.rescan"), icon = Icons.Rounded.Refresh) { m.scan() }
        else Row(Modifier.fillMaxWidth().height(54.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Tahoe.Accent, strokeWidth = 2.5.dp)
            Text(t("setup.guide_wait"), color = Tahoe.Dim, fontSize = TypeScale.Body)
        }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip("Android TV", !google) { google = false }
            Chip("Google TV", google) { google = true }
        }
        listOf(t(if (google) "setup.guide_gtv1" else "setup.guide_atv1"), t("setup.guide_2"), t("setup.guide_3")).forEachIndexed { i, s ->
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(Tahoe.Accent), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = Tahoe.OnAccent, fontWeight = FontWeight.Bold, fontSize = TypeScale.Body)
                    }
                    Text(s, color = Tahoe.Text, fontSize = TypeScale.Body, lineHeight = 22.sp, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Connect(m: SetupModel, back: () -> Unit) {
    val p = m.problem
    Frame(1, if (p == null) TvScene.Ask else TvScene.Stopped, p?.title(PhoneRegion.language) ?: t("setup.connect_step_title"), p?.todo(PhoneRegion.language) ?: t("setup.connect_step_sub"), onBack = back, action = if (p == null) null else ({
        PrimaryButton(t("common.retry"), icon = Icons.Rounded.Refresh) { m.connect() }
    })) {
        if (p == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(vertical = 12.dp)) {
                CircularProgressIndicator(color = Tahoe.Accent, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                Text(t("setup.connecting_to", m.host), color = Tahoe.Dim)
            }
            Note(t("setup.connect_note"), Icons.Rounded.Info)
        } else {
            LinkRow(Icons.Rounded.HelpOutline, t("setup.guide_help")) { m.guide(if (Scan.isIp(m.host)) m.host else "") }
        }
    }
}

@Composable
private fun Choose(m: SetupModel, back: () -> Unit) {
    val c = LocalContext.current
    val tv = m.tv ?: return
    var confirm by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf(false) }
    val about = listOfNotNull(
        "Android ${tv.release}", if (tv.lowRam) t("setup.low_ram") else null,
        if (m.freeBytes >= 0) t("setup.free", Formatter.formatShortFileSize(c, m.freeBytes)) else null,
        m.version?.let { t("setup.installed_note", it) },
    ).joinToString(" · ")
    Frame(2, TvScene.Ready, tv.model, about, onBack = back, action = {
        PrimaryButton(t(if (m.version != null) "setup.quick_update" else "setup.quick_btn"), icon = Icons.Rounded.Download) { m.apply() }
        Text(t("setup.quick_sub"), color = Tahoe.Dim, fontSize = TypeScale.Label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }) {
        if (tv.sdk < TvAdb.MIN_SDK) Note(t("setup.sdk_low"), Icons.Rounded.Info)
        val items = TvAdb.CATALOG.filter { it.pkg in m.debloat }
        if (items.isEmpty()) Note(t("setup.debloat_none"), Icons.Rounded.CheckCircle)
        else LinkRow(Icons.Rounded.CleaningServices, t("setup.apps_off", m.debloat.count { it.value }), t(if (list) "setup.debloat_sub" else "setup.show_all"),
            trailing = if (list) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore) { list = !list }
        AnimatedVisibility(list && items.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 8.dp)) {
                items.forEach { b -> CheckRow(b.what(PhoneRegion.language), b.pkg, m.debloat[b.pkg] == true) { m.debloat[b.pkg] = m.debloat[b.pkg] != true } }
                val off = TvAdb.CATALOG.count { it.pkg in m.alreadyOff }
                if (off > 0) Text(t("setup.debloat_off", off), color = Tahoe.Faint, fontSize = TypeScale.Label)
            }
        }
        if (tv.sdk >= TvAdb.MIN_SDK) LinkRow(Icons.Rounded.Tune, t("setup.customize"),
            listOf(m.name, m.city, m.dock.joinToString(", ") { tv.label(it) }).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { t("setup.personal_sub") }) { m.next() }
        GlassCard {
            SwitchRow(t("setup.adguard"), m.adguard) { m.adguard = it }
            SwitchRow(t("setup.disable_stock"), m.disableStock) { m.disableStock = it }
        }
        LinkRow(Icons.Rounded.BugReport, t("setup.tv_log_btn"), m.tvLogResult, tint = Tahoe.Dim) { if (!m.tvLogSending) m.sendTvLog() }
        LinkRow(Icons.Rounded.Restore, t("setup.restore_btn"), tint = Tahoe.Bad) { confirm = true }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(t("setup.restore_title")) }, text = { Text(t("setup.restore_body")) },
        confirmButton = { TextButton({ confirm = false; m.restore() }) { Text(t("setup.restore_confirm"), color = Tahoe.Bad) } },
        dismissButton = { TextButton({ confirm = false }) { Text(t("common.cancel")) } },
        containerColor = Tahoe.Surface,
    )
}

/** Built-in apps off and on again, one switch each, on a TV that is already set up. */
@Composable
private fun TidyUp(m: SetupModel, back: () -> Unit, debuggingOff: () -> Unit) {
    val c = LocalContext.current
    val tv = m.tv ?: return
    val busy = m.tidyBusy != null
    val ready = m.room != null
    val (safe, yours) = m.tidyApps.partition { it.bloat.safe }
    val left = safe.filter { it.on && it.bloat.pkg !in m.tidyNote }
    fun size(b: Long) = Formatter.formatShortFileSize(c, b)
    Frame(2, if (m.problem != null) TvScene.Stopped else if (busy) TvScene.Installing else TvScene.Ready, t("tidy.title"), tv.model + "\n" + t("tidy.sub"), 0.5f, onBack = back, action = {
        if (m.problem != null) PrimaryButton(t("common.retry"), icon = Icons.Rounded.Refresh) { m.connect() }
        else if (left.isNotEmpty()) PrimaryButton(t("tidy.all", left.size), enabled = !busy, icon = Icons.Rounded.CleaningServices) { m.setTidy(left.map { it.bloat.pkg }, false) }
        else if (ready && safe.isNotEmpty() && safe.none { it.on }) Row(Modifier.fillMaxWidth().height(54.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            Icon(Icons.Rounded.CheckCircle, null, tint = Tahoe.Good, modifier = Modifier.size(20.dp))
            Text(t("tidy.clean"), color = Tahoe.Dim, fontSize = TypeScale.Body)
        }
    }) {
        m.problem?.let { Trouble(it) }
        m.room?.let { r ->
            GlassCard {
                if (r.ramOf > 0 && r.ram >= 0) Meter(t("tidy.ram"), t("tidy.of", size(r.ram), size(r.ramOf)), 1f - r.ram.toFloat() / r.ramOf)
                if (r.disk >= 0) Meter(t("tidy.disk"), t("setup.free", size(r.disk)), null)
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Tahoe.Accent, trackColor = Tahoe.Glass)
        if (ready && m.tidyApps.isEmpty()) Note(t("tidy.none"), Icons.Rounded.CheckCircle)
        listOf("tidy.safe" to safe, "tidy.yours" to yours).forEach { (head, apps) ->
            if (apps.isEmpty()) return@forEach
            Section(t(head))
            GlassCard { apps.forEach { a -> TidyRow(a, m.tidyNote[a.bloat.pkg], !busy) { m.setTidy(listOf(a.bloat.pkg), it) } } }
        }
        if (ready) {
            LinkRow(Icons.Rounded.CleaningServices, t("tidy.trim"), t(m.tidyNote[""] ?: "tidy.trim_sub")) { m.trimCaches() }
            LinkRow(Icons.Rounded.Shield, t("setup.usb_off_btn"), t("setup.usb_off_note")) { if (!busy) m.disableDebugging(debuggingOff) }
        }
    }
}

@Composable
private fun TidyRow(a: Tidy.App, note: String?, enabled: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value = a.on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
        .semantics(mergeDescendants = true) {}.padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Column(Modifier.weight(1f)) {
        Text(a.bloat.what(PhoneRegion.language), color = if (a.on) Tahoe.Text else Tahoe.Dim, fontSize = TypeScale.Body, lineHeight = 20.sp)
        Text(note?.let { t(it) } ?: a.bloat.pkg, color = if (note == null) Tahoe.Faint else Tahoe.Warm, fontSize = TypeScale.Label, lineHeight = 17.sp)
    }
    FigmaSwitch(a.on, onChange, interactive = false)
}

@Composable
private fun Meter(name: String, value: String, used: Float?) = Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row { Text(name, color = Tahoe.Dim, fontSize = TypeScale.Body, modifier = Modifier.weight(1f)); Text(value, color = Tahoe.Text, fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold) }
    used?.let { ProgressBar(it, Modifier.fillMaxWidth()) }
}

@Composable
private fun Personal(m: SetupModel, back: () -> Unit) {
    val c = LocalContext.current
    val tv = m.tv ?: return
    var keys by remember { mutableStateOf(false) }
    Frame(2, TvScene.Ready, t("setup.personal_title"), t("setup.personal_sub"), onBack = back, action = {
        PrimaryButton(t("setup.install_tv_btn"), icon = Icons.Rounded.Download) { m.apply() }
    }) {
        Field(m.name, { m.name = it }, t("setup.name_hint"))
        Field(m.city, { m.city = it }, t("setup.city_hint"), trailing = {
            IconButton({ m.geocode() }) { Icon(Icons.Rounded.Search, t("setup.city_search"), tint = Tahoe.Accent) }
        })
        if (m.place.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Place, null, tint = Tahoe.Accent, modifier = Modifier.size(16.dp))
            Text(m.place, color = Tahoe.Dim, fontSize = TypeScale.Label)
        }
        Field(m.avatar, { m.avatar = it }, t("setup.avatar_hint"), KeyboardType.Uri)

        Section(t("setup.dock_title"))
        Text(t("setup.dock_note"), color = Tahoe.Dim, fontSize = TypeScale.Label)
        GlassCard {
            m.dockChoices.forEach { pkg ->
                val i = m.dock.indexOf(pkg)
                CheckRow(tv.label(pkg), pkg, i >= 0, badge = if (i >= 0) "${i + 1}" else null) {
                    if (!m.toggleDock(pkg)) Toast.makeText(c, t("setup.dock_max"), Toast.LENGTH_SHORT).show()
                }
            }
        }
        LinkRow(Icons.Rounded.Key, t("setup.api_optional"), t("setup.api_note"), trailing = if (keys) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore) { keys = !keys }
        AnimatedVisibility(keys) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(m.gemini, { m.gemini = it.trim() }, t("setup.api_gemini"), secret = true)
                Field(m.youtube, { m.youtube = it.trim() }, t("setup.api_yt"), secret = true)
                Field(m.tmdb, { m.tmdb = it.trim() }, t("setup.api_tmdb"), secret = true)
            }
        }
    }
}

@Composable
private fun Work(m: SetupModel, back: () -> Unit) {
    val restoring = m.step == SetupModel.Step.Restore
    val p = m.problem
    val finished = m.stages.values.count { it != Installer.State.Running && it != Installer.State.Failed }
    val sending = m.stages[Installer.Stage.Send] == Installer.State.Running
    // sending is by far the longest stage, so it gets most of the bar
    val whole = ((finished + if (sending) m.sent else 0f) / Installer.Stage.entries.size)
    val title = t(when {
        p != null -> "setup.stopped_title"
        restoring -> if (m.busy) "setup.restoring_title" else "setup.restored_title"
        else -> "setup.installing_title"
    })
    Frame(3, if (p != null) TvScene.Stopped else if (restoring && !m.busy) TvScene.Ready else TvScene.Installing, title, if (m.busy) t("setup.installing_sub") else null, if (restoring) 0.5f else whole,
        onBack = if (m.busy) null else back,
        action = if (m.busy) null else ({
            if (p != null && !restoring) PrimaryButton(t("common.retry"), icon = Icons.Rounded.Refresh) { m.apply() }
            else PrimaryButton(t("setup.go_home"), icon = Icons.Rounded.Home, onClick = back)
        })) {
        p?.let { Trouble(it) }
        if (restoring) { if (m.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Tahoe.Accent, trackColor = Tahoe.Glass) }
        else StageList(m)
        if (p != null) LinkRow(Icons.Rounded.BugReport, t("setup.tv_log_btn"), m.tvLogResult, tint = Tahoe.Dim) { if (!m.tvLogSending) m.sendTvLog() }
        Details(m.log)
    }
}

@Composable
private fun StageList(m: SetupModel) = GlassCard {
    Installer.Stage.entries.forEach { s ->
        val st = m.stages[s] ?: Installer.State.Waiting
        val pct = if (s == Installer.Stage.Send && st == Installer.State.Running) "${(m.sent * 100).toInt()}%" else null
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).semantics(mergeDescendants = true) { if (st == Installer.State.Running) liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                when (st) {
                    Installer.State.Running -> CircularProgressIndicator(Modifier.size(20.dp), color = Tahoe.Accent, strokeWidth = 2.5.dp)
                    Installer.State.Done -> Icon(Icons.Rounded.CheckCircle, null, tint = Tahoe.Good)
                    Installer.State.Warn -> Icon(Icons.Rounded.Info, null, tint = Tahoe.Warm)
                    Installer.State.Failed -> Icon(Icons.Rounded.Cancel, null, tint = Tahoe.Bad)
                    Installer.State.Skipped -> Icon(Icons.Rounded.RemoveCircleOutline, null, tint = Tahoe.Faint)
                    Installer.State.Waiting -> Box(Modifier.size(10.dp).border(2.dp, Tahoe.Faint, CircleShape))
                }
            }
            Text(t("setup.stage_" + s.name.lowercase()), fontSize = TypeScale.Body, modifier = Modifier.weight(1f),
                color = if (st == Installer.State.Waiting || st == Installer.State.Skipped) Tahoe.Dim else Tahoe.Text,
                fontWeight = if (st == Installer.State.Running) FontWeight.SemiBold else FontWeight.Medium)
            pct?.let { Text(it, color = Tahoe.Accent, fontSize = TypeScale.Label, fontWeight = FontWeight.SemiBold) }
        }
        if (pct != null) ProgressBar(m.sent, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Details(log: List<String>) {
    if (log.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    LinkRow(Icons.Rounded.Terminal, t("setup.details"), tint = Tahoe.Dim, trailing = if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore) { open = !open }
    AnimatedVisibility(open) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            log.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = TypeScale.Label, color = if (it.startsWith("✗")) Tahoe.Bad else Tahoe.Dim) }
        }
    }
}

@Composable
private fun Finished(m: SetupModel, exit: () -> Unit, debuggingOff: () -> Unit) {
    val good = m.isHome && !m.stockReturned
    val old = (m.tv?.sdk ?: 99) < TvAdb.MIN_SDK
    Frame(if (good) STEPS.size else 3, if (good) TvScene.Done else TvScene.Ready, t(if (good) "setup.ready_title" else "setup.done_label"), if (good) t("setup.done_sub") else null, 1f, onBack = null, action = {
        PrimaryButton(t("setup.go_home"), icon = Icons.Rounded.Home, onClick = exit)
    }) {
        when {
            old -> Note(t("setup.sdk_low"), Icons.Rounded.Info)
            m.stockReturned -> {
                Note(t("setup.stock_back"), Icons.Rounded.Info)
                LinkRow(Icons.Rounded.BugReport, t("setup.tv_log_btn"), m.tvLogResult) { if (!m.tvLogSending) m.sendTvLog() }
            }
            !m.isHome -> Note(t("setup.not_home"), Icons.Rounded.Info)
        }
        LinkRow(Icons.Rounded.Shield, t("setup.usb_off_btn"), t("setup.usb_off_note")) { m.disableDebugging(debuggingOff) }
        LinkRow(Icons.Rounded.AddToQueue, t("setup.another_tv")) { m.scan() }
        Details(m.log)
    }
}
