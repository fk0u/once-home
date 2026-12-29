package tech.kousozo.tahoetv.core

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.Reader
import java.io.StringReader
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** XMLTV programme guide, matched to playlist channels by `tvg-id` first, then by normalized channel name. */
class Epg private constructor(
    private val byName: Map<String, List<Programme>>,
    private val byId: Map<String, List<Programme>> = emptyMap(),
) {
    data class Programme(val start: Instant, val stop: Instant, val title: String, val desc: String?)

    /** Now + upcoming programmes for a channel (`tvg-id` first when provided, else normalized channel name). */
    @JvmOverloads
    fun schedule(channelName: String, now: Instant = Instant.now(), tvgId: String? = null): List<Programme> {
        val own = if (tvgId?.trim().equals(OnceGuide.ID, ignoreCase = true)) OnceGuide.rows.takeIf { it.isNotEmpty() } else null // channel 000 has its own guide
        val fromId = own ?: tvgId?.trim()?.takeIf { it.isNotEmpty() }?.let { id ->
            byId[id.lowercase()] ?: byId[norm(id)]
        }
        val all = (fromId ?: byName[norm(channelName)]).orEmpty()
        // lists are sorted and non-overlapping (see dedup), so stops ascend too: binary search, and a view instead of a copy.
        // The TV guide calls this for every row on the main thread (an ANR on a 1 GB box with long guides).
        var lo = 0; var hi = all.size
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (all[mid].stop > now) hi = mid else lo = mid + 1 }
        return if (lo == 0) all else all.subList(lo, all.size)
    }

    /** Now + upcoming programmes for a parsed [M3u.Channel]. */
    fun schedule(channel: M3u.Channel, now: Instant = Instant.now()): List<Programme> =
        schedule(channel.name, now, channel.tvgId)

    internal fun byId(id: String): List<Programme> = byId[id].orEmpty()

    val size get() = byName.size

    companion object {
        val EMPTY = Epg(emptyMap(), emptyMap())

        /** [epg], or an empty guide while it is still loading: channel 000's own schedule ([OnceGuide]) shows either way. */
        @JvmStatic fun of(epg: Epg?): Epg = epg ?: EMPTY

        /** Free daily XMLTV for Indonesian channels (epg.pw). */
        const val DEFAULT = "https://epg.pw/xmltv/epg_ID.xml"

        private val TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z")
        /** One pass over the tags we need; works line by line, so no backtracking over the whole document. */
        private val TAG = Regex("""<channel id="([^"]+)"|<display-name[^>]*>([^<]*)</display-name>|<programme\s([^>]*)>|<title[^>]*>([^<]*)</title>|<desc[^>]*>([^<]*)</desc>|(</programme>)""")
        /** Filler some guides use for "no data" (dhanytv: thousands of them); dropped so another guide can fill in. */
        private val PLACEHOLDER = Regex("""(?i)\s*(jadwal belum tersedia|no (programme|program|information)( available)?|tidak ada (jadwal|informasi))\s*""")
        private val ATTR = Regex("""(start|stop|channel)="([^"]+)"""")   // XMLTV doesn't fix attribute order (epg.pw: channel first)

        private val NORM_QUALITY = Regex("\\b(hd|sd|fhd|uhd|4k)\\b")
        private val NORM_BRACKETS = Regex("\\(.*?\\)|\\[.*?]")
        private val NORM_NONALNUM = Regex("[^a-z0-9]")

        /** "Metro TV HD", "METRO TV" and "MetroTV" all become "metrotv". */
        fun norm(s: String): String {
            NORM_CACHE[s]?.let { return it }
            val n = s.lowercase().replace(NORM_QUALITY, "").replace(NORM_BRACKETS, "").replace(NORM_NONALNUM, "")
            if (NORM_CACHE.size > 8192) NORM_CACHE.clear() // channel names repeat; bounded so a huge guide can't grow it forever
            NORM_CACHE[s] = n
            return n
        }
        private val NORM_CACHE = ConcurrentHashMap<String, String>()

        /** Longest record kept; a run this long with no line break or closing tag is malformed and skipped. */
        internal const val MAX_RECORD = 256 * 1024

        /**
         * Splits XMLTV into small records: at line breaks, and after each `</programme>` or `</channel>`.
         * Many big guides are minified onto one line; reading those line by line builds one huge String and runs a
         * 1 GB TV box out of memory (#197).
         */
        internal fun records(r: Reader): Sequence<String> = sequence {
            val sb = StringBuilder(4096)
            var overflow = false
            val tail = StringBuilder(16) // while skipping an oversized record: its last chars, to find where it closes
            val buf = CharArray(8192)
            while (true) {
                val n = r.read(buf)
                if (n < 0) break
                for (i in 0 until n) {
                    val c = buf[i]
                    if (c == '\n') {
                        if (!overflow && sb.isNotEmpty()) yield(sb.toString())
                        sb.setLength(0); overflow = false; tail.setLength(0) // a line break also ends a record
                        continue
                    }
                    if (overflow) { // drop the whole oversized record, up to its closing tag
                        tail.append(c); if (tail.length > 12) tail.deleteCharAt(0)
                        if (c == '>' && (tail.endsWith("</programme>") || tail.endsWith("</channel>"))) { overflow = false; tail.setLength(0) }
                        continue
                    }
                    sb.append(c)
                    if (c == '>' && (sb.endsWith("</programme>") || sb.endsWith("</channel>"))) {
                        yield(sb.toString()); sb.setLength(0)
                    } else if (sb.length > MAX_RECORD) {
                        sb.setLength(0); overflow = true; tail.setLength(0)
                    }
                }
            }
            if (!overflow && sb.isNotEmpty()) yield(sb.toString())
        }

        /** True for a record that only describes a programme of a channel we don't follow (or of one already being skipped). */
        private fun skippable(line: String, names: Map<String, String>, skipping: Boolean): Boolean {
            val at = line.indexOf("<programme")
            if (at < 0) return skipping && "</programme>" !in line && "<channel" !in line && "<display-name" !in line
            if (line.indexOf("<programme", at + 10) >= 0 || "<channel" in line || !line.trimEnd().endsWith("</programme>") || line.substring(0, at).isNotBlank()) return false
            val c = line.indexOf("channel=\"", at)
            if (c < 0 || c > line.indexOf('>', at)) return false
            val end = line.indexOf('"', c + 9)
            return end > 0 && line.substring(c + 9, end) !in names
        }

        private fun unescape(s: String) = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").trim()

        @JvmOverloads
        fun parse(
            reader: Reader,
            channelFilter: Set<String>? = null,
            windowStart: Instant? = null,
            windowEnd: Instant? = null,
            maxPerChannel: Int = 100,
            maxTotal: Int = 10_000
        ): Epg = runCatching {
            val rawFilter = channelFilter?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }?.toSet()
            val normFilter = channelFilter?.map { norm(it) }?.filter { it.isNotEmpty() }?.toSet()
            val names = HashMap<String, String>()
            val out = HashMap<String, MutableList<Programme>>()
            val outById = HashMap<String, MutableList<Programme>>()
            var channel: String? = null
            var startInst: Instant? = null
            var stopInst: Instant? = null
            var progChannel: String? = null
            var title: String? = null
            var desc: String? = null
            var skipProg = false
            var totalCount = 0

            val bufferedReader = if (reader is BufferedReader) reader else BufferedReader(reader, 16384)
            for (line in records(bufferedReader)) {
                if (totalCount >= maxTotal) break
                // Guides list thousands of channels this viewer doesn't have. Dropping their programmes before the regexes run
                // keeps the parse from holding a small TV's processor and heap while the viewer presses keys (ANRs on v4.0.7).
                if (skippable(line, names, skipProg)) continue
                for (m in TAG.findAll(line)) {
                    val g = m.groupValues
                    when {
                        g[1].isNotEmpty() -> {
                            channel = g[1]
                            val cid = channel
                            val normCid = norm(cid)
                            if (cid !in names && (normFilter == null || rawFilter!!.contains(cid.lowercase()) || normFilter.contains(normCid))) {
                                names[cid] = normCid
                            }
                        }
                        m.groups[2] != null -> channel?.let { cid ->
                            val n = norm(unescape(g[2]))
                            val normCid = norm(cid)
                            if (normFilter == null || rawFilter!!.contains(cid.lowercase()) || normFilter.contains(n) || normFilter.contains(normCid)) {
                                if (cid !in names || names[cid] == normCid) {
                                    names[cid] = n
                                }
                            }
                        }
                        m.groups[3] != null -> {
                            var attrStart: String? = null
                            var attrStop: String? = null
                            var attrChan: String? = null
                            for (am in ATTR.findAll(g[3])) {
                                when (am.groupValues[1]) {
                                    "start" -> attrStart = am.groupValues[2]
                                    "stop" -> attrStop = am.groupValues[2]
                                    "channel" -> attrChan = am.groupValues[2]
                                }
                            }
                            progChannel = attrChan
                            val name = names[progChannel]
                            if (name == null) {
                                skipProg = true
                            } else {
                                title = null
                                desc = null
                                skipProg = false
                                startInst = attrStart?.let { runCatching { OffsetDateTime.parse(it, TIME).toInstant() }.getOrElse { if (it is OutOfMemoryError) throw it; null } }
                                stopInst = attrStop?.let { runCatching { OffsetDateTime.parse(it, TIME).toInstant() }.getOrElse { if (it is OutOfMemoryError) throw it; null } }
                                val sInst = startInst
                                val eInst = stopInst
                                if (sInst != null && eInst != null) {
                                    if ((windowStart != null && eInst <= windowStart) ||
                                        (windowEnd != null && sInst >= windowEnd)) {
                                        skipProg = true
                                    }
                                }
                                if (!skipProg && (out[name]?.size ?: 0) >= maxPerChannel) {
                                    skipProg = true
                                }
                            }
                        }
                        m.groups[4] != null -> if (!skipProg && title == null) title = unescape(g[4])
                        m.groups[5] != null -> if (!skipProg && desc == null) desc = unescape(g[5]).takeIf { it.isNotEmpty() }?.take(160)
                        g[6].isNotEmpty() -> {
                            if (!skipProg) {
                                val cid = progChannel
                                val name = names[cid]
                                val t = title
                                val s = startInst
                                val e = stopInst
                                if (cid != null && name != null && t != null && !PLACEHOLDER.matches(t) && s != null && e != null && e > s) { // empty/backwards: not counted against the caps
                                    if ((windowStart == null || e > windowStart) && (windowEnd == null || s < windowEnd)) {
                                        val prog = Programme(s, e, t, desc)
                                        val list = out.getOrPut(name) { mutableListOf() }
                                        if (list.size < maxPerChannel) {
                                            list += prog
                                            val cidLower = cid.lowercase()
                                            outById.getOrPut(cidLower) { mutableListOf() } += prog
                                            val normId = norm(cid)
                                            if (normId.isNotEmpty() && normId != cidLower) {
                                                outById.getOrPut(normId) { mutableListOf() } += prog
                                            }
                                            totalCount++
                                        }
                                    }
                                }
                            }
                            progChannel = null
                            startInst = null
                            stopInst = null
                            skipProg = false
                        }
                    }
                }
            }
            fun dedup(map: Map<String, MutableList<Programme>>): Map<String, List<Programme>> =
                map.mapValues { (_, l) -> l.filter { it.stop > it.start }.sortedBy { it.start }.fold(mutableListOf<Programme>()) { acc, p -> if (acc.isEmpty() || p.start >= acc.last().stop) acc += p; acc } }
            Epg(dedup(out), dedup(outById))
        }.getOrElse { if (it is OutOfMemoryError) throw it; EMPTY } // #197: let the screen report OOM

        @JvmOverloads
        fun parse(
            xml: String,
            channelFilter: Set<String>? = null,
            windowStart: Instant? = null,
            windowEnd: Instant? = null
        ): Epg = parse(StringReader(xml), channelFilter, windowStart, windowEnd)

        private const val EPG_CACHE_TTL_MS = 6L * 3600 * 1000
        @Volatile private var cacheDir: File? = null
        private val refreshInFlight = ConcurrentHashMap.newKeySet<String>()
        private val bgPool = Executors.newFixedThreadPool(2) { r -> Thread(r, "tahoe-epg-cache").apply { isDaemon = true } }

        @JvmStatic
        fun initCache(dir: File) {
            cacheDir = File(dir, "epg-cache").also { runCatching { it.mkdirs() } }
        }

        private fun resolvedCacheDir(): File? = cacheDir ?: runCatching {
            File(System.getProperty("user.home"), ".tahoetv/epg-cache").apply { mkdirs() }
        }.getOrNull()?.takeIf { it.isDirectory && it.canWrite() }

        private fun cacheFile(url: String): File? = resolvedCacheDir()?.let { dir ->
            val key = url.hashCode().toUInt().toString(16) + "-" +
                url.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_").take(32)
            File(dir, "$key.xml")
        }

        private fun fetchToFileAtomic(url: String, target: File) {
            Web.stream(url, 60_000).use { input ->
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.outputStream().use { out -> input.copyTo(out) }
                if (tmp.length() > 64) {
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                } else {
                    tmp.delete()
                }
            }
        }

        @JvmOverloads
        fun load(
            url: String = DEFAULT,
            channelFilter: Set<String>? = null,
            now: Instant = Instant.now()
        ): Epg = runCatching {
            val winStart = now.minusSeconds(6 * 3600)
            val winEnd = now.plusSeconds(24 * 3600)
            val cached = if (url.startsWith("http://") || url.startsWith("https://")) cacheFile(url) else null
            if (cached != null && cached.isFile && cached.length() > 64) {
                val age = System.currentTimeMillis() - cached.lastModified()
                if (age >= EPG_CACHE_TTL_MS && refreshInFlight.add(url)) {
                    bgPool.execute {
                        try {
                            runCatching { fetchToFileAtomic(url, cached) }
                        } finally {
                            refreshInFlight.remove(url)
                        }
                    }
                }
                return@runCatching cached.bufferedReader(Charsets.UTF_8).use { reader ->
                    parse(reader, channelFilter, winStart, winEnd)
                }
            }
            if (cached != null) {
                runCatching { fetchToFileAtomic(url, cached) }
                if (cached.isFile && cached.length() > 64) {
                    return@runCatching cached.bufferedReader(Charsets.UTF_8).use { reader ->
                        parse(reader, channelFilter, winStart, winEnd)
                    }
                }
            }
            Web.stream(url, 60_000).use { input ->
                InputStreamReader(input, Charsets.UTF_8).use { reader ->
                    parse(reader, channelFilter, winStart, winEnd)
                }
            }
        }.getOrElse { if (it is OutOfMemoryError) throw it; EMPTY }

        /** Several guides combined; for a channel both know, the earlier guide wins. Unreachable guides are skipped. */
        @JvmOverloads
        fun load(
            urls: List<String>,
            channelFilter: Set<String>? = null,
            now: Instant = Instant.now()
        ): Epg = loadPriority(urls, channelFilter, now, null)

        /** Loads the first (priority) guide first and notifies [onPartial], then merges secondary guides. */
        @JvmStatic
        @JvmOverloads
        fun loadPriority(
            urls: List<String>,
            channelFilter: Set<String>? = null,
            now: Instant = Instant.now(),
            onPartial: ((Epg) -> Unit)? = null,
        ): Epg {
            if (urls.isEmpty()) return EMPTY
            val merged = HashMap<String, List<Programme>>()
            val mergedById = HashMap<String, List<Programme>>()
            urls.forEachIndexed { index, u ->
                runCatching { load(u, channelFilter, now) }.getOrElse { if (it is OutOfMemoryError) throw it; null }?.let { g ->
                    g.byName.forEach { (k, v) -> merged.putIfAbsent(k, v) }
                    g.byId.forEach { (k, v) -> mergedById.putIfAbsent(k, v) }
                    if (index == 0 && urls.size > 1 && onPartial != null && (merged.isNotEmpty() || mergedById.isNotEmpty())) {
                        onPartial(Epg(HashMap(merged), HashMap(mergedById)))
                    }
                }
            }
            return Epg(merged, mergedById)
        }
    }
}
