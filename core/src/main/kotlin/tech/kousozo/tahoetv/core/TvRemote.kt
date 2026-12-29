package tech.kousozo.tahoetv.core

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.math.BigInteger
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/** The remote control service that every certified Android TV and Google TV brings along; it is what the Google TV app on a phone talks to.
 *  Whoever has typed the code that it puts on the screen may press keys in every app. ONCE on the TV asks it on the TV itself, once, and
 *  from then on ONCE's own remotes work everywhere, without the accessibility permission and without network debugging.
 *
 *  The messages are Protocol Buffers, each with its length in front. Their numbers are written down in polo.proto and remotemessage.proto
 *  of github.com/tronikos/androidtvremote2 (Apache 2.0). */
object TvRemote {
    const val PAIR_PORT = 6467
    const val KEY_PORT = 6466

    /** How a key goes down: at once up again, or held until [UP]. The TV repeats a held key by itself. */
    const val DOWN = 1
    const val UP = 2
    const val TAP = 3

    private const val WAIT_MS = 5000
    private const val MAX = 1 shl 20

    // ---- who asks

    /** This end's key and its certificate, signed by itself: the service knows a remote by it. */
    class Identity internal constructor(internal val key: PrivateKey, internal val cert: X509Certificate) {
        fun save(): String = Mirror.hex(key.encoded) + ":" + Mirror.hex(cert.encoded)

        companion object {
            /** Takes a second or so on a slow TV. */
            @JvmStatic fun make(name: String): Identity {
                val pair = KeyPairGenerator.getInstance("RSA").run { initialize(2048); generateKeyPair() }
                return Identity(pair.private, certificate(name, pair.public, pair.private))
            }

            /** Null when [saved] is not one. */
            @JvmStatic fun load(saved: String): Identity? = try {
                val (k, c) = saved.split(':')
                Identity(KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(bytes(k))), x509(bytes(c)))
            } catch (e: Exception) { null }

            private fun bytes(hex: String) = ByteArray(hex.length / 2) { hex.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
        }
    }

    private fun x509(der: ByteArray) = CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate

