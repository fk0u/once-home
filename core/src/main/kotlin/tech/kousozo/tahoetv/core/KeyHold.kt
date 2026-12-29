package tech.kousozo.tahoetv.core

/** Timing of a held remote key: how long until it repeats, how fast, and when a silent phone counts as let go. */
object KeyHold {
    const val HEARTBEAT_MS = 150L
    /** No word from the phone for this long: the finger is gone or the Wi-Fi is. */
    const val LOST_MS = 500L
    const val FIRST_REPEAT_MS = 420L

    /** Gap before the next repeat; the longer the hold, the quicker it moves. */
    @JvmStatic fun gap(heldMs: Long): Long = when { heldMs < 1200 -> 130L; heldMs < 2500 -> 95L; else -> 65L }

    @JvmStatic fun repeats(key: String): Boolean = key in setOf("up", "down", "left", "right", "ok")
}
