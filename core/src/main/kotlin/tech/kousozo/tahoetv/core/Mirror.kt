package tech.kousozo.tahoetv.core

import java.io.IOException
import java.net.URI
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.withLock
import org.java_websocket.client.WebSocketClient
import org.java_websocket.exceptions.WebsocketNotConnectedException
import org.java_websocket.handshake.ServerHandshake
import org.json.JSONObject

/** A phone's screen on the TV ("Screen mirroring"). The phone asks with `POST /mirror`, both ends agree on a key for this one
 *  session, and from then on everything goes sealed through one socket on the TV's own port. It stays in the home network: there
 *  is no way through the relay. */
object Mirror {
    // phone → TV
    /** JSON {w, h, config, rate}: the size of the pictures that follow, the encoder's settings in hex, samples a second (0: no sound). */
    const val SHAPE = 'C'
    /** A whole picture (H.264), and one that only holds what changed since the one before. */
    const val KEY = 'K'
    const val PICTURE = 'P'
    /** 16-bit stereo samples, not compressed: that would cost 50 ms and save a tenth of the traffic. */
    const val SOUND = 'A'
    const val PING = 'H'
    // TV → phone
    /** The viewer allows it: start sending. */
    const val READY = 'R'
    /** The TV can't follow: send a whole picture. */
    const val WANT_KEY = 'W'
    const val PONG = 'h'
    /** The picture with this time is on the screen now. */
    const val SHOWN = 'S'
    /** Both ways: it is over; the text says why ([I18n] key without "mirror."), empty when this end chose to stop. */
    const val BYE = 'B'

    internal const val HEAD = 9 // type and time
    private val EMPTY = ByteArray(0)

    /** One message as it arrived; the data starts at [START] in [frame]. */
    class Message(@JvmField val type: Char, @JvmField val time: Long, @JvmField val frame: ByteArray) {
        val size get() = frame.size - HEAD
        fun text() = String(frame, HEAD, size, Charsets.UTF_8)
        companion object { const val START = HEAD }
    }

    /** Seals what this end says and opens what the other end said. Messages are counted on both sides and the count is not sent:
     *  the socket keeps their order, so one that was changed, repeated or left out does not open. */
    class Box internal constructor(private val mine: SecretKeySpec, private val theirs: SecretKeySpec) {
        private var said = 0L
        private var heard = 0L
        private val seal = Cipher.getInstance("AES/GCM/NoPadding")
        private val open = Cipher.getInstance("AES/GCM/NoPadding")

        /** Send the results in the order they were made. */
        @JvmOverloads fun seal(type: Char, time: Long, data: ByteArray = EMPTY): ByteArray {
            val b = ByteBuffer.allocate(HEAD + data.size).put(type.code.toByte()).putLong(time).put(data).array()
            seal.init(Cipher.ENCRYPT_MODE, mine, count(said++))
            return seal.doFinal(b)
        }

        /** Null when it does not come from the other end, or not whole and in order. */
        fun open(frame: ByteArray): Message? = if (frame.size < HEAD + 16) null else try {
            open.init(Cipher.DECRYPT_MODE, theirs, count(heard))
            val b = open.doFinal(frame)
            heard++
            Message(Char(b[0].toInt() and 255), ByteBuffer.wrap(b).getLong(1), b)
        } catch (e: GeneralSecurityException) { null }

        private fun count(n: Long) = GCMParameterSpec(128, ByteBuffer.allocate(12).putLong(4, n).array())
    }

    /** One end's throwaway key. The pairing token is mixed into the result: someone listening on the Wi-Fi who has seen the token
     *  (it travels in plain HTTP) still can't follow the picture, and someone without it can't pass for either end. */
    class Key {
        private val pair = KeyPairGenerator.getInstance("EC").run { initialize(ECGenParameterSpec("secp256r1")); generateKeyPair() }
        /** What the other end needs. */
        @JvmField val offer: String = hex(pair.public.encoded)

