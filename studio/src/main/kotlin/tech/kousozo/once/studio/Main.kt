package tech.kousozo.once.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Accent = Color(0xFFFF8A5C)
private val Panel = Color(0xFF1C1E22)
private val Back = Color(0xFF121316)
private val Muted = Color(0xFF9AA0A6)
private val ID = Locale.forLanguageTag("id")
private val DAYS = listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")

enum class Page(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Channel("Saluran", Icons.Default.Tv), Programs("Program", Icons.Default.VideoLibrary), Schedule("Jadwal", Icons.Default.CalendarMonth),
    Auto("Otomatis", Icons.Default.AutoMode), Guide("Panduan", Icons.Default.ViewList), Settings("Pengaturan", Icons.Default.Settings)
}

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "ONCE Studio · Saluran 000", state = rememberWindowState(width = 1180.dp, height = 780.dp)) {
        MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Back, surface = Panel, onPrimary = Color.Black)) {
            Surface(color = Back, modifier = Modifier.fillMaxSize()) { Studio() }
        }
    }
}

@Composable
fun Studio() {
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(if (Settings.key() == null) Page.Settings else Page.Channel) }
    var cfg by remember { mutableStateOf(ChannelCfg()) }
    var saved by remember { mutableStateOf(ChannelCfg()) }
    var status by remember { mutableStateOf("") }
    var onAir by remember { mutableStateOf("") }
    var guide by remember { mutableStateOf(emptyList<GuideEntry>()) }
    var busy by remember { mutableStateOf(false) }
    var logo by remember { mutableStateOf<ImageBitmap?>(null) }

    fun reload() = scope.launch {
        busy = true; status = "Memuat…"
        runCatching { withContext(Dispatchers.IO) { Api.load() to Api.logoBytes() } }
            .onSuccess { (l, bytes) ->
                cfg = l.cfg; saved = l.cfg; onAir = l.onAir; guide = l.guide; status = "Tersambung ke ${Settings.server}"
                logo = bytes?.let { runCatching { org.jetbrains.skia.Image.makeFromEncoded(it).toComposeImageBitmap() }.getOrNull() }
            }
            .onFailure { status = "Gagal memuat: ${it.message}" }
        busy = false
    }
    fun publish() = scope.launch {
        busy = true; status = "Menyiarkan…"
        runCatching { withContext(Dispatchers.IO) { Api.save(cfg); val n = runCatching { Api.cachePlaylists(cfg) }.getOrDefault(0); Api.load() to n } }
            .onSuccess { (it, n) -> cfg = it.cfg; saved = it.cfg; onAir = it.onAir; guide = it.guide
                status = "Tersimpan. TV mengikuti jadwal baru dalam ±15 detik." + if (n > 0) " $n playlist disalin untuk web." else "" }
            .onFailure { status = "Gagal menyimpan: ${it.message}" }
        busy = false
    }
    LaunchedEffect(Unit) { if (Settings.key() != null) reload() }
    val dirty = cfg.copy(updatedAt = null, hasLogo = false) != saved.copy(updatedAt = null, hasLogo = false)

    Row(Modifier.fillMaxSize()) {
        NavigationRail(containerColor = Panel) {
            Spacer(Modifier.height(12.dp))
            Text("000", color = Accent, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.height(16.dp))
            Page.entries.forEach { p ->
                NavigationRailItem(selected = page == p, onClick = { page = p }, icon = { Icon(p.icon, null) }, label = { Text(p.label) })
            }
        }
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(page.label, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    Text(onAir.ifEmpty { "Saluran 000 · ${cfg.name}" }, color = Muted, fontSize = 13.sp)
                }
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                OutlinedButton(onClick = { reload() }, enabled = !busy) { Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Muat ulang") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { publish() }, enabled = !busy && dirty) { Icon(Icons.Default.CloudUpload, null); Spacer(Modifier.width(6.dp)); Text(if (dirty) "Simpan & siarkan" else "Tersimpan") }
            }
            if (status.isNotEmpty()) Text(status, color = if (status.startsWith("Gagal")) Color(0xFFFF6B6B) else Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxSize()) {
                when (page) {
                    Page.Channel -> ChannelPage(cfg, logo, { cfg = it }) { f ->
                        scope.launch {
                            busy = true
                            runCatching { withContext(Dispatchers.IO) { Api.uploadLogo(f); Api.logoBytes() } }
                                .onSuccess { b -> logo = b?.let { org.jetbrains.skia.Image.makeFromEncoded(it).toComposeImageBitmap() }; status = "Logo terpasang" }
                                .onFailure { status = "Gagal memasang logo: ${it.message}" }
                            busy = false
                        }
                    }
                    Page.Programs -> ProgramsPage(cfg) { cfg = it }
                    Page.Schedule -> SchedulePage(cfg) { cfg = it }
                    Page.Auto -> AutoPage(cfg) { cfg = it }
                    Page.Guide -> GuidePage(cfg, guide, dirty)
                    Page.Settings -> SettingsPage { status = it; reload() }
                }
            }
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(Panel).padding(18.dp), content = content)

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), singleLine: Boolean = true, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = singleLine, modifier = modifier)

