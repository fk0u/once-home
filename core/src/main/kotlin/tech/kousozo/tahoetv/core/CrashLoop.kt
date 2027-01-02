package tech.kousozo.tahoetv.core

/** Counts how often the TV's Home started without getting anywhere, so a Home that keeps crashing ends on a plain page
 *  (Rescue) instead of starting over for ever. Pure, so it can be tested; the launcher keeps the number on disk. */
object CrashLoop {
    const val TIMES = 3

    /** [rescue]: show the plain page now. [starts]: the number to keep. */
    class Start(@JvmField val rescue: Boolean, @JvmField val starts: Int)

    /** Home starts, after [starts] starts that did not last. After the plain page one more try is allowed, not three. */
    @JvmStatic fun start(starts: Int): Start = if (starts >= TIMES) Start(true, TIMES - 1) else Start(false, starts + 1)

    /** Home is hidden. That counts as "left the normal way" only once setup is done: on a first run it is ONCE's own setup
     *  that hides it, and a setup that crashes brings Home back, which would start the count over each time. */
    @JvmStatic fun hidden(starts: Int, setupDone: Boolean): Int = if (setupDone) 0 else starts
}
