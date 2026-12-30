package tech.kousozo.tahoetv.core

/** Keeps a live channel playing on a poor connection, for the TV and phone players. It learns the way a music app does:
 *  what this connection could carry, and which servers stalled on it, is remembered, so the next start is already right.
 *   - a server that stalled is played further behind live next time (more video in hand),
 *   - a stall that lasts, or comes back, lowers the picture quality while it is still going on; a calm stretch raises it again,
 *   - with video in hand and no trouble, it tries a better quality than the measured speed suggests: small pieces of a
 *     light picture make a fast line look slow, so a player that starts low would otherwise stay there,
 *   - a nearly empty buffer plays a little slower for a while, which nobody hears, instead of stopping,
 *   - a stream with one quality only that still stalls gives way to the channel's next source, once.
 *  No player code here: the apps feed it and apply what it says. Main thread only. */
class SmoothPlay(saved: String? = null) {
    enum class Step { None, Lighter, NextSource }

    private class Host(var level: Int, var at: Long, var windowMs: Long)

    private val hosts = LinkedHashMap<String, Host>()
    private val stalls = ArrayDeque<Long>()
    private var host = ""
    private var lastStall = 0L
    private var calmSince = 0L
    private var capAt = 0L
    private var raiseAfter = RAISE_AFTER
    private var slowAt = 0L
    private var moved = false

    /** Highest video bitrate to play, 0 = no limit. The player's own thread reads it too (CappedMeter). */
    @Volatile var bitrateCap = 0; private set
    /** A video bitrate worth trying although the measured speed says no, 0 = none. */
    @Volatile var reach = 0; private set
    private var reachFrom = 0L
    private var reachRest = REACH_REST
    /** Playback speed right now. */
    var speed = 1f; private set

    init {
        saved?.split('|')?.forEach { row ->
            val p = row.split(',')
            if (p.size == 4 && p[0].isNotEmpty()) hosts[p[0]] = Host(p[1].toIntOrNull()?.coerceIn(0, MAX_LEVEL) ?: 0, p[2].toLongOrNull() ?: 0L, p[3].toLongOrNull() ?: 0L)
        }
    }

    /** What to keep across restarts: the last 60 servers. */
    fun save(): String = hosts.entries.toList().takeLast(60).joinToString("|") { (h, v) -> "$h,${v.level},${v.at},${v.windowMs}" }

    /** A source starts. [newChannel] = the viewer changed channel, not a backup or a reconnect of the same one. */
    fun begin(url: String, now: Long, newChannel: Boolean) {
        host = runCatching { java.net.URI(url.trim()).host }.getOrNull()?.lowercase().orEmpty()
        hosts[host]?.let { h -> // a bad evening is forgotten by the next day
            val drop = ((now - h.at) / FORGET_MS).toInt().coerceAtLeast(0)
            if (drop > 0) { h.level = (h.level - drop).coerceAtLeast(0); h.at = now }
        }
        stalls.clear(); speed = 1f; slowAt = 0L; calmSince = now; lastStall = 0L
        reach = 0; reachFrom = now + REACH_AFTER
        if (newChannel) { moved = false; bitrateCap = 0; capAt = 0L; raiseAfter = RAISE_AFTER; reachRest = REACH_REST }
    }

    /** How long the server's playlist is: the player can't stay further behind than that. */
    fun window(ms: Long) {
        if (host.isEmpty() || ms <= 0L) return
        val h = hosts[host]
        if (h != null) h.windowMs = ms else hosts[host] = Host(0, 0L, ms)
    }

    /** Extra distance behind live for the source that starts, on top of the chosen [targetMs] (0 = the stream's own edge). */
    fun extraMs(targetMs: Long): Long {
        val h = hosts[host] ?: return 0L
        if (targetMs <= 0L || h.level == 0) return 0L
        val room = if (h.windowMs > 0L) h.windowMs - 12_000L - targetMs else STEP_MS
        return minOf(h.level * STEP_MS, room).coerceAtLeast(0L)
    }

    /** The picture stopped to load: told once when it does and again every [AGAIN_MS] while it still stands, so a long stall
     *  counts as several. [videoBitrate]/[bandwidth] in bit/s, 0 = unknown; [canGoLower] = the stream has a lighter
     *  quality than the one playing; [hasNext] = the channel has another source. */
    fun stalled(now: Long, videoBitrate: Int, bandwidth: Long, canGoLower: Boolean, hasNext: Boolean): Step {
        stalls.addLast(now); lastStall = now; calmSince = now; dropReach(now, true)
        while (now - stalls.first() > STALL_WINDOW) stalls.removeFirst()
        if (stalls.size < 2) return Step.None
        if (host.isNotEmpty()) hosts.getOrPut(host) { Host(0, now, 0L) }.let { it.level = (it.level + 1).coerceAtMost(MAX_LEVEL); it.at = now }
        val base = listOf(videoBitrate.toLong(), bandwidth).filter { it > 0 }.minOrNull() ?: 0L
        if (canGoLower && base > 0L) {
            val cap = (base * 0.7).toLong().coerceIn(MIN_BITRATE, Int.MAX_VALUE.toLong()).toInt()
            if (bitrateCap == 0 || cap < bitrateCap) {
                if (bitrateCap > 0 || capAt > 0L) raiseAfter = (raiseAfter * 2).coerceAtMost(RAISE_MAX)
                bitrateCap = cap; capAt = now; stalls.clear()
                return Step.Lighter
            }
        }
        if (stalls.size >= 4 && hasNext && !moved) { moved = true; stalls.clear(); return Step.NextSource }
        return Step.None
    }

