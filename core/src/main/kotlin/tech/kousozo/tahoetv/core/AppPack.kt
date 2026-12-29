package tech.kousozo.tahoetv.core

import org.json.JSONObject

/** The icon and banner pack: colours and a simplified mark for the apps people have on their TVs, drawn for ONCE in one
 *  style (`/packs/apps.json`). Any screen can draw them at any size; nothing is copied from the apps. */
object AppPack {
    /** [a] and [b] are the ground's two colours, [ink] the mark on them, [hue] the app's colour on a dark or light ground.
     *  The mark is a shape ([path], 24 x 24, even-odd) or a few letters ([mark]). */
    class Art internal constructor(j: JSONObject) {
        @JvmField val id: String = j.getString("id")
        @JvmField val name: String = j.getString("name")
        @JvmField val kind: String = j.getString("kind")
        @JvmField val a: Int = colour(j.getString("a"))
        @JvmField val b: Int = colour(j.getString("b"))
        @JvmField val ink: Int = colour(j.getString("ink"))
        @JvmField val hue: Int = colour(j.getString("hue"))
        @JvmField val mark: String? = j.optString("mark").ifEmpty { null }
        @JvmField val path: String? = j.optString("path").ifEmpty { null }
        internal val pkgs: List<String> = j.getJSONArray("pkg").let { l -> List(l.length()) { l.getString(it) } }
        internal val names: List<String> = j.optJSONArray("names")?.let { l -> List(l.length()) { l.getString(it) } }.orEmpty()
    }

    /** How the pack paints an app: on its own colours, on near-black, or on white. */
    @JvmField val STYLES: List<String> = listOf("color", "dark", "light")

    @JvmStatic
    val all: List<Art> by lazy {
        runCatching {
            val j = JSONObject(AppPack::class.java.getResourceAsStream("/packs/apps.json")!!.use { it.bufferedReader(Charsets.UTF_8).readText() })
            j.getJSONArray("apps").let { l -> List(l.length()) { Art(l.getJSONObject(it)) } }
        }.getOrDefault(emptyList())
    }

    private val exact: Map<String, Art> by lazy { HashMap<String, Art>().apply { for (a in all) for (p in a.pkgs) if (!p.endsWith("*")) put(p, a) } }
    private val prefixes: List<Pair<String, Art>> by lazy { all.flatMap { a -> a.pkgs.filter { it.endsWith("*") }.map { it.dropLast(1) to a } } }
    private val byName: Map<String, Art> by lazy { HashMap<String, Art>().apply { for (a in all) for (n in a.names) put(n, a) } }

    /** The art of an installed app: by its package, else by its exact name (an app rebuilt for one TV brand keeps its name). */
    @JvmStatic
    fun find(pkg: String?, label: String?): Art? {
        if (pkg != null) { exact[pkg]?.let { return it }; prefixes.firstOrNull { pkg.startsWith(it.first) }?.let { return it.second } }
        return label?.trim()?.lowercase()?.let { byName[it] }
    }

    // ------------------------------------------------------------------ colours

    private fun colour(s: String): Int = (0xFF000000L or s.removePrefix("#").toLong(16)).toInt()

    /** Relative luminance, 0 (black) to 1 (white). */
    @JvmStatic
    fun luminance(c: Int): Double {
        fun f(v: Int): Double { val s = v / 255.0; return if (s <= 0.04045) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * f(c shr 16 and 255) + 0.7152 * f(c shr 8 and 255) + 0.0722 * f(c and 255)
    }

    @JvmStatic
    fun contrast(x: Int, y: Int): Double { val p = luminance(x); val q = luminance(y); return (maxOf(p, q) + 0.05) / (minOf(p, q) + 0.05) }

    @JvmStatic
    fun mix(x: Int, y: Int, t: Double): Int {
        fun f(s: Int) = Math.round((x shr s and 255) * (1 - t) + (y shr s and 255) * t).toInt() shl s
        return (0xFF shl 24) or f(16) or f(8) or f(0)
    }

    /** [c] made lighter or darker until it reads on [ground] at [ratio] to 1. */
    @JvmStatic
    fun readable(c: Int, ground: Int, ratio: Double): Int {
        val to = if (luminance(ground) < 0.18) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        var t = 0.0; var out = c
        while (contrast(out, ground) < ratio && t < 1) { t += 0.05; out = mix(c, to, t) }
        return out
    }

    /** The four colours of one tile: ground top left, ground bottom right, the mark, the name. */
    class Paint(@JvmField val a: Int, @JvmField val b: Int, @JvmField val ink: Int, @JvmField val name: Int)

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF17181C.toInt()

    /** The tile of an app of the pack in one of [STYLES]. */
    @JvmStatic
    fun paint(art: Art, style: String): Paint =
        if (style == "dark" || style == "light") paint(art.hue, style) else Paint(art.a, art.b, art.ink, if (luminance(art.ink) < 0.1) art.ink else WHITE)

    /** The same for an app outside the pack, from the one colour its icon is known by. */
    @JvmStatic
    fun paint(hue: Int, style: String): Paint = when (style) {
        "dark" -> { val a = mix(hue, 0xFF1D1F26.toInt(), 0.84); Paint(a, 0xFF0C0D10.toInt(), readable(hue, a, 4.5), WHITE) }
        "light" -> { val b = mix(hue, 0xFFE8EAEF.toInt(), 0.88); Paint(WHITE, b, readable(hue, b, 3.2), BLACK) }
        else -> Paint(mix(hue, WHITE, 0.10), mix(hue, 0xFF000000.toInt(), 0.55), WHITE, WHITE)
    }
}