@Composable
fun <T> Picker(label: String, options: List<T>, selected: T?, text: (T) -> String, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.let(text) ?: label, modifier = Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(text(o)) }, onClick = { onPick(o); open = false }) }
        }
    }
}

// ---------------------------------------------------------------- Saluran
@Composable
fun ChannelPage(cfg: ChannelCfg, logo: ImageBitmap?, onChange: (ChannelCfg) -> Unit, onLogo: (File) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.weight(1f)) {
            Text("Identitas saluran", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Field("Nama saluran (tampil di banner TV)", cfg.name) { onChange(cfg.copy(name = it.take(40))) }
            Spacer(Modifier.height(8.dp))
            Field("Slogan", cfg.tagline) { onChange(cfg.copy(tagline = it.take(120))) }
            Spacer(Modifier.height(12.dp))
            Text("Zona waktu jadwal", color = Muted, fontSize = 13.sp)
            val zones = listOf(420 to "WIB (UTC+7)", 480 to "WITA (UTC+8)", 540 to "WIT (UTC+9)")
            Picker("Zona waktu", zones, zones.firstOrNull { it.first == cfg.tzOffsetMin }, { it.second }) { onChange(cfg.copy(tzOffsetMin = it.first)) }
        }
        Card(Modifier.width(320.dp)) {
            Text("Logo", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.size(280.dp, 160.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2D33)), contentAlignment = Alignment.Center) {
                if (logo != null) Image(logo, null, Modifier.fillMaxSize().padding(16.dp)) else Text("Belum ada logo", color = Muted)
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                val d = FileDialog(null as Frame?, "Pilih logo (PNG / JPEG, maks 512 KB)", FileDialog.LOAD)
                d.setFilenameFilter { _, n -> n.lowercase().let { it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".webp") } }
                d.isVisible = true
                if (d.file != null) onLogo(File(d.directory, d.file))
            }) { Icon(Icons.Default.Image, null); Spacer(Modifier.width(6.dp)); Text("Pilih logo…") }
            Text("Logo langsung terpasang di server, tanpa menunggu Simpan.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

// ---------------------------------------------------------------- Program
@Composable
fun ProgramsPage(cfg: ChannelCfg, onChange: (ChannelCfg) -> Unit) {
    var editing by remember { mutableStateOf<Program?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${cfg.programs.size} program", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Button(onClick = { editing = Program("", "", "", 0) }) { Icon(Icons.Default.Add, null); Text("Program baru") }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(cfg.programs, key = { it.id }) { p ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (editing?.id == p.id) Color(0xFF33363D) else Color(0xFF24272C))
                        .clickable { editing = p }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.title, fontWeight = FontWeight.Medium)
                            Text(listOf(fmtDuration(p.duration), p.category).filter { it.isNotEmpty() }.joinToString(" · "), color = Muted, fontSize = 12.sp)
                        }
                        if (p.id in cfg.filler) AssistChip(onClick = {}, label = { Text("pengisi") })
                    }
                }
            }
        }
        val e = editing
        if (e != null) Card(Modifier.width(420.dp).fillMaxHeight()) { ProgramForm(cfg, e, onDone = { editing = null }, onChange = onChange) }
    }
}

