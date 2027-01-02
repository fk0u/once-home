package tech.kousozo.tahoetv.core

/** Which apps are on the TV's dock, and in what order. Pure, so it can be tested: an app that stands on the dock must be in
 *  this list, because its menu offers "take off" only then ("Dock is full" and no way out, until 4.1). */
object DockPins {
    /** A built-in app: [now] = the package it has on this TV, [pkgs] = every package it ever had. */
    class Module(@JvmField val id: String, @JvmField val now: String, @JvmField val pkgs: List<String>)

    /** [saved] with the built-in apps in it: they are on the dock until someone takes them off ([off]: their ids), installed or not. */
    @JvmStatic fun pins(saved: List<String>, off: Collection<String>, modules: List<Module>): MutableList<String> {
        val l = saved.toMutableList()
        for (m in modules) {
            val at = l.indexOfFirst { it in m.pkgs }
            if (at >= 0) { // one tile, under the id it has now
                l[at] = m.now
                for (i in l.indices.reversed()) if (i > at && l[i] in m.pkgs) l.removeAt(i)
            } else if (m.id !in off) l.add(m.now)
        }
        return l
    }

    /** The built-in apps left out of [pins] on purpose: they stay off. */
    @JvmStatic fun off(pins: Collection<String>, modules: List<Module>): List<String> =
        modules.filter { m -> m.pkgs.none { it in pins } }.map { it.id }
}
