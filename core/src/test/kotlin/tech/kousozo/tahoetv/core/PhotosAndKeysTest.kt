package tech.kousozo.tahoetv.core

import java.net.InetSocketAddress
import kotlin.test.*
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject

class PhotosAndKeysTest {
    @Test fun ticketRunsOutByTimeByUseAndWhenTheQrCloses() {
        var now = 0L
        val t = PhotoTicket { now }
        assertFalse(t.valid("")); assertFalse(t.valid(null))
        val a = t.issue()
        assertFalse(t.use("x" + a.drop(1)))
        repeat(PhotoTicket.MAX_USES) { assertTrue(t.use(a)) }
        assertFalse(t.use(a))
        t.giveBack(a); assertTrue(t.use(a)) // a failed upload costs nothing
        val b = t.issue()
        assertFalse(t.valid(a), "a new QR ends the old one")
        now += PhotoTicket.TTL_MS
        assertFalse(t.valid(b))
        val c = t.issue(); t.revoke()
        assertFalse(t.valid(c)); t.giveBack(c); assertFalse(t.valid(c)); assertFalse(t.valid(""))
    }

    @Test fun picturesAreJudgedByContentAndBounded() {
        assertEquals("jpg", PictureRules.sniff(byteArrayOf(-1, -40, -1, 0)))
        assertEquals("webp", PictureRules.sniff("RIFF0000WEBP".toByteArray()))
        assertNull(PictureRules.sniff("<svg onload=x>".toByteArray())); assertNull(PictureRules.sniff(ByteArray(0)))
        assertFalse(PictureRules.acceptable(0, 10)); assertFalse(PictureRules.acceptable(100_000, 100_000))
        assertEquals(1, PictureRules.sample(1920, 1080, 1920, 1080))
        assertEquals(2, PictureRules.sample(3840, 2160, 1920, 1080))
        assertEquals(1, PictureRules.sample(1920, 1080, 1280, 720), "a 720p screen gets the wallpaper unshrunk")
        for ((w, h) in listOf(1080 to 30_000, 30_000 to 400, 6000 to 4000, 1200 to 1600)) {
            val s = PictureRules.sample(w, h, 1920, 1080)
            assertTrue((w / s).toLong() * (h / s) * 4 <= 9L * 1920 * 1080, "$w x $h")
        }
    }

    @Test fun oldKeyPressesAreNotReplayed() {
        val link = TvLink("127.0.0.1", "tok")
        link.key("up"); link.volume(1); link.launch("a.b")
        assertEquals(3, link.freshCount())
        Thread.sleep(1700)
        assertEquals(1, link.freshCount(), "only the launch still makes sense")
        link.close()
    }

    @Test fun heldKeyReachesANewTvAsDownHoldUpAndAnOldOneAsPresses() {
        for (smart in listOf(true, false)) {
            val got = java.util.concurrent.CopyOnWriteArrayList<String>()
            val ready = java.util.concurrent.CountDownLatch(1)
            val tv = object : WebSocketServer(InetSocketAddress("127.0.0.1", 0)) {
                override fun onOpen(s: WebSocket, h: ClientHandshake) {
                    s.send(Protocol.encode(Protocol.Welcome(caps = if (smart) listOf("input2", "picture") else listOf("hls")), id = "s-1").toString())
                }
                override fun onMessage(s: WebSocket, m: String) {
                    when (val k = Protocol.decode(m)?.message) {
                        is Protocol.KeyAction -> got += "${k.key}:${k.action}"
                        is Protocol.Key -> got += k.key
                        else -> {}
                    }
                }
                override fun onClose(s: WebSocket, c: Int, r: String, b: Boolean) {}
                override fun onError(s: WebSocket?, e: Exception) {}
                override fun onStart() { ready.countDown() }
            }
            tv.start(); ready.await()
            val link = TvLink("127.0.0.1:${tv.port}", "tok").also { it.open() }
            try {
            val until = System.currentTimeMillis() + 5000
            while ((!link.connected || (smart && !link.takesPictures)) && System.currentTimeMillis() < until) Thread.sleep(20)
            Thread.sleep(100)
            link.keyDown("down"); Thread.sleep(700); link.keyUp("ok"); assertTrue(link.holding, "another finger lifting ends nothing"); link.keyUp("down"); assertFalse(link.holding)
            val end = System.currentTimeMillis() + 3000
            while (smart && got.lastOrNull() != "down:up" && System.currentTimeMillis() < end) Thread.sleep(20)
            if (!smart) Thread.sleep(300)
            val n = got.size
            Thread.sleep(300)
            assertEquals(n, got.size, "nothing after the finger lifts")
            if (smart) { assertEquals("down:down", got.first()); assertEquals("down:up", got.last()); assertTrue(got.count { it == "down:hold" } >= 2) }
            else { assertTrue(got.size >= 2 && got.all { it == "down" }, got.toString()) }
            } finally { link.close(); tv.stop(500) }
        }
    }

    @Test fun heldKeySpeedsUp() { assertTrue(KeyHold.gap(0) > KeyHold.gap(2000) && KeyHold.gap(2000) > KeyHold.gap(5000)); assertFalse(KeyHold.repeats("back")) }

    @Test fun keyActionSurvivesTheWire() {
        val m = Protocol.decode(Protocol.encode(Protocol.KeyAction("ok", "hold"), id = "", withLegacy = false).toString())!!
        assertEquals(Protocol.KeyAction("ok", "hold"), m.message); assertEquals("", m.envelope.id)
        assertEquals(Protocol.KeyAction("up", "down"), Protocol.decode("""{"t":"key2","k":"up","a":"down"}""")!!.message) // the TV's web remote
        assertNotNull(JSONObject(Protocol.encode(Protocol.KeyAction("ok", "up"), id = "").toString()))
    }
}
