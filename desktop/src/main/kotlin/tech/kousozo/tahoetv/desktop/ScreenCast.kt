package tech.kousozo.tahoetv.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import javax.swing.SwingUtilities
import org.json.JSONArray
import org.json.JSONObject
import tech.kousozo.tahoetv.core.DiagLog
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.Mirror
import tech.kousozo.tahoetv.core.ScreenRelay

/** This computer's screen on a TV with ONCE. On macOS 14 and later ONCE's own [MacScreen] takes the picture, after macOS has asked
 *  what to show. Elsewhere the browser does, with one question and in hardware: [page] opens in it, from an address only this
 *  computer can reach. [ScreenRelay] sends on what either hands over. State for the page in the app; main thread. */
object ScreenCast {
    data class Tv(val host: String, val token: String, val name: String)

    var at by mutableStateOf<ScreenRelay.At?>(null); private set
    /** An [I18n] key to tell the viewer, "" for none. */
    var note by mutableStateOf(""); private set
    var tvs by mutableStateOf(load()); private set
    private var relay: ScreenRelay? = null
    private var http: HttpServer? = null
    private var mac: MacScreen? = null
    /** macOS is asking what to show, not the browser. */
    var picking by mutableStateOf(false); private set
    private var last: Tv? = null

    /** What the TV calls this computer. */
    val me: String by lazy { runCatching { InetAddress.getLocalHost().hostName.substringBefore('.') }.getOrNull()?.takeIf { it.isNotBlank() && it != "localhost" } ?: System.getProperty("os.name").orEmpty() }

    /** The text for a note: what is said of a phone elsewhere is said of a computer here. */
    fun say(key: String, lang: String = Settings.lang): String = I18n.get(lang, key.replace("mirror.", "cast.").takeIf { it in I18n.table("en") } ?: key)

    private fun load() = runCatching { JSONArray(Settings.castTvs) }.getOrDefault(JSONArray()).let { a ->
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { Tv(it.optString("host"), it.optString("token"), it.optString("name")) }.filter { it.host.isNotEmpty() && it.token.isNotEmpty() }
    }

    /** Keeps [tv] first in the list; [gone]: takes it out, its key is not valid any more. */
    fun keep(tv: Tv, gone: Boolean = false) {
        tvs = (if (gone) emptyList() else listOf(tv)) + tvs.filter { it.host != tv.host }
        Settings.castTvs = JSONArray(tvs.map { JSONObject().put("host", it.host).put("token", it.token).put("name", it.name) }).toString()
    }

    /** The same with the browser, for when macOS's own choice doesn't work out. */
    fun useBrowser() { last?.let { start(it, browser = true) } }

