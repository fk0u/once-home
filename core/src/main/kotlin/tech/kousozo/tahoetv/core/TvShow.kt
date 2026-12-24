package tech.kousozo.tahoetv.core

import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

/** "Show on TV": asks a paired TV on this Wi-Fi to play what a [ShareServer] on this phone offers, and steers it.
 *  Every call blocks. */
class TvShow(private val host: String, private val token: String) {
    /** What the TV is showing. [error]: "format" (the TV can't play it) or "reach" (it can't read from this phone). */
    data class State(val key: String, val active: Boolean, val index: Int, val playing: Boolean, val loading: Boolean, val posMs: Long, val durMs: Long, val error: String)

    /** Why the TV would not start: [code] is an [I18n] key. */
    class Refused(val code: String) : IOException(code)

    /** [videos]: for each file, whether it is a video. */
    fun start(share: ShareServer, videos: List<Boolean>, index: Int = 0) {
        val o = JSONObject().put("port", share.port).put("key", share.key).put("index", index).put("videos", JSONArray(videos))
        call("POST", "/show", o)
    }

    fun state(): State = parse(call("GET", "/show", null))

    /** [action]: toggle | next | prev | seek (to [posMs]) | stop. */
    fun control(action: String, posMs: Long = 0) { call("POST", "/show/control", JSONObject().put("a", action).put("pos", posMs)) }

    private fun call(method: String, path: String, body: JSONObject?) = call(host, token, method, path, body) {
        when (it) { 401 -> "pair.not_paired"; 403 -> "show.err_kids"; 404 -> "photo.old_tv"; else -> "photo.err_failed" }
    }

    companion object {
        const val MAX = 100

        /** One question to the TV; [why] turns an answer other than 200 into the [I18n] key to refuse with. */
        internal fun call(host: String, token: String, method: String, path: String, body: JSONObject?, why: (Int) -> String): JSONObject {
            val c = java.net.URL(TvLink.httpBase(host) + path).openConnection() as java.net.HttpURLConnection
            try {
                c.requestMethod = method; c.connectTimeout = 4000; c.readTimeout = 6000
                c.setRequestProperty("Authorization", "Bearer $token")
                val code = try {
                    if (body != null) { val b = body.toString().toByteArray(); c.doOutput = true; c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
                    c.responseCode
                } catch (e: IOException) { throw Refused("photo.lan") }
                if (code != 200) throw Refused(why(code))
                return runCatching { JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }) }.getOrElse { throw Refused("photo.lan") }
            } finally { c.disconnect() }
        }

        internal fun parse(o: JSONObject) = State(o.optString("key"), o.optBoolean("active"), o.optInt("index"), o.optBoolean("playing"),
            o.optBoolean("loading"), o.optLong("pos"), o.optLong("dur"), o.optString("error"))

        /** The address the TV reads from: always the phone that asked ([ip], taken from the connection), so a request can't
         *  point the TV anywhere else. Null when [port] or [key] is not one of ours. */
        @JvmStatic fun base(ip: String, port: Int, key: String): String? =
            if (port !in 1024..65535 || !key.matches(Regex("[0-9a-f]{32}")) || !PairRequests.isLocal(ip)) null
            else "http://${if (':' in ip) "[$ip]" else ip}:$port/$key/"
    }
}
