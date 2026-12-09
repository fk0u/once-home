package tech.kousozo.once.studio

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** One programme in the library: a video file (or stream) with a fixed length. */
data class Program(
    val id: String,
    val title: String,
    val url: String,
    val duration: Int, // seconds
    val category: String = "",
    val description: String = "",
    val poster: String = "",
)

/** Every chosen day at [time] (channel time). Days: 0 = Sunday … 6 = Saturday, as on the server. */
data class Daily(val time: String, val days: Set<Int>, val program: String)

/** One-off broadcast at [start]. */
data class Slot(val start: Instant, val program: String)

data class ChannelCfg(
    val name: String = "ONCE",
    val tagline: String = "",
    val tzOffsetMin: Int = 480,
    val programs: List<Program> = emptyList(),
    val slots: List<Slot> = emptyList(),
    val daily: List<Daily> = emptyList(),
    val filler: List<String> = emptyList(),
    val hasLogo: Boolean = false,
    val updatedAt: String? = null,
) {
    val zone: ZoneOffset get() = ZoneOffset.ofTotalSeconds(tzOffsetMin * 60)
    fun program(id: String) = programs.firstOrNull { it.id == id }

    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("tagline", tagline).put("tz_offset_min", tzOffsetMin)
        .put("programs", JSONArray(programs.map {
            JSONObject().put("id", it.id).put("title", it.title).put("url", it.url).put("duration", it.duration)
                .put("category", it.category).put("description", it.description).put("poster", it.poster)
        }))
        .put("slots", JSONArray(slots.map { JSONObject().put("start", it.start.toString()).put("program", it.program) }))
        .put("daily", JSONArray(daily.map { JSONObject().put("time", it.time).put("days", JSONArray(it.days.sorted())).put("program", it.program) }))
        .put("filler", JSONArray(filler))

    companion object {
        fun fromJson(o: JSONObject) = ChannelCfg(
            name = o.optString("name", "ONCE"),
            tagline = o.optString("tagline"),
            tzOffsetMin = o.optInt("tz_offset_min", 480),
            programs = o.optJSONArray("programs").objects().map {
                Program(it.optString("id"), it.optString("title"), it.optString("url"), it.optInt("duration"),
                    it.optString("category"), it.optString("description"), it.optString("poster"))
            },
            slots = o.optJSONArray("slots").objects().mapNotNull { s ->
                runCatching { Slot(Instant.parse(s.optString("start")), s.optString("program")) }.getOrNull()
            },
            daily = o.optJSONArray("daily").objects().map { d ->
                val days = d.optJSONArray("days"); Daily(d.optString("time"), (0 until (days?.length() ?: 0)).map { days!!.getInt(it) }.toSet(), d.optString("program"))
            },
            filler = o.optJSONArray("filler").let { a -> (0 until (a?.length() ?: 0)).map { a!!.getString(it) } },
            hasLogo = o.optBoolean("has_logo"),
            updatedAt = o.optString("updated_at").ifEmpty { null },
        )
    }
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

/** A guide line from the server (what plays when). */
data class GuideEntry(val title: String, val program: String?, val start: Instant, val end: Instant)

object Auto {
    /** Fills [date] from [from] to [to] (channel time) with [ids] in turn, as one-off slots; slots already there that
     *  overlap the range are replaced. The last programme may run past [to]. */
    fun fill(cfg: ChannelCfg, date: LocalDate, from: LocalTime, to: LocalTime, ids: List<String>, shuffle: Boolean): ChannelCfg {
        val progs = ids.mapNotNull { cfg.program(it) }.let { if (shuffle) it.shuffled() else it }
        if (progs.isEmpty()) return cfg
        val start = date.atTime(from).toInstant(cfg.zone)
        var end = date.atTime(to).toInstant(cfg.zone)
        if (!end.isAfter(start)) end = end.plusSeconds(86_400) // e.g. 22:00 → 02:00
        val kept = cfg.slots.filter { s ->
            val p = cfg.program(s.program) ?: return@filter false
            val sEnd = s.start.plusSeconds(p.duration.toLong())
            !(s.start.isBefore(end) && sEnd.isAfter(start))
        }
        val made = ArrayList<Slot>()
        var t = start; var i = 0
        while (t.isBefore(end) && made.size < 2000) {
            val p = progs[i % progs.size]
            made += Slot(t, p.id)
            t = t.plusSeconds(p.duration.toLong()); i++
        }
        return cfg.copy(slots = (kept + made).sortedBy { it.start })
    }

    /** Copies one day's one-off slots to the next [days] days. */
    fun repeatDay(cfg: ChannelCfg, date: LocalDate, days: Int): ChannelCfg {
        val dayStart = date.atStartOfDay().toInstant(cfg.zone)
        val src = cfg.slots.filter { !it.start.isBefore(dayStart) && it.start.isBefore(dayStart.plusSeconds(86_400)) }
        if (src.isEmpty()) return cfg
        var out = cfg.slots
        for (d in 1..days) {
            val shift = 86_400L * d
            val from = dayStart.plusSeconds(shift); val to = from.plusSeconds(86_400)
            out = out.filter { it.start.isBefore(from) || !it.start.isBefore(to) } + src.map { it.copy(start = it.start.plusSeconds(shift)) }
        }
        return cfg.copy(slots = out.sortedBy { it.start })
    }

    fun newId(cfg: ChannelCfg, title: String): String {
        val base = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(30).ifEmpty { "program" }
        var id = base; var n = 2
        while (cfg.programs.any { it.id == id }) id = "$base-${n++}"
        return id
    }
}

fun fmtDuration(sec: Int): String {
    val h = sec / 3600; val m = sec % 3600 / 60; val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "1:30:00", "90:00", "45" (minutes) → seconds, or null. */
fun parseDuration(text: String): Int? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val parts = t.split(":").map { it.trim().toIntOrNull() ?: return null }
    return when (parts.size) {
        1 -> parts[0] * 60
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> null
    }?.takeIf { it in 5..86_400 }
}
