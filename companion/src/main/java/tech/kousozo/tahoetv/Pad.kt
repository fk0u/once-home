package tech.kousozo.tahoetv

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import tech.kousozo.tahoetv.core.Brand
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.InstallProblem
import tech.kousozo.tahoetv.core.TvLink
import tech.kousozo.tahoetv.core.TvMouse
import tech.kousozo.tahoetv.core.TvPad
import java.io.File
import kotlin.math.*

/** The phone as a mouse or a gamepad for the TV on the same Wi-Fi: ONCE's own cursor where the TV allows it ([TvPointer]), else Android's real mouse,
 *  which like the gamepad needs network debugging ([TvPad]). Never while the kids profile is on, and never through the server. */
@Composable
fun PadPage(gamepad: Boolean) {
    val c = LocalContext.current; val lang = PhoneRegion.language
    val dev = remember(Pairing.tick) { Sync.devices(c).active() }
    var pad by remember { mutableStateOf<TvMouse?>(null) }
    var link by remember { mutableStateOf<TvLink?>(null) } // with ONCE's own cursor
    var online by remember { mutableStateOf(true) }
    var offer by remember { mutableStateOf(false) } // that cursor would work here, once allowed on the TV
    var field by remember { mutableStateOf<TvField?>(null) }
    var why by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(dev?.host, dev?.token, round) {
        why = null; offer = false
        if (dev == null || dev.token.isEmpty()) { why = I18n.get(lang, "remote.not_paired_short") to null; return@LaunchedEffect }
        suspend fun ask() = withContext(Dispatchers.IO) { TvLink.padState(dev.host, dev.token) }
        fun kids(s: TvLink.PadState) = (s.why == "show.err_kids").also { if (it) why = I18n.get(lang, s.why!!) to null } // the profile can change on the TV at any moment
        var tv = ask()
        tv.why?.let { why = I18n.get(lang, it) to null; return@LaunchedEffect }
        if (gamepad || tv.touch != true) {
            var mine: TvPad? = null
            try {
                withContext(Dispatchers.IO) {
                    try { mine = TvPad.open(dev.host, File(c.filesDir, "adb")) { why = InstallProblem.Lost.let { it.title(lang) to it.todo(lang) } } }
                    catch (_: TvPad.NoHid) { why = I18n.get(lang, "pad.no_hid") to null }
                    catch (e: Exception) { why = InstallProblem.of(e).let { it.title(lang) to it.todo(lang) } }
                }
                if (mine != null) { pad = mine; while (isActive && why == null) { delay(10_000); kids(ask()) } }
            } finally { pad = null; mine?.let { Thread { it.close() }.start() } }
            if (gamepad || mine != null || tv.touch == null) return@LaunchedEffect
            offer = true
            while (tv.touch != true) { delay(1500); tv = ask(); if (kids(tv)) { offer = false; return@LaunchedEffect } } // goes on by itself once it is allowed there
            offer = false; why = null
        }
        val l = TvLink(dev.host, dev.token, { online = it }); val m = l.pointer()
        l.onCommand = { o -> if (o.optString("t") == "typing") field = o.optInt("field").let { if (it == 0) null else TvField(it) } }
        try {
            l.open(); link = l; pad = m
            while (isActive) { delay(4000); val s = ask(); if (kids(s)) break; if (s.why == null && s.touch != true) { round++; break } }
        } finally { pad = null; link = null; field = null; Thread { m.close(); l.close() }.start() }
    }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    val p = pad
    if (p != null && why == null) { if (p is TvPad && gamepad) Gamepad(p) else Mouse(p, link, if (online || link == null) dev?.name.orEmpty() else I18n.get(lang, "mirror.connecting"), field) }
    else if (offer) CursorOffer(dev?.name, why, { dev?.let { TvLink.shared(it.host, it.token).key("app_keys") } }) { round++ }
    else PageScaffold(I18n.get(lang, if (gamepad) "pad.gamepad" else "pad.mouse"), dev?.name) {
        GlassCard {
            Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val w = why
                if (w == null) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = Tahoe.Accent, strokeWidth = 2.dp)
                    Text(I18n.get(lang, "pad.opening"), fontSize = TypeScale.Body, lineHeight = TypeScale.Headline)
                } else {
                    Text(w.first, fontSize = TypeScale.Headline, fontWeight = FontWeight.SemiBold)
                    w.second?.let { Text(it, fontSize = TypeScale.Body, color = Tahoe.Dim, lineHeight = TypeScale.Headline) }
                }
            }
        }
        if (why != null) PrimaryButton(I18n.get(lang, "common.retry"), icon = Icons.Rounded.Refresh) { round++ }
        Text(I18n.get(lang, "pad.note"), fontSize = TypeScale.Label, color = Tahoe.Dim)
    }
}

