package tech.kousozo.tahoetv.core

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What is left of the channel list when the servers stop answering, or answer with something else (reported: after an
 *  update every channel was gone and only ONCE's own stayed). */
class PlaylistCacheTest {
    private val good = "#EXTM3U\n#EXTINF:-1,TVRI\nhttps://a.example/tvri.m3u8\n#EXTINF:-1,RTV\nhttps://a.example/rtv.m3u8\n"
    private val blockPage = "<!DOCTYPE html><html><body>Internet Positif</body></html>"
    private lateinit var server: HttpServer
    private lateinit var dir: File
    @Volatile private var body = good
    @Volatile private var code = 200
    private val url get() = "http://127.0.0.1:${server.address.port}/live.m3u"

    @BeforeTest fun up() {
        dir = Files.createTempDirectory("once-lists").toFile()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { x -> val b = body.toByteArray(); x.sendResponseHeaders(code, b.size.toLong()); x.responseBody.use { it.write(b) } }
        server.start()
        Sources.initCache(File(dir, "cache"))
    }

    @AfterTest fun down() { server.stop(0); Sources.memCache.clear(); dir.deleteRecursively() }

    /** A new process: nothing in memory, only what is on disk. */
    private fun restart() = Sources.memCache.clear()

    @Test fun aBlockPageDoesNotReplaceTheSavedList() {
        assertEquals(2, Sources.loadSource(url).size)
        body = blockPage
        assertEquals(2, Sources.loadSource(url, forceRefresh = true).size, "the daily refresh got a page that is no playlist")
        restart()
        assertEquals(2, Sources.loadSource(url).size, "after a restart")
    }

    @Test fun aBlockPageIsAskedAgainNextTime() {
        body = blockPage
        assertEquals(0, Sources.loadSource(url).size)
        body = good
        assertEquals(2, Sources.loadSource(url).size, "an empty answer must not be remembered")
    }

    @Test fun ownListOutlivesAClearedCache() {
        Sources.initCache(File(dir, "cache"), File(dir, "files"))
        assertEquals(2, Sources.own(listOf(url))?.size)
        File(dir, "cache").deleteRecursively() // the phone's installer trims caches when the TV is nearly full; so does Android
        restart(); code = 503; body = ""
        assertEquals(2, Sources.own(listOf(url))?.size)
    }
}
