package tech.kousozo.tahoetv.core

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DlnaTest {
    private class Tv : Dlna.Player {
        val said = ArrayList<String>(); var now = Dlna.Now.NOTHING; var vol = 30; var quiet = false; var kids = false; var last: Dlna.Item? = null
        override fun open(i: Dlna.Item): Boolean { if (kids) return false; said += "open ${i.url}"; last = i; now = Dlna.Now.PLAYING; return true }
        override fun play() { said += "play"; now = Dlna.Now.PLAYING }
        override fun pause() { said += "pause"; now = Dlna.Now.PAUSED }
        override fun end() { said += "stop"; now = Dlna.Now.NOTHING }
        override fun seek(ms: Long) { said += "seek $ms" }
        override fun state() = Dlna.State(now, 65_000, 3_725_000)
        override fun volume() = vol
        override fun volume(v: Int) { vol = v }
        override fun muted() = quiet
        override fun mute(on: Boolean) { quiet = on }
    }

    private fun free() = DatagramSocket(0).use { it.localPort }
    private fun with(tv: Tv = Tv(), run: (Dlna, Tv) -> Unit) {
        val d = Dlna("0b0c", { "Ruang <Tengah> & TV" }, tv, 0, free())
        assertTrue(d.start()); try { run(d, tv) } finally { d.stop() }
    }

    private fun ask(d: Dlna, raw: String): String = Socket("127.0.0.1", d.at).use { s -> s.soTimeout = 5000; s.getOutputStream().apply { write(raw.toByteArray()); flush() }; String(s.getInputStream().readBytes()) }
    private fun act(d: Dlna, name: String, args: String = "", service: String = "AVTransport"): String {
        val b = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body><u:$name xmlns:u=\"urn:schemas-upnp-org:service:$service:1\"><InstanceID>0</InstanceID>$args</u:$name></s:Body></s:Envelope>"
        return ask(d, "POST /do/$service HTTP/1.1\r\nHost: tv\r\nSOAPACTION: \"urn:schemas-upnp-org:service:$service:1#$name\"\r\nContent-Length: ${b.toByteArray().size}\r\n\r\n$b")
    }
    private fun xml(answer: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(answer.substringAfter("\r\n\r\n").byteInputStream())

    private val about = Dlna.esc("<DIDL-Lite xmlns:dc=\"x\" xmlns:upnp=\"y\"><item id=\"1\"><dc:title>Liburan &amp; Pantai</dc:title><dc:creator>Sari</dc:creator><upnp:class>object.item.videoItem</upnp:class><res protocolInfo=\"http-get:*:video/mp4:*\">x</res></item></DIDL-Lite>")

    @Test fun anAppFindsTheTvAndReadsItsPapers() = with { d, _ ->
        val port = Dlna::class.java.getDeclaredField("ssdp").apply { isAccessible = true }.getInt(d)
        fun search(st: String): List<String> = DatagramSocket().use { s ->
            s.soTimeout = 700
            val q = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: $st\r\n\r\n".toByteArray()
            s.send(DatagramPacket(q, q.size, InetAddress.getByName("127.0.0.1"), port))
            generateSequence { val p = DatagramPacket(ByteArray(2048), 2048); try { s.receive(p); String(p.data, 0, p.length) } catch (e: java.net.SocketTimeoutException) { null } }.toList()
        }
        val one = search("urn:schemas-upnp-org:device:MediaRenderer:1")
        assertEquals(1, one.size); assertEquals("http://127.0.0.1:${d.at}/dlna.xml", Dlna.header(one[0], "LOCATION"))
        assertEquals("uuid:0b0c::urn:schemas-upnp-org:device:MediaRenderer:1", Dlna.header(one[0], "USN"))
        assertEquals(6, search("ssdp:all").size); assertEquals(0, search("urn:schemas-upnp-org:device:Printer:1").size)
        val paper = xml(ask(d, "GET /dlna.xml HTTP/1.1\r\nHost: tv\r\n\r\n"))
        assertEquals("Ruang <Tengah> & TV", paper.getElementsByTagName("friendlyName").item(0).textContent)
        val urls = paper.getElementsByTagName("SCPDURL"); assertEquals(3, urls.length)
        for (i in 0 until 3) { // every argument names a variable that is there, or strict apps refuse the TV
            val s = xml(ask(d, "GET ${urls.item(i).textContent} HTTP/1.1\r\nHost: tv\r\n\r\n"))
            val names = s.getElementsByTagName("stateVariable").let { l -> (0 until l.length).map { (l.item(it) as org.w3c.dom.Element).getElementsByTagName("name").item(0).textContent } }
            val used = s.getElementsByTagName("relatedStateVariable").let { l -> (0 until l.length).map { l.item(it).textContent } }
            assertTrue(names.containsAll(used)); assertEquals(names.size, names.toSet().size)
        }
    }

    @Test fun aFilmIsSentPlayedPausedMovedAndStopped() = with { d, tv ->
        assertTrue("NO_MEDIA_PRESENT" in act(d, "GetTransportInfo")); assertTrue("<errorCode>701<" in act(d, "Play", "<Speed>1</Speed>"))
        assertTrue(act(d, "SetAVTransportURI", "<CurrentURI>http://192.168.1.5:8080/a%20b.mp4?x=1&amp;y=2</CurrentURI><CurrentURIMetaData>$about</CurrentURIMetaData>").startsWith("HTTP/1.1 200"))
        assertTrue(tv.said.isEmpty(), "nothing before play"); assertTrue(">STOPPED<" in act(d, "GetTransportInfo"))
        act(d, "Play", "<Speed>1</Speed>")
        assertEquals(listOf("open http://192.168.1.5:8080/a%20b.mp4?x=1&y=2"), tv.said)
        assertEquals("Liburan & Pantai", tv.last!!.title); assertEquals("Sari", tv.last!!.artist); assertEquals("video", tv.last!!.kind); assertEquals("video/mp4", tv.last!!.mime)
        val p = act(d, "GetPositionInfo"); assertTrue("<RelTime>0:01:05</RelTime>" in p && "<TrackDuration>1:02:05</TrackDuration>" in p)
        act(d, "Pause"); assertTrue("PAUSED_PLAYBACK" in act(d, "GetTransportInfo")); act(d, "Play", "<Speed>1</Speed>")
        act(d, "Seek", "<Unit>REL_TIME</Unit><Target>00:10:30.500</Target>"); assertTrue("<errorCode>710<" in act(d, "Seek", "<Unit>TRACK_NR</Unit><Target>1</Target>"))
        act(d, "Stop"); assertTrue(">STOPPED<" in act(d, "GetTransportInfo")); act(d, "Play", "<Speed>1</Speed>")
        assertEquals(listOf("pause", "play", "seek 630500", "stop", "open http://192.168.1.5:8080/a%20b.mp4?x=1&y=2"), tv.said.drop(1))
        act(d, "SetAVTransportURI", "<CurrentURI>http://192.168.1.5:8080/2.mp4</CurrentURI><CurrentURIMetaData/>")
        assertEquals("open http://192.168.1.5:8080/2.mp4", tv.said.last(), "the next one starts by itself while one is playing")
        tv.now = Dlna.Now.NOTHING; assertTrue(">STOPPED<" in act(d, "GetTransportInfo"), "Back was pressed at the TV")
    }

    @Test fun theVolumeAndWhatTheTvCanPlay() = with { d, tv ->
        act(d, "SetVolume", "<Channel>Master</Channel><DesiredVolume>140</DesiredVolume>", "RenderingControl"); assertEquals(100, tv.vol)
        assertTrue("<CurrentVolume>100<" in act(d, "GetVolume", "<Channel>Master</Channel>", "RenderingControl"))
        act(d, "SetMute", "<Channel>Master</Channel><DesiredMute>1</DesiredMute>", "RenderingControl"); assertTrue(tv.quiet)
        assertTrue("http-get:*:video/mp4:*" in act(d, "GetProtocolInfo", service = "ConnectionManager"))
    }

    @Test fun whatDoesNotBelongHereIsRefused() = with { d, tv ->
        for (u in listOf("file:///sdcard/a.mp4", "ftp://192.168.1.5/a.mp4", "", "content://x/1")) assertTrue("<errorCode>716<" in act(d, "SetAVTransportURI", "<CurrentURI>$u</CurrentURI>"), u)
        assertTrue("<errorCode>401<" in act(d, "Record")); assertTrue(ask(d, "GET /../x HTTP/1.1\r\n\r\n").startsWith("HTTP/1.1 404"))
        val b = "<Play/>"; assertTrue("<errorCode>401<" in ask(d, "POST /do/AVTransport HTTP/1.1\r\nContent-Type: text/plain\r\nContent-Length: ${b.length}\r\n\r\n$b"), "a form of some web page")
        assertEquals("", ask(d, "POST /do/AVTransport HTTP/1.1\r\nContent-Length: 99999999\r\n\r\n"))
        assertTrue(ask(d, "SUBSCRIBE /on/AVTransport HTTP/1.1\r\nCALLBACK: <http://192.168.77.1/x>\r\nNT: upnp:event\r\n\r\n").startsWith("HTTP/1.1 412"), "events go back to the asker only")
        tv.kids = true; act(d, "SetAVTransportURI", "<CurrentURI>http://192.168.1.5/a.mp4</CurrentURI>"); assertTrue("<errorCode>701<" in act(d, "Play", "<Speed>1</Speed>")); assertTrue(tv.said.isEmpty())
    }

    @Test fun anAppIsToldWhatHappensAtTheTv() = with { d, tv ->
        ServerSocket(0).use { door ->
            val heard = LinkedBlockingQueue<String>()
            Thread { try { while (true) door.accept().use { s ->
                s.soTimeout = 3000; val i = s.getInputStream(); val b = StringBuilder()
                while (true) { b.append(i.read().toChar()); val n = Dlna.header(b.toString(), "CONTENT-LENGTH")?.toIntOrNull(); if ("\r\n\r\n" in b && n != null && b.length == b.indexOf("\r\n\r\n") + 4 + n) break }
                heard += b.toString(); s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".toByteArray())
            } } catch (e: java.io.IOException) { } }.apply { isDaemon = true }.start()
            val r = ask(d, "SUBSCRIBE /on/AVTransport HTTP/1.1\r\nCALLBACK: <http://127.0.0.1:${door.localPort}/cb?a=1>\r\nNT: upnp:event\r\nTIMEOUT: Second-1800\r\n\r\n")
            val sid = assertNotNull(Dlna.header(r, "SID"))
            val first = assertNotNull(heard.poll(5, TimeUnit.SECONDS)); assertTrue(first.startsWith("NOTIFY /cb?a=1 HTTP/1.1")); assertEquals(sid, Dlna.header(first, "SID")); assertEquals("0", Dlna.header(first, "SEQ"))
            assertTrue("NO_MEDIA_PRESENT" in Dlna.arg(first, "LastChange")!!)
            act(d, "SetAVTransportURI", "<CurrentURI>http://192.168.1.5/a.mp4</CurrentURI>"); assertTrue("STOPPED" in heard.poll(5, TimeUnit.SECONDS)!!)
            act(d, "Play", "<Speed>1</Speed>"); assertTrue("PLAYING" in heard.poll(5, TimeUnit.SECONDS)!!)
            tv.now = Dlna.Now.PAUSED; d.changed(); d.changed(); val p = heard.poll(5, TimeUnit.SECONDS)!!; assertTrue("PAUSED_PLAYBACK" in p); assertEquals("3", Dlna.header(p, "SEQ"))
            assertNull(heard.poll(300, TimeUnit.MILLISECONDS), "the same is not said twice")
            assertTrue(ask(d, "SUBSCRIBE /on/AVTransport HTTP/1.1\r\nSID: $sid\r\nTIMEOUT: Second-1800\r\n\r\n").startsWith("HTTP/1.1 200"))
            ask(d, "UNSUBSCRIBE /on/AVTransport HTTP/1.1\r\nSID: $sid\r\n\r\n"); tv.now = Dlna.Now.PLAYING; d.changed(); assertNull(heard.poll(300, TimeUnit.MILLISECONDS))
        }
    }

    @Test fun whatIsSentIsRecognised() {
        fun k(u: String, a: String = "") = Dlna.item(u, a)?.let { "${it.kind} ${it.mime}" }
        assertEquals("audio audio/mpeg", k("http://1.2.3.4/x.mp3")); assertEquals("image image/jpeg", k("http://1.2.3.4/x.JPG?w=2")); assertEquals("video application/vnd.apple.mpegurl", k("https://a.b/live.m3u8"))
        assertEquals("audio ", k("http://1.2.3.4:90/item/7", "<upnp:class>object.item.audioItem.musicTrack</upnp:class>")); assertEquals("video ", k("http://1.2.3.4/7"))
        assertEquals("video video/mp4", k("http://1.2.3.4/7", "<res size=\"1\" protocolInfo=\"http-get:*:video/mp4:DLNA.ORG_OP=01\">u</res>"))
        assertEquals("Pantai Kuta 2", Dlna.item("http://1.2.3.4/Pantai%20Kuta%202.mp4", "")!!.title); assertEquals("", Dlna.item("http://1.2.3.4/8f7a.mp4", "")!!.title)
        assertEquals("https://youtu.be/abc?t=5", Dlna.shared("Lihat ini: https://youtu.be/abc?t=5.")!!.url); assertEquals("", Dlna.shared("https://youtu.be/abc")!!.mime)
        assertEquals("https://contoh.id/a/film.mp4", Dlna.shared("contoh.id/a/film.mp4")!!.url); assertEquals("video/mp4", Dlna.shared(" contoh.id/a/film.mp4 ")!!.mime)
        for (no in listOf("", "halo semua", "file:///etc/passwd", "javascript:alert(1)", "intent://x#Intent;end")) assertNull(Dlna.shared(no), no)
        assertEquals(3_600_000L, Dlna.millis("1:00:00")); assertNull(Dlna.millis("NOT_IMPLEMENTED")); assertNull(Dlna.millis("0:70:00")); assertEquals("A<b>&\"é", Dlna.plain("A&lt;b&gt;&amp;&quot;&#233;"))
    }
}