    /** macOS or the browser asks what to show, then [tv] shows it. */
    fun start(tv: Tv, browser: Boolean = false) {
        stop(); note = ""; last = tv
        if (!browser && MacScreen.here) { native(tv); return }
        val h = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val origin = "http://127.0.0.1:${h.address.port}"
        lateinit var r: ScreenRelay
        r = ScreenRelay(Mirror.Link(tv.host, tv.token, me), origin) { a, why -> SwingUtilities.invokeLater { heard(r, tv, a, why) } }
        val port = try { r.start() } catch (e: Exception) { DiagLog.error("cast", "soket", e); h.stop(0); note = "mirror.err"; return }
        val html = page(tv.name, Settings.lang, "ws://127.0.0.1:$port/${r.key}", port)
        h.createContext("/${r.key}") { ex ->
            try {
                if (ex.requestURI.path != "/${r.key}" || ex.requestHeaders.getFirst("Host") != origin.removePrefix("http://")) { ex.sendResponseHeaders(404, -1); return@createContext }
                for ((k, v) in HEADERS) ex.responseHeaders.add(k, v.replace("PORT", "$port"))
                ex.sendResponseHeaders(200, html.size.toLong()); ex.responseBody.use { it.write(html) }
            } finally { ex.close() }
        }
        h.executor = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "once-cast-page").apply { isDaemon = true } }
        h.start(); http = h; relay = r; at = ScreenRelay.At.WAITING
        if (!browse("$origin/${r.key}")) { stop(); note = "cast.browser" }
    }

    private fun native(tv: Tv) {
        val origin = "once://screen"
        lateinit var r: ScreenRelay
        r = ScreenRelay(Mirror.Link(tv.host, tv.token, me), origin) { a, why -> SwingUtilities.invokeLater { heard(r, tv, a, why) } }
        try {
            val port = r.start()
            mac = MacScreen("ws://127.0.0.1:$port/${r.key}", origin) { code -> SwingUtilities.invokeLater {
                if (r !== relay) return@invokeLater
                val early = at == ScreenRelay.At.WAITING
                stop()
                if (code == MacScreen.NOTHING) note = "cast.pick" else if (code != 0 && early) start(tv, browser = true)
            } }
            relay = r; at = ScreenRelay.At.WAITING; picking = true
        } catch (e: Exception) { DiagLog.error("cast", "layar", e); r.end(); start(tv, browser = true) }
    }

    fun stop() { val r = relay; relay = null; r?.end(); close(); at = null }

    private fun close() { http?.stop(0); http = null; mac?.close(); mac = null; picking = false }

    private fun heard(r: ScreenRelay, tv: Tv, a: ScreenRelay.At, why: String) {
        if (r !== relay) return
        if (a == ScreenRelay.At.OVER) { relay = null; close(); at = null; note = why; if (why == "pair.not_paired") keep(tv, gone = true) } else at = a
    }

    private val HEADERS = mapOf("Content-Type" to "text/html; charset=utf-8", "Cache-Control" to "no-store", "X-Frame-Options" to "DENY", "Referrer-Policy" to "no-referrer",
        "Content-Security-Policy" to "default-src 'none'; script-src 'unsafe-inline' blob:; worker-src blob:; style-src 'unsafe-inline'; connect-src ws://127.0.0.1:PORT; media-src blob:; frame-ancestors 'none'; base-uri 'none'; form-action 'none'")

    internal fun page(tv: String, lang: String, at: String, port: Int): ByteArray {
        val words = JSONObject().put("title", I18n.get(lang, "cast.page_title", tv)).put("sub", I18n.get(lang, "cast.page_sub")).put("go", I18n.get(lang, "cast.page_go")).put("stop", I18n.get(lang, "mirror.stop"))
        for (k in WORDS) words.put(k, say(k, lang))
        val c = JSONObject().put("at", at).put("lang", lang).put("rtl", I18n.isRtl(lang)).put("rate", ScreenRelay.RATE).put("words", words)
        val html = ScreenCast::class.java.getResourceAsStream("/assets/cast.html")!!.use { it.readBytes().toString(Charsets.UTF_8) }
        return html.replace("/*CONFIG*/null", c.toString().replace("<", "\\u003c")).toByteArray() // a TV may be called "</script>"
    }

    private val WORDS = listOf("cast.browser", "cast.pick", "cast.denied", "cast.echo", "cast.over", "mirror.connecting", "mirror.live",
        "mirror.err", "mirror.lan", "mirror.lost", "mirror.busy", "mirror.hidden", "mirror.tv_stopped", "pair.not_paired", "show.err_kids", "photo.old_tv").filter { it in I18n.table("en") }

    /** Chrome or Edge when there is one: they can send the sound too, and keep going behind other windows. */
    private fun browse(url: String): Boolean {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if ("mac" in os) for (n in listOf("Google Chrome", "Microsoft Edge", "Brave Browser")) {
            if (listOf("/Applications", System.getProperty("user.home") + "/Applications").any { File(it, "$n.app").isDirectory }
                && runCatching { ProcessBuilder("/usr/bin/open", "-a", n, url).start().waitFor() == 0 }.getOrDefault(false)) return true
        }
        return WebPlayer.browse(url)
    }
}
