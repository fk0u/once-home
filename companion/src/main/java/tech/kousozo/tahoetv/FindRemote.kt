package tech.kousozo.tahoetv

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import tech.kousozo.tahoetv.core.Brand
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.TvLink

/** Looking for the TV's remote. It has no buzzer, so the TV listens: the first button pressed, by a hand or under a cushion,
 *  makes this phone ring. Meanwhile: how far the remote is from the TV, its battery, a flashlight, and where it usually turns up. */
@Composable
fun FindRemotePage() {
    val c = LocalContext.current
    val lang = PhoneRegion.language
    val dev = remember(Pairing.tick) { Sync.devices(c).active() }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var info by remember { mutableStateOf<JSONObject?>(null) }
    var online by remember { mutableStateOf(false) }
    var away by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf(false) }
    val link = remember(dev?.host, dev?.token) {
        if (dev == null || dev.token.isEmpty()) null
        else TvLink(dev.host, dev.token, { o -> main.post { online = o } }, tech.kousozo.tahoetv.core.ControlPlane.baseUrl).apply {
            onCommand = { o -> if (o.optString("t") == "remote_info") main.post {
                info = o
                if (o.optBoolean("found") && !found) { found = true; Ring.chime(c) }
            } }
        }
    }
    DisposableEffect(link) { link?.open(); onDispose { link?.close(); main.removeCallbacksAndMessages(null) } }
    LaunchedEffect(link, online) { away = false; if (online) link?.key("find_remote") else { kotlinx.coroutines.delay(6000); away = true } }

    val cam = remember { c.getSystemService(CameraManager::class.java) }
    val torchId = remember { runCatching { cam.cameraIdList.firstOrNull { cam.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull() }
    var torch by remember { mutableStateOf(false) }
    fun light(on: Boolean) { torch = on && runCatching { cam.setTorchMode(torchId!!, on) }.isSuccess }
    DisposableEffect(Unit) { onDispose { if (torch) light(false) } }

    PageScaffold(I18n.get(lang, "findremote.title"), dev?.name) {
        GlassCard {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Radar(found, link != null && !away)
                Text(I18n.get(lang, when { found -> "findremote.found"; link == null -> "remote.not_paired_short"; else -> "findremote.hunt_title" }),
                    fontSize = TypeScale.Headline, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(I18n.get(lang, when { found -> "findremote.found_sub"; link == null || away -> "findremote.away"; else -> "findremote.hunt_sub" }),
                    fontSize = TypeScale.Body, color = Tahoe.Dim, textAlign = TextAlign.Center, lineHeight = TypeScale.Headline)
            }
        }
        if (found) MenuGroup(I18n.get(lang, "findremote.where")) {
            PLACES.forEach { (id, icon) -> MenuRow(icon, I18n.get(lang, "findremote.p_$id")) { Places.add(c, id); Nav.back() } }
        }
        TwoColumns(left = {
            info?.takeIf { online }?.let { i ->
                MenuGroup(null) {
                    val name = i.optString("name")
                    Fact(Icons.Rounded.SettingsRemote, I18n.get(lang, "findremote.status"),
                        if (i.optBoolean("connected")) I18n.get(lang, "findremote.connected", name) else if (name.isBlank()) I18n.get(lang, "findremote.none") else I18n.get(lang, "findremote.last_known", name))
                    i.optString("near").takeIf { it in setOf("near", "mid", "far") }?.let { Fact(Icons.Rounded.NetworkWifi, I18n.get(lang, "findremote.signal"), I18n.get(lang, "findremote.$it")) }
                    val b = i.optInt("battery", -1)
                    Fact(Icons.Rounded.BatteryStd, I18n.get(lang, "findremote.battery"), if (b < 0) I18n.get(lang, "findremote.unknown") else "$b%", if (b in 0..20) Color(Brand.SUN) else null)
                    val ago = i.optLong("ago", -1)
                    Fact(Icons.Rounded.Schedule, I18n.get(lang, "findremote.last"),
                        if (ago < 0) I18n.get(lang, "findremote.never") else android.text.format.DateUtils.getRelativeTimeSpanString(System.currentTimeMillis() - ago * 1000,
                            System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString())
                }
            }
        }, right = {
            MenuGroup(null) {
                if (torchId != null) SwitchMenuRow(Icons.Rounded.FlashlightOn, I18n.get(lang, "findremote.torch"), torch) { light(it) }
                if (link != null) MenuRow(Icons.Rounded.Gamepad, I18n.get(lang, "findremote.use_phone")) { Nav.remote() }
                else MenuRow(Icons.Rounded.Tv, I18n.get(lang, "profile.connect_tv")) { Nav.page = "connect" }
            }
            val usual = remember { Places.usual(c) }
            if (usual.isNotEmpty() && !found) MenuGroup(I18n.get(lang, "findremote.usual")) {
                usual.forEach { (id, n) -> Fact(PLACES.toMap()[id] ?: Icons.Rounded.Place, I18n.get(lang, "findremote.p_$id"), "$n×") }
            }
        })
    }
}

private val PLACES = listOf("sofa" to Icons.Rounded.Weekend, "bed" to Icons.Rounded.Bed, "table" to Icons.Rounded.TableRestaurant,
    "tv" to Icons.Rounded.Tv, "floor" to Icons.Rounded.Layers, "other" to Icons.Rounded.Place)

/** Where the remote turned up before. Stays on this phone. */
private object Places {
    private fun read(c: Context) = runCatching { JSONObject(Sync.prefs(c).getString("remote_places", "{}")!!) }.getOrDefault(JSONObject())
    fun add(c: Context, id: String) { val o = read(c); o.put(id, o.optInt(id) + 1); Sync.prefs(c).edit().putString("remote_places", o.toString()).apply() }
    fun usual(c: Context): List<Pair<String, Int>> = read(c).let { o -> o.keys().asSequence().filter { it != "other" }.map { it to o.optInt(it) }.sortedByDescending { it.second }.take(3).toList() }
}

@Composable
private fun Fact(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String, tint: Color? = null) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics(mergeDescendants = true) {}.padding(horizontal = 20.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Icon(icon, null, tint = tint ?: Tahoe.Dim, modifier = Modifier.size(22.dp))
    Column(Modifier.weight(1f)) {
        Text(title, fontSize = TypeScale.Label, color = Tahoe.Dim)
        Text(value, fontSize = TypeScale.Body, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Radar(found: Boolean, live: Boolean) {
    val tone = if (found) Tahoe.Good else if (live) Tahoe.Accent else Tahoe.Faint
    val t = if (found || !live || ThemePrefs.reduceMotion) 0f
        else rememberInfiniteTransition(label = "radar").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "ring").value
    Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val max = size.minDimension / 2
            for (i in 0 until 3) {
                val p = (t + i / 3f) % 1f
                drawCircle(tone.copy(alpha = if (found || !live) 0.25f else (1f - p) * 0.5f), max * (0.35f + 0.65f * p), style = Stroke(2.dp.toPx()))
            }
            drawCircle(tone.copy(alpha = 0.18f), max * 0.4f)
        }
        Icon(if (found) Icons.Rounded.Check else Icons.Rounded.SettingsRemote, null, tint = tone, modifier = Modifier.size(40.dp))
    }
}
