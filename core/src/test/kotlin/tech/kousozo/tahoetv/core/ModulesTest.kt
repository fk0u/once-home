package tech.kousozo.tahoetv.core

import org.json.JSONArray
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModulesTest {
    @Test fun startsWithTheFourKnownCards() {
        assertEquals(listOf("weather", "calendar", "prayer", "media"), Modules.parse(null).map { it.type })
        assertEquals(Modules.DEFAULT, Modules.parse("not json"))
        assertEquals(emptyList(), Modules.parse("[]"))
    }

    @Test fun keepsAListThroughJsonAndDropsWhatIsWrong() {
        var l = Modules.parse(null)
        l = Modules.with(l, Modules.Item("note", "Beli susu")); l = Modules.with(l, Modules.Item("note", "Bayar listrik"))
        l = Modules.with(l, Modules.Item("countdown", "Tahun Baru", "2027-01-01")); l = Modules.with(l, Modules.Item("weather"))
        assertEquals(listOf("weather", "calendar", "prayer", "media", "note1", "note2", "countdown1"), l.map { it.id })
        assertEquals(l, Modules.parse(Modules.json(l).toString()))
        val bad = JSONArray("""[{"type":"weather"},{"type":"weather"},{"type":"virus"},{"type":"note","text":" "},{"type":"countdown","value":"besok"},{"type":"feed","value":"file:///etc/passwd"},7]""")
        assertEquals(listOf("weather"), Modules.clean(bad).map { it.type })
        assertEquals(Modules.MAX, Modules.clean(JSONArray(List(40) { mapOf("type" to "note", "text" to "$it") })).size)
    }

    @Test fun editsMovesAndRemoves() {
        val l = Modules.with(Modules.DEFAULT, Modules.Item("note", "a"))
        assertEquals("b", Modules.with(l, l.last().copy(text = "b")).last().text)
        assertEquals(listOf("calendar", "weather", "prayer", "media", "note1"), Modules.move(l, "weather", 1).map { it.id })
        assertEquals(l, Modules.move(l, "weather", -1))
        assertEquals(listOf("calendar", "prayer", "media", "note1"), Modules.without(l, "weather").map { it.id })
        assertTrue("weather" !in Modules.addable(l) && "note" in Modules.addable(l) && "football" in Modules.addable(l))
    }

    @Test fun addressesAndDates() {
        assertEquals("https://example.com/feed", Modules.address("example.com/feed"))
        for (bad in listOf("", "ftp://a.com", "javascript:alert(1)", "http://user:pw@a.com", "localhost", "tv.local", "a b.com")) assertNull(Modules.address(bad), bad)
        assertEquals(8, Modules.daysLeft("2027-01-01", LocalDate.of(2026, 12, 24)))
        assertNull(Modules.daysLeft("", LocalDate.of(2026, 12, 24)))
    }

    @Test fun readsRssAtomAndJson() {
        val rss = Modules.stories("""<?xml version="1.0"?><rss><channel><title>Situs</title><itemsPerPage>2</itemsPerPage>
            <item><title><![CDATA[Harga &amp; pasar <b>naik</b>]]></title><description>&lt;p&gt;Isi&#8217;nya&lt;/p&gt;</description><link>https://a.com/1</link><pubDate>Wed, 23 Dec 2026 17:00:10 +0000</pubDate></item>
            <item rdf:about="x"><title>Dua</title></item><item><title></title></item></channel></rss>""")
        assertEquals(listOf("Harga & pasar naik", "Dua"), rss.map { it.title })
        assertEquals("Isi’nya", rss[0].text); assertEquals(1798045210000, rss[0].at)
        val atom = Modules.stories("""<feed><title>x</title><entry><title type="html">Satu</title><link rel="alternate" href="https://a.com/2"/><updated>2026-12-23T17:00:10Z</updated></entry></feed>""")
        assertEquals("Satu", atom[0].title); assertEquals("https://a.com/2", atom[0].link); assertEquals(1798045210000, atom[0].at)
        assertEquals(listOf("A", "B"), Modules.stories("""{"items":[{"title":"A","summary":"s"},{"title":"B"}]}""").map { it.title })
        assertEquals("31°", Modules.stories("""{"title":"Kolam","value":"31°"}""")[0].text)
        assertEquals(emptyList(), Modules.stories("<!DOCTYPE html><html><body>Not a feed</body></html>"))
    }
}
