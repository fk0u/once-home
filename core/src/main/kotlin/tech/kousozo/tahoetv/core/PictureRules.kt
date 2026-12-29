package tech.kousozo.tahoetv.core

/** What the TV accepts as a picture and how far it scales one down before holding it in memory (1 GB sticks). */
object PictureRules {
    const val MAX_PIXELS = 40_000_000L
    const val AVATAR = 512
    const val WALL = 1920

    /** "jpg", "png" or "webp" from the file's first bytes, never from its name; null for anything else. */
    @JvmStatic fun sniff(b: ByteArray): String? = when {
        b.size >= 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte() -> "jpg"
        b.size >= 8 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'N'.code.toByte() && b[3] == 'G'.code.toByte() &&
            b[4] == 0x0D.toByte() && b[5] == 0x0A.toByte() && b[6] == 0x1A.toByte() && b[7] == 0x0A.toByte() -> "png"
        b.size >= 12 && String(b, 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(b, 8, 4, Charsets.ISO_8859_1) == "WEBP" -> "webp"
        else -> null
    }

    @JvmStatic fun acceptable(w: Int, h: Int): Boolean = w > 0 && h > 0 && w.toLong() * h <= MAX_PIXELS

    /** Power-of-two sample for a view of [vw]×[vh]: stays sharp for normal photos, and never decodes more than 2.25
     *  times the view's pixels (1080p stays whole on a 720p screen), whatever the shape (a very tall picture used to be decoded in full). */
    @JvmStatic fun sample(w: Int, h: Int, vw: Int, vh: Int): Int {
        if (w <= 0 || h <= 0 || vw <= 0 || vh <= 0) return 1
        var s = 1
        while (w / (s * 2) >= vw && h / (s * 2) >= vh) s *= 2
        while (4L * (w / s) * (h / s) > 9L * vw * vh) s *= 2
        return s
    }
}
