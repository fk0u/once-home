package tech.kousozo.tahoetv.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FootballTest {
    private val kick = Instant.parse("2026-12-26T12:30:00Z")
    private fun match(home: String, away: String, league: String = "4328", id: String = "1", at: Instant = kick) =
        Football.Match(id, league, "Premier League", home, away, "", "", at.toEpochMilli(), listOf(Football.Air("Indonesia", "Vidio"), Football.Air("United Kingdom", "TNT Sports 1")))
    private fun show(title: String, from: Long = 0, minutes: Long = 120) = Epg.Programme(kick.plusSeconds(from * 60), kick.plusSeconds((from + minutes) * 60), title, null)
    private fun entry(name: String, cat: LocalTv.Category = LocalTv.Category.Sports, group: String = "") =
        LocalTv.Entry(M3u.Channel(name = name, url = "http://x/$name", logo = null, group = group), name, cat, false, false, false, 1000)

    @Test fun footballChannelsComeBeforeOtherSports() {
        assertEquals(0, Football.rank(entry("beIN Sports 1"))); assertEquals(0, Football.rank(entry("Soccer Channel"))); assertEquals(0, Football.rank(entry("Champions TV 3")))
        assertEquals(1, Football.rank(entry("Fight Sports"))); assertEquals(1, Football.rank(entry("SPOTV Golf"))); assertEquals(1, Football.rank(entry("SPOTV Voli"))); assertEquals(2, Football.rank(entry("Champions of News", LocalTv.Category.News)))
        val v = Viewer(country = "ID", favorites = listOf("http://x/RCTI"))
        val list = listOf(entry("RCTI", LocalTv.Category.National), entry("SCTV", LocalTv.Category.National), entry("Golf Sport"), entry("beIN Sports 1"))
        assertEquals("beIN Sports 1", v.copy(football = true).arrange(list)[1].name) // favourites keep the first places
        assertEquals("SCTV", v.arrange(list)[1].name)
        assertTrue(Viewer.fromJson(v.copy(football = true).toJson()).football); assertFalse(Viewer.fromJson("{}").football)
    }

    @Test fun titlesNameTeams() {
        assertTrue(Football.mentions("LIVE BRI Super League: Persib vs Bhayangkara FC", "Persib Bandung"))
        assertTrue(Football.mentions("LIVE BRI Super League: Persib vs Bhayangkara FC", "Bhayangkara Presisi Lampung"))
        assertTrue(Football.mentions("EPL: Man Utd v Sunderland", "Manchester United"))
        assertFalse(Football.mentions("Leeds United - Everton", "Manchester United"))
        assertTrue(Football.mentions("Bayern München – Köln", "Bayern Munich"))
        assertFalse(Football.mentions("Manchester City vs Liverpool", "Manchester United")); assertFalse(Football.mentions("Real Madrid - Getafe", "Atletico Madrid"))
        assertFalse(Football.mentions("Inter Milan vs Roma", "AC Milan")); assertTrue(Football.mentions("Milan vs Roma", "AC Milan")); assertTrue(Football.mentions("Inter vs Roma", "Inter Milan"))
    }

    @Test fun findsTheProgrammeAroundKickOff() {
        val m = match("Aston Villa", "Leeds United")
        assertEquals(true, Football.programme(m, listOf(show("News", -120, 100), show("Premier League: Aston Villa vs Leeds", -30)), true)?.second)
        assertNull(Football.programme(m, listOf(show("Aston Villa vs Leeds (ulangan)", 300)), true)) // a repeat later is not the match
        assertEquals(false, Football.programme(m, listOf(show("Liga Inggris")), true)?.second)
        assertNull(Football.programme(m, listOf(show("Liga Inggris")), false)) // which of the matches at that hour, nobody knows
        assertNull(Football.programme(m, listOf(show("Aston: a love story")), true))
    }

    @Test fun broadcastersOfTheViewersCountry() {
        val m = match("Aston Villa", "Leeds United")
        assertEquals(listOf("Vidio"), Football.where(m, listOf(m), emptyList(), null, "ID").map { it.name })
        assertEquals(listOf("TNT Sports 1"), Football.where(m, listOf(m), emptyList(), null, "GB").map { it.name })
        assertEquals(emptyList(), Football.where(m, listOf(m), emptyList(), null, "JP"))
        val own = entry("Vidio"); assertEquals(own, Football.where(m, listOf(m), listOf(own), null, "ID").single().entry)
        assertEquals(listOf(m), Football.parse(Football.json(listOf(m))))
    }

    @Test fun fallsBackToTheSource() {
        val asked = ArrayList<String>()
        val soon = Instant.now().plusSeconds(86_400).toString().take(19)
        val ev = """{"idEvent":"9","strHomeTeam":"Persib","strAwayTeam":"Persija","strTimestamp":"$soon","strSeason":"2026-2027","intRound":"16","strPostponed":"no"}"""
        var early = 0
        val got = Football.load("http://server", 0, { u: String -> asked += u
            when { "server" in u -> throw java.io.IOException("HTTP 404"); "eventsnextleague.php?id=4790" in u || "eventsround" in u -> """{"events":[$ev]}"""
                "lookuptv" in u -> """{"tvevent":[{"strCountry":"Indonesia","strChannel":"Indosiar"}]}"""; else -> """{"events":null}""" } }) { early = it.size }
        assertEquals("Indosiar", got.single().tv.single().channel); assertEquals("Liga 1", got.single().league)
        assertEquals(1, early) // shown before the channels are known
        assertEquals(emptyList(), Football.load("http://server", 0, { throw java.io.IOException("offline") }))
    }
}
