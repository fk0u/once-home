package tech.kousozo.tahoetv.desktop

import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.*
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject
import tech.kousozo.tahoetv.core.H264

/** The recorder with a drawn picture instead of the screen, so nobody has to choose one. On a Mac only. */
class MacScreenTest {
    @Test fun `the recorder speaks to the relay as the browser page does`() {
        if (!MacScreen.here) return
        val got = LinkedBlockingQueue<Any>(); val ready = CountDownLatch(1); val over = CountDownLatch(1); var origin = ""
        val s = object : WebSocketServer(InetSocketAddress("127.0.0.1", 0), 1) {
            override fun onStart() = ready.countDown()
            override fun onOpen(c: WebSocket, h: ClientHandshake) { origin = h.getFieldValue("Origin") }
            override fun onMessage(c: WebSocket, m: String) { got.put(JSONObject(m)) }
            override fun onMessage(c: WebSocket, m: ByteBuffer) { got.put(ByteArray(m.remaining()).also { m.get(it) }) }
            override fun onClose(c: WebSocket, code: Int, r: String?, remote: Boolean) {}
            override fun onError(c: WebSocket?, e: Exception) {}
        }.apply { isDaemon = true; start() }
        assertTrue(ready.await(5, TimeUnit.SECONDS))
        val m = MacScreen("ws://127.0.0.1:${s.port}/key", "once://screen", "--pattern") { over.countDown() }
        try {
            fun next() = assertNotNull(got.poll(15, TimeUnit.SECONDS), "the recorder went quiet")
            val hi = next() as JSONObject
            assertEquals("hi", hi.getString("t")); assertEquals(1280, hi.getInt("w")); assertEquals("once://screen", origin)
            s.broadcast("""{"t":"go","fps":30,"bitrate":3000000}""")
            assertEquals("size", (next() as JSONObject).getString("t"), "the size goes ahead of the pictures")
            val film = ByteArrayOutputStream(); var pictures = 0; var sound = 0; var keys = 0
            fun more(n: Int) { val end = pictures + n; while (pictures < end) { val b = next() as ByteArray; when (b[0].toInt().toChar()) {
                'K' -> { assertEquals(listOf(7, 8), H264.units(b.copyOfRange(1, b.size)).map { H264.type(it) }.filter { it in 7..8 }); keys++; pictures++; film.write(b, 1, b.size - 1) }
                'P' -> { assertTrue(keys > 0); pictures++; film.write(b, 1, b.size - 1) }
                'A' -> { assertEquals(3841, b.size); sound++ }
                else -> fail("${b[0]}")
            } } }
            more(45); assertEquals(1, keys); assertTrue(sound > 40, "$sound pieces of sound")
            s.broadcast("""{"t":"rate","bitrate":1000000}"""); s.broadcast("""{"t":"key"}"""); more(20); assertEquals(2, keys, "a whole picture when asked")
            System.getenv("ONCE_FILM")?.let { File(it).writeBytes(film.toByteArray()) }
        } finally { m.close() }
        assertTrue(over.await(5, TimeUnit.SECONDS), "it ends with ONCE"); s.stop(500)
    }
}
