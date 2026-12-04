package tech.kousozo.tahoetv.core

/**
 * Daily worship reminders for faiths other than Islam (Islam keeps its calculated prayer times from Aladhan).
 * Times are the customary fixed hours: the Angelus at 6/12/18, Puja Trisandhya at 6/12/18, morning and evening
 * puja for Buddhists, morning and night prayer for Protestants, plus the Sunday service for Christians and Catholics.
 */
object Faith {
    const val ISLAM = "islam"
    const val CHRISTIAN = "christian"
    const val CATHOLIC = "catholic"
    const val BUDDHIST = "buddhist"
    const val HINDU = "hindu"
    const val NONE = "none"

    @JvmField val ALL = listOf(ISLAM, CHRISTIAN, CATHOLIC, BUDDHIST, HINDU, NONE)

    /** One reminder: [key] is an I18n key suffix (`faith.ev_<key>`), at [minuteOfDay] local time. */
    data class Event(val key: String, val minuteOfDay: Int)

    /** Reminders for [faith] on a day; [sunday] adds the weekly service. Empty for Islam (computed elsewhere) and none. */
    @JvmStatic
    fun events(faith: String, sunday: Boolean): List<Event> = when (faith) {
        CHRISTIAN -> listOfNotNull(
            Event("morning_prayer", 6 * 60),
            if (sunday) Event("sunday_service", 9 * 60) else null,
            Event("night_prayer", 21 * 60))
        CATHOLIC -> listOfNotNull(
            Event("angelus", 6 * 60),
            if (sunday) Event("mass", 8 * 60) else null,
            Event("angelus", 12 * 60),
            Event("divine_mercy", 15 * 60),
            Event("angelus", 18 * 60))
        BUDDHIST -> listOf(Event("morning_puja", 5 * 60), Event("evening_puja", 18 * 60))
        HINDU -> listOf(Event("trisandhya", 6 * 60), Event("trisandhya", 12 * 60), Event("trisandhya", 18 * 60))
        else -> emptyList()
    }

    @JvmStatic fun normalize(f: String?): String = f?.takeIf { it in ALL } ?: ISLAM
}
