package tech.kousozo.tahoetv.core

import kotlin.test.*
import org.json.JSONObject

class ScreenRelayTest {
    private val sps = byteArrayOf(0, 0, 0, 1, 0x67, 0x42, 0x00, 0x1e, 0x55); private val pps = byteArrayOf(0, 0, 0, 1, 0x68, 0x11, 0x22)
    private val aud = byteArrayOf(0, 0, 0, 1, 9, 0x10); private val idr = byteArrayOf(0, 0, 0, 1, 0x65, 5, 6, 7); private val p = byteArrayOf(0, 0, 0, 1, 0x41, 8, 9)
    private fun msg(t: Char, vararg b: ByteArray) = byteArrayOf(t.code.toByte()) + b.fold(ByteArray(0)) { a, x -> a + x }

    @Test fun `the settings go ahead of the first picture and again when the size changes`() {
        val out = ArrayList<Pair<Char, ByteArray>>(); val f = ScreenRelay.Feed { t, d -> out += t to d; true }
        assertTrue(f.page(msg(Mirror.KEY, sps, pps, idr))); assertTrue(out.isEmpty(), "no size yet")
        f.size(1280, 720)
        assertFalse(f.page(msg(Mirror.PICTURE, p)), "a whole picture has to come first")
        assertTrue(f.page(msg(Mirror.SOUND, ByteArray(8)))); assertTrue(out.isEmpty())
        assertTrue(f.page(msg(Mirror.KEY, aud, sps, pps, idr))); assertTrue(f.page(msg(Mirror.PICTURE, p))); assertTrue(f.page(msg(Mirror.SOUND, ByteArray(8)))); f.page(msg(Mirror.SOUND, ByteArray(7)))
        assertEquals("CKPA", out.map { it.first }.joinToString(""))
        val s = JSONObject(String(out[0].second)); assertEquals(1280, s.getInt("w")); assertEquals(720, s.getInt("h")); assertEquals(Mirror.hex(sps + pps), s.getString("config")); assertEquals(48000, s.getInt("rate"))
        assertContentEquals(idr, out[1].second); assertContentEquals(p, out[2].second)
        f.page(msg(Mirror.KEY, sps, pps, idr)); assertEquals("CKPAK", out.map { it.first }.joinToString(""), "the same settings are not told twice")
        f.page(msg(Mirror.KEY, idr)); assertEquals("CKPAKK", out.map { it.first }.joinToString(""))
        f.size(960, 720); assertFalse(f.page(msg(Mirror.PICTURE, p))); f.page(msg(Mirror.KEY, sps, pps, idr)); assertEquals("CKPAKKCK", out.map { it.first }.joinToString(""))
        for (bad in listOf(0 to 720, 1280 to 5000)) { f.size(bad.first, bad.second); f.page(msg(Mirror.KEY, sps, pps, idr)) }
        assertEquals("CKPAKKCKKK", out.map { it.first }.joinToString(""))
    }

    @Test fun `only the page from this computer with the key gets in`() {
        val over = java.util.concurrent.CountDownLatch(1)
        val r = ScreenRelay(Mirror.Link("127.0.0.1", "x", "Mac"), "http://127.0.0.1:1234") { a, _ -> if (a == ScreenRelay.At.OVER) over.countDown() }
        val port = r.start()
        fun open(path: String, origin: String): Boolean {
            val closed = java.util.concurrent.CountDownLatch(1)
            val c = object : org.java_websocket.client.WebSocketClient(java.net.URI("ws://127.0.0.1:$port/$path"), mapOf("Origin" to origin)) {
                override fun onOpen(h: org.java_websocket.handshake.ServerHandshake) {}
                override fun onMessage(m: String) {}
                override fun onClose(code: Int, reason: String?, remote: Boolean) = closed.countDown()
                override fun onError(e: Exception) {}
            }
            c.connectBlocking(3, java.util.concurrent.TimeUnit.SECONDS)
            val stays = !closed.await(400, java.util.concurrent.TimeUnit.MILLISECONDS)
            if (stays) c.close()
            return stays
        }
        assertFalse(open("wrong", "http://127.0.0.1:1234")); assertFalse(open(r.key, "https://example.com"))
        assertEquals(1L, over.count, "a stranger ends nothing")
        assertTrue(open(r.key, "http://127.0.0.1:1234"))
        assertTrue(over.await(3, java.util.concurrent.TimeUnit.SECONDS), "over when the page goes")
        assertTrue(r.key.matches(Regex("[0-9a-f]{32}")))
    }
}