        /** Null when [peer] is not such a key. [phone]: this end is the phone. */
        fun box(peer: String, token: String, phone: Boolean): Box? = try {
            val other = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unhex(peer))) as ECPublicKey
            if (other.params.curve != (pair.public as ECPublicKey).params.curve) null else {
                val secret = KeyAgreement.getInstance("ECDH").run { init(pair.private); doPhase(other, true); generateSecret() }
                val root = mac(MessageDigest.getInstance("SHA-256").digest("once-mirror-1:$token".toByteArray()), secret)
                val both = if (phone) "$offer.$peer" else "$peer.$offer"
                val p = SecretKeySpec(mac(root, "phone:$both".toByteArray()), "AES"); val t = SecretKeySpec(mac(root, "tv:$both".toByteArray()), "AES")
                if (phone) Box(p, t) else Box(t, p)
            }
        } catch (e: GeneralSecurityException) { null } catch (e: RuntimeException) { null } // not hex, not a key

        private fun mac(key: ByteArray, data: ByteArray) = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(data) }
    }

    @JvmStatic fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    @JvmStatic fun unhex(s: String): ByteArray {
        require(s.length % 2 == 0 && s.length <= 4096)
        return ByteArray(s.length / 2) { ((Character.digit(s[2 * it], 16).also { d -> require(d >= 0) } shl 4) or Character.digit(s[2 * it + 1], 16).also { d -> require(d >= 0) }).toByte() }
    }

    /** The size to send for a [w] × [h] screen: its own shape, the long side [long] at most, in the steps of 16 every encoder takes. */
    fun fit(w: Int, h: Int, long: Int = 1280): Pair<Int, Int> {
        val k = minOf(1.0, long.toDouble() / maxOf(w, h, 1))
        fun step(v: Int) = (Math.round(v * k / 16) * 16).toInt().coerceIn(16, long)
        return step(w) to step(h)
    }

    /** What waits to go out. The TV should show the phone as it is now, so when the Wi-Fi can't keep up the waiting pictures are
     *  thrown away, not sent late; the next one must then be a whole one. The same when the TV can't: it answers a [PING] only
     *  after everything that was sent before it, so one without an answer for [stuckMs] tells that old pictures pile up there. */
    class Queue(private val lateMs: Long = 350, private val soundMs: Long = 200, private val stuckMs: Long = 1000) {
        class Item(val type: Char, val time: Long, val data: ByteArray, internal val at: Long)
        private val lock = java.util.concurrent.locks.ReentrantLock()
        private val news = lock.newCondition()
        private val items = ArrayDeque<Item>()
        private val pings = ArrayDeque<Item>() // not answered yet
        private var whole = false // the TV has what the next [PICTURE] builds on
        private var worst = 0L
        private var closed = false

        /** False: not taken, the encoder has to make a whole picture first. */
        fun put(type: Char, time: Long, data: ByteArray, now: Long): Boolean = lock.withLock {
            if (closed) return true
            if ((type == KEY || type == PICTURE) && behind(now) > stuckMs) { noPictures(); whole = false; return false }
            if (type == KEY) { noPictures(); whole = true }
            if (type == PICTURE) {
                if (whole && age(now) > lateMs) { worst = maxOf(worst, age(now)); noPictures(); whole = false }
                if (!whole) return false
            }
            val i = Item(type, time, data, now)
            items.addLast(i)
            if (type == PING) pings.addLast(i)
            news.signalAll()
            return true
        }

        /** The TV has come as far as the [PING] with this time. */
        fun answered(time: Long) = lock.withLock { while (pings.isNotEmpty() && pings.first().time <= time) pings.removeFirst() }

        /** Waits for the next one; null once closed. */
        fun take(now: () -> Long): Item? = lock.withLock {
            while (true) {
                if (closed) return null
                val i = items.removeFirstOrNull()
                if (i == null) { news.await(); continue }
                val waited = now() - i.at
                if (i.type == SOUND && waited > soundMs) continue
                if (i.type == KEY || i.type == PICTURE) worst = maxOf(worst, waited)
                return i
            }
            null
        }

        /** The longest a picture had to wait since the last call, here or on the way. */
        fun waited(now: Long): Long = lock.withLock { maxOf(worst, age(now), behind(now)).also { worst = 0 } }

        /** The next picture must be a whole one: the TV lost its place, or the size changed. */
        fun restart() = lock.withLock { noPictures(); whole = false }

        fun close() = lock.withLock { closed = true; items.clear(); news.signalAll() }

        private fun behind(now: Long) = pings.firstOrNull()?.let { now - it.at } ?: 0
        private fun age(now: Long) = items.firstOrNull { it.type == KEY || it.type == PICTURE }?.let { now - it.at } ?: 0
        private fun noPictures() { items.removeAll { it.type == KEY || it.type == PICTURE } }
    }

    /** How much picture a second the Wi-Fi takes, learned from how long the pictures wait before they leave: down quickly, up slowly. */
    class Pace(private val top: Int = 6_000_000, private val floor: Int = 700_000) {
        var bitrate = 3_000_000; private set
        private var calm = -1L
        private var cut = -10_000L
        /** The picture is visibly softer than it could be. */
        val weak get() = bitrate < 1_500_000

        /** About twice a second. True when [bitrate] changed. */
        fun tick(waitedMs: Long, now: Long): Boolean {
            val was = bitrate
            if (calm < 0 || waitedMs > 40) calm = now
            if (waitedMs > 120) { if (now - cut >= 800) { cut = now; bitrate = maxOf(floor, bitrate / 3 * 2) } }
            else if (now - calm >= 3000) { calm = now; bitrate = minOf(top, bitrate / 4 * 5) }
            return bitrate != was
        }
    }

    /** The phone's end of the connection. */
    class Link(private val host: String, private val token: String, private val name: String) {
        private var id = ""
        private var box: Box? = null
        private var ws: WebSocketClient? = null

        /** How many pictures a second the TV can draw. */
        var fps = 30; private set

        /** Asks the TV to show a [w] × [h] screen. True: the viewer still has to allow it there. Blocks; throws [TvShow.Refused] with the reason. */
        fun ask(w: Int, h: Int): Boolean {
            val key = Key()
            val o = try {
                TvShow.call(host, token, "POST", "/mirror", JSONObject().put("pub", key.offer).put("name", name).put("w", w).put("h", h)) {
                    when (it) { 401 -> "pair.not_paired"; 403 -> "show.err_kids"; 404 -> "photo.old_tv"; 409 -> "mirror.busy"; 429 -> "mirror.denied"; else -> "mirror.err" }
                }
            } catch (e: TvShow.Refused) { throw if (e.code == "photo.lan") TvShow.Refused("mirror.lan") else e }
            fps = o.optInt("fps", 30).coerceIn(15, 60)
            id = o.optString("id")
            box = key.box(o.optString("pub"), token, true) ?: throw TvShow.Refused("mirror.err")
            return o.optBoolean("ask")
        }

        /** Opens the socket. [on] gets every message from the TV, then null once when it is over; on the network thread. Blocks. */
        fun connect(on: (Message?) -> Unit) {
            val b = box ?: throw IOException("ask first")
            val c = object : WebSocketClient(URI("ws" + TvLink.httpBase(host).removePrefix("http") + "/mirror?id=$id"), mapOf("Authorization" to "Bearer $token")) {
                override fun onOpen(h: ServerHandshake) { runCatching { socket.sendBufferSize = 96 * 1024 } } // a full buffer has to show in our own queue, where old pictures can be dropped
                override fun onMessage(m: String) {}
                override fun onMessage(m: ByteBuffer) { val x = b.open(ByteArray(m.remaining()).also { a -> m.get(a) }); if (x == null) close() else on(x) }
                override fun onClose(code: Int, reason: String?, remote: Boolean) = on(null)
                override fun onError(e: Exception) {}
            }
            c.isTcpNoDelay = true
            c.connectionLostTimeout = 0 // PING does that
            ws = c
            if (!c.connectBlocking(5, TimeUnit.SECONDS)) throw TvShow.Refused("mirror.lan")
        }

        /** Returns when the network has taken it. One thread only. */
        fun send(type: Char, time: Long, data: ByteArray = EMPTY) {
            val c = ws ?: return; val b = box ?: return
            try { c.send(b.seal(type, time, data)) } catch (e: WebsocketNotConnectedException) { return } // the TV just closed it: [connect] has told
            while (c.isOpen && c.hasBufferedData()) Thread.sleep(1)
        }

        fun close() { ws?.close() }
    }
}

