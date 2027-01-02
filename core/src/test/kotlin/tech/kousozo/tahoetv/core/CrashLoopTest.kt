package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashLoopTest {
    /** Starts Home [times] times; each time it is hidden by the next screen, which then crashes. True when the plain page came. */
    private fun crashes(times: Int, setupDone: Boolean): Boolean {
        var starts = 0
        repeat(times) {
            val s = CrashLoop.start(starts); starts = s.starts
            if (s.rescue) return true
            starts = CrashLoop.hidden(starts, setupDone)
        }
        return false
    }

    @Test fun aSetupThatKeepsCrashingEndsOnThePlainPage() = assertTrue(crashes(CrashLoop.TIMES + 1, setupDone = false))

    @Test fun openingAppsQuicklyIsNoCrash() = assertFalse(crashes(20, setupDone = true))

    @Test fun afterThePlainPageOneTryIsAllowed() {
        val page = CrashLoop.start(CrashLoop.TIMES)
        assertTrue(page.rescue)
        val again = CrashLoop.start(page.starts)
        assertFalse(again.rescue)
        assertTrue(CrashLoop.start(again.starts).rescue)
        assertEquals(1, CrashLoop.start(0).starts)
    }
}
