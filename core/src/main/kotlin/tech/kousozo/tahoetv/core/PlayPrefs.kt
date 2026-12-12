package tech.kousozo.tahoetv.core

/** Viewer choices shared by every player (TV, phone, desktop): the highest video quality to use, and how far behind the
 *  live point to play. Stored by key, so each app keeps them in its own settings. */
object PlayPrefs {
    /** [maxHeight] 0 = no cap (the player adapts to the connection). A cap picks the best variant at or under it; a stream
     *  that only has bigger variants plays its smallest one. */
    enum class Quality(val key: String, val label: String, val maxHeight: Int) {
        Auto("auto", "Otomatis", 0), P1080("1080", "1080p", 1080), P720("720", "720p", 720), P480("480", "480p", 480);
        fun label(lang: String): String = I18n.get(lang, "quality.$key")
        companion object {
            @JvmStatic fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Auto
        }
    }

    /** How far behind live to play. Closer = more like live TV but more pauses on a slow server; further = steadier. */
    enum class Latency(val key: String, val label: String, val note: String, val offsetMs: Long) {
        Low("low", "Realtime", "±8 detik di belakang siaran", 8_000),
        Standard("standard", "Standar", "±20 detik, seimbang & halus", 20_000),
        Stable("stable", "Stabil", "±35 detik, buffer maksimal anti-jeda", 35_000);
        fun label(lang: String): String = I18n.get(lang, "latency.$key")
        fun note(lang: String): String = I18n.get(lang, "latency.$key.note")
        companion object {
            @JvmStatic fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Standard
        }
    }

    /** Next option in the list, wrapping around (◀ ▶ on the TV). */
    @JvmStatic fun next(q: Quality, dir: Int) = Quality.entries[((q.ordinal + dir) % Quality.entries.size + Quality.entries.size) % Quality.entries.size]
    @JvmStatic fun next(l: Latency, dir: Int) = Latency.entries[((l.ordinal + dir) % Latency.entries.size + Latency.entries.size) % Latency.entries.size]

    /** ExoPlayer buffer & live-offset configuration tuned for stream characteristics and TV hardware tier (#32, #38). */
    data class PlaybackTuning(
        val targetOffsetMs: Long,
        val minOffsetMs: Long,
        val maxOffsetMs: Long,
        val minPlaybackSpeed: Float,
        val maxPlaybackSpeed: Float,
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val bufferForPlaybackMs: Int,
        val bufferForPlaybackAfterRebufferMs: Int,
    )

    private val SHORT_WINDOW_HOSTS = Regex("""rplus\.|rctiplus|inisemar|visionplus|mncnow|mncplay|metube""", RegexOption.IGNORE_CASE)

    /** True for stream hosts known to publish very short HLS live sliding windows (8-12s), such as the MNC group's own
     *  feeds. Decided by the host only: RCTI / MNCTV / GTV / iNews are also carried by servers with normal windows, and
     *  matching them by name made the chosen latency do nothing on those channels. A source that still falls behind its
     *  window drops to the stream's own live edge by itself (behind-live-window recovery). */
    @JvmStatic
    @JvmOverloads
    @Suppress("UNUSED_PARAMETER")
    fun isShortWindowStream(url: String, channelName: String = ""): Boolean =
        runCatching { java.net.URI(url.trim()).host }.getOrNull()?.let { SHORT_WINDOW_HOSTS.containsMatchIn(it) } ?: false

