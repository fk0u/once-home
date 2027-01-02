package tech.kousozo.tahoetv.core

/** Notices a channel whose sound goes on while its picture stands still or never came. First the player is set up again,
 *  then the channel's next source is tried. Pure: the phone feeds it the number of pictures drawn so far. */
class PictureWatch {
    enum class Step { None, Refresh, NextSource }

    private var frames = -1
    private var since = 0L
    private var last = 0L
    private var refreshedAt = 0L

    /** Another source starts. */
    fun begin() { frames = -1; since = 0L; refreshedAt = 0L }

    /** Every two seconds while it plays. [watching]: the picture is on screen, the sound plays and the stream has video. */
    fun tick(now: Long, watching: Boolean, drawn: Int, hasNext: Boolean): Step {
        val paused = now - last > GAP_MS; last = now // nobody asked for a while: it was paused or loading, which is no dark picture
        if (!watching || paused || drawn != frames) {
            frames = if (watching) drawn else -1; since = now
            return Step.None
        }
        if (now - since < DARK_MS) return Step.None
        since = now
        if (refreshedAt == 0L || now - refreshedAt > CALM_MS) { refreshedAt = now; return Step.Refresh }
        return if (hasNext) Step.NextSource else Step.None // setting it up again and again would only add gaps in the sound
    }

    companion object {
        const val DARK_MS = 8_000L
        const val GAP_MS = 5_000L
        const val CALM_MS = 300_000L
    }
}