@Composable
fun ProgramForm(cfg: ChannelCfg, p: Program, onDone: () -> Unit, onChange: (ChannelCfg) -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember(p) { mutableStateOf(p.title) }
    var url by remember(p) { mutableStateOf(p.url) }
    var dur by remember(p) { mutableStateOf(if (p.duration > 0) fmtDuration(p.duration) else "") }
    var cat by remember(p) { mutableStateOf(p.category) }
    var desc by remember(p) { mutableStateOf(p.description) }
    var poster by remember(p) { mutableStateOf(p.poster) }
    var note by remember(p) { mutableStateOf("") }
    val isNew = p.id.isEmpty()
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(if (isNew) "Program baru" else "Ubah program", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Field("Judul", title) { title = it }
        Field("Link video (https://…mp4 / .m3u8)", url) { url = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Field("Durasi (jam:menit:detik atau menit)", dur, Modifier.weight(1f)) { dur = it }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = {
                note = "Mengukur…"
                scope.launch {
                    val d = withContext(Dispatchers.IO) { Api.probeDuration(url.trim()) }
                    if (d != null) { dur = fmtDuration(d); note = "" } else note = "Tidak bisa diukur (pasang ffprobe: brew install ffmpeg), isi manual."
                }
            }, enabled = url.startsWith("http")) { Text("Ukur") }
        }
        Field("Kategori (Berita, Film, Musik…)", cat) { cat = it }
        Field("Deskripsi (tampil di panduan)", desc, singleLine = false) { desc = it }
        Field("Poster (link gambar, opsional)", poster) { poster = it }
        if (note.isNotEmpty()) Text(note, color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val d = parseDuration(dur)
                when {
                    title.isBlank() -> note = "Judul wajib diisi"
                    !url.trim().matches(Regex("^https?://\\S+$")) -> note = "Link harus http(s)://"
                    d == null -> note = "Durasi tidak valid (contoh 1:30:00 atau 45)"
                    else -> {
                        val np = Program(if (isNew) Auto.newId(cfg, title) else p.id, title.trim(), url.trim(), d, cat.trim(), desc.trim(), poster.trim())
                        onChange(cfg.copy(programs = if (isNew) cfg.programs + np else cfg.programs.map { if (it.id == p.id) np else it }))
                        onDone()
                    }
                }
            }) { Text(if (isNew) "Tambah" else "Simpan") }
            OutlinedButton(onClick = onDone) { Text("Batal") }
            if (!isNew) TextButton(onClick = {
                onChange(cfg.copy(programs = cfg.programs.filter { it.id != p.id }, slots = cfg.slots.filter { it.program != p.id },
                    daily = cfg.daily.filter { it.program != p.id }, filler = cfg.filler.filter { it != p.id }))
                onDone()
            }) { Text("Hapus", color = Color(0xFFFF6B6B)) }
        }
        if (!isNew) Text("Menghapus program juga menghapusnya dari jadwal dan pengisi.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

// ---------------------------------------------------------------- Jadwal
@Composable
fun SchedulePage(cfg: ChannelCfg, onChange: (ChannelCfg) -> Unit) {
    var date by remember { mutableStateOf(LocalDate.now(cfg.zone)) }
    val tf = DateTimeFormatter.ofPattern("HH:mm")
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.weight(1f).fillMaxHeight()) {
            Text("Acara harian (berulang)", fontWeight = FontWeight.SemiBold)
            Text("Tayang setiap hari terpilih pada jam yang sama.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            DailyAdder(cfg) { onChange(cfg.copy(daily = (cfg.daily + it).sortedBy { d -> d.time })) }
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(cfg.daily) { d ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF24272C)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(d.time, color = Accent, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cfg.program(d.program)?.title ?: d.program)
                            Text(if (d.days.size == 7) "Setiap hari" else d.days.sorted().joinToString(", ") { DAYS[it] }, color = Muted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { onChange(cfg.copy(daily = cfg.daily - d)) }) { Icon(Icons.Default.Delete, "Hapus") }
                    }
                }
            }
        }
        Card(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { date = date.minusDays(1) }) { Icon(Icons.Default.ChevronLeft, null) }
                Text(date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", ID)), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { date = date.plusDays(1) }) { Icon(Icons.Default.ChevronRight, null) }
            }
            Text("Acara sekali tayang. Menang atas acara harian dan pengisi.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            SlotAdder(cfg, date) { onChange(cfg.copy(slots = (cfg.slots + it).sortedBy { s -> s.start })) }
            Spacer(Modifier.height(8.dp))
            val dayStart = date.atStartOfDay().toInstant(cfg.zone)
            val day = cfg.slots.filter { !it.start.isBefore(dayStart) && it.start.isBefore(dayStart.plusSeconds(86_400)) }
            if (day.isEmpty()) Text("Belum ada acara sekali tayang di hari ini.", color = Muted)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(day) { s ->
                    val p = cfg.program(s.program)
                    val end = s.start.plusSeconds((p?.duration ?: 0).toLong())
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF24272C)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${tf.format(s.start.atOffset(cfg.zone))}–${tf.format(end.atOffset(cfg.zone))}", color = Accent, fontWeight = FontWeight.Bold, modifier = Modifier.width(110.dp))
                        Text(p?.title ?: s.program, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onChange(cfg.copy(slots = cfg.slots - s)) }) { Icon(Icons.Default.Delete, "Hapus") }
                    }
                }
            }
        }
    }
}

