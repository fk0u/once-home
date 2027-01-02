package tech.kousozo.tahoetv.core

/** Makes room on a TV that is already set up: switches the apps of [TvAdb.CATALOG] off or back on, and empties caches.
 *  Nothing is removed and no login is lost. The phone's twin of tools/debloat.sh. Blocking: run it off the main thread. */
class Tidy(private val tv: TvAdb) {
    /** Bytes; -1 where the TV doesn't say. */
    class Room(val ram: Long, val ramOf: Long, val disk: Long)
    class App(val bloat: TvAdb.Bloat, val on: Boolean)
    enum class Off { Done, Needed, Refused }

    fun room(): Room {
        val mem = tv.sh("cat /proc/meminfo")
        fun kb(k: String) = Regex("(?m)^$k:\\s+(\\d+)").find(mem)?.groupValues?.get(1)?.toLongOrNull()
        val free = kb("MemAvailable") ?: kb("MemFree")?.let { f -> f + (kb("Cached") ?: 0) } // MemAvailable is missing on old kernels
        return Room(free?.times(1024) ?: -1, kb("MemTotal")?.times(1024) ?: -1, tv.freeBytes())
    }

    /** What of the list is on this TV, on or off. */
    fun apps(): List<App> {
        val have = tv.packages(); val off = tv.disabled()
        return TvAdb.CATALOG.filter { it.pkg in have && !TvAdb.protectedPkg(it.pkg) }.map { App(it, it.pkg !in off) }
    }

    fun off(pkg: String): Off {
        if (needed(pkg)) return Off.Needed
        tv.sh("pm disable-user --user 0 $pkg")
        return if (pkg in tv.disabled()) Off.Done else Off.Refused // the answer's wording differs per TV: the list is the proof
    }

    fun on(pkg: String): Boolean { tv.sh("pm enable $pkg"); return pkg !in tv.disabled() }

    /** A TV set up before ONCE asked for this gets it here. */
    fun keepOnce(): Boolean = tv.keepRunning()

    fun trim() { tv.sh("pm trim-caches 999G") }

    /** Not on the list, never to be touched, or in use on this very TV as its Home, keyboard or accessibility service. */
    private fun needed(pkg: String): Boolean =
        TvAdb.CATALOG.none { it.pkg == pkg } || TvAdb.protectedPkg(pkg) || pkg == home ||
            listOf("default_input_method", "enabled_input_methods", "enabled_accessibility_services")
                .any { k -> tv.sh("settings get secure $k").split(':', '\n').any { it.trim().substringBefore('/') == pkg } }

    /** Asking Android 6 means pressing Home, so there it is not asked: nothing on the list is a Home on Android 6. */
    private val home by lazy { if (tv.sdk < 24) "" else tv.homePackage() }
}
