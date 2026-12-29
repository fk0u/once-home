package tech.kousozo.tahoetv.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The modules someone puts together for their TV: which cards, in which order, and what each of them shows. The TV keeps the
 *  list, the phone edits the same one through the settings it already shares. */
object Modules {
    /** The ones there can be only one of, then the ones that can be added again and again. */
    @JvmField val SINGLE = listOf("weather", "calendar", "prayer", "media", "football", "rates", "onnow", "sources")
    @JvmField val MANY = listOf("countdown", "note", "feed")
    @JvmField val TYPES = SINGLE + MANY
    const val MAX = 12

    /** [text]: a note's words or a countdown's name. [value]: a countdown's date (2026-12-31) or a feed's address. */
    data class Item(val type: String, val text: String = "", val value: String = "", val id: String = type)

    @JvmField val DEFAULT = listOf("weather", "calendar", "prayer", "media").map { Item(it) }

    /** Ready-made sources: name, address. */
    @JvmField val FEEDS = listOf(
        "ANTARA" to "https://www.antaranews.com/rss/terkini.xml",
        "BBC News Indonesia" to "https://feeds.bbci.co.uk/indonesia/rss.xml",
        "BBC World" to "https://feeds.bbci.co.uk/news/world/rss.xml",
        "NASA" to "https://www.nasa.gov/feed/",
    )
    @JvmStatic fun feedName(url: String): String = FEEDS.firstOrNull { it.second == url }?.first
        ?: runCatching { java.net.URI(url).host.removePrefix("www.") }.getOrNull() ?: url

    /** Null or unreadable: the four cards ONCE has always had. An empty list is a choice and stays empty. */
    @JvmStatic fun parse(json: String?): List<Item> {
        if (json.isNullOrBlank()) return DEFAULT
        return runCatching { clean(JSONArray(json)) }.getOrDefault(DEFAULT)
    }

