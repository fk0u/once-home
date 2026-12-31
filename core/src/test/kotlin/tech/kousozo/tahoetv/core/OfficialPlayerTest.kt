package tech.kousozo.tahoetv.core

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfficialPlayerTest {
    @BeforeTest @AfterTest fun clean() = SourceHealth.resetForTest()

    private fun ch(url: String, key: String? = null) = M3u.Channel("Trans TV", url, null, null, drmType = key?.let { "com.widevine.alpha" }, drmKey = key)
    private val free = ch("https://a.example/live.m3u8")
    private val licensed = ch("https://b.example/index.mpd", "https://licence.example/x")
    private val page = OfficialPlayer.page("Trans TV")!!

    @Test fun `every spelling of a channel finds its page`() {
        for (n in listOf("Trans TV", "TransTV", "TransTV HD", "TRANS TV (720p)")) assertEquals(page, OfficialPlayer.page(n), n)
        assertEquals("https://m.rctiplus.com/tv/rcti", OfficialPlayer.page("RCTI R+"))
        assertEquals("https://m.rctiplus.com/tv/mnctv", OfficialPlayer.page("MNC TV (R+)"))
        assertEquals("https://m.rctiplus.com/tv/gtv", OfficialPlayer.page("GTV"))
        assertNull(OfficialPlayer.page("SCTV"))
        assertTrue(OfficialPlayer.isPage(page))
        assertFalse(OfficialPlayer.isPage("https://m.rctiplus.com/"))
    }

    @Test fun `it comes after what may play and before what does not`() {
        assertEquals(listOf(free.url, licensed.url, page), OfficialPlayer.place("Trans TV", listOf(free, licensed), emptySet()).map { it.url })
        assertEquals(listOf(free.url, page, licensed.url), OfficialPlayer.place("Trans TV", listOf(free, licensed), setOf(licensed.url)).map { it.url })
        SourceHealth.report(free.url, false)
        assertEquals(listOf(page, licensed.url, free.url), OfficialPlayer.place("Trans TV", listOf(licensed, free), setOf(licensed.url)).map { it.url })
    }

    @Test fun `a thumbnail-sized picture never goes before the official player`() {
        val tiny = ch("https://dsgtq5sngxkde.cloudfront.net/transtv/index.m3u8")
        SourceHealth.report(tiny.url, true) // it answers, and it plays
        assertEquals(listOf(page, tiny.url), OfficialPlayer.place("Trans TV", listOf(tiny), emptySet()).map { it.url })
        assertEquals(listOf(free.url, tiny.url), SourceHealth.order(listOf(tiny, free)).map { it.url })
        assertFalse(LocalTv.isDeprioritizedSource("https://dsgtq5sngxkde.cloudfront.net/tv5/index.m3u8"))
        // any other address, once its best quality is known
        SourceHealth.reportMetrics(free.url, StreamSelector.Metrics(live = true, latencyMs = 100, height = 90))
        assertEquals(listOf(page, free.url), OfficialPlayer.place("Trans TV", listOf(free), emptySet()).map { it.url })
        SourceHealth.reportMetrics(free.url, StreamSelector.Metrics(live = true, latencyMs = 100, height = 720))
        assertEquals(listOf(free.url, page), OfficialPlayer.place("Trans TV", listOf(free), emptySet()).map { it.url })
    }

    @Test fun `RCTI+ stations try every direct source first, also one that just failed`() {
        val rcti = OfficialPlayer.page("MNCTV")!!
        SourceHealth.report(free.url, false)
        assertEquals(listOf(free.url, rcti, licensed.url), OfficialPlayer.place("MNCTV", listOf(free, licensed), setOf(licensed.url)).map { it.url })
        SourceHealth.ban(free.url)
        assertEquals(listOf(rcti, free.url), OfficialPlayer.place("MNCTV", listOf(free), emptySet()).map { it.url })
    }

    @Test fun `a page that failed goes last, and other channels keep their order`() {
        SourceHealth.report(page, false)
        assertEquals(listOf(free.url, licensed.url, page), OfficialPlayer.place("Trans TV", listOf(free, licensed), setOf(licensed.url)).map { it.url })
        assertEquals(listOf(free), OfficialPlayer.place("SCTV", listOf(free), emptySet()))
        assertEquals(listOf(page), OfficialPlayer.place("Trans TV", emptyList(), emptySet()).map { it.url })
    }

    @Test fun `the quality hook runs on Detik's page only and keeps automatic quality`() {
        assertTrue("detik\\.com" in OfficialPlayer.BEST_JS)
        assertTrue("abrBandWidthUpFactor=0.95" in OfficialPlayer.BEST_JS)
        assertFalse("Level" in OfficialPlayer.BEST_JS) // a level set by hand would fix the quality for good
    }

    @Test fun `the TV web app lists the same pages`() {
        val js = java.io.File("../webos/app/js/lib.js").readText()
        for (n in listOf("Trans TV", "Trans7", "RCTI", "MNCTV", "GTV", "iNews")) assertTrue(OfficialPlayer.page(n)!! in js, n)
    }
}