    /** Neither Java nor Android has a public way to write one. */
    private fun certificate(name: String, pub: PublicKey, key: PrivateKey): X509Certificate {
        fun der(tag: Int, vararg parts: ByteArray): ByteArray {
            val n = parts.sumOf { it.size }
            val len = if (n < 128) byteArrayOf(n.toByte()) else BigInteger.valueOf(n.toLong()).toByteArray().dropWhile { it == 0.toByte() }.toByteArray().let { byteArrayOf((0x80 or it.size).toByte()) + it }
            return parts.fold(byteArrayOf(tag.toByte()) + len) { a, b -> a + b }
        }
        val rsaSha256 = der(0x30, der(6, byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 1, 1, 11)), der(5))
        val who = der(0x30, der(0x31, der(0x30, der(6, byteArrayOf(0x55, 4, 3)), der(12, name.toByteArray()))))
        val years = der(0x30, der(0x17, "200101000000Z".toByteArray()), der(0x17, "491231235959Z".toByteArray())) // the clock of a TV that just started may be years off
        val body = der(0x30, der(0xA0, der(2, byteArrayOf(2))), der(2, BigInteger(62, java.security.SecureRandom()).toByteArray()), rsaSha256, who, years, who, pub.encoded)
        val sig = Signature.getInstance("SHA256withRSA").run { initSign(key); update(body); sign() }
        return x509(der(0x30, body, rsaSha256, der(3, byteArrayOf(0), sig)))
    }

    /** What to remember a certificate by. */
    private fun print(c: X509Certificate) = Mirror.hex(MessageDigest.getInstance("SHA-256").digest(c.encoded))

    /** [pin]: the service as it was when the code was typed; null while pairing, when it is the code that proves who is there. */
    private fun connect(host: String, port: Int, me: Identity, pin: String?): SSLSocket {
        val keys = object : X509ExtendedKeyManager() {
            override fun getClientAliases(t: String?, i: Array<Principal>?) = arrayOf("once")
            override fun chooseClientAlias(t: Array<String>?, i: Array<Principal>?, s: Socket?) = "once"
            override fun chooseEngineClientAlias(t: Array<String>?, i: Array<Principal>?, e: SSLEngine?) = "once"
            override fun getServerAliases(t: String?, i: Array<Principal>?): Array<String>? = null
            override fun chooseServerAlias(t: String?, i: Array<Principal>?, s: Socket?): String? = null
            override fun getCertificateChain(a: String?) = arrayOf(me.cert)
            override fun getPrivateKey(a: String?) = me.key
        }
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(c: Array<X509Certificate>?, t: String?) = throw CertificateException("no server here")
            override fun checkServerTrusted(c: Array<X509Certificate>?, t: String?) {
                val it = c?.firstOrNull() ?: throw CertificateException("no certificate")
                if (it.publicKey !is RSAPublicKey || pin != null && print(it) != pin) throw CertificateException("another service")
            }
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        }
        val plain = Socket()
        try {
            plain.connect(InetSocketAddress(host, port), 1500)
            plain.tcpNoDelay = true; plain.soTimeout = WAIT_MS
            val s = SSLContext.getInstance("TLS").apply { init(arrayOf(keys), arrayOf(trust), null) }.socketFactory.createSocket(plain, host, port, true) as SSLSocket
            s.startHandshake()
            return s
        } catch (e: Exception) { plain.close(); throw e }
    }

    // ---- the code

    enum class Typed { RIGHT, WRONG, OVER }

    /** The TV shows its code from [start] on and until this is closed: six characters, 0–9 and A–F. */
    class Pairing private constructor(private val s: SSLSocket, private val me: Identity) : Closeable {
        private val input = DataInputStream(s.inputStream.buffered())
        private var tries = 0
        /** The service's certificate, to know it again: for [Link]. */
        val pin: String = print(s.session.peerCertificates[0] as X509Certificate)

        /** Blocks for a moment. [Typed.OVER]: this code is not on the screen any more, start again. */
        @Synchronized fun type(code: String): Typed {
            val c = code.trim().uppercase()
            if (s.isClosed) return Typed.OVER
            if (c.length != 6 || c.any { Character.digit(it, 16) < 0 }) return Typed.WRONG
            val all = MessageDigest.getInstance("SHA-256")
            for (k in listOf(me.cert.publicKey, s.session.peerCertificates[0].publicKey)) { k as RSAPublicKey; all.update(bare(k.modulus)); all.update(bare(k.publicExponent)) }
            all.update(byteArrayOf(c.substring(2, 4).toInt(16).toByte(), c.substring(4, 6).toInt(16).toByte()))
            val secret = all.digest()
            // The first two characters check the other four. A code that fails here was not sent: the one on the screen still counts.
            if (secret[0] != c.substring(0, 2).toInt(16).toByte()) { if (++tries < 3) return Typed.WRONG; close(); return Typed.OVER }
            return try {
                say(Out().sub(40, Out().raw(1, secret)))
                if (41 in hear()) Typed.RIGHT else Typed.OVER
            } catch (e: IOException) { Typed.OVER } finally { close() }
        }

        private fun bare(n: BigInteger) = n.toByteArray().let { if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }

        private fun say(o: Out) = send(s, Out().num(1, 2).num(2, 200).also { it.b.write(o.b.toByteArray()) })
        private fun hear(): Map<Int, List<Any>> = parse(read(input)).also { if (it.num(2) != 200L) throw IOException("status ${it.num(2)}") }

        override fun close() { runCatching { s.close() } }

        companion object {
            /** Puts the code on the TV's screen. [name]: the remote, as the TV's settings will list it. Blocks; throws when the TV has no such service. */
            @Throws(IOException::class) @JvmStatic @JvmOverloads fun start(me: Identity, name: String, host: String = "127.0.0.1", port: Int = PAIR_PORT): Pairing {
                val p = Pairing(connect(host, port, me, null), me)
                try {
                    val hex = Out().num(1, 3).num(2, 6) // hexadecimal, six characters; this end types it in
                    p.say(Out().sub(10, Out().text(1, "atvremote").text(2, name))); p.want(11)
                    p.say(Out().sub(20, Out().sub(1, hex).num(3, 1))); p.want(20)
                    p.say(Out().sub(30, Out().sub(1, hex).num(2, 1))); p.want(31)
                    return p
                } catch (e: Exception) { p.close(); throw e }
            }
        }
        private fun want(field: Int) { if (field !in hear()) throw IOException("not $field") }
    }

    // ---- the keys

    /** The service hung up on this remote before it took a key. Twice in a row: someone took it off the TV's list, or the service was reset, and it needs a new code. */
    class Unpaired(e: Exception) : IOException(e)

    /** An open line to press keys. It hangs up after [idleMs] without one. */
    class Link @Throws(IOException::class) @JvmOverloads constructor(me: Identity, pin: String, host: String = "127.0.0.1", port: Int = KEY_PORT, private val idleMs: Long = 90_000) : Closeable {
        private val s: SSLSocket
        private val input: DataInputStream
        @Volatile private var used = System.nanoTime()
        /** Still connected, as far as this end knows. */
        @Volatile var open = true; private set

        /** Blocks until the TV takes keys. */
        init {
            try {
                s = connect(host, port, me, pin)
                input = DataInputStream(s.inputStream.buffered())
                try { while (!hear(parse(read(input)))) Unit } catch (e: Exception) { s.close(); throw e }
            } catch (e: SSLException) { throw Unpaired(e) } catch (e: EOFException) { throw Unpaired(e) }
            catch (e: SocketException) { if (e is ConnectException || e is NoRouteToHostException) throw e; throw Unpaired(e) } // a refusal can arrive as a line that is cut
            s.soTimeout = 20_000 // it says something every 5 s
            Thread({ try { while (open) hear(parse(read(input))) } catch (e: Exception) {} finally { close() } }, "tv-remote-ear").apply { isDaemon = true; start() }
        }

        /** [how]: [TAP], [DOWN] or [UP]. Not on the main thread. */
        @Throws(IOException::class) fun key(code: Int, how: Int = TAP) { used = System.nanoTime(); say(Out().sub(10, Out().num(1, code.toLong()).num(2, how.toLong()))) }

        /** True once the TV has started to listen. */
        private fun hear(m: Map<Int, List<Any>>): Boolean {
            m.sub(1)?.let { say(Out().sub(1, Out().num(1, FEATURES and (it.num(1) ?: FEATURES)).sub(2, Out().num(3, 1).text(4, "1").text(5, "atvremote").text(6, "1.0.0")))) }
            if (2 in m) say(Out().sub(2, Out().num(1, FEATURES)))
            m.sub(8)?.let {
                if (System.nanoTime() - used > idleMs * 1_000_000) close() else say(Out().sub(9, Out().num(1, it.num(1) ?: 0)))
            }
            return 40 in m
        }

        private fun say(o: Out) = synchronized(this) { send(s, o) }
        override fun close() { open = false; runCatching { s.close() } }

        private companion object {
            /** Pings, keys, power, volume and links. Not the keyboard: a TV that thinks a phone has one stops showing its own. */
            const val FEATURES = 1L or 2 or 32 or 64 or 512
        }
    }

    /** The keys that turn [was] into [now] in a text field with the cursor at its end. What no key of a remote can type is left out. */
    @JvmStatic fun typing(was: String, now: String): IntArray {
        val same = was.commonPrefixWith(now).length
        val out = ArrayList<Int>()
        for (c in was.substring(same)) if (key(c) != 0) out += 67 // DEL
        for (c in now.substring(same)) key(c).let { if (it != 0) out += it }
        return out.toIntArray()
    }

    /** Android's key code for a character; 0: none. */
    private fun key(c: Char): Int = when (c) {
        in 'a'..'z' -> 29 + (c - 'a'); in 'A'..'Z' -> 29 + (c - 'A'); in '0'..'9' -> 7 + (c - '0')
        ' ' -> 62; ',' -> 55; '.' -> 56; '-' -> 69; '=' -> 70; ';' -> 74; '\'' -> 75; '/' -> 76; '@' -> 77; '+' -> 81; '*' -> 17; '#' -> 18
        else -> 0
    }

    // ---- Protocol Buffers, as much as these messages need

    internal class Out {
        val b = ByteArrayOutputStream()
        fun num(field: Int, v: Long) = apply { varint(b, field.toLong() shl 3); varint(b, v) }
        fun raw(field: Int, v: ByteArray) = apply { varint(b, (field.toLong() shl 3) or 2); varint(b, v.size.toLong()); b.write(v) }
        fun text(field: Int, v: String) = raw(field, v.toByteArray())
        fun sub(field: Int, v: Out) = raw(field, v.b.toByteArray())
    }

    private fun varint(b: ByteArrayOutputStream, v: Long) { var x = v; while (x and -128L != 0L) { b.write((x and 127 or 128).toInt()); x = x ushr 7 }; b.write(x.toInt()) }

    private fun varint(i: InputStream): Long {
        var v = 0L; var at = 0
        while (at < 64) { val c = i.read(); if (c < 0) throw EOFException(); v = v or ((c and 127).toLong() shl at); if (c < 128) return v; at += 7 }
        throw IOException("number too long")
    }

    /** In one piece, so that it goes out in one packet. */
    internal fun send(s: Socket, o: Out) {
        val m = ByteArrayOutputStream().also { varint(it, o.b.size().toLong()); it.write(o.b.toByteArray()) }
        s.outputStream.write(m.toByteArray()); s.outputStream.flush()
    }

    internal fun read(i: DataInputStream): ByteArray {
        val n = varint(i)
        if (n !in 0..MAX) throw IOException("message of $n")
        return ByteArray(n.toInt()).also { i.readFully(it) }
    }

    /** Field → its values: a Long, or the bytes of a text or of a message inside. */
    internal fun parse(b: ByteArray): Map<Int, List<Any>> {
        val i = b.inputStream(); val m = HashMap<Int, MutableList<Any>>()
        while (i.available() > 0) {
            val tag = varint(i)
            val v: Any = when ((tag and 7).toInt()) {
                0 -> varint(i)
                2 -> varint(i).let { n -> if (n > i.available() || n < 0) throw IOException("cut short"); ByteArray(n.toInt()).also { i.read(it) } }
                1 -> ByteArray(8).also { i.read(it) }
                5 -> ByteArray(4).also { i.read(it) }
                else -> throw IOException("not a message")
            }
            m.getOrPut((tag ushr 3).toInt()) { ArrayList() } += v
        }
        return m
    }

    internal fun Map<Int, List<Any>>.num(field: Int) = this[field]?.lastOrNull() as? Long
    internal fun Map<Int, List<Any>>.sub(field: Int) = (this[field]?.lastOrNull() as? ByteArray)?.let { parse(it) }
}
