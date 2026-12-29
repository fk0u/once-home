package tech.kousozo.tahoetv.core

import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FilePullTest {
    private val film = ByteArray(3 * FilePull.PIECE + 1234) { (it * 31 + it / 7).toByte() }

    private data class Ask(val id: Int, val file: Int, val from: Long, val length: Int)
    private fun answer(id: Int, body: ByteArray) = byteArrayOf((id shr 24).toByte(), (id shr 16).toByte(), (id shr 8).toByte(), id.toByte()) + body
    private fun FilePull.give(a: Ask) = piece(answer(a.id, film.copyOfRange(a.from.toInt(), a.from.toInt() + a.length)))

    private fun FilePull.Reader.all(): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val b = ByteArray(10_000)
        while (true) { val n = read(b, 0, b.size); if (n < 0) return out.toByteArray(); out.write(b, 0, n) }
    }

    @Test fun readsAFileThroughThePageInOrder() {
        val page = Executors.newFixedThreadPool(3) // answers overtake each other
        try {
            lateinit var p: FilePull
            p = FilePull(longArrayOf(film.size.toLong())) { id, f, from, n -> page.execute { Thread.sleep((id % 3) * 5L); p.give(Ask(id, f, from, n)) } }
            assertContentEquals(film, p.reader(0, 0).all())
            assertContentEquals(film.copyOfRange(300_001, film.size), p.reader(0, 300_001).all())
            assertEquals(-1, p.reader(0, film.size.toLong()).read(ByteArray(9), 0, 9))
            assertEquals(0, p.quietMs())
        } finally { page.shutdownNow() }
    }

    @Test fun asksOnlyAFewPiecesAhead() {
        val asked = mutableListOf<Ask>()
        val p = FilePull(longArrayOf(100L * FilePull.PIECE), waitMs = 60) { id, f, from, n -> asked += Ask(id, f, from, n) }
        val r = p.reader(0, 0)
        assertFailsWith<FilePull.Gone> { r.read(ByteArray(10), 0, 10) }
        assertEquals(FilePull.AHEAD, asked.size)
        r.close()
        val quiet = p.quietMs()
        assertFailsWith<FilePull.Gone> { p.reader(0, 0).read(ByteArray(10), 0, 10) }
        assertTrue(quiet >= 60 && p.quietMs() >= quiet + 60, "asking anew must not hide how long the page has been silent")
        p.piece(answer(asked.first().id, ByteArray(FilePull.PIECE))) // late, and no longer wanted, but a sign of life
        p.reader(0, 0).close(); asked.toList().forEach { p.piece(answer(it.id, ByteArray(1))) }
        assertEquals(0, p.quietMs())
    }

    @Test fun goesOnWhenThePageComesBack() {
        val asked = java.util.Collections.synchronizedList(mutableListOf<Ask>())
        val p = FilePull(longArrayOf(film.size.toLong())) { id, f, from, n -> asked += Ask(id, f, from, n) }
        var got: ByteArray? = null
        val t = thread { got = p.reader(0, 0).all() }
        while (asked.size < 4) Thread.sleep(5)
        asked.clear() // the phone was locked: these questions went nowhere
        p.again()
        assertEquals(4, asked.size)
        asked.toList().forEach { p.give(it); p.give(it) } // answered twice does no harm
        t.join(3000)
        assertContentEquals(film, got)
    }

    @Test fun saysWhyItStops() {
        lateinit var p: FilePull
        p = FilePull(longArrayOf(50), 5000) { id, _, _, _ -> p.piece(answer(id, ByteArray(0))) }
        assertFailsWith<FilePull.Unreadable> { p.reader(0, 0).read(ByteArray(9), 0, 9) }
        p = FilePull(longArrayOf(50), 5000) { id, _, _, _ -> p.piece(answer(id, ByteArray(20))) } // the file shrank meanwhile
        assertFailsWith<FilePull.Unreadable> { p.reader(0, 0).read(ByteArray(9), 0, 9) }
        val q = FilePull(longArrayOf(50), 5000) { _, _, _, _ -> }
        val t = System.nanoTime()
        thread { Thread.sleep(50); q.close() }
        assertFailsWith<FilePull.Gone> { q.reader(0, 0).read(ByteArray(9), 0, 9) }
        assertTrue(System.nanoTime() - t < 2_000_000_000)
        assertFailsWith<FilePull.Gone> { q.reader(0, 0).read(ByteArray(9), 0, 9) }
    }

    @Test fun aPictureComesInOnePiece() {
        val jpg = ByteArray(70_000) { it.toByte() }
        lateinit var p: FilePull
        p = FilePull(longArrayOf(9)) { id, f, _, n -> assertEquals(1 to FilePull.ALL, f to n); p.piece(byteArrayOf(1)); p.piece(answer(id, jpg)) }
        assertContentEquals(jpg, p.picture(1, 100_000))
        assertFailsWith<FilePull.Unreadable> { p.picture(1, 1000) }
    }
}