/** A text field on the TV that has the focus. Not a data class: hearing of the same one again means it was tapped again. */
private class TvField(val id: Int)

/** This TV has no network debugging: ONCE's own cursor needs one permission there instead. [usb] is what stopped the other way. */
@Composable
private fun CursorOffer(tv: String?, usb: Pair<String, String?>?, open: () -> Unit, retry: () -> Unit) {
    val lang = PhoneRegion.language
    var asked by remember { mutableStateOf(false) }
    PageScaffold(I18n.get(lang, "pad.mouse"), tv) {
        GlassCard {
            Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(I18n.get(lang, "pad.cursor_title"), fontSize = TypeScale.Headline, fontWeight = FontWeight.SemiBold, modifier = Modifier.a11yHeading())
                Text(I18n.get(lang, "pad.cursor_why"), fontSize = TypeScale.Body, color = Tahoe.Dim, lineHeight = TypeScale.Headline)
                if (asked) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = Tahoe.Accent, strokeWidth = 2.dp)
                    Text(I18n.get(lang, "pad.cursor_steps"), fontSize = TypeScale.Body, lineHeight = TypeScale.Headline)
                }
            }
        }
        PrimaryButton(I18n.get(lang, "pad.cursor_open"), icon = Icons.Rounded.Tv) { asked = true; open() }
        if (usb != null) {
            GlassCard {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(I18n.get(lang, "pad.cursor_usb"), fontSize = TypeScale.Label, color = Tahoe.Dim)
                    Text(usb.first, fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold)
                    usb.second?.let { Text(it, fontSize = TypeScale.Body, color = Tahoe.Dim, lineHeight = TypeScale.Headline) }
                }
            }
            SecondaryButton(I18n.get(lang, "common.retry"), Icons.Rounded.Refresh, onClick = retry)
        }
        Text(I18n.get(lang, "pad.note"), fontSize = TypeScale.Label, color = Tahoe.Dim)
    }
}

/** A laptop's touchpad: slide moves, two fingers scroll up and down or sideways ([pan]; [lift] once they let go), a tap is a [click] of button 0, a two-finger tap of 3 (Back), hold then slide drags. */
internal fun Modifier.trackpad(key: Any, move: (Float, Float, Float) -> Unit, button: (Int, Boolean) -> Unit,
                               click: (Int) -> Unit = { button(it, true); button(it, false) }, pan: (Float) -> Unit = {}, lift: () -> Unit = {}) = composed {
    val haptic = LocalHapticFeedback.current
    pointerInput(key) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val first = awaitFirstDown(); first.consume()
            var fingers = 1; var moved = 0f; var dragging = false; var way = Offset.Zero; var sideways: Boolean? = null; var scrolls = false
            try {
                while (true) {
                    val e = if (moved > slop || dragging || fingers > 1) awaitPointerEvent()
                        else withTimeoutOrNull(max(1L, viewConfiguration.longPressTimeoutMillis - (android.os.SystemClock.uptimeMillis() - first.uptimeMillis))) { awaitPointerEvent() }
                    if (e == null) { dragging = true; button(0, true); haptic.performHapticFeedback(HapticFeedbackType.LongPress); continue }
                    val down = e.changes.filter { it.pressed }
                    e.changes.forEach { it.consume() }
                    if (down.isEmpty()) break
                    fingers = max(fingers, down.size)
                    val d = down.fold(Offset.Zero) { a, ch -> a + ch.position - ch.previousPosition } / down.size.toFloat()
                    moved += d.getDistance(); way += d
                    if (moved <= slop) continue // a tap never nudges the cursor
                    if (down.size < fingers) { if (scrolls) { scrolls = false; lift() }; continue } // the first of two fingers to go ends it, or a flick would lose its swing
                    if (fingers > 1) { // one way at a time, as it began: a row on a TV shouldn't slip while its page moves
                        scrolls = true
                        val side = sideways ?: (abs(way.x) > abs(way.y)).also { sideways = it }
                        if (side) pan(d.x / (22 * density)) else move(0f, 0f, d.y / (22 * density))
                    }
                    else {
                        val speed = d.getDistance() / density / max(1L, down[0].uptimeMillis - down[0].previousUptimeMillis) // dp per ms
                        val gain = (0.8f + speed * 1.3f).coerceAtMost(3.2f) * 2f / density // slow is exact, fast crosses the screen
                        move(d.x * gain, d.y * gain, 0f)
                    }
                }
                if (!dragging && moved <= slop) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); click(if (fingers > 1) 3 else 0) }
            } finally { if (dragging) button(0, false) else if (scrolls) lift() }
        }
    }
}

