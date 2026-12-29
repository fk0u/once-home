package tech.kousozo.tahoetv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.Scan
import tech.kousozo.tahoetv.core.ScreenRelay
import tech.kousozo.tahoetv.core.TvLink
import tech.kousozo.tahoetv.core.TvShow

private fun t(k: String, vararg a: Any?) = I18n.get(Settings.lang, k, *a)

/** This computer's screen, or a link, on a TV with ONCE on the same Wi-Fi. The first time the TV shows a code to type here. */
@Composable
fun CastScreen() {
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<List<Scan.Found>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf<Pair<ScreenCast.Tv, TvLink.Asked>?>(null) } // the TV that shows a code now
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf("") }
    var ip by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }

    fun scan() {
        if (scanning) return
        scanning = true; found = emptyList()
        scope.launch { try { Scan.run(Scan.localAddress()) { f -> if (f.tahoe) scope.launch { found = found.filter { it.ip != f.ip } + f } } } finally { scanning = false } }
    }
    fun ask(host: String, name: String) = scope.launch {
        busy = true; trouble = ""; code = ""
        try {
            val a = withContext(Dispatchers.IO) { TvLink.requestPair(host, ScreenCast.me, Settings.lang) }
            if (a == null || a.code == TvLink.Code.NONE) trouble = t("photo.old_tv") else asked = ScreenCast.Tv(host, "", name) to a
        } catch (e: java.io.IOException) { trouble = e.message.orEmpty() } finally { busy = false }
    }
    fun type() = scope.launch {
        val (tv, a) = asked ?: return@launch
        busy = true; trouble = ""
        try {
            val r = withContext(Dispatchers.IO) { TvLink.typeCode(tv.host, a.id, code) }
            if (r == null) { trouble = t("pair.code_wrong"); code = "" }
            else { asked = null; val n = ScreenCast.Tv(tv.host, r.token, r.name.ifBlank { tv.name }); ScreenCast.keep(n); ScreenCast.start(n) }
        } catch (e: TvLink.CodeGone) { asked = null; trouble = t("pair.code_new") } catch (e: java.io.IOException) { trouble = t("pair.unreachable") } finally { busy = false }
    }
    LaunchedEffect(Unit) { scan() }

    TwoPane(left = {
        Title(t("cast.title"), t("cast.sub"))
        val note = ScreenCast.note
        when {
            ScreenCast.at != null -> Glass(Modifier.fillMaxWidth()) {
                if (ScreenCast.at == ScreenRelay.At.LIVE) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Cast, null, tint = Tahoe.Good); Text(t("mirror.live"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                } else Busy(t(if (ScreenCast.at == ScreenRelay.At.WAITING) (if (ScreenCast.picking) "cast.picking" else "cast.in_browser") else "mirror.connecting"))
                GhostButton(t("mirror.stop"), Icons.Rounded.Stop, Tahoe.Bad) { ScreenCast.stop() }
                if (ScreenCast.picking && ScreenCast.at == ScreenRelay.At.WAITING) GhostButton(t("cast.use_browser"), Icons.Rounded.Language) { ScreenCast.useBrowser() }
                if (ScreenCast.picking && ScreenCast.at == ScreenRelay.At.LIVE) Text(t("cast.echo"), color = Tahoe.Dim, fontSize = 13.sp, lineHeight = 19.sp)
            }
            asked != null -> Glass(Modifier.fillMaxWidth()) {
                Text(t("pair.code_title"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(t("pair.code_sub", asked!!.first.name), color = Tahoe.Dim, fontSize = 14.sp, lineHeight = 20.sp)
                Field(code, { v -> code = v.uppercase().filter { it.isLetterOrDigit() }.take(6) }, t("pair.code_title"), Modifier.fillMaxWidth().onEnter { if (code.length == 6 && !busy) type() })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(t("setup.connect_btn"), enabled = code.length == 6 && !busy) { type() }
                    GhostButton(t("common.cancel")) { asked = null }
                }
            }
            busy -> Glass(Modifier.fillMaxWidth()) { Busy(t("mirror.connecting")) }
        }
        val say = trouble.ifEmpty { if (note.isEmpty()) "" else ScreenCast.say(note) }
        if (say.isNotEmpty()) Text(say, color = Tahoe.Bad, fontSize = 15.sp, lineHeight = 21.sp)
        ScreenCast.tvs.firstOrNull()?.let { tv ->
            Glass(Modifier.fillMaxWidth()) {
                Text(t("cast.link_title", tv.name), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                fun go() = scope.launch {
                    val u = link.trim(); if (u.isEmpty()) return@launch
                    trouble = ""
                    try { withContext(Dispatchers.IO) { TvShow(tv.host, tv.token).link(u) }; link = "" } catch (e: TvShow.Refused) { trouble = ScreenCast.say(e.code); if (e.code == "pair.not_paired") ScreenCast.keep(tv, gone = true) }
                }
                Field(link, { link = it }, t("send.link"), Modifier.fillMaxWidth().onEnter { go() })
                GhostButton(t("send.link_go"), Icons.Rounded.PlayArrow) { go() }
            }
        }
        Text(t("cast.phones"), color = Tahoe.Dim, fontSize = 13.sp, lineHeight = 19.sp)
    }, right = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Section(t(if (scanning) "setup.scanning" else "setup.pick_tv"))
            Spacer(Modifier.weight(1f))
            IconAction(Icons.Rounded.Refresh, t("setup.rescan"), enabled = !scanning) { scan() }
        }
        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Tahoe.Accent, trackColor = Tahoe.Glass)
        val known = ScreenCast.tvs
        known.forEach { tv -> TvRow(tv.name, t("cast.ready")) { trouble = ""; asked = null; ScreenCast.keep(tv); ScreenCast.start(tv) } }
        found.filter { f -> known.none { it.host == f.ip } }.forEach { f -> TvRow(f.name?.takeIf { it.isNotBlank() } ?: "ONCE", t("cast.first")) { if (!busy) ask(f.ip, f.name.orEmpty().ifBlank { "ONCE" }) } }
        if (!scanning && known.isEmpty() && found.isEmpty()) Text(t("cast.none"), color = Tahoe.Dim, fontSize = 14.sp, lineHeight = 20.sp)
        Glass(Modifier.fillMaxWidth()) {
            Text(t("setup.or_ip"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            fun go() { val h = ip.trim(); if (Scan.isIp(h) && !busy) ask(h, "ONCE") }
            Field(ip, { ip = it }, t("setup.ip_field"), Modifier.fillMaxWidth().onEnter { go() })
            GhostButton(t("setup.connect_btn"), Icons.Rounded.Link) { go() }
        }
    })
}

@Composable
private fun TvRow(name: String, sub: String, onClick: () -> Unit) = Glass(Modifier.fillMaxWidth(), onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Tahoe.Accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Tv, null, tint = Tahoe.Accent) }
        Column(Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Tahoe.Dim, fontSize = 13.sp)
        }
        Icon(Icons.Rounded.Cast, null, tint = Tahoe.Faint)
    }
}
