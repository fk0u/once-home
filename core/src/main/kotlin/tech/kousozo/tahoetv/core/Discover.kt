package tech.kousozo.tahoetv.core

import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/** Where a film can be watched, songs with their lyrics, and exchange rates, from the ONCE server (server/src/discover.mjs),
 *  which asks JustWatch, Apple Music, LRCLIB and Google Finance once for everyone. Every call here blocks. */
object Discover {
    /** One way to watch a title. [kind]: free | sub | cinema | rent | buy. */
    data class Offer(val id: Int, val name: String, val kind: String, val price: String, val url: String)

    data class Title(val id: String, val series: Boolean, val title: String, val original: String, val year: Int, val minutes: Int, val seasons: Int,
        val overview: String, val imdb: Double, val genres: List<String>, val poster: String, val backdrop: String, val offers: List<Offer>) {
        val free: Boolean get() = offers.any { it.kind == "free" }
    }

    /** [covered] false: JustWatch has nothing for this country at all. */
    data class Titles(val items: List<Title>, val covered: Boolean)

    data class Song(val id: String, val title: String, val artist: String, val album: String, val seconds: Int, val cover: String, val url: String)

    /** [lines] has times when [timed], else -1 for each. Empty when nobody wrote this song's words down. */
    data class Lyrics(val lines: List<Line>, val timed: Boolean)
    data class Line(val atMs: Long, val text: String)

    data class Quote(val id: String, val price: Double, val percent: Double)

    // ------------------------------------------------------------------ asking

    /** Blank [query]: what is popular now. */
    @JvmStatic @JvmOverloads fun titles(query: String, country: String, lang: String, base: String = ControlPlane.baseUrl): Titles =
        parseTitles(get(base, "watch", "q" to query.trim(), "country" to country, "lang" to lang))

    @JvmStatic @JvmOverloads fun songs(query: String, country: String, base: String = ControlPlane.baseUrl): List<Song> =
        parseSongs(get(base, "songs", "q" to query.trim(), "country" to country))

    @JvmStatic @JvmOverloads fun lyrics(title: String, artist: String, seconds: Int, base: String = ControlPlane.baseUrl): Lyrics =
        parseLyrics(get(base, "lyrics", "title" to title.trim(), "artist" to artist.trim(), "seconds" to seconds.toString()))

    @JvmStatic @JvmOverloads fun quotes(base: String = ControlPlane.baseUrl): List<Quote> = parseQuotes(get(base, "markets"))