    @JvmStatic fun clean(a: JSONArray): List<Item> {
        val out = ArrayList<Item>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val it = Item(o.optString("type"), o.optString("text").trim().take(280), o.optString("value").trim().take(500), o.optString("id").take(40))
            if (valid(it) && out.size < MAX) add(out, it)
        }
        return out
    }

    @JvmStatic fun json(l: List<Item>): JSONArray = JSONArray().also { a -> l.forEach { a.put(JSONObject().put("type", it.type).put("text", it.text).put("value", it.value).put("id", it.id)) } }

    @JvmStatic fun valid(i: Item): Boolean = when (i.type) {
        "countdown" -> date(i.value) != null
        "note" -> i.text.isNotBlank()
        "feed" -> address(i.value) != null
        else -> i.type in SINGLE
    }

    /** Adds at the end; the single ones only once, the others under a name of their own. */
    private fun add(out: MutableList<Item>, i: Item) {
        if (i.type in SINGLE) { if (out.none { it.type == i.type }) out += i.copy(id = i.type, text = "", value = ""); return }
        val id = i.id.takeIf { x -> x.isNotBlank() && x != i.type && out.none { it.id == x } } ?: generateSequence(1) { it + 1 }.map { "${i.type}$it" }.first { x -> out.none { it.id == x } }
        out += i.copy(id = id, value = if (i.type == "feed") address(i.value)!! else i.value)
    }
    @JvmStatic fun with(l: List<Item>, i: Item): List<Item> {
        val at = l.indexOfFirst { it.id == i.id && it.type == i.type }
        if (at >= 0) return l.toMutableList().also { it[at] = i }
        return if (!valid(i) || l.size >= MAX) l else l.toMutableList().also { add(it, i.copy(id = "")) }
    }
    @JvmStatic fun without(l: List<Item>, id: String): List<Item> = l.filter { it.id != id }
    @JvmStatic fun move(l: List<Item>, id: String, by: Int): List<Item> {
        val i = l.indexOfFirst { it.id == id }; val to = (i + by).coerceIn(0, maxOf(0, l.size - 1))
        return if (i < 0 || to == i) l else l.toMutableList().also { it.add(to, it.removeAt(i)) }
    }
    /** What can still be added. */
    @JvmStatic fun addable(l: List<Item>): List<String> = if (l.size >= MAX) emptyList() else TYPES.filter { t -> t in MANY || l.none { it.type == t } }

    @JvmStatic fun date(s: String): LocalDate? = runCatching { LocalDate.parse(s.trim()) }.getOrNull()
    /** Days from [today] to the date; negative when it has been. Null: no date. */
    @JvmStatic fun daysLeft(value: String, today: LocalDate): Long? = date(value)?.let { ChronoUnit.DAYS.between(today, it) }

    /** What someone typed as an address: https is added, anything that is not a public web address is refused. */
    @JvmStatic fun address(s: String): String? {
        val t = s.trim(); if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        val u = if (t.contains("://")) t else "https://$t"
        val uri = runCatching { java.net.URI(u) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.userInfo != null || '.' !in host || host.endsWith(".local")) return null
        return u
    }

    // ------------------------------------------------------------------ feeds

    data class Story(val title: String, val text: String, val link: String, val at: Long)
    private const val STORIES = 20
    private const val LIMIT = 1_500_000

    /** The latest stories of an RSS, Atom or JSON feed. Only public addresses, also after a redirect. Blocks. */
    @JvmStatic fun load(url: String): List<Story> {
        val c = Web.openFollowingRedirects(address(url) ?: throw java.io.IOException("Not a web address"), 12_000, userAgent = "ONCE/1.0", blockPrivateNetwork = true)
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            val raw = if (c.contentEncoding.equals("gzip", true)) java.util.zip.GZIPInputStream(c.inputStream) else if (c.contentEncoding.equals("deflate", true)) java.util.zip.InflaterInputStream(c.inputStream) else c.inputStream
            val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16_384)
            raw.use { while (out.size() < LIMIT) { val n = it.read(buf); if (n < 0) break; out.write(buf, 0, n) } }
            val bytes = out.toByteArray()
            val named = Regex("(?:charset|encoding)=[\"']?([A-Za-z0-9_-]+)").let { r -> r.find(c.contentType.orEmpty()) ?: r.find(String(bytes, 0, minOf(200, bytes.size), Charsets.ISO_8859_1)) }
            return stories(String(bytes, runCatching { charset(named!!.groupValues[1]) }.getOrDefault(Charsets.UTF_8)))
        } finally { c.disconnect() }
    }

    /** Read by hand, not with an XML parser: real feeds are often not valid XML, and nothing in one can make us open another file. */
    @JvmStatic fun stories(body: String): List<Story> {
        val s = body.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (s.startsWith("{") || s.startsWith("[")) return runCatching { fromJson(s) }.getOrDefault(emptyList())
        val tag = if (s.contains("<item")) "item" else "entry"
        val out = ArrayList<Story>(); var i = 0
        while (out.size < STORIES) {
            val a = open(s, tag, i); if (a < 0) break
            val b = s.indexOf("</$tag>", a); if (b < 0) break
            val x = s.substring(a, b); i = b + tag.length + 3
            val title = plain(inner(x, "title")); if (title.isEmpty()) continue
            val link = plain(inner(x, "link")).ifEmpty { Regex("<link[^>]*href=[\"']([^\"']+)").find(x)?.groupValues?.get(1).orEmpty() }
            out += Story(title.take(200), plain(inner(x, "description").ifEmpty { inner(x, "summary") }).take(400), link,
                time(plain(inner(x, "pubDate").ifEmpty { inner(x, "published") }.ifEmpty { inner(x, "updated") }.ifEmpty { inner(x, "dc:date") })))
        }
        return out
    }

    private fun fromJson(s: String): List<Story> {
        val a = if (s.startsWith("[")) JSONArray(s) else JSONObject(s).let { it.optJSONArray("items") ?: it.optJSONArray("articles") ?: JSONArray().put(it) }
        return (0 until minOf(a.length(), STORIES)).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull a.optString(i).trim().takeIf { it.isNotEmpty() }?.let { Story(it.take(200), "", "", 0) }
            fun of(vararg k: String) = k.firstNotNullOfOrNull { n -> if (o.isNull(n)) null else plain(o.optString(n)).ifEmpty { null } }.orEmpty()
            of("title", "name").ifEmpty { null }?.let { Story(it.take(200), of("summary", "content_text", "description", "value").take(400), of("url", "link"), time(of("date_published", "publishedAt", "date"))) }
        }
    }

    /** Just after the opening tag, not one that only begins the same (items, title-long). */
    private fun open(s: String, tag: String, from: Int): Int {
        var i = from
        while (true) {
            i = s.indexOf("<$tag", i); if (i < 0) return -1
            val c = s.getOrNull(i + tag.length + 1) ?: return -1
            if (c == '>' || c.isWhitespace()) return s.indexOf('>', i).let { if (it < 0) -1 else it + 1 }
            i++
        }
    }
    private fun inner(x: String, tag: String): String { val a = open(x, tag, 0); if (a < 0) return ""; val b = x.indexOf("</$tag>", a); return if (b < 0) "" else x.substring(a, b) }

    private val TAGS = Regex("<[^>]*>"); private val SPACE = Regex("\\s+"); private val REF = Regex("&(#x?[0-9A-Fa-f]{1,6}|[a-z]{2,6});")
    private val NAMES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "hellip" to "…", "ndash" to "–", "mdash" to "—", "rsquo" to "’", "lsquo" to "‘", "ldquo" to "“", "rdquo" to "”")
    private fun refs(s: String) = REF.replace(s) { m ->
        val k = m.groupValues[1]
        if (k[0] != '#') NAMES[k] ?: m.value
        else runCatching { String(Character.toChars(if (k[1] == 'x') k.substring(2).toInt(16) else k.substring(1).toInt())) }.getOrDefault("")
    }
    private fun plain(s: String): String { // the words only: HTML inside is often escaped once more
        val t = s.replace("<![CDATA[", "").replace("]]>", "")
        return SPACE.replace(refs(TAGS.replace(refs(TAGS.replace(t, " ")), " ")), " ").trim()
    }

    private fun time(s: String): Long {
        if (s.isEmpty()) return 0
        return runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
            .recoverCatching { Instant.from(DateTimeFormatter.RFC_1123_DATE_TIME.parse(s)).toEpochMilli() }
            .recoverCatching { java.text.SimpleDateFormat("EEE, d MMM yyyy HH:mm:ss z", Locale.US).parse(s)!!.time }.getOrDefault(0L)
    }
}
