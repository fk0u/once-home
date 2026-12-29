package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HdmiPortsTest {
    private val later = HdmiPorts.SETTLE_MS + 1

    @Test fun `a console that is switched on counts, from off and from standby`() {
        val p = HdmiPorts(0); p.listed("hw1", 2, 0); p.listed("hw2", 1, 0)
        assertTrue(p.changed("hw1", 0, later)); assertTrue(p.connected("hw1"))
        assertFalse(p.changed("hw1", 0, later + 1)) // said again
        assertTrue(p.changed("hw2", 0, later))
        assertFalse(p.changed("hw1", 2, later + 2)); assertFalse(p.connected("hw1"))
        assertTrue(p.changed("hw1", 0, later + 3))
    }

    @Test fun `a set-top box that is always on does not take the screen when the TV wakes`() {
        val p = HdmiPorts(0); p.listed("hw1", 0, 0)
        val on = 900_000L
        p.changed("hw1", 2, on - 1); p.woke(on)
        assertFalse(p.changed("hw1", 0, on + 3_000))
        assertTrue(p.connected("hw1"))
    }

    @Test fun `ports the TV lists after Home started are watched too`() { // after a cold start the TV's input service comes later
        val p = HdmiPorts(0)
        assertFalse(p.changed("hw1", 0, 5_000)) // not listed yet
        p.listed("hw1", 2, 30_000)
        assertFalse(p.changed("hw1", 0, 31_000)) // the ports report in
        p.changed("hw1", 2, 60_000)
        assertTrue(p.changed("hw1", 0, 61_000))
    }

    @Test fun `a console on another port does not wait because its name was listed again`() {
        val p = HdmiPorts(0); p.listed("hw1", 2, 0)
        p.listed("hw1", 2, later) // the same port again: no new quiet time
        assertTrue(p.changed("hw1", 0, later + 1))
        p.gone("hw1")
        assertFalse(p.changed("hw1", 0, later + 2))
    }

    @Test fun `what a port is called says what is on it`() {
        mapOf("PlayStation 5" to "console", "PS4" to "console", "Xbox" to "console", "Nintendo Switch" to "console", "Apple TV" to "box", "Chromecast" to "box", "Dekoder" to "box",
            "MacBook Pro" to "computer", "Soundbar" to "sound", "Blu-ray" to "player", "HDMI 1" to "", "AV" to "", "" to "").forEach { (name, kind) -> kotlin.test.assertEquals(kind, HdmiPorts.kind(name), name) }
    }
}