@Composable
private fun Mouse(pad: TvMouse, link: TvLink?, tv: String, field: TvField?) {
    val lang = PhoneRegion.language
    LaunchedEffect(pad) { (pad as? TvPad)?.ready(false) }
    BackHandler { Nav.back() }
    var typing by remember { mutableStateOf(false) }
    var byTv by remember { mutableStateOf(false) } // the TV opened the keyboard here, so it closes it as well
    var into by remember { mutableIntStateOf(0) } // the field on the TV that it types into
    LaunchedEffect(field) {
        delay(300) // a tap can take a field's focus away for a moment, and a page that opens often moves it on at once
        if (field != null) { into = field.id; if (!typing) { typing = true; byTv = true } }
        else if (byTv) { typing = false; byTv = false }
    }
    Column(Modifier.fillMaxSize().background(Tahoe.Bg).systemBarsPadding().imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BackCircle(I18n.get(lang, "common.back")) { Nav.back() }
            Column { Text(I18n.get(lang, "pad.mouse"), fontSize = TypeScale.Headline, fontWeight = FontWeight.Bold); Text(tv, fontSize = TypeScale.Label, color = Tahoe.Dim) }
        }
        val hint = I18n.get(lang, "pad.hint")
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp)).background(Tahoe.Surface).border(1.dp, Tahoe.Stroke, RoundedCornerShape(28.dp))
            .semantics { contentDescription = hint }
            .trackpad(pad, pad::move, pad::button, pad::click, pad::pan, pad::lift), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Rounded.Mouse, null, Modifier.size(32.dp), Tahoe.Faint)
                Text(hint, fontSize = TypeScale.Body, lineHeight = TypeScale.Headline, color = Tahoe.Dim, textAlign = TextAlign.Center)
            }
        }
        if (typing && link != null) TypeToTv(link, into)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundGlass(Icons.AutoMirrored.Rounded.ArrowBack, I18n.get(lang, "common.back"), 50.dp) { pad.click(3) }
            if (link != null) {
                RoundGlass(Icons.Rounded.Home, I18n.get(lang, "nav.home"), 50.dp) { link.key("home") }
                RoundGlass(Icons.Rounded.Keyboard, I18n.get(lang, "remote.type"), 50.dp, tint = if (typing) Tahoe.Accent else Tahoe.Text) { typing = !typing; byTv = false }
            }
            Box(Modifier.weight(1f)) { PrimaryButton("OK") { pad.click(0) } }
        }
        Text(I18n.get(lang, "pad.note"), fontSize = TypeScale.Label, color = Tahoe.Dim)
    }
}

/** What the gamepad's controls are doing; every change sends the whole state. */
private class PadState(private val pad: TvPad) {
    private var keys = 0; private var hat = 8; private var l = Offset.Zero; private var r = Offset.Zero
    fun key(k: TvPad.Key, down: Boolean) { keys = if (down) keys or k.mask else keys and k.mask.inv(); send() }
    fun hat(v: Int) { if (v != hat) { hat = v; send() } }
    fun left(o: Offset) { l = o; send() }
    fun right(o: Offset) { r = o; send() }
    private fun send() = pad.pad(keys, hat, l.x, l.y, r.x, r.y)
}

@Composable
private fun Gamepad(pad: TvPad) {
    val c = LocalContext.current; val lang = PhoneRegion.language
    val s = remember(pad) { PadState(pad) }
    LaunchedEffect(pad) { pad.ready(true) }
    DisposableEffect(Unit) {
        val a = c as? android.app.Activity
        a?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { a?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    BackHandler { Nav.back() }
    KeepLtr {
        BoxWithConstraints(Modifier.fillMaxSize().background(Tahoe.Bg).systemBarsPadding().padding(12.dp)) {
            val u = minOf(maxHeight / 6.4f, maxWidth / 12.5f) // one button; everything grows with the screen
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PadKey("L2", u * 1.7f, u * 0.9f, s, TvPad.Key.L2); PadKey("L1", u * 1.7f, u * 0.9f, s, TvPad.Key.L1) }
                    Stick(I18n.get(lang, "pad.left_stick"), u * 2.3f, s::left)
                    Box(Modifier.padding(start = u * 1.6f)) { Cross(u * 2.4f, s) }
                }
                Column(Modifier.fillMaxHeight().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                    BackCircle(I18n.get(lang, "common.back")) { Nav.back() }
                    Text(I18n.get(lang, "pad.note"), Modifier.widthIn(max = u * 3.4f), fontSize = TypeScale.Label, color = Tahoe.Dim, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PadKey("Select", u * 1.5f, u * 0.8f, s, TvPad.Key.SELECT); PadKey("Start", u * 1.5f, u * 0.8f, s, TvPad.Key.START) }
                }
                Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.SpaceBetween) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PadKey("R1", u * 1.7f, u * 0.9f, s, TvPad.Key.R1); PadKey("R2", u * 1.7f, u * 0.9f, s, TvPad.Key.R2) }
                    Box(Modifier.size(u * 2.9f)) {
                        PadKey("Y", u, u, s, TvPad.Key.Y, Modifier.align(Alignment.TopCenter)); PadKey("X", u, u, s, TvPad.Key.X, Modifier.align(Alignment.CenterStart))
                        PadKey("B", u, u, s, TvPad.Key.B, Modifier.align(Alignment.CenterEnd)); PadKey("A", u, u, s, TvPad.Key.A, Modifier.align(Alignment.BottomCenter), Color(Brand.SUN))
                    }
                    Box(Modifier.padding(end = u * 1.6f)) { Stick(I18n.get(lang, "pad.right_stick"), u * 2.1f, s::right) }
                }
            }
        }
    }
}