    /** Every couple of seconds while a live channel plays. [bufferMs] = video in hand; [topBitrate] = the stream's best quality.
     *  [tight] = a server with a very short playlist, where slowing down would fall off its end. True when [bitrateCap] changed. */
    fun tick(now: Long, bufferMs: Long, bandwidth: Long, topBitrate: Int, tight: Boolean): Boolean {
        speed = when {
            tight -> 1f
            speed < 1f -> if (bufferMs >= 10_000L || now - slowAt > SLOW_FOR) 1f else speed
            bufferMs < 4_000L && (slowAt == 0L || now - slowAt > SLOW_FOR + SLOW_REST) -> { slowAt = now; if (lastStall > 0L || (hosts[host]?.level ?: 0) > 0) 0.95f else 0.97f }
            else -> 1f
        }
        if (bitrateCap > 0 || bandwidth <= 0L || topBitrate <= 0) reach = 0
        else if (reach > 0 && bufferMs < REACH_KEEP) dropReach(now, false)
        else if (bufferMs >= REACH_BUFFER && now >= reachFrom) reach = minOf(topBitrate.toLong(), bandwidth * 5 / 2).toInt()
        if (now - calmSince > RELAX_MS) { calmSince = now; hosts[host]?.let { if (it.level > 0) { it.level--; it.at = now } } }
        if (bitrateCap > 0 && now - maxOf(capAt, lastStall) > raiseAfter && bufferMs >= 8_000L && bandwidth > bitrateCap * 1.6) {
            val up = bitrateCap * 1.5
            bitrateCap = if (up >= (if (topBitrate > 0) topBitrate else 20_000_000)) 0 else up.toInt()
            capAt = now
            return true
        }
        return false
    }

    /** The better quality was too much: back to what the meter says, and a longer rest before the next try. */
    private fun dropReach(now: Long, stall: Boolean) {
        if (reach > 0) { reach = 0; reachFrom = now + reachRest; reachRest = (reachRest * 2).coerceAtMost(RAISE_MAX) }
        else if (stall) reachFrom = maxOf(reachFrom, now + reachRest)
    }

    /** How far a player that fell behind may jump forward, 0 = stay. Falling behind is how a slow line gets its reserve, so
     *  the jump goes only through video already loaded and leaves a reserve; none soon after a stall. Far behind is
     *  another matter: then all the way back. */
    fun jumpMs(now: Long, offsetMs: Long, targetMs: Long, bufferMs: Long): Long {
        val behind = offsetMs - targetMs
        if (behind > 90_000L) return behind
        if (lastStall != 0L && now - lastStall < 600_000L) return 0L
        val jump = minOf(behind, bufferMs - targetMs.coerceIn(10_000L, 25_000L))
        return if (jump >= 5_000L) jump else 0L
    }

    companion object {
        private const val MAX_LEVEL = 3
        private const val STEP_MS = 10_000L
        private const val STALL_WINDOW = 180_000L
        private const val FORGET_MS = 6 * 3_600_000L
        private const val RELAX_MS = 1_800_000L
        private const val RAISE_AFTER = 90_000L
        private const val RAISE_MAX = 1_800_000L
        private const val REACH_AFTER = 8_000L
        private const val REACH_REST = 60_000L
        private const val REACH_BUFFER = 7_000L
        private const val REACH_KEEP = 4_000L
        private const val SLOW_FOR = 90_000L
        private const val SLOW_REST = 180_000L
        private const val MIN_BITRATE = 300_000L
        /** The first word about a stall, and the next ones. */
        const val STALL_MS = 1_500L
        const val AGAIN_MS = 4_000L

        /** What the player may believe about the connection: under a quality cap, no more than that quality
         *  needs; while trying a better one, at least what that needs. Said this way
         *  (not as a limit on the tracks), a change keeps the video already loaded. */
        @JvmStatic @JvmOverloads fun believed(estimate: Long, cap: Int, reach: Int = 0): Long =
            if (cap > 0) minOf(estimate, (cap / 0.7).toLong() + 1) else if (reach > 0) maxOf(estimate, (reach / 0.7).toLong() + 1) else estimate

        /** The connection speed to start with: the remembered one, as slow as it was. */
        @JvmStatic fun startBitrate(saved: Long): Long = if (saved <= 0L) 5_000_000L else saved.coerceIn(MIN_BITRATE, 80_000_000L)
    }
}
