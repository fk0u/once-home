package tech.kousozo.tahoetv.core

/**
 * Tells when a console or player was switched on, from what the TV says about its HDMI ports (#323).
 *
 * Only a port that was seen without a signal and then gets one counts. Every port reports in when the TV wakes, when
 * Home starts and when the TV lists its ports (after a cold start that is later than Home), and a set-top box that is
 * always on would take the screen each time: nothing counts for [SETTLE_MS] then.
 * Times are the caller's clock, in milliseconds.
 */
class HdmiPorts(now: Long) {
    private val states = HashMap<String, Int>()
    private var quietUntil = now + SETTLE_MS

    fun woke(now: Long) { quietUntil = now + SETTLE_MS }

    /** The TV lists [id]: at the start, or later when its input service comes up. */
    fun listed(id: String, state: Int, now: Long) { if (states.put(id, state) == null) woke(now) }

    fun gone(id: String) { states.remove(id) }

    fun connected(id: String): Boolean = states[id] == CONNECTED

    /** True when this change means the device on [id] was just switched on. A port never listed doesn't count. */
    fun changed(id: String, state: Int, now: Long): Boolean {
        val before = states[id] ?: return false
        states[id] = state
        return before != CONNECTED && state == CONNECTED && now >= quietUntil
    }

    companion object {
        const val SETTLE_MS = 20_000L
        /** TvInputManager's INPUT_STATE_CONNECTED; standby is 1, disconnected 2. */
        const val CONNECTED = 0

        /** What a device calls itself over HDMI (or what the viewer named its port) says what it is: "console", "player", "box", "computer", "sound", else "". */
        @JvmStatic fun kind(name: String): String {
            val s = name.lowercase()
            return KINDS.firstOrNull { (_, words) -> words.containsMatchIn(s) }?.first.orEmpty()
        }

        private val KINDS = listOf(
            "console" to Regex("play ?station|\\bps ?[1-5]\\b|xbox|nintendo|switch|\\bwii|steam ?deck|konsol|console"),
            "sound" to Regex("sound ?bar|receiver|\\bavr\\b|sonos|bose|home ?theat"),
            "computer" to Regex("\\bpc\\b|laptop|computer|komputer|macbook|\\bmac\\b|notebook"),
            "player" to Regex("blu-?ray|\\bbd\\b|\\bdvd\\b|player|\\bvcr\\b"),
            "box" to Regex("chromecast|apple ?tv|fire ?tv|roku|mi ?box|shield|set-?top|\\bstb\\b|decoder|dekoder|indihome|first ?media|android ?tv|google ?tv|\\bbox\\b|stick"),
        )
    }
}
