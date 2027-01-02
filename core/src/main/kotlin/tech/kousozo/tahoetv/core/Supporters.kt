package tech.kousozo.tahoetv.core

/**
 * People and companies who support ONCE: the one list behind the About screens (TV, phone, desktop) and the READMEs.
 * Support unlocks nothing. Every supporter gets their name; a [Supporter.sponsor] can also have a logo and a link.
 *
 * To add someone (only with their permission): add a line to [ALL], put a sponsor's PNG logo in
 * `core/src/main/resources/supporters/`, then run `./gradlew :core:test -Dbrand.write=true` to rewrite the READMEs.
 */
object Supporters {
    const val GITHUB = "https://github.com/sponsors/fk0u"
    const val TRAKTEER = "https://trakteer.id/kousozo"

    /** [link] (https) and [logo] (a PNG file name) are for sponsors only. */
    data class Supporter(val name: String, val sponsor: Boolean = false, val link: String = "", val logo: String = "")

    // Supporter("Name")  or  Supporter("Company", sponsor = true, link = "https://example.com", logo = "company.png")
    @JvmField val ALL: List<Supporter> = listOf()

    @JvmStatic fun sponsors(all: List<Supporter> = ALL): List<Supporter> = all.filter { it.sponsor }

    /** The names of everyone who is not a sponsor, on one line; empty when there are none. */
    @JvmStatic fun names(all: List<Supporter> = ALL): String = all.filter { !it.sponsor }.joinToString("  ·  ") { it.name }

    /** The PNG bytes of a sponsor's logo, or null without one. */
    @JvmStatic fun logo(s: Supporter): ByteArray? =
        if (s.logo.isEmpty()) null else Supporters::class.java.getResourceAsStream("/supporters/${s.logo}")?.use { it.readBytes() }

    /** The list as it stands in a README, in [lang]. */
    internal fun markdown(lang: String, all: List<Supporter> = ALL): String {
        if (all.isEmpty()) return I18n.get(lang, "sup.empty")
        val sponsors = sponsors(all).joinToString("\n") { s ->
            val shown = if (s.logo.isEmpty()) s.name else "<img src=\"core/src/main/resources/supporters/${s.logo}\" alt=\"${s.name}\" height=\"48\">"
            "- " + if (s.link.isEmpty()) shown else "<a href=\"${s.link}\">$shown</a>"
        }
        return listOf(
            if (sponsors.isEmpty()) "" else "**${I18n.get(lang, "sup.sponsors")}**\n\n$sponsors",
            names(all).let { if (it.isEmpty()) "" else "**${I18n.get(lang, "sup.title")}**\n\n$it" },
        ).filter { it.isNotEmpty() }.joinToString("\n\n")
    }
}
