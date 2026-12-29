package tech.kousozo.tahoetv.core

import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tech.kousozo.tahoetv.core.TvRemote.num
import tech.kousozo.tahoetv.core.TvRemote.sub

/** [TvRemote] against a TV's remote service made of the same messages: TLS both ways, the code on the screen, then keys. */
class TvRemoteTest {
    /** Knows the remotes whose code was right, like the service on a TV. */
    private class FakeTv(private val tls: Array<String>) : AutoCloseable {
        private val me = TV
        private val known = CopyOnWriteArrayList<X509Certificate>()
        val codes = LinkedBlockingQueue<String>()
        val keys = LinkedBlockingQueue<Pair<Long, Long>>()
        val pongs = LinkedBlockingQueue<Long>()
        val names = LinkedBlockingQueue<String>()
        val features = LinkedBlockingQueue<Long>()
        private val pair = listen(false) { pairing(it) }
        private val key = listen(true) { keys(it) }
        val pairPort get() = pair.localPort
        val keyPort get() = key.localPort

        fun forget() = known.clear()

        private fun listen(onlyKnown: Boolean, talk: (SSLSocket) -> Unit): SSLServerSocket {
            val ks = KeyStore.getInstance("PKCS12").apply { load(null); setKeyEntry("tv", me.key, CharArray(0), arrayOf(me.cert)) }
            val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, CharArray(0)) }.keyManagers
            val tm = object : X509TrustManager {
                override fun checkServerTrusted(c: Array<X509Certificate>, t: String) = Unit
                override fun checkClientTrusted(c: Array<X509Certificate>, t: String) { if (onlyKnown && c[0] !in known) throw java.security.cert.CertificateException("unknown remote") }
                override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
            }
            val s = SSLContext.getInstance("TLS").apply { init(km, arrayOf(tm), null) }.serverSocketFactory.createServerSocket(0, 5, InetAddress.getLoopbackAddress()) as SSLServerSocket
            s.needClientAuth = true; s.enabledProtocols = tls
            thread(isDaemon = true) { while (!s.isClosed) { val c = runCatching { s.accept() as SSLSocket }.getOrNull() ?: break; thread(isDaemon = true) { runCatching { c.use(talk) } } } }
            return s
        }

        private fun ok() = TvRemote.Out().num(1, 2).num(2, 200)
        private fun bare(k: RSAPublicKey) = listOf(k.modulus, k.publicExponent).map { it.toByteArray().dropWhile { b -> b == 0.toByte() }.toByteArray() }

        private fun pairing(s: SSLSocket) {
            val i = DataInputStream(s.inputStream)
            fun hear() = TvRemote.parse(TvRemote.read(i)).also { assertEquals(200L, it.num(2)); assertEquals(2L, it.num(1)) }
            val ask = hear().sub(10)!!
            assertEquals("atvremote", String(ask[1]!![0] as ByteArray)); names += String(ask[2]!![0] as ByteArray)
            TvRemote.send(s, ok().sub(11, TvRemote.Out().text(1, "TV")))
            assertEquals(1L, hear().sub(20)!!.num(3))
            TvRemote.send(s, ok().sub(20, TvRemote.Out().sub(2, TvRemote.Out().num(1, 3).num(2, 6)).num(3, 2)))
            assertEquals(6L, hear().sub(30)!!.sub(1)!!.num(2))
            val client = s.session.peerCertificates[0] as X509Certificate
            val nonce = byteArrayOf(0x4D, 0xE9.toByte())
            val sum = MessageDigest.getInstance("SHA-256").apply { (bare(client.publicKey as RSAPublicKey) + bare(me.cert.publicKey as RSAPublicKey)).forEach(::update); update(nonce) }.digest()
            codes += Mirror.hex(byteArrayOf(sum[0]) + nonce).uppercase()
            TvRemote.send(s, ok().sub(31, TvRemote.Out()))
            val said = hear().sub(40)!![1]!![0] as ByteArray
            if (said.contentEquals(sum)) { known += client; TvRemote.send(s, ok().sub(41, TvRemote.Out().raw(1, sum))) }
            else TvRemote.send(s, TvRemote.Out().num(1, 2).num(2, 402))
        }

        private fun keys(s: SSLSocket) {
            val i = DataInputStream(s.inputStream)
            TvRemote.send(s, TvRemote.Out().sub(1, TvRemote.Out().num(1, 2 + 1 + 4 + 32 + 64 + 512).sub(2, TvRemote.Out().text(1, "TV"))))
            features += TvRemote.parse(TvRemote.read(i)).sub(1)!!.num(1)!!
            TvRemote.send(s, TvRemote.Out().sub(2, TvRemote.Out()))
            assertNotNull(TvRemote.parse(TvRemote.read(i)).sub(2))
            TvRemote.send(s, TvRemote.Out().sub(40, TvRemote.Out().num(1, 1)))
            TvRemote.send(s, TvRemote.Out().sub(50, TvRemote.Out().num(7, 12))) // news nobody asked for
            TvRemote.send(s, TvRemote.Out().sub(8, TvRemote.Out().num(1, 300)))
            while (true) {
                val m = TvRemote.parse(TvRemote.read(i))
                m.sub(9)?.let { pongs += it.num(1)!!; Thread.sleep(50); TvRemote.send(s, TvRemote.Out().sub(8, TvRemote.Out().num(1, 301))) }
                m.sub(10)?.let { keys += it.num(1)!! to it.num(2)!! }
            }
        }

        override fun close() { pair.close(); key.close() }
    }

    private companion object { // making a key takes a while
        val TV = TvRemote.Identity.make("atvremote/TV")
        val ONCE = TvRemote.Identity.make("ONCE")
        val STRANGER = TvRemote.Identity.make("ONCE")
    }

    private val tvs = ArrayList<FakeTv>()
    private fun tv(vararg tls: String = arrayOf("TLSv1.2")) = FakeTv(arrayOf(*tls)).also { tvs += it }
    @AfterTest fun off() = tvs.forEach { it.close() }

    private fun <T> LinkedBlockingQueue<T>.next() = assertNotNull(poll(5, TimeUnit.SECONDS))

    private fun paired(tv: FakeTv): Pair<TvRemote.Identity, String> {
        val p = TvRemote.Pairing.start(ONCE, "ONCE", "127.0.0.1", tv.pairPort)
        assertEquals(TvRemote.Typed.RIGHT, p.type(" " + tv.codes.next().lowercase()))
        return ONCE to p.pin
    }

    @Test fun theCodeOnTheScreenOpensTheKeys() {
        for (tls in listOf("TLSv1.2", "TLSv1.3")) {
            val tv = tv(tls)
            val (me, pin) = paired(tv)
            assertEquals("ONCE", tv.names.next())
            val again = assertNotNull(TvRemote.Identity.load(me.save())) // after a restart of the TV
            TvRemote.Link(again, pin, "127.0.0.1", tv.keyPort).use { l ->
                assertEquals(1L + 2 + 32 + 64 + 512, tv.features.next()) // without the keyboard, though the TV offers it
                l.key(20); l.key(23, TvRemote.DOWN); l.key(23, TvRemote.UP); l.key(166)
                assertEquals(listOf(20L to 3L, 23L to 1L, 23L to 2L, 166L to 3L), List(4) { tv.keys.next() })
                assertEquals(300L, tv.pongs.next())
                assertTrue(l.open)
            }
        }
    }

    @Test fun withoutTheCodeThereAreNoKeys() {
        for (tls in listOf("TLSv1.2", "TLSv1.3")) {
            val tv = tv(tls)
            val (me, pin) = paired(tv)
            assertFailsWith<TvRemote.Unpaired> { TvRemote.Link(STRANGER, pin, "127.0.0.1", tv.keyPort) }
            tv.forget() // taken off the list in the TV's settings
            assertFailsWith<TvRemote.Unpaired> { TvRemote.Link(me, pin, "127.0.0.1", tv.keyPort) }
        }
        assertTrue(tvs.all { it.keys.isEmpty() })
    }

    @Test fun anotherServiceOnThatPortIsNotTrusted() {
        val (me, _) = paired(tv())
        val other = tv(); val (_, otherPin) = paired(other)
        assertFailsWith<TvRemote.Unpaired> { TvRemote.Link(me, otherPin.reversed(), "127.0.0.1", other.keyPort) }
    }

    @Test fun aTypoCostsNothingUntilTheThird() {
        val tv = tv()
        val p = TvRemote.Pairing.start(ONCE, "ONCE", "127.0.0.1", tv.pairPort)
        val code = tv.codes.next()
        fun typo(by: Int) = "%02X".format((code.substring(0, 2).toInt(16) + by) and 255) + code.substring(2)
        listOf("", "12345", "12345G", "1234567").forEach { assertEquals(TvRemote.Typed.WRONG, p.type(it)) }
        assertEquals(TvRemote.Typed.WRONG, p.type(typo(1))); assertEquals(TvRemote.Typed.WRONG, p.type(typo(2)))
        assertEquals(TvRemote.Typed.OVER, p.type(typo(3)))
        assertEquals(TvRemote.Typed.OVER, p.type(code)) // that code is gone from the screen
        val q = TvRemote.Pairing.start(ONCE, "ONCE", "127.0.0.1", tv.pairPort)
        assertEquals(TvRemote.Typed.WRONG, q.type(typo(1).lowercase()).also { q.close() })
    }

    @Test fun aLineNobodyUsesHangsUp() {
        val tv = tv()
        val (me, pin) = paired(tv)
        val l = TvRemote.Link(me, pin, "127.0.0.1", tv.keyPort, idleMs = 200)
        val until = System.currentTimeMillis() + 5000
        while (l.open && System.currentTimeMillis() < until) Thread.sleep(20)
        assertFalse(l.open)
        assertFailsWith<IOException> { l.key(19) }
    }

    @Test fun aTvWithoutTheServiceSaysSoAtOnce() {
        val t = System.nanoTime()
        val e = assertFailsWith<IOException> { TvRemote.Pairing.start(ONCE, "ONCE", "127.0.0.1", 1) }
        assertFalse(e is TvRemote.Unpaired)
        assertTrue(System.nanoTime() - t < 4_000_000_000)
    }

    @Test fun damagedMessagesAndIdentitiesAreRefused() {
        assertNull(TvRemote.Identity.load("")); assertNull(TvRemote.Identity.load("00:zz")); assertNull(TvRemote.Identity.load("a:b:c"))
        assertFailsWith<IOException> { TvRemote.parse(byteArrayOf(0x0A, 9, 1)) }
        assertFailsWith<IOException> { TvRemote.parse(byteArrayOf(0x0B, 1)) }
        assertFailsWith<IOException> { TvRemote.read(DataInputStream(byteArrayOf(-1, -1, -1, -1, 127).inputStream())) }
    }

    @Test fun typingSendsOnlyWhatChanged() {
        assertContentEquals(intArrayOf(29, 30, 62, 7), TvRemote.typing("", "aB 0"))
        assertContentEquals(intArrayOf(49), TvRemote.typing("ab", "abu"))
        assertContentEquals(intArrayOf(67, 67, 31), TvRemote.typing("abd ", "abc"))
        assertContentEquals(intArrayOf(), TvRemote.typing("a", "a音")) // no key types that, so nothing has to be deleted for it either
        assertContentEquals(intArrayOf(67), TvRemote.typing("a音", ""))
    }
}
