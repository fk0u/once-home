package tech.kousozo.tahoetv.core

import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.*

class TvPadTest {
    private fun run(block: (TvPad) -> Unit): List<JSONObject> {
        val out = CopyOnWriteArrayList<String>()
        val p = TvPad({ out += it }, {}, {})
        block(p); Thread.sleep(400); p.close()
        return out.flatMap { it.lines() }.map { JSONObject(it) }
    }
    private fun JSONObject.data() = getJSONArray("report").let { a -> List(a.length()) { a.getInt(it) } }
    private fun s(v: Int) = v.toByte().toInt()

    @Test fun `a click after a long move lands where the move ends`() {
        val got = run { it.move(300.4f, -200f); it.move(0.7f, 0f); it.click() }
        assertEquals(listOf("register", "delay"), got.take(2).map { it.getString("command") })
        val r = got.drop(2).map { it.data() }
        val down = r.indexOfFirst { it[0] == 1 }
        assertEquals(301, r.take(down).sumOf { s(it[1]) }); assertEquals(-200, r.take(down).sumOf { s(it[2]) })
        assertEquals(listOf(1, 0), r.drop(down).map { it[0] })
        assertTrue(r.all { v -> v.size == 4 && v.all { it in 0..255 } })
    }

    @Test fun `movements that pile up become one, and buttons are never lost`() {
        val got = run { p -> repeat(500) { p.move(1f, 0f) }; p.button(0, true); repeat(100) { p.move(0f, 1f) }; p.button(0, false) }.drop(2).map { it.data() }
        assertEquals(500, got.filter { it[0] == 0 }.sumOf { s(it[1]) }); assertEquals(100, got.filter { it[0] == 1 }.sumOf { s(it[2]) })
        assertEquals(0, got.last()[0]); assertTrue(got.size < 60, "${got.size}")
    }

    @Test fun `the gamepad sends buttons, hat and sticks`() {
        val got = run { it.pad(TvPad.Key.A.mask or TvPad.Key.START.mask, 2, -1f, 1f, 0f, 0.5f); it.pad(0, 8, 0f, 0f, 0f, 0f) }
        assertEquals(TvPad.GAMEPAD, got.first().getInt("id"))
        assertEquals(listOf("report", "delay", "report", "delay"), got.drop(2).map { it.getString("command") }, "the TV holds each direction, however the network bunches them")
        val r = got.drop(2).filter { it.has("report") }.map { it.data() }
        assertEquals(listOf(1, 8, 2, 129, 127, 0, 63), r.first()); assertEquals(listOf(0, 0, 8, 0, 0, 0, 0), r.last())
    }

    @Test fun `getting ready makes the device and presses nothing`() {
        for (pad in listOf(false, true)) {
            val got = run { it.ready(pad) }
            assertEquals(listOf("register", "delay", "report"), got.map { it.getString("command") })
            assertEquals(if (pad) listOf(0, 0, 8, 0, 0, 0, 0) else listOf(0, 0, 0, 0), got.last().data())
        }
    }

    @Test fun `a lost connection is reported once`() {
        var lost = 0
        val p = TvPad({ throw java.io.IOException("gone") }, {}, { lost++ })
        p.click(); Thread.sleep(200); p.close(); assertEquals(1, lost)
    }
}