    private fun get(base: String, what: String, vararg q: Pair<String, String>): JSONObject {
        val query = q.filter { it.second.isNotEmpty() }.joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, "UTF-8")}" }
        val c = URI(base.trimEnd('/') + "/api/public/discover/$what" + if (query.isEmpty()) "" else "?$query").toURL().openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 6000; c.readTimeout = 14_000
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
        } finally { c.disconnect() }
    }

    // ------------------------------------------------------------------ reading the answers

    internal fun parseTitles(o: JSONObject) = Titles(o.optJSONArray("items").each { t ->
        Title(t.optString("id"), t.optString("kind") == "series", t.optString("title"), t.optString("original"), t.optInt("year"), t.optInt("minutes"), t.optInt("seasons"),
            t.optString("overview"), t.optDouble("imdb", 0.0).takeUnless { it.isNaN() } ?: 0.0,
            (0 until (t.optJSONArray("genres")?.length() ?: 0)).map { t.getJSONArray("genres").optString(it) },
            https(t.optString("poster")), https(t.optString("backdrop")),
            t.optJSONArray("offers").each { Offer(it.optInt("id"), it.optString("name"), it.optString("kind"), it.optString("price"), https(it.optString("url"))) })
    }.filter { it.title.isNotBlank() }, o.optBoolean("supported", true))

    internal fun parseSongs(o: JSONObject) = o.optJSONArray("items").each { Song(it.optString("id"), it.optString("title"), it.optString("artist"), it.optString("album"),
        it.optInt("seconds"), https(it.optString("cover")), https(it.optString("url"))) }.filter { it.title.isNotBlank() }

    internal fun parseQuotes(o: JSONObject) = o.optJSONArray("quotes").each { Quote(it.optString("id"), it.optDouble("price", 0.0), it.optDouble("percent", 0.0)) }.filter { it.price > 0 }

    private val STAMP = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    internal fun parseLyrics(o: JSONObject): Lyrics {
        val timed = o.optString("synced").lineSequence().flatMap { raw ->
            val stamps = STAMP.findAll(raw).toList()
            val text = raw.replace(STAMP, "").trim()
            stamps.asSequence().map { m -> // one line may be sung more than once: [00:10.00][01:10.00] words
                val f = m.groupValues[3]
                Line(m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toLong() * 1000 + (if (f.isEmpty()) 0 else f.padEnd(3, '0').toLong()), text)
            }
        }.sortedBy { it.atMs }.toList()
        if (timed.isNotEmpty()) return Lyrics(timed, true)
        return Lyrics(o.optString("plain").trim().lines().map { Line(-1, it.trim()) }.takeUnless { l -> l.all { it.text.isEmpty() } } ?: emptyList(), false)
    }

    /** The line being sung at [posMs], -1 before the first. */
    @JvmStatic fun lineAt(lines: List<Line>, posMs: Long): Int {
        val i = lines.binarySearchBy(posMs) { it.atMs }
        return if (i < 0) -i - 2 else lines.indexOfLast { it.atMs == posMs }
    }

    private fun https(u: String) = if (u.startsWith("https://")) u else ""
    private fun <T> JSONArray?.each(f: (JSONObject) -> T): List<T> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }.map(f)

    // ------------------------------------------------------------------ from a service to an app on this device

    /** Services whose app we know: JustWatch's numbers, the web address its links use, the app on a TV (first) and on a phone. */
    private class Service(val ids: Set<Int>, val host: String, val apps: List<String>)
    private val SERVICES = listOf(
        Service(setOf(8, 1796), "netflix.com", listOf("com.netflix.ninja", "com.netflix.mediaclient")),
        Service(setOf(9, 10, 119, 2100), "primevideo.com", listOf("com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient")),
        Service(setOf(337), "disneyplus.com", listOf("com.disney.disneyplus")),
        Service(setOf(489), "vidio.com", listOf("com.vidio.android.tv", "com.vidio.android")),
        Service(setOf(158), "viu.com", listOf("com.viu.tv", "com.vuclip.viu")),
        Service(setOf(283), "crunchyroll.com", listOf("com.crunchyroll.crunchyroid")),
        Service(setOf(1899), "hbomax.com", listOf("com.wbd.stream")),
        Service(setOf(2, 350), "tv.apple.com", listOf("com.apple.atve.androidtv.appletv")),
        Service(setOf(538), "plex.tv", listOf("com.plexapp.android")),
        Service(setOf(188, 192), "youtube.com", listOf("com.google.android.youtube.tv", "com.google.android.youtube")),
        Service(setOf(3), "play.google.com", listOf("com.google.android.videos")),
    )

    /** What to start for an offer: [pkg], and [url] when that app opens this very title (blank: only the app itself). */
    data class Launch(val pkg: String, val url: String)

    private fun word(s: String) = s.lowercase().replace("plus", "").filter { it.isLetterOrDigit() }

    /** The installed app for a service, or null. [installed]: package → name on its tile. The address goes along only to an app we
     *  know and only when it is that service's own, so a request from a phone can't send the TV anywhere else. */
    @JvmStatic fun appFor(id: Int, name: String, url: String, installed: Map<String, String>): Launch? {
        SERVICES.firstOrNull { id in it.ids }?.let { s ->
            val pkg = s.apps.firstOrNull { it in installed }
            if (pkg != null) return Launch(pkg, if (onHost(url, s.host)) url else "")
        }
        val want = word(name)
        if (want.length < 3) return null
        val pkg = installed.entries.firstOrNull { word(it.value) == want }?.key
            ?: installed.entries.firstOrNull { val w = word(it.value); w.length >= 4 && (want.endsWith(w) || w.startsWith(want) && want.length >= 4) }?.key // "Amazon Prime Video" is "Prime Video" on its tile
        return pkg?.let { Launch(it, "") }
    }

    /** The app to look for in the store when none is there; null when we don't know it. */
    @JvmStatic fun storePkg(id: Int, tv: Boolean): String? = SERVICES.firstOrNull { id in it.ids }?.apps?.let { if (tv) it.first() else it.last() }

    private fun onHost(url: String, host: String): Boolean = runCatching {
        val u = URI(url); u.scheme == "https" && u.userInfo == null && u.host.lowercase().let { it == host || it.endsWith(".$host") }
    }.getOrDefault(false)
}

/** "Play it on the TV" from the phone: asks a paired TV to open a title in its own app, or to look a song up on YouTube. Blocks. */
object TvOpen {
    /** Null when it worked, else the [I18n] key that says why not. */
    fun title(host: String, token: String, o: Discover.Offer): String? =
        post(host, token, JSONObject().put("id", o.id).put("name", o.name).put("url", o.url))

    fun song(host: String, token: String, query: String): String? = post(host, token, JSONObject().put("youtube", query))

    private fun post(host: String, token: String, body: JSONObject): String? {
        val c = URI(TvLink.httpBase(host) + "/open").toURL().openConnection() as HttpURLConnection
        return try {
            c.requestMethod = "POST"; c.connectTimeout = 4000; c.readTimeout = 6000; c.doOutput = true
            c.setRequestProperty("Authorization", "Bearer $token")
            val b = body.toString().toByteArray()
            c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) }
            when (c.responseCode) { 200 -> null; 401 -> "pair.not_paired"; 403 -> "show.err_kids"; 404 -> "photo.old_tv"; 409 -> "watch.not_on_tv"; else -> "photo.err_failed" }
        } catch (e: java.io.IOException) { "photo.lan" } finally { c.disconnect() }
    }
}

/** How [Discover.Quote]s read on screen. */
object Money {
    /** What one of it costs: "1 USD"; the index and others keep their name. */
    @JvmStatic fun name(id: String): String = if (id.endsWith("/IDR")) "1 " + id.removeSuffix("/IDR") else id

    @JvmStatic fun price(q: Discover.Quote, lang: String): String =
        (if (q.id.endsWith("/IDR")) "Rp" else "") + number(q.price, if (q.price >= 100_000) 0 else 2, lang)

    /** With an arrow and a sign, so it doesn't lean on colour alone. */
    @JvmStatic fun percent(q: Discover.Quote, lang: String): String {
        val n = number(kotlin.math.abs(q.percent), 2, lang)
        return if (n.none { it in '1'..'9' }) "0%" else (if (q.percent > 0) "▲ +" else "▼ −") + n + "%"
    }

    private fun number(v: Double, digits: Int, lang: String): String =
        java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag(if (lang == "ar" || lang == "hi") "en" else lang)).apply { minimumFractionDigits = digits; maximumFractionDigits = digits }.format(v)
}
