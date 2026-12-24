package tech.kousozo.tahoetv.core

import java.io.DataInputStream
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.concurrent.BlockingQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.json.JSONObject

class MirrorTest {
    private fun ends(phoneToken: String = "t", tvToken: String = "t"): Pair<Mirror.Box, Mirror.Box> {
        val p = Mirror.Key(); val t = Mirror.Key()
        return p.box(t.offer, phoneToken, true)!! to t.box(p.offer, tvToken, false)!!
    }

    @Test fun bothEndsUnderstandEachOther() {
        val (phone, tv) = ends()
        val picture = ByteArray(60_000) { (it * 7).toByte() }
        for (n in 0..3) {
            val m = assertNotNull(tv.open(phone.seal(Mirror.PICTURE, 123_456_789_012 + n, picture)))
            assertEquals(Mirror.PICTURE, m.type); assertEquals(123_456_789_012 + n, m.time)
            assertContentEquals(picture, m.frame.copyOfRange(Mirror.Message.START, m.frame.size))
        }
        val back = assertNotNull(phone.open(tv.seal(Mirror.BYE, -1, "denied".toByteArray())))
        assertEquals("denied", back.text()); assertEquals(-1, back.time)
        assertEquals(0, assertNotNull(tv.open(phone.seal(Mirror.PING, 0))).size)
    }

