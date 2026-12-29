package tech.kousozo.tahoetv.core

import java.io.File

/**
 * "Share what's on": off until the viewer switches it on. While on, this device tells the ONCE server what it is doing
 * now (never a list of what it did), and the server sees the address the call came from. Switching it off deletes what the
 * server kept; that is tried again until the server has answered, also after a restart.
 */
object ActivityShare {
    /** The viewer's switch, in the app's own preferences. */
    const val PREF = "share_activity"

    /** [kind]: live (with the channel's name), recording, cast, app (looking around in ONCE) or away (ONCE is not in front). */
    data class Now(val kind: String, val title: String = "")

    interface Source {
        fun enabled(): Boolean
        /** What is on now; null says nothing at all (the Kids profile). */
        fun now(): Now?
    }

    private const val LOOK_MS = 60_000L
    private const val REPEAT_MS = 5 * 60_000L
    private val lock = Object()
    private var nudged = false
    private var worker: Thread? = null

    /** The switch was moved: act now instead of at the next look. */
    @JvmStatic fun changed() = synchronized(lock) { nudged = true; lock.notifyAll() }

    @JvmStatic
    fun start(storageDir: File?, profile: ControlPlane.DeviceProfile, source: Source) {
        val sender = Sender(File(storageDir ?: ControlPlane.defaultStorageDir(), "activity_shared"), source) { ControlPlane.sendActivity(profile, it) }
        synchronized(lock) {
            worker?.interrupt()
            worker = Thread({
                try {
                    while (true) {
                        sender.look(System.currentTimeMillis())
                        synchronized(lock) { if (!nudged) lock.wait(LOOK_MS); nudged = false }
                    }
                } catch (_: InterruptedException) {}
            }, "once-activity").apply { isDaemon = true; start() }
        }
    }

    /** One look at the source, and a call to the server when there is something to say. [shared] exists while the server has something of ours. */
    internal class Sender(private val shared: File, private val source: Source, private val send: (Now?) -> Boolean) {
        private var last: Now? = null
        private var lastAt = 0L

        fun look(at: Long) {
            if (!source.enabled()) {
                last = null
                if (shared.exists() && send(null)) shared.delete()
                return
            }
            val now = runCatching { source.now() }.getOrNull() ?: run { last = null; return }
            if (now == last && at - lastAt < REPEAT_MS) return
            // written down first: an answer that got lost must still be deleted later
            if (!shared.exists() && !runCatching { shared.createNewFile() }.getOrDefault(false)) return
            if (send(now)) { last = now; lastAt = at }
        }
    }
}
