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
    @Test fun catholicWeekdayHasNoMass() {
        val e = Faith.events(Faith.CATHOLIC, sunday = false)
        assertTrue(e.none { it.key == "mass" })
        assertEquals(3, e.count { it.key == "angelus" })
    }
    @Test fun christianSundayAddsService() {
        assertTrue(Faith.events(Faith.CHRISTIAN, true).any { it.key == "sunday_service" })
        assertTrue(Faith.events(Faith.CHRISTIAN, false).none { it.key == "sunday_service" })
    }
    @Test fun otherFaithsHaveDailyTimes() {
        assertEquals(listOf(5 * 60, 18 * 60), Faith.events(Faith.BUDDHIST, false).map { it.minuteOfDay })
        assertEquals(listOf(6 * 60, 12 * 60, 18 * 60), Faith.events(Faith.HINDU, true).map { it.minuteOfDay })
    }
    @Test fun normalize() {
        assertEquals(Faith.ISLAM, Faith.normalize("x"))
        assertEquals(Faith.ISLAM, Faith.normalize(null))
        assertEquals(Faith.HINDU, Faith.normalize("hindu"))
    }
}
