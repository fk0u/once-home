package tech.kousozo.tahoetv.core

import java.io.IOException
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject

/** A computer's screen on the TV. A page in this computer's own browser takes the picture (the browser asks which screen, window
 *  or tab) and hands it to this socket, which only this computer can reach; from here on it is the same as a phone's: [Mirror].
 *
 *  The page sends text {t: "hi", w, h}, {t: "size", w, h}, {t: "stop"} and binary messages: one of [Mirror.KEY], [Mirror.PICTURE]
 *  or [Mirror.SOUND], then the H.264 (with start codes) or the sound. It is told {t: "go", fps, bitrate}, {t: "key"},
 *  {t: "rate", bitrate}, {t: "delay", ms} and {t: "end", why}. [on] hears of every change; on any thread. */
class ScreenRelay(private val link: Mirror.Link, private val origin: String, private val on: (At, String) -> Unit) {
    enum class At { WAITING, CONNECTING, LIVE, OVER }

    /** The page has to know this: other programs and web pages on this computer do not. */
    val key: String = Mirror.hex(ByteArray(16).also { java.security.SecureRandom().nextBytes(it) })
    private val queue = Mirror.Queue()
    private val pace = Mirror.Pace()
    private val feed = Feed(::put)
    private val clock = Executors.newSingleThreadScheduledExecutor { Thread(it, "once-cast-clock").apply { isDaemon = true } }
    @Volatile private var page: WebSocket? = null
    @Volatile private var at = At.WAITING
    @Volatile private var heard = 0L
    @Volatile private var way = Long.MAX_VALUE
    private var begun = false
    private var asked = 0L

    private val server = object : WebSocketServer(InetSocketAddress("127.0.0.1", 0), 1) {
        private val ready = java.util.concurrent.CountDownLatch(1)
        override fun onStart() = ready.countDown()
        fun await() { if (!ready.await(5, TimeUnit.SECONDS)) throw IOException("no port") }
        override fun onOpen(c: WebSocket, h: ClientHandshake) {
            if (h.resourceDescriptor != "/$key" || h.getFieldValue("Origin") != origin || page != null) { c.close(1008); return }
            page = c
        }
        override fun onMessage(c: WebSocket, m: String) { if (c === page) text(m) }
        override fun onMessage(c: WebSocket, m: ByteBuffer) {
            if (c !== page || at == At.OVER || m.remaining() < 2) return
            val b = ByteArray(m.remaining()).also { m.get(it) }
            if (!feed.page(b)) whole()
        }
        override fun onClose(c: WebSocket, code: Int, reason: String?, remote: Boolean) { if (c === page) end("") }
        override fun onError(c: WebSocket?, e: Exception) { if (c == null) end("mirror.err") }
    }.apply { isDaemon = true; isTcpNoDelay = true; isReuseAddr = true }

    /** Opens the socket for the page. */
    fun start(): Int { server.start(); server.await(); return server.port }

    private fun text(m: String) {
        val o = runCatching { JSONObject(m) }.getOrNull() ?: return
        when (o.optString("t")) {
            "hi" -> if (!begun) { begun = true; Thread({ talk(o.optInt("w"), o.optInt("h")) }, "once-cast").apply { isDaemon = true }.start() }
            "size" -> feed.size(o.optInt("w"), o.optInt("h"))
            "stop" -> end("")
        }
    }

    private fun talk(w: Int, h: Int) {
        if (w !in 16..16384 || h !in 16..16384) { end("mirror.err"); return }
        tell(At.CONNECTING)
        try { link.ask(w, h); heard = now(); link.connect(::tv) }
        catch (e: IOException) { end((e as? TvShow.Refused)?.code ?: "mirror.lan"); return }
        clock.scheduleWithFixedDelay(::beat, 0, 500, TimeUnit.MILLISECONDS)
        while (true) {
            val i = queue.take(::now) ?: break
            link.send(i.type, i.time, i.data)
            if (i.type == Mirror.BYE) break
        }
        link.close()
    }