    @JvmStatic
    @JvmOverloads
    fun tuningFor(latency: Latency, tightWindow: Boolean = false, lightDevice: Boolean = false): PlaybackTuning {
        // For short-window HLS streams (e.g. RCTI/MNCTV/GTV), forcing a 20s targetOffsetMs pushes ExoPlayer
        // past the back edge of the 8-12s playlist window and triggers infinite ERROR_CODE_BEHIND_LIVE_WINDOW loops.
        // Passing 0L tells the player to use ExoPlayer's native manifest live edge (C.TIME_UNSET).
        val target = if (tightWindow) 0L else latency.offsetMs
        val minOff = if (tightWindow) 0L else maxOf(4_000L, target / 2L)
        val maxOff = if (tightWindow) 0L else maxOf(target + 15_000L, target * 2L)
        val minSpeed = when {
            tightWindow -> 0.98f
            latency == Latency.Stable -> 0.94f
            else -> 0.96f
        }
        // every mode may catch up a little (1.00 meant Stable/Standard could only fall further behind after a stall)
        val maxSpeed = when {
            tightWindow -> 1.02f
            latency == Latency.Stable -> 1.01f
            latency == Latency.Standard -> 1.02f
            else -> 1.03f
        }
        val baseMinBuf = when (latency) {
            Latency.Low -> if (lightDevice) 10_000 else 14_000
            Latency.Standard -> if (lightDevice) 18_000 else 26_000
            Latency.Stable -> if (lightDevice) 26_000 else 40_000
        }
        val baseMaxBuf = when (latency) {
            Latency.Low -> if (lightDevice) 24_000 else 36_000
            Latency.Standard -> if (lightDevice) 30_000 else 56_000
            Latency.Stable -> if (lightDevice) 48_000 else 85_000
        }
        val startBuf = when {
            tightWindow -> 2_200
            latency == Latency.Low -> 2_500
            latency == Latency.Standard -> 3_500
            else -> 5_500
        }
        val rebuf = when {
            tightWindow -> 3_500
            latency == Latency.Low -> 4_500
            latency == Latency.Standard -> 6_000
            else -> 10_000
        }
        return PlaybackTuning(target, minOff, maxOff, minSpeed, maxSpeed, baseMinBuf, baseMaxBuf, startBuf, rebuf)
    }

    /** Subtitle caption font scale & accessibility preference (#51). */
    enum class SubtitleSize(val key: String, val spTv: Float, val spPhone: Float) {
        Normal("normal", 20f, 15f),
        Large("large", 25f, 18f),
        ExtraLarge("xlarge", 30f, 22f);

        fun label(lang: String): String = I18n.get(lang, "sub.size_$key")

        companion object {
            @JvmStatic fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Normal
            @JvmStatic fun next(s: SubtitleSize, dir: Int) = entries[((s.ordinal + dir) % entries.size + entries.size) % entries.size]
        }
    }

    /** Stable key for remembering audio/subtitle language preferences per channel (#51). */
    @JvmStatic
    fun channelTrackKey(channelId: String?, name: String): String =
        channelId?.trim()?.takeIf { it.isNotEmpty() } ?: name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_")

    private val CODECS = Regex("""CODECS="([^"]*)"""")
    private val VIDEO = Regex("""^(avc|hvc|hev|vp0?[89]|av01|mp4v|dvh)""")
    private fun isAudioOnly(inf: String): Boolean {
        val codecs = CODECS.find(inf)?.groupValues?.get(1)?.split(',')?.map { it.trim().lowercase() } ?: return false
        return codecs.isNotEmpty() && codecs.none { VIDEO.containsMatchIn(it) }
    }
    private val RES = Regex("""RESOLUTION=\d+x(\d+)""")

    /** A master playlist limited to [maxHeight]: keeps the variants at or under it (or the smallest one if none fit), so
     *  players that can't choose a quality themselves (JavaFX) play the chosen one. Other playlists come back unchanged. */
    @JvmStatic fun capVariants(text: String, maxHeight: Int): String {
        if (maxHeight <= 0 || "#EXT-X-STREAM-INF" !in text) return text
        val lines = text.lines()
        data class V(val inf: Int, val uri: Int, val h: Int)
        val variants = lines.indices.filter { lines[it].startsWith("#EXT-X-STREAM-INF") }.mapNotNull { i ->
            val u = (i + 1 until lines.size).firstOrNull { lines[it].isNotBlank() && !lines[it].startsWith("#") } ?: return@mapNotNull null
            V(i, u, RES.find(lines[i])?.groupValues?.get(1)?.toIntOrNull() ?: 0)
        }
        if (variants.isEmpty()) return text
        val known = variants.filter { it.h > 0 }
        if (known.isEmpty()) return text // no resolutions given: can't tell, leave it to the player
        // variants without a resolution are dropped too once others have one (they could be any size), except
        // audio-only ones (CODECS without a video codec): those have no size to cap
        val audioOnly = variants.filter { it.h == 0 && isAudioOnly(lines[it.inf]) }
        val keep = (known.filter { it.h <= maxHeight }.ifEmpty { listOf(known.minBy { it.h }) } + audioOnly).toSet()
        val drop = (variants - keep).flatMap { listOf(it.inf, it.uri) }.toSet()
        return lines.filterIndexed { i, _ -> i !in drop }.joinToString("\n")
    }
}