/** The little of H.264 the TV has to know. */
object H264 {
    /** An encoder's settings split into units, each with a start code of four bytes. */
    @JvmStatic fun units(b: ByteArray): List<ByteArray> {
        val at = (0..b.size - 3).filter { b[it] == ZERO && b[it + 1] == ZERO && b[it + 2] == 1.toByte() }
        return at.mapIndexedNotNull { n, i ->
            var end = at.getOrElse(n + 1) { b.size }
            while (end > i + 3 && b[end - 1] == ZERO) end--
            if (end <= i + 3) null else byteArrayOf(0, 0, 0, 1) + b.copyOfRange(i + 3, end)
        }
    }

    /** 7: size and rules of the video (SPS), 8: its other settings (PPS). */
    @JvmStatic fun type(unit: ByteArray) = if (unit.size < 5) 0 else unit[4].toInt() and 31

    /** Adds to an SPS that pictures arrive in the order they are shown. Phones rarely say so, and then many TV chips keep a few
     *  pictures back in case an earlier one still comes: up to half a second on a screen that has stopped moving. Unchanged when
     *  it can't be read. */
    @JvmStatic fun inOrder(sps: ByteArray): ByteArray = try {
        val raw = unescape(sps.copyOfRange(4, sps.size)); val r = Reader(raw); val w = Writer()
        r.u(8); val profile = r.u(8); r.u(16); r.ue()
        if (profile in HIGH) {
            val chroma = r.ue()
            if (chroma == 3) r.u(1)
            r.ue(); r.ue(); r.u(1)
            if (r.u(1) == 1) repeat(if (chroma == 3) 12 else 8) { i -> if (r.u(1) == 1) { var last = 8; var next = 8; repeat(if (i < 6) 16 else 64) { if (next != 0) next = (last + r.se() + 256) and 255; if (next != 0) last = next } } }
        }
        r.ue()
        when (r.ue()) { 0 -> r.ue(); 1 -> { r.u(1); r.se(); r.se(); repeat(r.ue()) { r.se() } } }
        val kept = r.ue()
        r.u(1); r.ue(); r.ue()
        if (r.u(1) == 0) r.u(1)
        r.u(1)
        if (r.u(1) == 1) repeat(4) { r.ue() }
        val vui = r.pos
        if (r.u(1) == 0) { w.copy(raw, vui); w.u(1, 1); w.u(8, 0) } // no extra information yet: all of it "not given"
        else {
            if (r.u(1) == 1 && r.u(8) == 255) r.u(32)
            if (r.u(1) == 1) r.u(1)
            if (r.u(1) == 1) { r.u(4); if (r.u(1) == 1) r.u(24) }
            if (r.u(1) == 1) { r.ue(); r.ue() }
            if (r.u(1) == 1) { r.u(32); r.u(32); r.u(1) }
            var hrd = 0
            repeat(2) { if (r.u(1) == 1) { hrd++; val n = r.ue() + 1; r.u(8); repeat(n) { r.ue(); r.ue(); r.u(1) }; r.u(20) } }
            if (hrd > 0) r.u(1)
            r.u(1)
            w.copy(raw, r.pos)
        }
        w.u(1, 1); w.u(1, 1); w.ue(0); w.ue(0); w.ue(15); w.ue(15)
        w.ue(0) // pictures that may have to wait for an earlier one
        w.ue(maxOf(1, kept))
        w.u(1, 1)
        byteArrayOf(0, 0, 0, 1) + escape(w.done())
    } catch (e: RuntimeException) { sps }

