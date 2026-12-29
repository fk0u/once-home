package tech.kousozo.tahoetv.core

import java.io.File
import java.io.IOException
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** What a touchpad on the phone drives: Android's real mouse ([TvPad]) or ONCE's own cursor on the TV ([TvPointer]). */
interface TvMouse : AutoCloseable {
    /** Moves the cursor by [dx], [dy]; [wheel] in notches, up is positive. */
    fun move(dx: Float, dy: Float, wheel: Float = 0f)
    /** Scrolls sideways, in notches: a row's content to the right is positive. */
    fun pan(by: Float) {}
    /** 0 = select, 3 = Back. Down, then up, holds or drags. */
    fun button(b: Int, down: Boolean)
    fun click(b: Int = 0) { button(b, true); button(b, false) }
    /** The fingers that scrolled have left the phone. */
    fun lift() {}
}

/** The phone as the TV's mouse and gamepad. Android's own `hid` command makes a virtual device from what it reads on its input,
 *  so the cursor is the system's and the buttons reach every app that takes a mouse or a gamepad. Needs network debugging on the TV,
 *  which has already asked "Allow USB debugging?" for this phone. The devices are gone the moment the connection is.
 *  Calls return at once; one thread writes, joining movements that pile up on a slow network instead of playing them late. */
class TvPad internal constructor(private val write: (String) -> Unit, private val end: () -> Unit, private val onLost: () -> Unit) : TvMouse {
    private class Report(val id: Int, val data: IntArray)
    private val queue = LinkedBlockingDeque<Report>()
    private val made = mutableSetOf<Int>()
    @Volatile private var closed = false
    private var held = 0
    private var fx = 0f; private var fy = 0f; private var fw = 0f

    private var hat = 8 // as last sent

    private val writer = Thread({
        try {
            while (!closed) {
                val r = queue.poll(1, TimeUnit.SECONDS) ?: continue
                if (made.add(r.id)) write(register(r.id))
                pieces(r).forEach { write("""{"id":${r.id},"command":"report","report":[${it.joinToString(",")}]}""") }
                // the network can hand over a press and its release together, and Android then sees neither: the TV itself keeps each direction long enough
                if (r.id == GAMEPAD && r.data[2] != hat) { hat = r.data[2]; write("""{"id":$GAMEPAD,"command":"delay","duration":40}""") }
                Thread.sleep(8) // about 120 a second: smoother than the screen, and no flood
            }
        } catch (_: InterruptedException) {
        } catch (_: IOException) { if (!closed) onLost() }
    }, "tv-pad").apply { isDaemon = true; start() }

    /** Moves the cursor by [dx], [dy] TV pixels; [wheel] in notches, up is positive. Parts of a pixel are kept for the next call. */
    @Synchronized override fun move(dx: Float, dy: Float, wheel: Float) {
        fx += dx; fy += dy; fw += wheel
        val x = fx.toInt(); val y = fy.toInt(); val w = fw.toInt()
        if (x == 0 && y == 0 && w == 0) return
        fx -= x; fy -= y; fw -= w
        val last = queue.pollLast()
        if (last != null && last.id == MOUSE && last.data[0] == held) { last.data[1] += x; last.data[2] += y; last.data[3] += w; queue.add(last) }
        else { if (last != null) queue.add(last); queue.add(Report(MOUSE, intArrayOf(held, x, y, w))) }
    }

    /** 0 = left (select), 1 = right, 2 = middle, 3 = the side button, which Android takes as Back in every app. */
    @Synchronized override fun button(b: Int, down: Boolean) {
        held = if (down) held or (1 shl b) else held and (1 shl b).inv()
        queue.add(Report(MOUSE, intArrayOf(held, 0, 0, 0)))
    }

    /** The gamepad as it is now: [buttons] bits from [Key], [hat] 0 = up, clockwise to 7, 8 = nothing, sticks -1..1. */
    @Synchronized fun pad(buttons: Int, hat: Int, lx: Float, ly: Float, rx: Float, ry: Float) {
        fun axis(v: Float) = (v.coerceIn(-1f, 1f) * 127).toInt() and 0xFF
        val d = intArrayOf(buttons and 0xFF, buttons shr 8 and 0xFF, hat.coerceIn(0, 8), axis(lx), axis(ly), axis(rx), axis(ry))
        val last = queue.pollLast()
        // only the sticks moved: the newest position is all that matters
        if (last != null && !(last.id == GAMEPAD && (0..2).all { last.data[it] == d[it] })) queue.add(last)
        queue.add(Report(GAMEPAD, d))
    }