@Composable
private fun PadKey(name: String, w: Dp, h: Dp, s: PadState, key: TvPad.Key, modifier: Modifier = Modifier, tint: Color = Tahoe.Text) {
    var on by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Box(modifier.size(w, h).clip(RoundedCornerShape(50)).background(if (on) tint else Tahoe.Surface).border(1.dp, if (on) tint else Tahoe.Stroke, RoundedCornerShape(50))
        .semantics { contentDescription = name; role = Role.Button; onClick { s.key(key, true); s.key(key, false); true } }
        .pointerInput(s) {
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); on = true; s.key(key, true); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                try { do { val ch = awaitPointerEvent().changes.firstOrNull { it.id == d.id }; ch?.consume() } while (ch?.pressed == true) } finally { on = false; s.key(key, false) }
            }
        }, contentAlignment = Alignment.Center) { Text(name, fontSize = TypeScale.Body, fontWeight = FontWeight.Bold, color = if (on) Tahoe.Bg else tint) }
}

/** Calls [to] with the finger's place in the circle, -1..1 each way, and with zero when it lifts. */
private fun Modifier.touch(key: Any, to: (Offset) -> Unit) = pointerInput(key) {
    awaitEachGesture {
        val d = awaitFirstDown(); d.consume()
        fun at(p: Offset) { val v = (p - Offset(size.width / 2f, size.height / 2f)) / (size.width / 2f); to(if (v.getDistance() > 1f) v / v.getDistance() else v) }
        at(d.position)
        try { while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; ch.consume(); if (!ch.pressed) break; at(ch.position) } } finally { to(Offset.Zero) }
    }
}

@Composable
private fun Stick(name: String, size: Dp, move: (Offset) -> Unit) {
    var at by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.size(size).clip(CircleShape).background(Tahoe.Surface).border(1.dp, Tahoe.Stroke, CircleShape).semantics { contentDescription = name }
        .touch(Unit) { at = it; move(it) }, contentAlignment = Alignment.Center) {
        Box(Modifier.offset { val r = size.toPx() * 0.28f; IntOffset((at.x * r).roundToInt(), (at.y * r).roundToInt()) }.size(size * 0.44f).clip(CircleShape)
            .background(if (at == Offset.Zero) Tahoe.Glass else Tahoe.Accent).border(1.dp, Tahoe.Stroke, CircleShape))
    }
}

/** The D-pad: eight directions, and sliding from one to the next works. */
@Composable
private fun Cross(size: Dp, s: PadState) {
    val lang = PhoneRegion.language
    var dir by remember { mutableIntStateOf(8) }
    val haptic = LocalHapticFeedback.current
    fun go(v: Int) { if (v != dir) { dir = v; s.hat(v); if (v != 8) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
    Box(Modifier.size(size).clip(CircleShape).background(Tahoe.Surface).border(1.dp, Tahoe.Stroke, CircleShape)
        .semantics { contentDescription = "D-pad"; customActions = listOf("up" to 0, "right" to 2, "down" to 4, "left" to 6).map { (k, v) -> CustomAccessibilityAction(I18n.get(lang, "remote.dir_$k")) { s.hat(v); s.hat(8); true } } }
        .touch(s) { o -> go(if (o.getDistance() < 0.25f) 8 else ((atan2(o.x, -o.y) / (PI / 4)).roundToInt() + 8) % 8) }) {
        listOf(Triple(Icons.Rounded.KeyboardArrowUp, Alignment.TopCenter, setOf(7, 0, 1)), Triple(Icons.Rounded.KeyboardArrowRight, Alignment.CenterEnd, setOf(1, 2, 3)),
            Triple(Icons.Rounded.KeyboardArrowDown, Alignment.BottomCenter, setOf(3, 4, 5)), Triple(Icons.Rounded.KeyboardArrowLeft, Alignment.CenterStart, setOf(5, 6, 7))).forEach { (i, a, on) ->
            Icon(i, null, Modifier.align(a).padding(4.dp).size(size * 0.3f), if (dir in on) Tahoe.Accent else Tahoe.Text)
        }
    }
}