    private const val ZERO: Byte = 0
    private val HIGH = setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)

    internal class Reader(private val b: ByteArray) {
        var pos = 0
        fun u(n: Int): Int { var v = 0; repeat(n) { v = v shl 1 or (b[pos shr 3].toInt() shr (7 - (pos and 7)) and 1); pos++ }; return v }
        fun ue(): Int { var z = 0; while (u(1) == 0) check(++z < 31); return (1 shl z) - 1 + u(z) }
        fun se(): Int { val v = ue(); return if (v and 1 == 1) (v + 1) / 2 else -v / 2 }
    }

    internal class Writer {
        private val bits = java.util.BitSet(); private var n = 0
        fun u(count: Int, v: Int) { for (i in count - 1 downTo 0) { if (v shr i and 1 == 1) bits.set(n); n++ } }
        fun ue(v: Int) { val len = 32 - Integer.numberOfLeadingZeros(v + 1); u(len - 1, 0); u(len, v + 1) }
        fun copy(b: ByteArray, count: Int) { val r = Reader(b); repeat(count) { u(1, r.u(1)) } }
        fun done() = ByteArray((n + 7) / 8) { i -> var v = 0; for (k in 0..7) v = v shl 1 or (if (bits.get(i * 8 + k)) 1 else 0); v.toByte() }
    }

    /** Inside a unit "00 00 03" stands for "00 00", so that no start code appears by chance. */
    internal fun unescape(b: ByteArray): ByteArray {
        val o = java.io.ByteArrayOutputStream(b.size); var zeros = 0
        for (x in b) { if (zeros >= 2 && x == 3.toByte()) { zeros = 0; continue }; o.write(x.toInt()); zeros = if (x == ZERO) zeros + 1 else 0 }
        return o.toByteArray()
    }

    internal fun escape(b: ByteArray): ByteArray {
        val o = java.io.ByteArrayOutputStream(b.size + 4); var zeros = 0
        for (x in b) { if (zeros >= 2 && x in 0..3) { o.write(3); zeros = 0 }; o.write(x.toInt()); zeros = if (x == ZERO) zeros + 1 else 0 }
        return o.toByteArray()
    }
}