    @Test fun nobodyElseCanReadOrJoin() {
        val (phone, _) = ends(); val (_, otherTv) = ends()
        val secret = "ruang keluarga".toByteArray()
        val sealed = phone.seal(Mirror.SHAPE, 1, secret)
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("ruang"))
        assertNull(otherTv.open(sealed), "another session's TV")
        val (p2, t2) = ends("token", "not the token")
        assertNull(t2.open(p2.seal(Mirror.SHAPE, 1, secret)), "a wrong token")
    }

    @Test fun changedRepeatedOrMissingMessagesDoNotOpen() {
        val (phone, tv) = ends()
        val a = phone.seal(Mirror.PICTURE, 1, byteArrayOf(1)); val b = phone.seal(Mirror.PICTURE, 2, byteArrayOf(2)); val c = phone.seal(Mirror.PICTURE, 3, byteArrayOf(3))
        assertNull(phone.open(a), "sent back to where it came from")
        assertNull(tv.open(a.copyOf().also { it[0] = (it[0] + 1).toByte() }), "changed")
        assertNotNull(tv.open(a))
        assertNull(tv.open(a), "repeated"); assertNull(tv.open(c), "one left out")
        assertNotNull(tv.open(b)); assertNotNull(tv.open(c))
        assertNull(tv.open(ByteArray(3)))
    }

    @Test fun strangeKeysAreRefused() {
        val k = Mirror.Key()
        val otherCurve = KeyPairGenerator.getInstance("EC").run { initialize(ECGenParameterSpec("secp384r1")); generateKeyPair() }
        val rsa = KeyPairGenerator.getInstance("RSA").run { initialize(1024); generateKeyPair() }
        for (bad in listOf("", "zz", "abc", "00".repeat(91), k.offer.dropLast(2), "0".repeat(5000), Mirror.hex(otherCurve.public.encoded), Mirror.hex(rsa.public.encoded)))
            assertNull(k.box(bad, "t", false), bad.take(20))
    }

    @Test fun theScreenKeepsItsShape() {
        assertEquals(576 to 1280, Mirror.fit(1080, 2400)); assertEquals(1280 to 576, Mirror.fit(2400, 1080))
        assertEquals(576 to 1280, Mirror.fit(1344, 2992)); assertEquals(1280 to 800, Mirror.fit(2560, 1600))
        assertEquals(480 to 800, Mirror.fit(480, 800)); assertEquals(16 to 1280, Mirror.fit(1, 4000))
    }

    private class Clock { var now = 0L }
    private fun Mirror.Queue.next(c: Clock) = take { c.now }!!

    @Test fun everythingGoesOutInOrderWhileTheWifiKeepsUp() {
        val q = Mirror.Queue(); val c = Clock()
        assertFalse(q.put(Mirror.PICTURE, 0, byteArrayOf(), c.now), "nothing to build on yet")
        assertTrue(q.put(Mirror.SHAPE, 0, byteArrayOf(), c.now))
        assertTrue(q.put(Mirror.KEY, 1, byteArrayOf(), c.now)); assertTrue(q.put(Mirror.SOUND, 1, byteArrayOf(), c.now)); assertTrue(q.put(Mirror.PICTURE, 2, byteArrayOf(), c.now))
        c.now = 20
        assertEquals("CKAP", (1..4).map { q.next(c).type }.joinToString(""))
        assertEquals(20, q.waited(c.now)); assertEquals(0, q.waited(c.now))
    }

    @Test fun latePicturesAreThrownAwayNotSentLate() {
        val q = Mirror.Queue(lateMs = 300, soundMs = 200); val c = Clock()
        q.put(Mirror.KEY, 1, byteArrayOf(), 0); q.put(Mirror.PICTURE, 2, byteArrayOf(), 100); q.put(Mirror.SOUND, 2, byteArrayOf(), 100)
        assertFalse(q.put(Mirror.PICTURE, 3, byteArrayOf(), 301), "the oldest has waited too long: start over")
        assertFalse(q.put(Mirror.PICTURE, 4, byteArrayOf(), 330))
        assertEquals(301, q.waited(330))
        assertTrue(q.put(Mirror.SHAPE, 5, byteArrayOf(), 340)); assertTrue(q.put(Mirror.KEY, 5, byteArrayOf(), 340)); assertTrue(q.put(Mirror.PICTURE, 6, byteArrayOf(), 350))
        c.now = 360 // the sound is 260 ms old by now
        assertEquals(listOf(Mirror.SHAPE to 5L, Mirror.KEY to 5L, Mirror.PICTURE to 6L), (1..3).map { q.next(c).let { i -> i.type to i.time } })
        q.put(Mirror.PICTURE, 7, byteArrayOf(), 360); q.restart()
        assertFalse(q.put(Mirror.PICTURE, 8, byteArrayOf(), 361))
        q.close(); assertNull(q.take { 0 })
    }

    @Test fun closingEndsAWait() {
        val q = Mirror.Queue(); var got: Any? = "waiting"
        val t = Thread { got = q.take { 0 } }.apply { start() }
        Thread.sleep(50); q.close(); t.join(2000)
        assertNull(got)
    }

    @Test fun lessPictureOnAWeakWifiAndMoreWhenItIsCalm() {
        val p = Mirror.Pace(top = 6_000_000, floor = 700_000); var now = 0L
        val start = p.bitrate
        assertFalse(p.tick(10, now)); now += 500
        assertTrue(p.tick(200, now)); assertTrue(p.bitrate < start)
        assertFalse(p.tick(200, now + 100), "one step at a time")
        repeat(20) { now += 1000; p.tick(400, now) }
        assertEquals(700_000, p.bitrate); assertTrue(p.weak)
        repeat(5) { now += 500; assertFalse(p.tick(5, now), "not yet") }
        repeat(100) { now += 500; p.tick(5, now) }
        assertEquals(6_000_000, p.bitrate, "all the way up again"); assertFalse(p.weak)
        repeat(20) { now += 500; assertFalse(p.tick(80, now), "in between: leave it") }
    }

    // ---- H.264

    /** What the rest of the SPS says after everything that was there before. */
    private fun restriction(sps: ByteArray, upTo: Int): List<Int> {
        val r = H264.Reader(H264.unescape(sps.copyOfRange(4, sps.size))); r.pos = upTo
        return listOf(r.u(1), r.u(1), r.ue(), r.ue(), r.ue(), r.ue(), r.ue(), r.ue(), r.u(1))
    }

    @Test fun anSpsWithoutExtraInformationSaysPicturesComeInOrder() {
        // baseline, level 3.1, 2 pictures kept, 576 × 1280
        val w = H264.Writer().apply { u(8, 0x67); u(8, 66); u(8, 0xC0); u(8, 31); ue(0); ue(0); ue(0); ue(2); ue(2); u(1, 0); ue(35); ue(79); u(1, 1); u(1, 1); u(1, 0) }
        val before = 24 + 8 + 1 + 1 + 1 + 3 + 3 + 1 + 11 + 13 + 1 + 1 + 1
        w.u(1, 0); w.u(1, 1) // no extra information, end
        val sps = byteArrayOf(0, 0, 0, 1) + H264.escape(w.done())
        val out = H264.inOrder(sps)
        val r = H264.Reader(H264.unescape(out.copyOfRange(4, out.size))); r.pos = before
        assertEquals(1, r.u(1)); assertEquals(0, r.u(8))
        assertEquals(listOf(1, 1, 0, 0, 15, 15, 0, 2, 1), restriction(out, before + 9))
        assertContentEquals(out, H264.inOrder(out), "twice is once")
    }

    @Test fun aRealSpsKeepsWhatItSaid() {
        // a 640 × 360 film: main profile with frame times, so also "00 00 03" inside
        val sps = byteArrayOf(0) + Mirror.unhex("000001674d4016eca05017fcb80880000003008000000f478b16cb")
        val out = H264.inOrder(sps)
        assertFalse(out.contentEquals(sps))
        assertContentEquals(sps.copyOf(20), out.copyOf(20))
        assertContentEquals(out, H264.inOrder(out), "twice is once")
        val bits = H264.unescape(out.copyOfRange(4, out.size)).size * 8
        assertTrue((0 until bits).any { at -> runCatching { restriction(out, at) }.getOrNull() == listOf(1, 1, 0, 0, 15, 15, 0, 4, 1) }, "no waiting for earlier pictures, 4 kept as before")
    }

    @Test fun anUnreadableSpsIsLeftAlone() {
        for (bad in listOf(byteArrayOf(0, 0, 0, 1), byteArrayOf(0, 0, 0, 1, 0x67), byteArrayOf(0, 0, 0, 1, 0x67, 66, 0, 31, 0, 0, 0, 0, 0, 0, 0, 0))) assertContentEquals(bad, H264.inOrder(bad))
        assertContentEquals(byteArrayOf(1, 2), H264.inOrder(byteArrayOf(1, 2)))
    }

    @Test fun settingsAreSplitIntoUnits() {
        val u = H264.units(Mirror.unhex("0000000167420000010568ce3c800000000168aabb"))
        assertEquals(listOf(7, 5, 8), u.map(H264::type))
        assertContentEquals(Mirror.unhex("000000016742"), u[0]); assertContentEquals(Mirror.unhex("0000000168aabb"), u[2])
        assertTrue(H264.units(ByteArray(0)).isEmpty()); assertTrue(H264.units(byteArrayOf(0, 0, 0, 1)).isEmpty())
        val body = byteArrayOf(0, 0, 0, 0, 1, 0, 0, 3, 5, 0, 0)
        assertContentEquals(body, H264.unescape(H264.escape(body)))
    }

    @Test fun aTvThatFallsBehindGetsNoMoreOldPictures() {
        val q = Mirror.Queue(lateMs = 350, stuckMs = 1000)
        fun sent(now: Long, n: Int) = List(n) { q.take { now }!!.type }
        assertTrue(q.put(Mirror.KEY, 1, ByteArray(1), 0)); assertTrue(q.put(Mirror.PING, 100, ByteArray(0), 0)); assertEquals(listOf(Mirror.KEY, Mirror.PING), sent(0, 2))
        assertTrue(q.put(Mirror.PING, 200, ByteArray(0), 500)); assertTrue(q.put(Mirror.PICTURE, 2, ByteArray(1), 900)); sent(900, 2)
        assertEquals(900, q.waited(900), "the TV is still busy with the first one: fewer bits")
        assertFalse(q.put(Mirror.PICTURE, 3, ByteArray(1), 1100), "it would be seen far too late"); assertFalse(q.put(Mirror.KEY, 4, ByteArray(1), 1200), "a whole one as well")
        q.answered(100)
        assertFalse(q.put(Mirror.PICTURE, 5, ByteArray(1), 1300), "it needs a whole one now"); assertTrue(q.put(Mirror.KEY, 6, ByteArray(1), 1400))
        q.answered(200); assertEquals(listOf(Mirror.KEY), sent(1400, 1))
        assertEquals(0, q.waited(1500)); assertTrue(q.put(Mirror.PICTURE, 7, ByteArray(1), 60_000))
    }

    private fun DataInputStream.head(): Map<String, String> = generateSequence { readLine().ifEmpty { null } }.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
    private fun DataInputStream.frame(): ByteArray {
        readUnsignedByte()
        val n = when (val short = readUnsignedByte() and 127) { 126 -> readUnsignedShort(); 127 -> readLong().toInt(); else -> short }
        val mask = ByteArray(4).also(::readFully)
        return ByteArray(n).also(::readFully).also { for (i in it.indices) it[i] = (it[i].toInt() xor mask[i and 3].toInt()).toByte() }
    }

    /** A TV that hears one message, says why it stops and hangs up at once. */
    private fun shortTempered(door: ServerSocket, heard: BlockingQueue<Mirror.Message>) = thread {
        lateinit var box: Mirror.Box
        door.accept().use { s ->
            val i = DataInputStream(s.getInputStream()); val h = i.head()
            val o = JSONObject(String(ByteArray(h.getValue("content-length").toInt()).also(i::readFully)))
            val key = Mirror.Key(); box = key.box(o.getString("pub"), "secret", false)!!
            val answer = JSONObject().put("id", "7").put("pub", key.offer).put("ask", true).put("fps", 60).toString()
            s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${answer.length}\r\nConnection: close\r\n\r\n$answer".toByteArray())
        }
        door.accept().use { s ->
            val i = DataInputStream(s.getInputStream()); val out = s.getOutputStream()
            val accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((i.head().getValue("sec-websocket-key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
            out.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray())
            heard += box.open(i.frame())!!
            val bye = box.seal(Mirror.BYE, 0, "no_answer".toByteArray())
            out.write(byteArrayOf(0x82.toByte(), bye.size.toByte()) + bye)
        }
    }

    @Test fun theTvMayHangUpWhileThePhoneStillTalks() {
        ServerSocket(0).use { door ->
            val heard = LinkedBlockingQueue<Mirror.Message>(); val told = LinkedBlockingQueue<String>()
            shortTempered(door, heard)
            val link = Mirror.Link("127.0.0.1:${door.localPort}", "secret", "HP")
            assertTrue(link.ask(1080, 2400), "the viewer has to allow it"); assertEquals(60, link.fps)
            link.connect { told += if (it == null) "over" else it.type + it.text() }
            link.send(Mirror.PING, 5)
            assertEquals(5, heard.poll(5, TimeUnit.SECONDS)?.time)
            assertEquals("Bno_answer", told.poll(5, TimeUnit.SECONDS)); assertEquals("over", told.poll(5, TimeUnit.SECONDS))
            repeat(3) { link.send(Mirror.PING, 6) } // nobody is there any more, and that is no reason to fall over
            assertNull(told.poll(200, TimeUnit.MILLISECONDS), "told once")
        }
    }
}
