package tech.kousozo.tahoetv.core

import java.io.IOException
import java.io.InterruptedIOException

/** Files that stay in a web page on a phone or laptop. A page can't serve them like [ShareServer] does, so the TV asks for one
 *  piece after another ([ask], over the page's socket) and the answers come back through [piece]. A few pieces are always asked
 *  for ahead, or every one would cost a trip over the Wi-Fi; what is ahead is all that is ever kept in memory.
 *  [ask] may lose a question (no page there just now): [again] repeats what is still open once the page is back. */
class FilePull(private val sizes: LongArray, private val waitMs: Long = 12_000, private val ask: (id: Int, file: Int, from: Long, length: Int) -> Unit) {
    /** The page did not answer in time, or the show is over. */
    class Gone(why: String) : IOException(why)
    /** The page is there but can't read the file. */
    class Unreadable : IOException("unreadable")

    private class Part(val id: Int, val file: Int, val from: Long, val length: Int) { var data: ByteArray? = null; var bad = false }

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN") private val lock = Object() // for wait and notify
    private val open = LinkedHashMap<Int, Part>()
    private var last = 0
    private var closed = false
    private var heard = System.nanoTime() // what a wait is counted from
    private var owing = 0L // since when the page owes an answer, 0 when it doesn't; goes on when a reader gives up and asks anew

    fun size(file: Int): Long = sizes[file]

    /** How long the page has said nothing though it was asked; 0 when it has answered everything. */
    fun quietMs(): Long = synchronized(lock) { if (owing == 0L) 0 else (System.nanoTime() - owing) / 1_000_000 }

    /** An answer: the question's number in four bytes, then what was asked for. Nothing after the number: the file can't be read. */
    fun piece(message: ByteArray) {
        if (message.size < HEAD) return
        val id = (message[0].toInt() and 255 shl 24) or (message[1].toInt() and 255 shl 16) or (message[2].toInt() and 255 shl 8) or (message[3].toInt() and 255)
        synchronized(lock) {
            heard = System.nanoTime()
            val p = open.remove(id)
            owing = if (open.isEmpty()) 0 else heard
            if (p == null) return // asked twice, or no longer wanted
            val n = message.size - HEAD
            if (n == 0 || p.length != ALL && n != p.length) p.bad = true else p.data = message
            lock.notifyAll()
        }
    }

    /** The page is back: what it still owes is asked for once more. */
    fun again() {
        val owed = synchronized(lock) { heard = System.nanoTime(); owing = if (open.isEmpty()) 0 else heard; open.values.toList() }
        for (p in owed) ask(p.id, p.file, p.from, p.length)
    }

    /** The show is over: whoever still reads is told so. */
    fun close() = synchronized(lock) { closed = true; open.clear(); lock.notifyAll() }

    private fun want(file: Int, from: Long, length: Int): Part {
        val p = synchronized(lock) {
            if (closed) throw Gone("over")
            if (open.isEmpty()) heard = System.nanoTime()
            if (owing == 0L) owing = System.nanoTime()
            Part(++last, file, from, length).also { open[it.id] = it }
        }
        ask(p.id, file, from, length)
        return p
    }

    private fun drop(p: Part) { synchronized(lock) { open.remove(p.id) } }

    /** Waits for [p]. The time starts over with every answer, so a slow page is not taken for one that left. */
    private fun await(p: Part): ByteArray = synchronized(lock) {
        while (p.data == null) {
            if (p.bad) throw Unreadable()
            if (closed) throw Gone("over")
            val left = waitMs - (System.nanoTime() - heard) / 1_000_000
            if (left <= 0) throw Gone("quiet")
            try { lock.wait(left) } catch (e: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException() }
        }
        p.data!!
    }

    /** A picture in one go, as the page makes it for this TV (its size isn't known before). */
    fun picture(file: Int, max: Int): ByteArray {
        val p = want(file, 0, ALL)
        try {
            val d = await(p)
            if (d.size - HEAD > max) throw Unreadable()
            return d.copyOfRange(HEAD, d.size)
        } finally { drop(p) }
    }

    /** Reads [file] from byte [from] on. One thread at a time. */
    inner class Reader(private val file: Int, from: Long) {
        private var next = from // where the pieces not asked for yet begin
        private var used = 0 // of the first piece in [ahead]
        private val ahead = ArrayDeque<Part>()

        /** Some bytes into [to], or -1 at the end of the file. */
        fun read(to: ByteArray, at: Int, length: Int): Int {
            if (length == 0) return 0
            while (ahead.size < AHEAD && next < sizes[file]) {
                val n = minOf(PIECE.toLong(), sizes[file] - next).toInt()
                ahead.addLast(want(file, next, n)); next += n
            }
            val p = ahead.firstOrNull() ?: return -1
            val d = await(p)
            val n = minOf(length, p.length - used)
            System.arraycopy(d, HEAD + used, to, at, n)
            used += n
            if (used == p.length) { ahead.removeFirst(); used = 0 }
            return n
        }

        fun close() { ahead.forEach(::drop); ahead.clear() }
    }

    fun reader(file: Int, from: Long) = Reader(file, from)

    companion object {
        private const val HEAD = 4
        const val PIECE = 256 * 1024; const val AHEAD = 4
        /** As a length: the whole picture. */
        const val ALL = 0
    }
}
