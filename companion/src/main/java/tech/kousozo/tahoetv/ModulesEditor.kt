package tech.kousozo.tahoetv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.Modules
import tech.kousozo.tahoetv.core.Region

/** The TV's module board while it is being edited here; it is sent with the other settings on Save. */
class ModulesState {
    var items by mutableStateOf<List<Modules.Item>>(emptyList()); private set
    var supported by mutableStateOf(true); private set
    private var was: List<Modules.Item> = emptyList()
    val changed get() = supported && items != was
    fun load(l: List<Modules.Item>?) { supported = l != null; items = l.orEmpty(); was = items }
    fun set(l: List<Modules.Item>) { items = l }
}

private fun iconOf(type: String) = when (type) {
    "weather" -> Icons.Rounded.WbSunny; "calendar" -> Icons.Rounded.CalendarMonth; "prayer" -> Icons.Rounded.NightsStay; "media" -> Icons.Rounded.MusicNote
    "football" -> Icons.Rounded.SportsSoccer; "rates" -> Icons.Rounded.TrendingUp; "onnow" -> Icons.Rounded.LiveTv; "sources" -> Icons.Rounded.Input; "countdown" -> Icons.Rounded.HourglassTop
    "note" -> Icons.Rounded.StickyNote2; else -> Icons.Rounded.RssFeed
}

/** The cards in their order, each with up, down and remove, and below them everything that can still be added. */
@Composable
fun ModulesEditor(state: ModulesState, lang: String) {
    var form by remember { mutableStateOf<Modules.Item?>(null) }
    Text(I18n.get(lang, if (state.supported) "mod.sub" else "mod.nothing"), fontSize = TypeScale.Label, color = Tahoe.Dim)
    if (!state.supported) return
    state.items.forEachIndexed { i, it ->
        val name = it.text.ifEmpty { if (it.type == "feed") Modules.feedName(it.value) else I18n.get(lang, "mod.${it.type}") }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Tahoe.Glass).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(iconOf(it.type), null, tint = Tahoe.Accent, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val under = when (it.type) { "countdown" -> Modules.date(it.value)?.let { d -> show(d, lang) }; "feed" -> Modules.feedName(it.value); else -> null }
                if (under != null && under != name) Text(under, fontSize = TypeScale.Label, color = Tahoe.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (it.type in Modules.MANY) IconButton({ form = it }) { Icon(Icons.Rounded.Edit, I18n.get(lang, "mod.edit"), tint = Tahoe.Dim, modifier = Modifier.size(20.dp)) }
            IconButton({ state.set(Modules.move(state.items, it.id, -1)) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, I18n.get(lang, "mod.up")) }
            IconButton({ state.set(Modules.move(state.items, it.id, 1)) }, enabled = i < state.items.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, I18n.get(lang, "mod.down")) }
            IconButton({ state.set(Modules.without(state.items, it.id)) }) { Icon(Icons.Rounded.Close, I18n.get(lang, "mod.remove"), tint = Tahoe.Dim, modifier = Modifier.size(20.dp)) }
        }
    }
    val more = Modules.addable(state.items).filter { it != "rates" || PhoneRegion.country == Region.HOME } // the rates are to the rupiah
    Text(I18n.get(lang, if (more.isEmpty()) "mod.full" else "mod.add"), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    more.forEach { t ->
        Surface({ if (t in Modules.MANY) form = Modules.Item(t, id = "") else state.set(Modules.with(state.items, Modules.Item(t))) }, shape = RoundedCornerShape(16.dp), color = Tahoe.Glass, contentColor = Tahoe.Text) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(iconOf(t), null, tint = Tahoe.Dim, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(I18n.get(lang, "mod.$t"), fontWeight = FontWeight.Medium)
                    Text(I18n.get(lang, "mod.d_$t"), fontSize = TypeScale.Label, color = Tahoe.Dim)
                }
                Icon(Icons.Rounded.Add, null, tint = Tahoe.Accent)
            }
        }
    }
    form?.let { f -> ModuleForm(f, lang, { form = null }) { state.set(Modules.with(state.items, it)); form = null } }
}

private fun show(d: LocalDate, lang: String) = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.forLanguageTag(lang)))

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ModuleForm(start: Modules.Item, lang: String, onClose: () -> Unit, onSave: (Modules.Item) -> Unit) {
    var text by remember { mutableStateOf(start.text) }
    var url by remember { mutableStateOf(start.value) }
    val day = rememberDatePickerState((Modules.date(start.value) ?: LocalDate.now().plusDays(7)).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), initialDisplayMode = DisplayMode.Input)
    val item = start.copy(text = text.trim(), value = when (start.type) {
        "countdown" -> day.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }.orEmpty()
        "feed" -> Modules.address(url).orEmpty(); else -> "" })
    AlertDialog(onClose, containerColor = Tahoe.Surface, title = { Text(I18n.get(lang, "mod.${start.type}")) },
        confirmButton = { TextButton({ onSave(item) }, enabled = Modules.valid(item)) { Text(I18n.get(lang, "common.done")) } },
        dismissButton = { TextButton(onClose) { Text(I18n.get(lang, "common.cancel")) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (start.type == "feed") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Modules.FEEDS.forEach { (n, u) -> FilterChip(url == u, { url = u; text = "" }, { Text(n) }) }
                    }
                    OutlinedTextField(url, { url = it.take(500) }, Modifier.fillMaxWidth(), label = { Text(I18n.get(lang, "mod.address")) }, singleLine = true,
                        isError = url.isNotBlank() && Modules.address(url) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                }
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                if (start.type == "note") LaunchedEffect(Unit) { focus.requestFocus() } // nothing else to do here but type
                OutlinedTextField(text, { text = it.take(if (start.type == "note") 280 else 60) }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = start.type != "note",
                    label = { Text(I18n.get(lang, if (start.type == "note") "mod.words" else "mod.name")) })
                if (start.type == "countdown") DatePicker(day, title = null, headline = null, showModeToggle = true, colors = DatePickerDefaults.colors(containerColor = Tahoe.Surface))
            }
        })
}