@Composable
fun DailyAdder(cfg: ChannelCfg, onAdd: (Daily) -> Unit) {
    var time by remember { mutableStateOf("06:00") }
    var prog by remember { mutableStateOf<Program?>(null) }
    var days by remember { mutableStateOf((0..6).toSet()) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field("Jam", time, Modifier.width(90.dp)) { time = it.take(5) }
        Picker("Pilih program", cfg.programs, prog, { it.title }, Modifier.weight(1f)) { prog = it }
        Button(onClick = { val p = prog; if (p != null && time.matches(Regex("([01]\\d|2[0-3]):[0-5]\\d")) && days.isNotEmpty()) onAdd(Daily(time, days, p.id)) },
            enabled = prog != null) { Text("Tambah") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 6.dp)) {
        DAYS.forEachIndexed { i, d -> FilterChip(selected = i in days, onClick = { days = if (i in days) days - i else days + i }, label = { Text(d) }) }
    }
}

@Composable
fun SlotAdder(cfg: ChannelCfg, date: LocalDate, onAdd: (Slot) -> Unit) {
    var time by remember { mutableStateOf("20:00") }
    var prog by remember { mutableStateOf<Program?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field("Jam", time, Modifier.width(90.dp)) { time = it.take(5) }
        Picker("Pilih program", cfg.programs, prog, { it.title }, Modifier.weight(1f)) { prog = it }
        Button(onClick = {
            val p = prog; val t = runCatching { LocalTime.parse(time) }.getOrNull()
            if (p != null && t != null) onAdd(Slot(date.atTime(t).toInstant(cfg.zone), p.id))
        }, enabled = prog != null) { Text("Tambah") }
    }
}