    private fun beat() {
        if (at == At.OVER) return
        val t = now()
        if (t - heard > QUIET_MS) { end("mirror.lost"); return }
        put(Mirror.PING, ByteArray(0))
        if (at == At.LIVE && pace.tick(queue.waited(t), t)) say(JSONObject().put("t", "rate").put("bitrate", pace.bitrate))
    }

    /** From the TV. */
    private fun tv(m: Mirror.Message?) {
        val t = micros(); heard = now()
        when (m?.type) {
            null -> end("mirror.lost")
            Mirror.READY -> { say(JSONObject().put("t", "go").put("fps", link.fps).put("bitrate", pace.bitrate)); tell(At.LIVE) }
            Mirror.WANT_KEY -> { queue.restart(); asked = 0; whole() }
            Mirror.PONG -> { way = minOf(way, t - m.time); queue.answered(m.time) }
            Mirror.SHOWN -> if (way != Long.MAX_VALUE) say(JSONObject().put("t", "delay").put("ms", ((t - m.time - way / 2) / 1000).coerceIn(0, 60_000)))
            Mirror.BYE -> end(("mirror." + m.text().ifEmpty { "tv_stopped" }).takeIf { it in I18n.table("en") } ?: "mirror.lost")
        }
    }

    /** Asks the page for a whole picture, not more often than one can come. */
    private fun whole() { val t = now(); if (t - asked > 400) { asked = t; say(JSONObject().put("t", "key")) } }

    private fun put(type: Char, data: ByteArray) = queue.put(type, micros(), data, now())
    private fun say(o: JSONObject) { runCatching { page?.send(o.toString()) } }
    private fun now() = System.nanoTime() / 1_000_000
    private fun micros() = System.nanoTime() / 1000

    @Synchronized private fun tell(a: At, why: String = "") { if (at == At.OVER || at == a) return; at = a; on(a, why) }

    /** Over. [why]: an [I18n] key when it was not this side's own choice. */
    fun end(why: String = "") {
        synchronized(this) { if (at == At.OVER) return; tell(At.OVER, why) }
        say(JSONObject().put("t", "end").put("why", why))
        queue.restart(); put(Mirror.BYE, ByteArray(0))
        Thread { Thread.sleep(1200); queue.close(); link.close(); clock.shutdownNow(); runCatching { server.stop(500) } }.apply { isDaemon = true }.start()
    }

    /** Makes what the TV takes out of what a browser's encoder gives: the settings go ahead of the pictures, once per size. */
    internal class Feed(private val put: (Char, ByteArray) -> Boolean) {
        private var w = 0; private var h = 0
        private var told = ""

        @Synchronized fun size(w: Int, h: Int) { if (w in 16..4096 && h in 16..4096) { this.w = w; this.h = h; told = "" } }

        /** False: a whole picture is needed now. */
        @Synchronized fun page(m: ByteArray): Boolean {
            val type = m[0].toInt().toChar(); val data = m.copyOfRange(1, m.size)
            if (type == Mirror.SOUND) { if (told.isNotEmpty() && data.size % 4 == 0) put(type, data); return true }
            if (type == Mirror.PICTURE) return told.isNotEmpty() && put(type, data)
            if (type != Mirror.KEY || w == 0) return true
            val units = H264.units(data); val rules = units.filter { H264.type(it) == 7 || H264.type(it) == 8 }
            if (rules.size >= 2) {
                val config = "$w $h " + Mirror.hex(rules.fold(ByteArray(0)) { a, b -> a + b })
                if (config != told) { told = config; put(Mirror.SHAPE, JSONObject().put("w", w).put("h", h).put("config", config.substringAfterLast(' ')).put("rate", RATE).toString().toByteArray()) }
            }
            if (told.isEmpty()) return true // an encoder that keeps its settings to itself: nothing the TV could draw
            return put(type, units.filter { H264.type(it) !in 7..9 }.fold(java.io.ByteArrayOutputStream(data.size)) { o, u -> o.write(u); o }.toByteArray())
        }
    }

    companion object {
        /** Samples a second of the sound the page sends: 16 bit, left and right. */
        const val RATE = 48_000
        private const val QUIET_MS = 8000L
    }
}
