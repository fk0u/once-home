package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FaithTest {
    @Test fun catholicSundayHasMass() {
        val e = Faith.events(Faith.CATHOLIC, sunday = true)
        assertTrue(e.any { it.key == "mass" })
        assertEquals(e.sortedBy { it.minuteOfDay }, e)
    }
    @Test fun islamAndNoneAreEmpty() {
        assertTrue(Faith.events(Faith.ISLAM, true).isEmpty())
        assertTrue(Faith.events(Faith.NONE, false).isEmpty())
    }
    @Test fun unknownFallsBackToIslam() = assertEquals(Faith.ISLAM, Faith.normalize("x"))
}
