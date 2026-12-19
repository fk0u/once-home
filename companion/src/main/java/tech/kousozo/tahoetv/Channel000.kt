package tech.kousozo.tahoetv

import tech.kousozo.tahoetv.core.LocalTv
import tech.kousozo.tahoetv.core.M3u

/**
 * Channel 000: ONCE's own broadcast, programmed in ONCE Studio. The phone joins the programme on air at the same second
 * as the TVs; with nothing on air it plays the ONCE intro loop.
 */
object Channel000 {
    const val URL = "once://000"
    private const val API = "https://once.kousozo.tech/api/public/channel000"
    private const val INTRO = "https://once.kousozo.tech/channel/once-000.mp4"

    data class OnAir(val name: String, val title: String?, val url: String, val offsetMs: Long, val endsAt: Long, val source: String = "", val live: Boolean = false)

    @Volatile var name = "ONCE"; private set
    @Volatile var logo: String? = "https://once.kousozo.tech/api/public/channel000/logo"; private set

    /** The same moment with the intro loop, when its song can't play. */
    fun OnAir.loop() = copy(title = null, url = INTRO, offsetMs = 0L, source = "")

    const val SONGS = "https://once.kousozo.tech/channel/music.html"

    /** A song: it plays in YouTube's own player ([SONGS] follows the schedule by itself), never as a file. */
    /** The channel's own stream has the logo, the clock and what is on in the picture. */
    fun isBranded(url: String) = url.endsWith("/channel000/live.m3u8")
    fun isSong(url: String?) = url?.startsWith("https://www.youtube.com/watch") == true

    fun isOnce(e: LocalTv.Entry?) = e?.channel?.url == URL

    fun entry() = LocalTv.Entry(M3u.Channel("000 · $name", URL, logo, "ONCE", tvgId = "once.000"), "000 · $name",
        LocalTv.Category.National, near = false, partTime = false, geoBlocked = false, rank = -1)

    /** Blocking (call off the main thread). Null only when the answer can't be read; then the intro plays. */
    fun now(): OnAir {
        val asked = System.currentTimeMillis()
        val d = runCatching {
            val conn = java.net.URL(API).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 6000; conn.readTimeout = 6000; conn.useCaches = false
            conn.inputStream.use { org.json.JSONObject(it.readBytes().decodeToString()) }
        }.getOrNull() ?: return OnAir(name, null, INTRO, 0, 0)
        name = d.optString("name").ifBlank { "ONCE" }
        logo = d.optString("logo_url").ifBlank { null }
        val n = d.optJSONObject("now") ?: return OnAir(name, null, INTRO, 0, 0)
        val took = System.currentTimeMillis() - asked
        val end = runCatching { java.time.Instant.parse(n.optString("end")).toEpochMilli() }.getOrDefault(0L)
        return OnAir(name, n.optString("title"), n.optString("url"), if (n.optBoolean("live")) 0 else (n.optDouble("offset", 0.0) * 1000).toLong() + took, end, n.optString("source"), n.optBoolean("live")) // a relayed channel is joined live
    }
}