// ---------------------------------------------------------------- Otomatis
@Composable
fun AutoPage(cfg: ChannelCfg, onChange: (ChannelCfg) -> Unit) {
    var date by remember { mutableStateOf(LocalDate.now(cfg.zone).toString()) }
    var from by remember { mutableStateOf("06:00") }
    var to by remember { mutableStateOf("24:00") }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var shuffle by remember { mutableStateOf(false) }
    var repeat by remember { mutableStateOf("6") }
    var note by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
            Text("Isi jadwal otomatis", fontWeight = FontWeight.SemiBold)
            Text("Program terpilih diputar bergiliran dari jam mulai sampai jam selesai, menjadi acara sekali tayang.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Tanggal (yyyy-mm-dd)", date, Modifier.weight(1f)) { date = it }
                Field("Mulai", from, Modifier.width(90.dp)) { from = it.take(5) }
                Field("Selesai", to, Modifier.width(90.dp)) { to = it.take(5) }
            }
            Spacer(Modifier.height(8.dp))
            cfg.programs.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(p.id in picked, { picked = if (it) picked + p.id else picked - p.id })
                    Text("${p.title}  ·  ${fmtDuration(p.duration)}")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(shuffle, { shuffle = it }); Text("Acak urutan") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    val d = runCatching { LocalDate.parse(date) }.getOrNull()
                    val f = runCatching { LocalTime.parse(from) }.getOrNull()
                    val t = if (to == "24:00") LocalTime.MIDNIGHT else runCatching { LocalTime.parse(to) }.getOrNull()
                    note = if (d == null || f == null || t == null) "Tanggal atau jam tidak valid"
                    else if (picked.isEmpty()) "Pilih minimal satu program"
                    else { onChange(Auto.fill(cfg, d, f, t, cfg.programs.map { it.id }.filter { it in picked }, shuffle)); "Jadwal $date terisi. Tekan Simpan & siarkan." }
                }) { Text("Isi otomatis") }
                Field("Ulangi ke … hari berikutnya", repeat, Modifier.width(200.dp)) { repeat = it.filter(Char::isDigit).take(2) }
                OutlinedButton(onClick = {
                    val d = runCatching { LocalDate.parse(date) }.getOrNull(); val n = repeat.toIntOrNull() ?: 0
                    if (d != null && n in 1..60) { onChange(Auto.repeatDay(cfg, d, n)); note = "Jadwal $date disalin ke $n hari berikutnya." }
                }) { Text("Salin hari ini") }
            }
            if (note.isNotEmpty()) Text(note, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Card(Modifier.width(380.dp).fillMaxHeight()) {
            Text("Pengisi (diputar bergiliran saat kosong)", fontWeight = FontWeight.SemiBold)
            Text("Tanpa pengisi, TV menayangkan intro ONCE saat tidak ada acara.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            LazyColumn {
                items(cfg.programs, key = { it.id }) { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(p.id in cfg.filler, { on -> onChange(cfg.copy(filler = if (on) cfg.filler + p.id else cfg.filler - p.id)) })
                        Text(p.title, modifier = Modifier.weight(1f))
                        Text(fmtDuration(p.duration), color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Panduan
@Composable
fun GuidePage(cfg: ChannelCfg, guide: List<GuideEntry>, dirty: Boolean) {
    val tf = DateTimeFormatter.ofPattern("EEE HH:mm", ID)
    Card(Modifier.fillMaxSize()) {
        Text("24 jam ke depan, seperti yang dilihat TV", fontWeight = FontWeight.SemiBold)
        if (dirty) Text("Ada perubahan yang belum disimpan: panduan ini masih versi server.", color = Accent, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        val now = Instant.now()
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(guide) { g ->
                val live = !g.start.isAfter(now) && g.end.isAfter(now)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (live) Color(0xFF3A2A22) else Color(0xFF24272C))
                    .let { if (live) it.border(1.dp, Accent, RoundedCornerShape(6.dp)) else it }.padding(10.dp)) {
                    Text(tf.format(g.start.atOffset(cfg.zone)), color = Accent, modifier = Modifier.width(110.dp))
                    Text(if (g.program == null) "Intro ${cfg.name}" else g.title, modifier = Modifier.weight(1f), color = if (g.program == null) Muted else Color.Unspecified)
                    if (live) Text("● TAYANG", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Pengaturan
@Composable
fun SettingsPage(onSaved: (String) -> Unit) {
    var server by remember { mutableStateOf(Settings.server) }
    var key by remember { mutableStateOf("") }
    val has = remember { mutableStateOf(Settings.key() != null) }
    Card(Modifier.width(560.dp)) {
        Text("Sambungan server", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Field("Alamat server", server) { server = it }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(key, { key = it }, label = { Text(if (has.value) "Kunci studio (tersimpan di Keychain; isi untuk mengganti)" else "Kunci studio") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(autoCorrect = false), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                Settings.server = server
                if (key.isNotBlank()) { if (Settings.saveKey(key)) { has.value = true; key = "" } else { onSaved("Gagal menyimpan kunci ke Keychain"); return@Button } }
                onSaved("Pengaturan tersimpan")
            }) { Text("Simpan & sambungkan") }
            if (has.value) TextButton(onClick = { Settings.forgetKey(); has.value = false }) { Text("Lupakan kunci", color = Color(0xFFFF6B6B)) }
        }
        Text("Kunci hanya disimpan di Keychain Mac ini dan dikirim ke server lewat HTTPS. Jangan bagikan.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
    }
}
