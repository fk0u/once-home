package tech.kousozo.tahoetv.core

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.*

class TvPointerTest {
    private fun run(busy: () -> Boolean = { false }, block: (TvPointer) -> Unit): List<Protocol.Message> {
        val out = CopyOnWriteArrayList<Protocol.Message>()
        val p = TvPointer(busy) { out += it }
        block(p); Thread.sleep(150); p.close(); Thread.sleep(60)
        p.move(5f, 5f); p.click() // too late: the page is closed
        Thread.sleep(60)
        return out
    }
    private fun List<Protocol.Message>.moves() = filterIsInstance<Protocol.Pointer>().filter { it.act.isEmpty() }
    private fun List<Protocol.Message>.acts() = mapNotNull { if (it is Protocol.Pointer) it.act.ifEmpty { null } else (it as Protocol.Key).key }

    @Test fun `movements that pile up are joined and none is lost`() {
        val got = run { p -> repeat(500) { p.move(1f, -0.5f) }; p.move(0f, 0f, 2f) }
        assertEquals(500f, got.moves().sumOf { it.x.toDouble() }.toFloat()); assertEquals(-250f, got.moves().sumOf { it.y.toDouble() }.toFloat())
        assertEquals(2f, got.moves().sumOf { it.wheel.toDouble() }.toFloat())
        assertTrue(got.moves().size < 20, "${got.moves().size}"); assertEquals(listOf("bye"), got.acts())
    }

    @Test fun `a slow network gets one long step instead of many late ones`() {
        var slow = true
        val got = run({ slow }) { p -> repeat(10) { p.move(3f, 0f); Thread.sleep(16) }; slow = false }
        assertEquals(1, got.moves().size); assertEquals(30f, got.moves()[0].x)
    }

    @Test fun `a tap comes after the movement before it`() {
        val got = run { it.move(40f, 0f); it.click(); it.move(7f, 0f); it.button(0, true); it.move(9f, 0f); it.button(0, false); it.click(3); it.move(0f, 0f, 1f); it.pan(-3f); it.lift() }
        assertEquals(listOf("tap", "down", "up", "back", "lift", "bye"), got.acts())
        assertEquals(listOf(40f, 7f, 9f), got.moves().map { it.x }.filter { it != 0f })
        assertEquals(-3f, got.moves().sumOf { it.pan.toDouble() }.toFloat()); assertEquals("lift", (got.last { it is Protocol.Pointer && it.act != "bye" } as Protocol.Pointer).act)
        assertEquals("tap", (got[got.indexOfFirst { it is Protocol.Pointer && it.x == 40f } + 1] as Protocol.Pointer).act)
    }

    @Test fun `the message survives the way to the TV, from the app and from a browser`() {
        val m = Protocol.Pointer(-12.346f, 0.5f, 0f, "tap")
        val sent = Protocol.encode(m).toString(); assertFalse("\"w\"" in sent)
        assertEquals(Protocol.Pointer(-12.35f, 0.5f, 0f, "tap"), Protocol.decode(sent)!!.message)
        assertEquals(Protocol.Pointer(1.5f, 0f, -2f, pan = 4f), Protocol.decode("""{"t":"pointer","x":1.5,"w":-2,"h":4}""")!!.message)
        assertEquals(Protocol.Pointer(4000f, 0f, 0f, "down"), Protocol.decode("""{"t":"pointer","x":9e99,"y":"abc","a":"down"}""")!!.message)
    }

    @Test fun `the TV says whether its cursor works`() {
        var code = 200; var body = ""
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/pad") { x -> val b = body.toByteArray(); x.sendResponseHeaders(code, b.size.toLong()); x.responseBody.use { it.write(b) } }; start()
        }
        try {
            fun ask(c: Int, b: String): Pair<String?, Boolean?> { code = c; body = b; return TvLink.padState("127.0.0.1:${s.address.port}", "t").let { it.why to it.touch } }
            assertEquals(null to true, ask(200, """{"ok":true,"touch":true}""")); assertEquals(null to false, ask(200, """{"ok":true,"touch":false}"""))
            assertEquals(null to null, ask(200, """{"ok":true}""")); assertEquals("show.err_kids" to null, ask(403, """{"code":"kids"}""")); assertEquals("pad.old" to null, ask(404, "{}"))
        } finally { s.stop(0) }
    }
}