    /** Makes the device before it is needed. The TV takes over half a second to know a new one, and a press made meanwhile reaches it
     *  together with its release, too short to count. */
    fun ready(gamepad: Boolean) = if (gamepad) pad(0, 8, 0f, 0f, 0f, 0f) else synchronized(this) { queue.add(Report(MOUSE, intArrayOf(held, 0, 0, 0))); Unit }

    override fun close() { closed = true; writer.interrupt(); runCatching(end) }

    /** This TV's Android has no `hid` command. */
    class NoHid : IOException("no hid")

    /** Buttons as Linux numbers a generic gamepad: Android's own key map turns them into A, B, X, Y, L1… */
    enum class Key(val bit: Int) { A(0), B(1), X(3), Y(4), L1(6), R1(7), L2(8), R2(9), SELECT(10), START(11), HOME(12), L3(13), R3(14); val mask get() = 1 shl bit }

    companion object {
        internal const val MOUSE = 1
        internal const val GAMEPAD = 2
        private val MOUSE_MAP = intArrayOf(0x05, 1, 0x09, 2, 0xA1, 1, 0x09, 1, 0xA1, 0,
            0x05, 9, 0x19, 1, 0x29, 5, 0x15, 0, 0x25, 1, 0x95, 5, 0x75, 1, 0x81, 2, 0x95, 1, 0x75, 3, 0x81, 3, // five buttons
            0x05, 1, 0x09, 0x30, 0x09, 0x31, 0x09, 0x38, 0x15, 0x81, 0x25, 0x7F, 0x75, 8, 0x95, 3, 0x81, 6, 0xC0, 0xC0) // X, Y, wheel
        private val PAD_MAP = intArrayOf(0x05, 1, 0x09, 5, 0xA1, 1,
            0x05, 9, 0x19, 1, 0x29, 16, 0x15, 0, 0x25, 1, 0x75, 1, 0x95, 16, 0x81, 2,
            0x05, 1, 0x09, 0x39, 0x15, 0, 0x25, 7, 0x35, 0, 0x46, 0x3B, 1, 0x65, 0x14, 0x75, 4, 0x95, 1, 0x81, 0x42, // the hat: 8 is "nothing"
            0x65, 0, 0x45, 0, 0x75, 4, 0x95, 1, 0x81, 3,
            0x09, 0x30, 0x09, 0x31, 0x09, 0x32, 0x09, 0x35, 0x15, 0x81, 0x25, 0x7F, 0x75, 8, 0x95, 4, 0x81, 2, 0xC0)

        internal fun register(id: Int): String {
            val pad = id == GAMEPAD
            return """{"id":$id,"command":"register","name":"ONCE ${if (pad) "Gamepad" else "Mouse"}","vid":${0x1209},"pid":${0x4F4E + id},"bus":"bluetooth","descriptor":[${(if (pad) PAD_MAP else MOUSE_MAP).joinToString(",")}]}""" +
                "\n" + """{"id":$id,"command":"delay","duration":600}""" // the TV needs a moment before it listens to a new device
        }

        /** One report holds at most 127 steps each way: a longer jump goes as several. */
        internal fun pieces(d: IntArray): List<IntArray> {
            var x = d[1]; var y = d[2]; var w = d[3]
            val out = mutableListOf<IntArray>()
            do {
                val n = maxOf(1, (maxOf(abs(x), abs(y), abs(w)) + 126) / 127)
                val px = x / n; val py = y / n; val pw = w / n
                out += intArrayOf(d[0], px and 0xFF, py and 0xFF, pw and 0xFF)
                x -= px; y -= py; w -= pw
            } while (x != 0 || y != 0 || w != 0)
            return out
        }
        private fun pieces(r: Report) = if (r.id == MOUSE) pieces(r.data) else listOf(r.data)

        /** Blocking. Fails with an [InstallException] that says what to do, like the installer. */
        fun open(host: String, keyDir: File, onLost: () -> Unit): TvPad {
            val tv = Installer.connect(host, keyDir)
            try {
                if (tv.sdk < 26 || "hid" !in tv.sh("ls /system/bin/hid 2>/dev/null")) throw NoHid()
                val pipe = tv.pipe("hid -")
                return TvPad({ pipe.sink.writeUtf8(it).writeUtf8("\n"); pipe.sink.flush() }, { runCatching { pipe.close() }; tv.close() }, onLost)
            } catch (e: Exception) { tv.close(); throw e }
        }
    }
}
