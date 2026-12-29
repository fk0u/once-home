package tech.kousozo.tahoetv.core

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Lets the TV read the photos and videos chosen on this phone while they are being shown: the TV plays them from here,
 *  so nothing is copied to it. Only those files, only under a random address, and only until [close]. */
class ShareServer(private val items: List<Item>) {
    /** What one file looks like to the TV. [open] starts at byte [open.from]; both may throw IOException. */
    class Body(val size: Long, val mime: String, val open: (from: Long) -> InputStream)
    fun interface Item { fun body(): Body }

    /** The unguessable part of the address. */
    val key: String = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private val socket = ServerSocket(0)
    val port: Int get() = socket.localPort
    private val open = java.util.Collections.synchronizedSet(HashSet<Socket>())
    // a player opens a second connection when it jumps; more than a few at once is not a TV
    private val pool = ThreadPoolExecutor(0, 8, 10, TimeUnit.SECONDS, SynchronousQueue()) { r -> Thread(r, "once-share").apply { isDaemon = true } }

    init {
        Thread({
            while (!socket.isClosed) {
                val s = try { socket.accept() } catch (e: IOException) { break }
                open += s
                if (socket.isClosed) { drop(s); break } // accepted while close() was running
                try { pool.execute { serve(s) } } catch (e: java.util.concurrent.RejectedExecutionException) { drop(s) }
            }
        }, "once-share-accept").apply { isDaemon = true }.start()
    }

    fun close() {
        runCatching { socket.close() }
        synchronized(open) { open.toList() }.forEach(::drop)
        pool.shutdownNow()
    }

    private fun drop(s: Socket) { runCatching { s.close() }; open -= s }

    private fun serve(s: Socket) {
        try {
            s.soTimeout = 15_000
            s.tcpNoDelay = true
            val inp = BufferedInputStream(s.getInputStream()); val out = s.getOutputStream()
            while (one(inp, out)) Unit
        } catch (_: IOException) { // the TV jumped, stopped, or went away
        } catch (_: SecurityException) { // the gallery took its permission back
        } finally { drop(s) }
    }

    /** One request; false when the connection is over. */
    private fun one(inp: InputStream, out: OutputStream): Boolean {
        val first = line(inp) ?: return false
        var range: String? = null; var keep = true; var n = 0
        while (true) {
            val h = line(inp) ?: return false
            if (h.isEmpty()) break
            if (++n > 64) return false
            val v = h.substringAfter(':', "").trim()
            when (h.substringBefore(':').lowercase()) { "range" -> range = v; "connection" -> keep = !v.equals("close", true) }
        }
        val (method, path) = first.split(' ').let { it[0] to it.getOrElse(1) { "" } }
        val item = path.removePrefix("/").split('/').takeIf { it.size == 2 && it[0] == key }?.get(1)?.toIntOrNull()?.let(items::getOrNull)
        if (item == null || method != "GET" && method != "HEAD") { head(out, "404 Not Found", 0, "text/plain"); return keep }
        val b = try { item.body() } catch (e: IOException) { head(out, "410 Gone", 0, "text/plain"); return keep }
        val r = range(range, b.size)
        if (r == null) { head(out, "416 Range Not Satisfiable", 0, b.mime, "Content-Range: bytes */${b.size}\r\n"); return keep }
        val (from, to) = r
        val left = to - from + 1
        val part = if (range == null) "" else "Content-Range: bytes $from-$to/${b.size}\r\n"
        if (method == "HEAD") { head(out, "200 OK", b.size, b.mime); return keep }
        val src = try { b.open(from) } catch (e: IOException) { head(out, "410 Gone", 0, "text/plain"); return keep }
        src.use { i ->
            head(out, if (range == null) "200 OK" else "206 Partial Content", left, b.mime, part)
            val buf = ByteArray(64 * 1024); var rest = left
            while (rest > 0) {
                val k = i.read(buf, 0, minOf(buf.size.toLong(), rest).toInt())
                if (k <= 0) return false // shorter than it said: only closing tells the TV
                out.write(buf, 0, k); rest -= k
            }
        }
        out.flush()
        return keep
    }

    private fun head(out: OutputStream, status: String, len: Long, mime: String, more: String = "") {
        out.write("HTTP/1.1 $status\r\nContent-Type: $mime\r\nContent-Length: $len\r\nAccept-Ranges: bytes\r\nCache-Control: no-store\r\n$more\r\n".toByteArray(Charsets.ISO_8859_1))
        out.flush()
    }

    private fun line(i: InputStream): String? {
        val b = StringBuilder()
        while (true) {
            val c = i.read()
            if (c < 0) return null
            if (c == '\n'.code) return b.toString().trimEnd('\r')
            if (b.length > 4096) return null
            b.append(c.toChar())
        }
    }

    internal companion object {
        /** First and last byte of "bytes=a-b" (either side may be missing), the whole file without one; null when it is outside the file. */
        fun range(h: String?, size: Long): Pair<Long, Long>? {
            val m = h?.let { Regex("""bytes=(\d*)-(\d*)""").matchEntire(it.trim()) }
            val a = m?.groupValues?.get(1)?.toLongOrNull(); val z = m?.groupValues?.get(2)?.toLongOrNull()
            if (h != null && a == null && z == null) return null
            val from = a ?: if (z != null) (size - z).coerceAtLeast(0) else 0
            val to = if (a != null && z != null) minOf(z, size - 1) else size - 1
            return if (from > to && size > 0 || size == 0L && h != null) null else from to to
        }
    }
}
