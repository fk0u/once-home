package tech.kousozo.tahoetv.core

import org.json.JSONArray
import org.json.JSONObject

/** The TVs, boxes, sticks and projectors ONCE knows, and what their remotes look like (`packs/devices.json`, the one source for
 *  the TV app, the phone app and docs/DEVICES.md). A remote is a picture made of rows of keys, so adding one is a few lines of
 *  data; every key knows its Android key codes, so the right one lights up when it is pressed. */
object DeviceBook {
    /** One kind of key. [help] names its line of text ("rk.<help>"); "tv" means Android keeps the key for itself. */
    class KeyKind(@JvmField val name: String, @JvmField val codes: List<Int>, @JvmField val glyph: String?, @JvmField val text: String?, @JvmField val app: String?,
                  @JvmField val ink: Int, @JvmField val fill: Int, @JvmField val help: String)

    enum class Shape { ROUND, PILL, UPPER, LOWER, OK, UP, DOWN, LEFT, RIGHT, SIDE_UPPER, SIDE_LOWER }

    /** A key on a remote, in millimetres from the remote's top left. For the four arrows the box is the whole ring's. */
    class Key(@JvmField val kind: KeyKind, @JvmField val shape: Shape, @JvmField val x: Float, @JvmField val y: Float, @JvmField val w: Float, @JvmField val h: Float)

    class Remote(@JvmField val id: String, @JvmField val name: String, @JvmField val infrared: Boolean, @JvmField val w: Float, @JvmField val h: Float, @JvmField val round: Float,
                 @JvmField val body: Int, @JvmField val keyFill: Int, @JvmField val ink: Int, @JvmField val ringFill: Int, @JvmField val keys: List<Key>) {
        fun has(name: String) = keys.any { it.kind.name == name }
    }

    class Device(@JvmField val id: String, @JvmField val brand: String, @JvmField val name: String, @JvmField val form: String, @JvmField val remote: String,
                 @JvmField val makers: List<String>, @JvmField val models: List<String>, @JvmField val status: String)

    private val json: JSONObject by lazy { JSONObject(DeviceBook::class.java.getResourceAsStream("/packs/devices.json")!!.use { it.readBytes().toString(Charsets.UTF_8) }) }

