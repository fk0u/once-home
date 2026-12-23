package tech.kousozo.tahoetv.core

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.json.JSONObject

class DiscoverTest {
    private val tv = mapOf("com.netflix.ninja" to "Netflix", "com.amazon.amazonvideo.livingroom" to "Prime Video", "id.wetv" to "WeTV", "com.x.maxplayer" to "Max", "tech.kousozo.once.home" to "ONCE")

    @Test fun titlesAreReadAndUnsafeAddressesDropped() {
        val r = Discover.parseTitles(JSONObject("""{"supported":true,"items":[{"id":"tm1","kind":"movie","title":"Satan's Slaves","original":"Pengabdi Setan","year":2017,"minutes":106,"seasons":null,"imdb":6.5,
            "genres":["Horror"],"poster":"https://i/x.jpg","backdrop":"file:///etc","overview":"o","offers":[{"id":8,"name":"Netflix","kind":"sub","price":"","url":"https://www.netflix.com/title/1"},{"id":9,"name":"Viu","kind":"free","price":"","url":"intent://x"}]},{"id":"x"}]}"""))
        val t = r.items.single()
        assertEquals(listOf("Pengabdi Setan", "https://i/x.jpg", ""), listOf(t.original, t.poster, t.backdrop))
        assertEquals("", t.offers[1].url)
        assertTrue(t.free); assertFalse(t.series); assertTrue(r.covered)
        assertFalse(Discover.parseTitles(JSONObject("""{"supported":false,"items":[]}""")).covered)
        assertEquals(0.0, Discover.parseTitles(JSONObject("""{"items":[{"title":"a","imdb":null}]}""")).items[0].imdb)
    }

    @Test fun aServiceOpensItsOwnAppAtTheTitle() {
        assertEquals(Discover.Launch("com.netflix.ninja", "https://www.netflix.com/title/1"), Discover.appFor(8, "Netflix", "https://www.netflix.com/title/1", tv))
        assertEquals("com.amazon.amazonvideo.livingroom", Discover.appFor(119, "Amazon Prime Video", "https://app.primevideo.com/detail?gti=a", tv)?.pkg)
        assertEquals(Discover.Launch("id.wetv", ""), Discover.appFor(623, "WeTV", "https://wetv.vip/x", tv)) // unknown service: its app by name, never with the address
        assertNull(Discover.appFor(489, "Vidio", "https://www.vidio.com/x", tv))
        assertNull(Discover.appFor(1, "", "https://x", tv))
        assertNull(Discover.appFor(1899, "HBO Max", "https://play.hbomax.com/x", tv)) // "Max" is too short to be sure
        assertEquals("com.vidio.android.tv", Discover.storePkg(489, true))
        assertEquals("com.vidio.android", Discover.storePkg(489, false))
    }

    @Test fun anAddressThatIsNotTheServicesOwnNeverGoesAlong() {
        for (bad in listOf("https://netflix.com.evil.example/title/1", "http://www.netflix.com/title/1", "https://www.netflix.com@evil.example/", "javascript:1", "", "not a url"))
            assertEquals(Discover.Launch("com.netflix.ninja", ""), Discover.appFor(8, "Netflix", bad, tv), bad)
    }

    @Test fun lyricsWithTimesFollowTheSong() {
        val l = Discover.parseLyrics(JSONObject().put("synced", "[ar:Tulus]\n[00:13.24] Perjalanan\n[00:18.1][01:18.10] Bertemu\n[00:20] ").put("plain", "x"))
        assertTrue(l.timed)
        assertEquals(listOf(13240L, 18100L, 20000L, 78100L), l.lines.map { it.atMs })
        assertEquals(listOf(-1, 0, 0, 1, 2, 3), listOf(0L, 13240L, 18099L, 18100L, 30000L, 999999L).map { Discover.lineAt(l.lines, it) })
        val p = Discover.parseLyrics(JSONObject().put("synced", "").put("plain", "a\n\nb"))
        assertFalse(p.timed); assertEquals(listOf("a", "", "b"), p.lines.map { it.text })
        assertTrue(Discover.parseLyrics(JSONObject()).lines.isEmpty())
    }

    @Test fun asksTheServerAndTheTv() {
        val seen = mutableListOf<String>()
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        s.createContext("/") { x ->
            seen += x.requestURI.toString() + " " + x.requestBody.readBytes().toString(Charsets.UTF_8)
            val (code, body) = when {
                "watch" in x.requestURI.path -> 200 to """{"items":[{"title":"A"}]}"""
                x.requestURI.path == "/open" -> (if (x.requestHeaders.getFirst("Authorization") == "Bearer t") 409 else 401) to "{}"
                else -> 503 to "{}"
            }
            x.sendResponseHeaders(code, body.length.toLong()); x.responseBody.use { it.write(body.toByteArray()) }
        }
        s.start()
        try {
            val base = "http://127.0.0.1:${s.address.port}"
            assertEquals("A", Discover.titles(" satan's & co ", "ID", "id", base).items[0].title)
            assertEquals("/api/public/discover/watch?q=satan%27s+%26+co&country=ID&lang=id ", seen.last())
            assertFailsWith<java.io.IOException> { Discover.quotes(base) }
            val tvAt = "127.0.0.1:${s.address.port}"
            assertEquals("watch.not_on_tv", TvOpen.title(tvAt, "t", Discover.Offer(8, "Netflix", "sub", "", "https://www.netflix.com/title/1")))
            assertEquals("Netflix", org.json.JSONObject(seen.last().removePrefix("/open ")).getString("name"))
            assertEquals("pair.not_paired", TvOpen.song(tvAt, "wrong", "Tulus Hati-Hati di Jalan"))
            assertEquals("Tulus Hati-Hati di Jalan", org.json.JSONObject(seen.last().removePrefix("/open ")).getString("youtube"))
        } finally { s.stop(0) }
    }

    @Test fun moneyReadsLikeMoney() {
        fun q(id: String, p: Double, c: Double) = Discover.Quote(id, p, c)
        assertEquals(listOf("1 USD", "Rp18.421,40", "▲ +0,07%"), q("USD/IDR", 18421.3968, 0.0727).let { listOf(Money.name(it.id), Money.price(it, "id"), Money.percent(it, "id")) })
        assertEquals(listOf("IHSG", "5,189.21", "▼ −1.61%"), q("IHSG", 5189.205001, -1.606).let { listOf(Money.name(it.id), Money.price(it, "en"), Money.percent(it, "en")) })
        assertEquals("Rp869.266.586", Money.price(q("BTC/IDR", 869266586.04, 0.0), "id"))
        assertEquals("0%", Money.percent(q("SAR/IDR", 1.0, 0.0031), "id"))
    }
}
