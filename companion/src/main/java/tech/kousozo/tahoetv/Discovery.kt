package tech.kousozo.tahoetv

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.kousozo.tahoetv.core.Discover
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.Money
import tech.kousozo.tahoetv.core.Region
import tech.kousozo.tahoetv.core.TvOpen

/** Where to watch a film, songs with their lyrics, and exchange rates (core/Discover.kt), with "open it on the TV". */
internal object Discovery {
    fun country(): String = PhoneRegion.country.ifBlank { Region.HOME }

    /** What the last "open on the TV" came to: an [I18n] key, blank for nothing to say. */
    var note by mutableStateOf(""); private set
    private var turn = 0
    fun clear() { note = ""; turn++ }

    fun onTv(c: Context, scope: CoroutineScope, send: (host: String, token: String) -> String?) {
        val dev = Sync.devices(c).active()
        if (dev == null) { Nav.page = "connect"; return }
        note = ""
        val mine = ++turn
        scope.launch { val said = withContext(Dispatchers.IO) { send(dev.host, dev.token) } ?: "watch.opened"; if (mine == turn) note = said } // only the last one tapped speaks
    }

    fun open(c: Context, url: String) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

/** Loading, an answer, or that it can't be loaded now. */
private sealed interface Load<out T> {
    data object Wait : Load<Nothing>
    data object Failed : Load<Nothing>
    data class Got<T>(val value: T) : Load<T>
}

/** Asks for [key] once it has stood still for a moment, and again when [turn] changes. */
@Composable
private fun <T> rememberLoad(key: Any?, turn: Int, waitMs: Long = 0, ask: () -> T): Load<T> {
    var state by remember(key) { mutableStateOf<Load<T>>(Load.Wait) }
    LaunchedEffect(key, turn) {
        if (state !is Load.Got) state = Load.Wait
        delay(waitMs)
        state = withContext(Dispatchers.IO) { runCatching { Load.Got(ask()) }.getOrElse { Load.Failed } }
    }
    return state
}

@Composable
private fun Waiting() = Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Tahoe.Accent) }

@Composable
private fun CantLoad(retry: () -> Unit) {
    Note(I18n.get(PhoneRegion.language, "watch.err"), Icons.Rounded.CloudOff)
    SecondaryButton(I18n.get(PhoneRegion.language, "watch.retry"), Icons.Rounded.Refresh, onClick = retry)
}

@Composable
private fun Credit(key: String) = Text(I18n.get(PhoneRegion.language, key), color = Tahoe.Faint, fontSize = TypeScale.Label, lineHeight = 17.sp)

