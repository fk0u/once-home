package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertEquals
import tech.kousozo.tahoetv.core.PictureWatch.Step

class PictureWatchTest {
    /** What it does over [seconds], looking every 2 s. */
    private fun run(w: PictureWatch, from: Int, seconds: Int, watching: Boolean = true, hasNext: Boolean = true, drawn: (Int) -> Int) =
        (from..from + seconds step 2).map { w.tick(1_000_000L + it * 1000L, watching, drawn(it), hasNext) }.filter { it != Step.None }

    @Test fun aMovingPictureIsLeftAlone() = assertEquals(emptyList(), run(PictureWatch(), 0, 600) { it * 25 })

    @Test fun darkAfterAMomentIsSetUpAgainThenMovesOn() =
        assertEquals(listOf(Step.Refresh, Step.NextSource), run(PictureWatch(), 0, 22) { minOf(it, 4) * 25 })

    @Test fun aPictureThatNeverCame() = assertEquals(Step.Refresh, run(PictureWatch(), 0, 10) { 0 }.single())

    @Test fun withoutAnotherSourceItTriesOnce() = assertEquals(listOf(Step.Refresh), run(PictureWatch(), 0, 120, hasNext = false) { 0 })

    @Test fun nobodyIsLooking() {
        val w = PictureWatch()
        assertEquals(emptyList(), run(w, 0, 60, watching = false) { 0 })
        assertEquals(emptyList(), run(w, 62, 6) { 0 }) // back on the page: it gets its time first
    }

    @Test fun aPauseIsNoDarkPicture() {
        val w = PictureWatch(); run(w, 0, 10) { it * 25 }
        assertEquals(emptyList(), run(w, 70, 6) { 250 })
    }

    @Test fun anotherSourceStartsAfresh() {
        val w = PictureWatch(); run(w, 0, 10) { 0 }; w.begin()
        assertEquals(listOf(Step.Refresh), run(w, 12, 10) { 0 })
    }
}
