package tech.kousozo.tahoetv.core

import java.net.HttpURLConnection
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShareServerTest {
    private val data = ByteArray(200_000) { (it * 31).toByte() }
    private fun share() = ShareServer(listOf(
        ShareServer.Item { ShareServer.Body(data.size.toLong(), "video/mp4") { from -> data.inputStream().apply { skip(from) } } },
        ShareServer.Item { throw java.io.IOException("gone") },
    ))
    private fun get(url: String, range: String? = null): Pair<HttpURLConnection, ByteArray> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 3000; c.readTimeout = 3000
        if (range != null) c.setRequestProperty("Range", range)
        val b = if (c.responseCode < 400) c.inputStream.use { it.readBytes() } else ByteArray(0)
        return c to b
    }

    @Test fun servesAFileWholeAndInParts() {
        val s = share()
        try {
            val base = "http://127.0.0.1:${s.port}/${s.key}/0"
            get(base).let { (c, b) -> assertEquals(200, c.responseCode); assertEquals("video/mp4", c.contentType); assertContentEquals(data, b) }
            get(base, "bytes=150000-").let { (c, b) ->
                assertEquals(206, c.responseCode); assertEquals("bytes 150000-199999/200000", c.getHeaderField("Content-Range"))
                assertContentEquals(data.copyOfRange(150_000, 200_000), b)
            }
            get(base, "bytes=10-19").let { (_, b) -> assertContentEquals(data.copyOfRange(10, 20), b) }
            assertEquals(416, get(base, "bytes=200000-").first.responseCode)
        } finally { s.close() }
    }

    @Test fun givesNothingElse() {
        val s = share()
        try {
            for (p in listOf("/", "/0", "/${"0".repeat(32)}/0", "/${s.key}/2", "/${s.key}/-1", "/${s.key}/../0", "/${s.key}"))
                assertEquals(404, get("http://127.0.0.1:${s.port}$p").first.responseCode, p)
            assertEquals(410, get("http://127.0.0.1:${s.port}/${s.key}/1").first.responseCode)
        } finally { s.close() }
        assertTrue(runCatching { get("http://127.0.0.1:${s.port}/${s.key}/0") }.isFailure, "still answering after close")
        assertFalse(share().also { it.close() }.key == s.key)
    }

    @Test fun ranges() {
        assertEquals(0L to 99L, ShareServer.range(null, 100))
        assertEquals(5L to 99L, ShareServer.range("bytes=5-", 100))
        assertEquals(90L to 99L, ShareServer.range("bytes=-10", 100))
        assertEquals(0L to 99L, ShareServer.range("bytes=0-500", 100))
        for (bad in listOf("bytes=100-", "bytes=9-3", "bytes=-", "items=0-1")) assertNull(ShareServer.range(bad, 100), bad)
    }

    @Test fun theTvOnlyReadsFromThePhoneThatAsked() {
        val k = "0123456789abcdef".repeat(2)
        assertEquals("http://192.168.1.7:40123/$k/", TvShow.base("192.168.1.7", 40123, k))
        assertNull(TvShow.base("8.8.8.8", 40123, k))
        assertNull(TvShow.base("192.168.1.7", 80, k))
        assertNull(TvShow.base("192.168.1.7", 40123, "../../x"))
    }

    @Test fun startsAndReadsTheTv() {
        val seen = java.util.concurrent.LinkedBlockingQueue<String>()
        val tv = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        tv.createContext("/") { x ->
            seen += "${x.requestMethod} ${x.requestURI} ${x.requestHeaders.getFirst("Authorization")} ${x.requestBody.readBytes().toString(Charsets.UTF_8)}"
            val (code, b) = when { x.requestURI.path == "/show/control" -> 403 to "{}"; x.requestMethod == "GET" -> 200 to """{"key":"k","active":true,"index":1,"playing":true,"pos":5000,"dur":9000}"""; else -> 200 to "{}" }
            x.sendResponseHeaders(code, b.length.toLong()); x.responseBody.use { it.write(b.toByteArray()) }
        }
        tv.start()
        val s = share()
        try {
            val t = TvShow("127.0.0.1:${tv.address.port}", "tok")
            t.start(s, listOf(true, false), 1)
            val sent = seen.poll()!!
            assertTrue(sent.startsWith("POST /show Bearer tok ") && s.key in sent && "[true,false]" in sent, sent)
            assertEquals(TvShow.State("k", true, 1, true, false, 5000, 9000, ""), t.state())
            assertEquals("show.err_kids", (runCatching { t.control("stop") }.exceptionOrNull() as TvShow.Refused).code)
        } finally { s.close(); tv.stop(0) }
    }

    @Test fun aTvAddressBecomesAUrl() {
        for ((host, url) in listOf("192.168.1.5" to "http://192.168.1.5:8765", "192.168.1.5:9000" to "http://192.168.1.5:9000",
            "fe80::1" to "http://[fe80::1]:8765", "[fe80::1]" to "http://[fe80::1]:8765", "[fe80::1]:9000" to "http://[fe80::1]:9000")) {
            assertEquals(url, TvLink.httpBase(host))
            assertEquals("ws" + url.removePrefix("http") + "/ws", TvLink.wsBase(host))
        }
    }
}
