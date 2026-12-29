package tech.kousozo.tahoetv.core

import java.time.Instant

/**
 * Channel 000's own programme guide, from the ONCE server. It is kept apart from the big XMLTV guides, which take long to
 * read, are cached for hours and may fail: ONCE TV's day can change in the admin at any time.
 * [Epg.schedule] answers from here for every entry with `tvg-id` [ID].
 */
object OnceGuide {
    const val ID = "once.000"
    private const val FRESH_MS = 10 * 60_000L
    private const val RETRY_MS = 60_000L

    @Volatile var rows: List<Epg.Programme> = emptyList(); private set
    @Volatile private var nextAt = 0L
    private val lock = Any()

    @JvmStatic fun stale(): Boolean = System.nanoTime() / 1_000_000 >= nextAt || nextAt == 0L

    /** Reads the guide when the copy is older than 10 minutes. Blocking: call off the main thread. True when the rows changed;
     *  an unreachable server keeps the old ones and is asked again after a minute. */
    @JvmStatic fun refresh(): Boolean {
        synchronized(lock) {
            if (!stale()) return false
            nextAt = System.nanoTime() / 1_000_000 + RETRY_MS // also keeps a second caller from asking at the same time
        }
        val xml = runCatching { Web.get(ControlPlane.baseUrl.trimEnd('/') + "/api/public/channel000/epg.xml") }.getOrNull() ?: return false
        val found = read(xml)
        if (found.isNotEmpty()) nextAt = System.nanoTime() / 1_000_000 + FRESH_MS
        return set(found)
    }

    internal fun read(xml: String) = Epg.parse(java.io.StringReader(xml), setOf(ID), maxPerChannel = 500).byId(ID)

    /** An answer without programmes of 000 (an error page, a half-sent file) changes nothing. */
    internal fun set(found: List<Epg.Programme>): Boolean {
        if (found.isEmpty() || found == rows) return false
        rows = found
        return true
    }

    internal fun clear() { rows = emptyList(); nextAt = 0L }
}