@Composable
private fun TvNote() {
    val n = Discovery.note
    if (n.isNotEmpty()) Text(I18n.get(PhoneRegion.language, n), color = if (n == "watch.opened") Tahoe.Text else Tahoe.Bad, fontSize = TypeScale.Body,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun Picture(url: String, name: String, modifier: Modifier, px: Int) {
    val img = rememberNetImage(url.ifEmpty { null }, px)
    Box(modifier.background(Tahoe.Surface), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(name, color = Tahoe.Dim, fontSize = TypeScale.Label, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
    }
}

// ============================================================================ where to watch

@Composable
fun WatchPage() {
    val lang = PhoneRegion.language
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Discover.Title?>(null) }
    DisposableEffect(Unit) { onDispose { Discovery.clear() } }
    picked?.let { TitlePage(it) { picked = null; Discovery.clear() }; return }
    val q = query.trim().takeIf { it.length >= 2 }.orEmpty()
    var turn by remember { mutableIntStateOf(0) }
    val got = rememberLoad(q, turn, if (q.isEmpty()) 0 else 500) { Discover.titles(q, Discovery.country(), lang) }
    PageScaffold(I18n.get(lang, "watch.title"), I18n.get(lang, "watch.sub")) {
        SearchPill(query, { query = it }, I18n.get(lang, "watch.hint"), active = query.isNotEmpty())
        when (got) {
            Load.Wait -> Waiting()
            Load.Failed -> CantLoad { turn++ }
            is Load.Got -> {
                val t = got.value
                if (t.items.isEmpty()) Note(I18n.get(lang, if (t.covered) "watch.none" else "watch.uncovered"), Icons.Rounded.SearchOff)
                else {
                    Section(if (q.isEmpty()) I18n.get(lang, "watch.trending") else I18n.get(lang, "watch.results", q))
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val across = (maxWidth / 122.dp).toInt().coerceIn(2, 7)
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            for (row in t.items.chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (i in row) Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { picked = i }.semantics(mergeDescendants = true) {},
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Picture(i.poster, i.title, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)), 400)
                                    Text(i.title, color = Tahoe.Text, fontSize = TypeScale.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(i.offers.firstOrNull()?.name ?: if (i.year > 0) "${i.year}" else " ", color = Tahoe.Dim, fontSize = TypeScale.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
        Credit("watch.credit")
    }
}

@Composable
private fun TitlePage(t: Discover.Title, back: () -> Unit) {
    val c = LocalContext.current; val lang = PhoneRegion.language; val scope = rememberCoroutineScope()
    fun s(k: String, vararg a: Any?) = I18n.get(lang, k, *a)
    PageScaffold(t.title, t.original.ifEmpty { null }, onBack = back) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Picture(t.poster, t.title, Modifier.width(120.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)), 400)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(listOfNotNull(s(if (t.series) "watch.series" else "watch.movie"), t.year.takeIf { it > 0 }, t.seasons.takeIf { t.series && it > 1 }?.let { s("watch.seasons", it) },
                    t.minutes.takeIf { it > 0 }?.let { s("watch.minutes", it) }, t.imdb.takeIf { it > 0 }?.let { "IMDb %.1f".format(it) }).joinToString(" · "), color = Tahoe.Text, fontSize = TypeScale.Body, lineHeight = 20.sp)
                if (t.genres.isNotEmpty()) Text(t.genres.joinToString(", "), color = Tahoe.Dim, fontSize = TypeScale.Label)
            }
        }
        if (t.overview.isNotEmpty()) Text(t.overview, color = Tahoe.Dim, fontSize = TypeScale.Body, lineHeight = 21.sp)
        TvNote()
        if (t.offers.isEmpty()) Note(s("watch.no_offers"), Icons.Rounded.TvOff)
        for (o in t.offers) Offered(o.name, listOf(s("watch.k_${o.kind}"), o.price).filter { it.isNotEmpty() }.joinToString(" · "),
            // a cinema has no app to open on a TV
            onTv = if (o.kind == "cinema") null else ({ Discovery.onTv(c, scope) { h, k -> TvOpen.title(h, k, o) } }), onPhone = { Discovery.open(c, o.url) }.takeIf { o.url.isNotEmpty() })
        Credit("watch.credit")
    }
}

@Composable
private fun Offered(name: String, sub: String, onTv: (() -> Unit)?, onPhone: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tahoe.Surface).padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    val lang = PhoneRegion.language
    Column(Modifier.weight(1f)) {
        Text(name, color = Tahoe.Text, fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(sub, color = Tahoe.Dim, fontSize = TypeScale.Label)
    }
    if (onPhone != null) RoundGlass(Icons.Rounded.Smartphone, I18n.get(lang, "watch.open_phone") + ", " + name) { onPhone() }
    if (onTv != null) RoundGlass(Icons.Rounded.Tv, I18n.get(lang, "watch.open_tv") + ", " + name, filled = true) { onTv() }
}

// ============================================================================ songs and lyrics

@Composable
fun SongsPage() {
    val lang = PhoneRegion.language
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Discover.Song?>(null) }
    DisposableEffect(Unit) { onDispose { Discovery.clear() } }
    picked?.let { SongPage(it) { picked = null; Discovery.clear() }; return }
    val q = query.trim().takeIf { it.length >= 2 }.orEmpty()
    var turn by remember { mutableIntStateOf(0) }
    PageScaffold(I18n.get(lang, "song.title"), I18n.get(lang, "song.sub")) {
        SearchPill(query, { query = it }, I18n.get(lang, "song.hint"), active = query.isNotEmpty())
        if (q.isNotEmpty()) when (val got = rememberLoad(q, turn, 700) { Discover.songs(q, Discovery.country()) }) {
            Load.Wait -> Waiting()
            Load.Failed -> CantLoad { turn++ }
            is Load.Got -> {
                if (got.value.isEmpty()) Note(I18n.get(lang, "song.none"), Icons.Rounded.SearchOff)
                for (s in got.value) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { picked = s }.semantics(mergeDescendants = true) {}.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Picture(s.cover, "", Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)), 200)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(s.title, color = Tahoe.Text, fontSize = TypeScale.Body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, color = Tahoe.Dim, fontSize = TypeScale.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Credit("song.credit")
    }
}

@Composable
private fun SongPage(s: Discover.Song, back: () -> Unit) {
    val c = LocalContext.current; val lang = PhoneRegion.language; val scope = rememberCoroutineScope()
    var turn by remember { mutableIntStateOf(0) }
    val got = rememberLoad(s.id, turn) { Discover.lyrics(s.title, s.artist, s.seconds) }
    PageScaffold(s.title, s.artist, onBack = back) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Picture(s.cover, "", Modifier.size(112.dp).clip(RoundedCornerShape(20.dp)), 300)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(s.album, color = Tahoe.Text, fontSize = TypeScale.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (s.seconds > 0) Text("%d:%02d".format(s.seconds / 60, s.seconds % 60), color = Tahoe.Dim, fontSize = TypeScale.Label)
            }
        }
        TvNote()
        PrimaryButton(I18n.get(lang, "song.on_tv"), icon = Icons.Rounded.Tv) { Discovery.onTv(c, scope) { h, k -> TvOpen.song(h, k, "${s.title} ${s.artist}") } }
        SecondaryButton(I18n.get(lang, "song.apple"), Icons.Rounded.MusicNote) { Discovery.open(c, s.url) }
        Section(I18n.get(lang, "song.lyrics"))
        when (got) {
            Load.Wait -> Waiting()
            Load.Failed -> CantLoad { turn++ }
            is Load.Got -> if (got.value.lines.isEmpty()) Note(I18n.get(lang, "song.no_lyrics"), Icons.Rounded.MusicOff)
                else Text(got.value.lines.joinToString("\n") { it.text }, color = Tahoe.Text, fontSize = TypeScale.Body, lineHeight = 27.sp)
        }
        Credit("song.credit")
    }
}

// ============================================================================ rates

@Composable
fun RatesPage() {
    val lang = PhoneRegion.language
    var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(10 * 60_000L); turn++ } }
    val got = rememberLoad("rates", turn) { Discover.quotes() }
    PageScaffold(I18n.get(lang, "rate.title"), I18n.get(lang, "rate.sub")) {
        when (got) {
            Load.Wait -> Waiting()
            Load.Failed -> CantLoad { turn++ }
            is Load.Got -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Tahoe.Surface).padding(vertical = 8.dp)) {
                for (q in got.value) Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).semantics(mergeDescendants = true) {}.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Money.name(q.id), Modifier.weight(1f), color = Tahoe.Text, fontSize = TypeScale.Body, fontWeight = FontWeight.Medium)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Money.price(q, lang), color = Tahoe.Text, fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold)
                        Text(Money.percent(q, lang), color = Tahoe.Dim, fontSize = TypeScale.Label)
                    }
                }
            }
        }
        Credit("rate.credit")
    }
}
