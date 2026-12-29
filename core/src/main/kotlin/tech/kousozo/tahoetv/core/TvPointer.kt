package tech.kousozo.tahoetv.core

import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The phone as a touchpad for ONCE's own cursor on the TV. Unlike [TvPad] it needs no network debugging, only ONCE's accessibility help there.
 *  Calls return at once; one thread sends, joining movements that pile up on a slow network instead of playing them late. */
class TvPointer internal constructor(private val busy: () -> Boolean, private val send: (Protocol.Message) -> Unit) : TvMouse {
    private val line = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "tv-pointer").apply { isDaemon = true } }
    private var x = 0f; private var y = 0f; private var wheel = 0f; private var pan = 0f
    private val queue = ArrayDeque<Protocol.Message>()
    private var due = false
    private var sentAt = 0L

    @Synchronized override fun move(dx: Float, dy: Float, wheel: Float) {
        x += dx; y += dy; this.wheel += wheel
        soon()
    }

    @Synchronized override fun pan(by: Float) { pan += by; soon() }

    private fun soon() {
        if (due || line.isShutdown) return
        due = true
        line.schedule(::next, (sentAt + GAP_MS - System.currentTimeMillis()).coerceIn(0, GAP_MS), TimeUnit.MILLISECONDS)
    }

    private fun next() {
        if (busy() && !line.isShutdown) { line.schedule(::next, GAP_MS, TimeUnit.MILLISECONDS); return }
        synchronized(this) { due = false; sentAt = System.currentTimeMillis(); join() }
        drain()
    }

    private fun join() {
        if (x != 0f || y != 0f || wheel != 0f || pan != 0f) queue.add(Protocol.Pointer(x, y, wheel, pan = pan))
        x = 0f; y = 0f; wheel = 0f; pan = 0f
    }

    private fun drain() { while (true) send(synchronized(this) { queue.poll() } ?: return) }

    /** In order: a tap lands where the movement before it ended, not where the one after it goes. */
    @Synchronized private fun now(m: Protocol.Message) { if (!line.isShutdown) { join(); queue.add(m); line.execute(::drain) } }

    override fun button(b: Int, down: Boolean) { if (b == 0) now(Protocol.Pointer(act = if (down) "down" else "up")) else if (b == 3 && down) now(Protocol.Key("back")) }
    override fun click(b: Int) { if (b == 0) now(Protocol.Pointer(act = "tap")) else button(b, true) }
    override fun lift() = now(Protocol.Pointer(act = "lift"))
    /** Takes the cursor off the TV. */
    override fun close() {
        synchronized(this) { now(Protocol.Pointer(act = "bye")); line.shutdown() }
        line.awaitTermination(300, TimeUnit.MILLISECONDS) // whoever closes this closes the connection next
    }

    private companion object { const val GAP_MS = 14L } // about once a frame
}