    private fun strings(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    private fun color(s: String?, or: Int) = if (s.isNullOrEmpty()) or else s.removePrefix("#").toLong(16).toInt() or (0xFF shl 24)

    @JvmStatic val kinds: Map<String, KeyKind> by lazy {
        val o = json.getJSONObject("keys")
        o.keys().asSequence().associateWith { k ->
            val j = o.getJSONObject(k); val c = j.optJSONArray("codes")
            KeyKind(k, if (c == null) emptyList() else (0 until c.length()).map { c.getInt(it) }, j.optString("glyph").ifEmpty { null }, j.optString("text").ifEmpty { null },
                j.optString("app").ifEmpty { null }, color(j.optString("ink"), 0), color(j.optString("fill"), 0), j.optString("help", "tv"))
        }
    }

    /** A key's sign as an SVG path in a 24 x 24 box. */
    @JvmStatic fun glyph(name: String): String = json.getJSONObject("glyphs").getString(name)

    @JvmStatic val remotes: List<Remote> by lazy { val o = json.getJSONObject("remotes"); o.keys().asSequence().map { remote(it, o.getJSONObject(it)) }.sortedBy { it.name.lowercase() }.toList() }
    @JvmStatic fun remote(id: String): Remote = remotes.firstOrNull { it.id == id } ?: remotes.first { it.id == "standard" }

    @JvmStatic val devices: List<Device> by lazy {
        val a = json.getJSONArray("devices")
        (0 until a.length()).map { a.getJSONObject(it) }.map { j ->
            Device(j.getString("id"), j.optString("brand"), j.getString("name"), j.getString("form"), j.getString("remote"), strings(j.optJSONArray("makers")), strings(j.optJSONArray("models")), j.optString("status", "should"))
        }
    }

    private fun matches(rule: String, model: String) = if (rule.endsWith("*")) model.startsWith(rule.dropLast(1), true) else model.equals(rule, true)

    /** The device behind Android's own names: its exact model, then a model family ("MiTV*"), then its maker. Many makers sell TVs
     *  under one shared model name ("Smart TV"), so a rule with both a maker and that name wins over either. */
    @JvmStatic fun find(maker: String?, model: String?): Device? {
        val b = maker.orEmpty().trim().lowercase(); val m = model.orEmpty().trim()
        fun made(d: Device) = d.makers.any { b == it || b.startsWith("$it ") }
        return devices.firstOrNull { d -> made(d) && d.models.any { matches(it, m) } }
            ?: devices.firstOrNull { d -> d.makers.isEmpty() && d.models.any { !it.endsWith("*") && matches(it, m) } }
            ?: devices.filter { d -> d.models.any { it.endsWith("*") && matches(it, m) } }.maxByOrNull { d -> d.models.filter { matches(it, m) }.maxOf { it.length } }
            ?: devices.lastOrNull { made(it) }
    }

    /** A name people know: "Mi TV Stick" for "Xiaomi MiTV-AESP0"; the raw names when the device isn't in the book. */
    @JvmStatic fun name(maker: String?, model: String?): String {
        find(maker, model)?.let { return it.name }
        val b = maker.orEmpty().trim().takeIf { !it.equals("unknown", true) }.orEmpty(); val m = model.orEmpty().trim()
        return if (b.isEmpty() || m.startsWith(b, true)) m.ifEmpty { b } else "$b $m".trim()
    }

    /** The same for the two names in one ("Xiaomi MiTV-AESP0"), as a TV tells the phone. */
    @JvmStatic fun name(both: String): String { val s = both.trim(); return find(s.substringBefore(' '), s.substringAfter(' ', s))?.name ?: s.removePrefix("unknown ") }

    /** The key on [r] a key code belongs to, null when this remote's picture has none. */
    @JvmStatic fun key(r: Remote, code: Int): Key? = r.keys.firstOrNull { code == it.kind.codes.firstOrNull() } ?: r.keys.firstOrNull { code in it.kind.codes }
    @JvmStatic fun kind(code: Int): KeyKind? = kinds.values.firstOrNull { code == it.codes.firstOrNull() } ?: kinds.values.firstOrNull { code in it.codes }

    // ------------------------------------------------------------------ rows → keys

    /** `[y, "back home menu"]` is a row of keys centred on y, spread evenly; `.` leaves a gap, `name~` is a wide key, `vol:24` a rocker
     *  24 mm tall, `ring` the arrows with OK in the middle. "side": [y, height] puts a volume rocker on the edge. */
    private fun remote(id: String, j: JSONObject): Remote {
        val size = j.getJSONArray("size"); val w = size.getDouble(0).toFloat(); val h = size.getDouble(1).toFloat()
        val body = color(j.getString("body"), 0); val ring = j.getDouble("ring").toFloat(); val key = j.optDouble("key", 9.0).toFloat()
        val keyFill = color(j.optString("keys"), AppPack.mix(body, -0x1, 0.10)); val ink = color(j.optString("ink"), -0x1)
        val keys = ArrayList<Key>(); val rows = j.getJSONArray("rows")
        fun kind(n: String) = kinds[n] ?: error("$id: no key \"$n\"")
        for (i in 0 until rows.length()) {
            val y = rows.getJSONArray(i).getDouble(0).toFloat(); val t = rows.getJSONArray(i).getString(1).split(' ')
            val side = w * 0.07f; val step = (w - 2 * side) / t.size
            t.forEachIndexed { n, token ->
                val x = side + step * (n + 0.5f); val name = token.substringBefore(':').removeSuffix("~")
                when {
                    token == "." -> Unit
                    token == "ring" -> {
                        for ((s, k) in listOf(Shape.UP to "up", Shape.DOWN to "down", Shape.LEFT to "left", Shape.RIGHT to "right")) keys.add(Key(kind(k), s, x - ring / 2, y - ring / 2, ring, ring))
                        val c = ring * 0.44f; keys.add(Key(kind("ok"), Shape.OK, x - c / 2, y - c / 2, c, c))
                    }
                    ':' in token -> {
                        val tall = token.substringAfter(':').toFloat()
                        keys.add(Key(kind(name + "up"), Shape.UPPER, x - key / 2, y - tall / 2, key, tall / 2)); keys.add(Key(kind(name + "down"), Shape.LOWER, x - key / 2, y, key, tall / 2))
                    }
                    token.endsWith("~") -> { val pw = minOf(step * 0.9f, w * 0.42f); val ph = key * 0.78f; keys.add(Key(kind(name), Shape.PILL, x - pw / 2, y - ph / 2, pw, ph)) }
                    else -> { val d = minOf(key, step * 0.86f); keys.add(Key(kind(name), Shape.ROUND, x - d / 2, y - d / 2, d, d)) }
                }
            }
        }
        j.optJSONArray("side")?.let { val y = it.getDouble(0).toFloat(); val t = it.getDouble(1).toFloat(); keys.add(Key(kind("volup"), Shape.SIDE_UPPER, w - 0.6f, y, 2.2f, t / 2)); keys.add(Key(kind("voldown"), Shape.SIDE_LOWER, w - 0.6f, y + t / 2, 2.2f, t / 2)) }
        return Remote(id, j.getString("name"), j.optString("link") == "ir", w, h, j.optDouble("round", 8.0).toFloat(), body, keyFill, ink, color(j.optString("ringfill"), AppPack.mix(body, if (AppPack.luminance(body) > 0.4) -0x1000000 else -0x1, 0.07)), keys)
    }
}
