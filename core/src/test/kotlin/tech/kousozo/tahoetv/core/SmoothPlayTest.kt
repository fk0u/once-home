package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SmoothPlayTest {
    private val url = "https://cdn.example.com/live/index.m3u8"
    private val t0 = 1_800_000_000_000L
    private fun fresh(saved: String? = null) = SmoothPlay(saved).also { it.begin(url, t0, true) }

    @Test fun oneStallChangesNothing() {
        val s = fresh()
        assertEquals(SmoothPlay.Step.None, s.stalled(t0 + 10_000, 4_000_000, 2_000_000, true, true))
        assertEquals(0, s.bitrateCap); assertEquals(0L, s.extraMs(20_000))
        s.stalled(t0 + 400_000, 4_000_000, 2_000_000, true, true) // long after the first
        assertEquals(0, s.bitrateCap)
    }

    @Test fun repeatedStallsLowerTheQualityAndAreRemembered() {
        val s = fresh()
        s.stalled(t0 + 10_000, 4_000_000, 2_000_000, true, true)
        assertEquals(SmoothPlay.Step.Lighter, s.stalled(t0 + 40_000, 4_000_000, 2_000_000, true, true))
        assertEquals(1_400_000, s.bitrateCap) // under what the line carries, not just under what was playing
        val next = SmoothPlay(s.save()).also { it.begin(url, t0 + 60_000, true) }
        assertEquals(10_000L, next.extraMs(20_000)); assertEquals(0L, next.extraMs(0))
        next.begin("https://other.example.com/a.m3u8", t0 + 60_000, true); assertEquals(0L, next.extraMs(20_000))
        next.begin(url, t0 + 7 * 3_600_000L, true); assertEquals(0L, next.extraMs(20_000)) // forgotten
    }

    @Test fun theDistanceStaysInsideThePlaylist() {
        val s = fresh()
        for (i in 1..5) s.stalled(t0 + i * 10_000L, 0, 0, false, false)
        s.window(60_000); assertEquals(28_000L, s.extraMs(20_000))
        s.window(120_000); assertEquals(30_000L, s.extraMs(20_000))
        s.window(24_000); assertEquals(0L, s.extraMs(20_000))
    }

    @Test fun oneQualityOnlyTriesTheNextSourceOnce() {
        val s = fresh()
        val steps = (1..4).map { s.stalled(t0 + it * 20_000L, 4_000_000, 1_000_000, false, true) }
        assertEquals(SmoothPlay.Step.NextSource, steps.last()); assertEquals(3, steps.count { it == SmoothPlay.Step.None })
        s.begin("https://b.example.com/x.m3u8", t0 + 90_000, false)
        assertTrue((1..8).all { s.stalled(t0 + 90_000 + it * 20_000L, 4_000_000, 1_000_000, false, true) == SmoothPlay.Step.None })
    }

    @Test fun qualityComesBackWhenItIsCalm() {
        val s = fresh()
        s.stalled(t0, 4_000_000, 2_000_000, true, false); s.stalled(t0 + 20_000, 4_000_000, 2_000_000, true, false)
        assertFalse(s.tick(t0 + 100_000, 15_000, 9_000_000, 4_000_000, false))
        assertFalse(s.tick(t0 + 260_000, 15_000, 1_500_000, 4_000_000, false)) // the line is still slow
        assertTrue(s.tick(t0 + 262_000, 15_000, 9_000_000, 4_000_000, false)); assertEquals(2_100_000, s.bitrateCap)
        var t = t0 + 262_000; while (s.bitrateCap > 0 && t < t0 + 3_600_000) { t += 2_000; s.tick(t, 15_000, 9_000_000, 4_000_000, false) }
        assertEquals(0, s.bitrateCap)
    }

    @Test fun aNearlyEmptyBufferPlaysSlowerForAWhile() {
        val s = fresh()
        s.tick(t0 + 2_000, 3_000, 0, 0, false); assertEquals(0.97f, s.speed)
        s.tick(t0 + 4_000, 7_000, 0, 0, false); assertEquals(0.97f, s.speed)
        s.tick(t0 + 6_000, 10_500, 0, 0, false); assertEquals(1f, s.speed)
        s.tick(t0 + 8_000, 3_000, 0, 0, false); assertEquals(1f, s.speed) // rests before it may slow down again
        s.tick(t0 + 400_000, 3_000, 0, 0, false); assertEquals(0.97f, s.speed)
        s.tick(t0 + 500_000, 3_000, 0, 0, false); assertEquals(1f, s.speed)
        s.tick(t0 + 900_000, 1_000, 0, 0, true); assertEquals(1f, s.speed) // short playlist: never
    }

    @Test fun noJumpAheadRightAfterAStall() {
        val s = fresh()
        assertEquals(20_000L, s.jumpMs(t0, 40_000, 20_000, 45_000)); assertEquals(8_000L, s.jumpMs(t0, 40_000, 20_000, 28_000))
        assertEquals(0L, s.jumpMs(t0, 33_000, 20_000, 14_000)) // the reserve is all there is: a jump would empty it
        s.stalled(t0 + 10_000, 0, 0, false, false)
        assertEquals(0L, s.jumpMs(t0 + 20_000, 60_000, 20_000, 60_000)); assertEquals(95_000L, s.jumpMs(t0 + 20_000, 115_000, 20_000, 5_000)); assertEquals(40_000L, s.jumpMs(t0 + 700_000, 60_000, 20_000, 70_000))
    }

    @Test fun theCapIsWhatThePlayerBelieves() {
        assertEquals(5_000_000L, SmoothPlay.believed(5_000_000, 0)); assertEquals(1_000_000L, SmoothPlay.believed(1_000_000, 1_400_000))
        assertTrue((SmoothPlay.believed(9_000_000, 1_400_000) * 0.7).toLong() in 1_400_000L..1_400_001L) // just enough for that quality
    }

    @Test fun aLowStartReachesForTheBestQuality() {
        val s = fresh()
        s.tick(t0 + 4_000, 12_000, 1_400_000, 1_500_000, false); assertEquals(0, s.reach) // just started
        s.tick(t0 + 10_000, 5_000, 1_400_000, 1_500_000, false); assertEquals(0, s.reach) // nothing in hand yet
        s.tick(t0 + 12_000, 12_000, 1_400_000, 1_500_000, false); assertEquals(1_500_000, s.reach)
        assertTrue((SmoothPlay.believed(1_400_000, 0, s.reach) * 0.7).toLong() >= 1_500_000L)
        assertEquals(9_000_000L, SmoothPlay.believed(9_000_000, 0, s.reach)) // never less than measured
        s.tick(t0 + 14_000, 12_000, 1_000_000, 12_000_000, false); assertEquals(2_500_000, s.reach) // a far heavier one: step by step
    }

    @Test fun reachingTooFarStopsAndRestsLongerEachTime() {
        val s = fresh()
        fun tick(at: Long, buffer: Long) { s.tick(t0 + at, buffer, 1_000_000, 1_500_000, false) }
        tick(10_000, 9_000); assertEquals(1_500_000, s.reach)
        tick(20_000, 3_500); assertEquals(0, s.reach)
        tick(60_000, 9_000); assertEquals(0, s.reach)
        tick(82_000, 9_000); assertEquals(1_500_000, s.reach)
        s.stalled(t0 + 90_000, 1_500_000, 1_000_000, true, true); assertEquals(0, s.reach)
        for (i in 1..5) s.stalled(t0 + 90_000 + i, 0, 0, false, false) // one long stall is one failure
        tick(200_000, 9_000); assertEquals(0, s.reach)
        tick(330_100, 9_000); assertEquals(1_500_000, s.reach)
    }

    @Test fun underACapItDoesNotReach() {
        val s = fresh()
        s.stalled(t0, 4_000_000, 2_000_000, true, false); s.stalled(t0 + 20_000, 4_000_000, 2_000_000, true, false)
        s.tick(t0 + 100_000, 15_000, 1_500_000, 4_000_000, false)
        assertEquals(1_400_000, s.bitrateCap); assertEquals(0, s.reach)
    }

    @Test fun damagedMemoryIsIgnored() { assertEquals("", SmoothPlay("x|a,b|,,,").save()); assertEquals(300_000L, SmoothPlay.startBitrate(90_000)) }
}
