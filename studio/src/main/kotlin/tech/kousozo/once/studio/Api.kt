package tech.kousozo.once.studio

import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.util.prefs.Preferences

/** Settings: the server address in user preferences, the studio key in the macOS Keychain (never in a file). */
object Settings {
    private val prefs = Preferences.userRoot().node("tech/kousozo/once/studio")
    private const val SERVICE = "ONCE Studio"
    private const val ACCOUNT = "channel000"

    var server: String
        get() = prefs.get("server", "https://once.kousozo.tech")
        set(v) = prefs.put("server", v.trim().trimEnd('/'))

    fun key(): String? = runCatching {
        val p = ProcessBuilder("security", "find-generic-password", "-s", SERVICE, "-a", ACCOUNT, "-w").redirectErrorStream(false).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        if (p.waitFor() == 0 && out.isNotEmpty()) out else null
    }.getOrNull()

    fun saveKey(key: String): Boolean = runCatching {
        ProcessBuilder("security", "add-generic-password", "-U", "-s", SERVICE, "-a", ACCOUNT, "-w", key.trim()).start().waitFor() == 0
    }.getOrDefault(false)

    fun forgetKey() { runCatching { ProcessBuilder("security", "delete-generic-password", "-s", SERVICE, "-a", ACCOUNT).start().waitFor() } }
}

class ApiException(message: String) : Exception(message)

data class Loaded(val cfg: ChannelCfg, val onAir: String, val guide: List<GuideEntry>)

object Api {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()

    private fun req(path: String): HttpRequest.Builder {
        val key = Settings.key() ?: throw ApiException("Kunci studio belum diisi (Pengaturan)")
        return HttpRequest.newBuilder(URI.create(Settings.server + path)).timeout(Duration.ofSeconds(30))
            .header("Authorization", "Bearer $key")
    }

    private fun check(r: HttpResponse<String>): JSONObject {
        val o = runCatching { JSONObject(r.body()) }.getOrElse { JSONObject() }
        if (r.statusCode() !in 200..299) throw ApiException(o.optString("error").ifEmpty { "Server menjawab ${r.statusCode()}" })
        return o
    }

    fun load(): Loaded {
        val o = check(http.send(req("/api/studio/channel000").GET().build(), HttpResponse.BodyHandlers.ofString()))
        return Loaded(ChannelCfg.fromJson(o), onAirText(o.optJSONObject("preview")), guide(o))
    }

    fun save(cfg: ChannelCfg): String {
        val o = check(http.send(req("/api/studio/channel000").header("Content-Type", "application/json")
            .PUT(HttpRequest.BodyPublishers.ofString(cfg.toJson().toString())).build(), HttpResponse.BodyHandlers.ofString()))
        return onAirText(o.optJSONObject("preview"))
    }

    /**
     * Some video hosts refuse the ONCE server (datacenter blocks) and send no CORS, so browsers can't read their
     * playlists. This Mac fetches every programme's .m3u8 (and the playlists it lists) and stores a copy on the server,
     * which /watch then plays. Returns how many playlists were stored.
     */
    fun cachePlaylists(cfg: ChannelCfg): Int {
        val lists = JSONObject()
        fun fetch(url: String, depth: Int) {
            if (depth > 2 || lists.has(url)) return
            val r = runCatching { http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "Mozilla/5.0").build(), HttpResponse.BodyHandlers.ofString()) }.getOrNull() ?: return
            val text = r.body()
            if (r.statusCode() !in 200..299 || !text.startsWith("#EXTM3U")) return
            lists.put(url, text)
            var variant = false
            for (line in text.lines().map { it.trim() }) {
                if (line.startsWith("#")) {
                    variant = line.startsWith("#EXT-X-STREAM-INF")
                    Regex("URI=\"([^\"]+)\"").findAll(line).forEach { m -> val u = URI.create(url).resolve(m.groupValues[1]).toString(); if (".m3u8" in u) fetch(u, depth + 1) }
                } else if (line.isNotEmpty()) {
                    val u = runCatching { URI.create(url).resolve(line).toString() }.getOrNull()
                    if (u != null && (variant || ".m3u8" in u)) fetch(u, depth + 1)
                    variant = false
                }
            }
        }
        cfg.programs.map { it.url }.filter { ".m3u8" in it }.forEach { fetch(it, 0) }
        check(http.send(req("/api/studio/channel000/hls").header("Content-Type", "application/json")
            .PUT(HttpRequest.BodyPublishers.ofString(JSONObject().put("lists", lists).toString())).build(), HttpResponse.BodyHandlers.ofString()))
        return lists.length()
    }

    fun uploadLogo(file: File) {
        if (file.length() > 512 * 1024) throw ApiException("Logo maksimal 512 KB")
        check(http.send(req("/api/studio/channel000/logo").PUT(HttpRequest.BodyPublishers.ofFile(file.toPath())).build(), HttpResponse.BodyHandlers.ofString()))
    }

    fun logoBytes(): ByteArray? = runCatching {
        val r = http.send(HttpRequest.newBuilder(URI.create(Settings.server + "/api/public/channel000/logo?t=" + System.currentTimeMillis())).build(),
            HttpResponse.BodyHandlers.ofByteArray())
        if (r.statusCode() == 200) r.body() else null
    }.getOrNull()

    private fun onAirText(p: JSONObject?): String {
        val now = p?.optJSONObject("now") ?: return "Tidak ada acara: TV menayangkan intro ONCE"
        return "Sedang tayang: ${now.optString("title")}"
    }

    private fun guide(o: JSONObject): List<GuideEntry> {
        val a = o.optJSONArray("guide") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val g = a.getJSONObject(i)
            runCatching {
                GuideEntry(g.optString("title"), if (g.isNull("program")) null else g.optString("program"),
                    Instant.parse(g.getString("start")), Instant.parse(g.getString("end")))
            }.getOrNull()
        }
    }

    /** Length of a video by ffprobe, when it is installed (Homebrew); null otherwise. */
    fun probeDuration(url: String): Int? = runCatching {
        val ff = listOf("/usr/local/bin/ffprobe", "/opt/homebrew/bin/ffprobe").firstOrNull { File(it).canExecute() } ?: return null
        val p = ProcessBuilder(ff, "-v", "error", "-show_entries", "format=duration", "-of", "default=nw=1:nk=1", url).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        if (p.waitFor() == 0) out.toDoubleOrNull()?.toInt()?.takeIf { it >= 5 } else null
    }.getOrNull()
}
