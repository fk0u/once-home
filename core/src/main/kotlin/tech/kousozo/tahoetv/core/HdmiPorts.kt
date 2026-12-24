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
    }
}
