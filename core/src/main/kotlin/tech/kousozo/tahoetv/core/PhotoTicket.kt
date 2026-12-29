package tech.kousozo.tahoetv.core

import java.security.MessageDigest
import java.security.SecureRandom

/** The key inside the TV's photo QR code. It opens nothing but the photo upload, for ten minutes and five pictures, and
 *  dies when the QR leaves the screen. The pairing QR, by contrast, hands over the whole remote. */
class PhotoTicket(private val ttl: Long = TTL_MS, private val uses: Int = MAX_USES, private val now: () -> Long = System::currentTimeMillis) {
    private var value = ""
    private var until = 0L
    private var left = 0

    @Synchronized fun issue(): String {
        val b = ByteArray(18).also { SecureRandom().nextBytes(it) }
        value = b.joinToString("") { "%02x".format(it) }
        until = now() + ttl
        left = uses
        return value
    }

    /** The key in use with its hour started over, or a new one: the QR code shown again must not lock out the editor that is still open. */
    @Synchronized fun current(): String = if (valid(value)) value.also { until = now() + ttl } else issue()

    @Synchronized fun valid(given: String?): Boolean =
        value.isNotEmpty() && left > 0 && now() < until && given != null &&
            MessageDigest.isEqual(given.toByteArray(), value.toByteArray())

    /** The key in use, null when the TV shows none. */
    @Synchronized fun shown(): String? = value.takeIf { valid(it) }

    /** Takes one of the uploads; false when the ticket is wrong, old or used up. */
    @Synchronized fun use(given: String?): Boolean { if (!valid(given)) return false; left--; return true }

    /** An upload that failed (cut off, not a picture) does not cost one. */
    @Synchronized fun giveBack(given: String?) { if (value.isNotEmpty() && given == value && left < uses) left++ }

    @Synchronized fun revoke() { value = ""; left = 0 }

    companion object {
        const val TTL_MS = 10 * 60_000L; const val MAX_USES = 5
        /** The key of the theme editor's QR code: an hour, and it opens nothing but this TV's themes. */
        @JvmStatic fun forThemes() = PhotoTicket(ttl = 60 * 60_000L, uses = 1)
    }
}
