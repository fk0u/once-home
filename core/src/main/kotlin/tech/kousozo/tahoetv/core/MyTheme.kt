package tech.kousozo.tahoetv.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** A Home theme the viewer wrote: a small CSS file, read into the numbers the TV draws with. The TV has no browser, so only
 *  the selectors and properties of docs/THEMES.md mean something; the rest is skipped and reported by line, never an error.
 *  Text always stays readable: backgrounds and surfaces that are too bright for it are darkened. */
data class MyTheme(
    val name: String = "",
    val layout: String = "tvos",              // the Home it sits on: tvos, material or minimal
    val accent: Int = Brand.CYAN, val onAccent: Int = Brand.ON_CYAN,
    val focus: Int = Brand.FOCUS_RING, val focusScale: Float = 1.12f,
    val base: List<Int> = listOf(0xFF2A211C.toInt(), 0xFF15100D.toInt()), val angle: Float = 180f,
    val glows: List<Glow> = emptyList(),
    val surface: Int = 0xFF241C18.toInt(), val glass: Boolean = false,
    val radius: Int = 28, val buttonRadius: Int = 999,
    val button: Int? = null, val onButton: Int? = null,
    val text: Int = Brand.SNOW, val live: Int = 0xFFD92D20.toInt(),
    val font: String = "", val hidden: Set<String> = emptySet(),
) {
    /** A soft light: centre in parts of the screen, radius in parts of its width, colour with its alpha. */
    data class Glow(val x: Float, val y: Float, val r: Float, val color: Int)
    /** Something in the CSS the TV could not use: an [I18n] key and the word it is about. */
    data class Note(val line: Int, val key: String, val arg: String)
    data class Result(val theme: MyTheme, val notes: List<Note>)

    val buttonFill get() = button ?: accent
    val buttonInk get() = onButton ?: ink(buttonFill)

    /** The background at ([x], [y]) in parts of the screen, opaque. */
    fun colorAt(x: Float, y: Float): Int {
        var r: Float; var g: Float; var b: Float
        if (base.size == 1) base[0].let { r = ch(it, 16); g = ch(it, 8); b = ch(it, 0) } else {
            val a = Math.toRadians(angle.toDouble()); val dx = sin(a).toFloat(); val dy = -cos(a).toFloat() // CSS: 0deg points up, 90deg right
            val px = (x - .5f) * 16; val py = (y - .5f) * 9
            val half = (abs(dx) * 16 + abs(dy) * 9) / 2
            val t = (((px * dx + py * dy) / half + 1) / 2).coerceIn(0f, 1f) * (base.size - 1)
            val i = t.toInt().coerceAtMost(base.size - 2); val f = t - i
            r = mix(ch(base[i], 16), ch(base[i + 1], 16), f); g = mix(ch(base[i], 8), ch(base[i + 1], 8), f); b = mix(ch(base[i], 0), ch(base[i + 1], 0), f)
        }
        for (k in glows) {
            val d = hypot((x - k.x), (y - k.y) * 9 / 16) / k.r
            if (d >= 1) continue
            val f = (1 - d).let { it * it * (3 - 2 * it) } * (k.color ushr 24) / 255f
            r = mix(r, ch(k.color, 16), f); g = mix(g, ch(k.color, 8), f); b = mix(b, ch(k.color, 0), f)
        }
        return rgb(r, g, b)
    }

    /** The background as [w] x [h] pixels. */
    fun paint(w: Int, h: Int) = IntArray(w * h) { colorAt((it % w + .5f) / w, (it / w + .5f) / h) }

    /** The theme as a CSS file, for the TV's own editor and for "download". */
    fun css(): String = buildString {
        append("@once { name: \"").append(name.replace(Regex("[\"\\\\{};\n]"), "")).append("\"; layout: ").append(LAYOUTS.entries.first { it.value == layout }.key).append("; }\n\n")
        append(":root {\n  --accent: ").append(hex(accent)).append(";\n  --accent-text: ").append(hex(onAccent)).append(";\n}\n\n")
        append("body {\n  color: ").append(hex(text)).append(";\n")
        if (font.isNotEmpty()) append("  font-family: ").append(font).append(";\n")
        append("  background:\n")
        for (g in glows) append("    radial-gradient(circle at ${pct(g.x)} ${pct(g.y)}, ${hex(g.color)}, transparent ${pct(g.r)}),\n")
        append(if (base.size == 1) "    ${hex(base[0])};\n" else "    linear-gradient(${num(angle)}deg, ${base.joinToString(", ") { hex(it) }});\n").append("}\n\n")
        append(".surface {\n  background: ${hex(surface)};\n  backdrop-filter: ${if (glass) "blur(24px)" else "none"};\n}\n\n.card { border-radius: ${radius}px; }\n\n")
        append(".button {\n  background: ${hex(buttonFill)};\n  color: ${hex(buttonInk)};\n  border-radius: ${buttonRadius}px;\n}\n\n")
        append(".focus {\n  outline-color: ${hex(focus)};\n  transform: scale(${num(focusScale)});\n}\n\n.live { background: ${hex(live)}; }\n\n")
        for (p in PARTS) append(".$p { display: ").append(if (p in hidden) "none" else "block").append("; }\n")
    }.trimEnd()

    companion object {
        const val MAX_CSS = 16_384
        /** Names in the CSS → the TV's own ids. */
        val LAYOUTS = linkedMapOf("dock" to "tvos", "flow" to "material", "clean" to "minimal")
        val PARTS = listOf("greeting", "hero", "channels", "clock", "widgets")
        val FONTS = listOf("quicksand", "outfit", "system", "serif")

        /** The colours of the built-in Nothing look, on every screen: black or paper white, and one red. */
        @JvmStatic fun nothing(light: Boolean): MyTheme {
            val page = if (light) 0xFFEFEFED.toInt() else 0xFF shl 24; val ink = if (light) 0xFF111112.toInt() else WHITE; val red = 0xFFD71921.toInt()
            return MyTheme("Nothing", "nothing", red, WHITE, ink, 1.08f, listOf(page), surface = if (light) WHITE else 0xFF1B1B1D.toInt(), radius = 28, buttonRadius = 36,
                button = ink, onButton = if (light) WHITE else 0xFF111112.toInt(), text = ink, live = red, font = "outfit")
        }

        private const val WHITE = 0xFFFFFFFF.toInt(); private const val DARK = 0xFF15100D.toInt()

        @JvmStatic fun parse(css: String?): Result {
            val src = (css ?: "").take(MAX_CSS)
            val clean = Regex("/\\*.*?(\\*/|$)", RegexOption.DOT_MATCHES_ALL).replace(src) { m -> m.value.filter { it == '\n' } } // keeps the line numbers
            val notes = ArrayList<Note>(); var t = MyTheme()
            var accentText: Int? = null
            fun line(at: Int) = clean.substring(0, at.coerceAtMost(clean.length)).count { it == '\n' } + 1
            for (rule in Regex("([^{}]+)\\{([^{}]*)\\}").findAll(clean)) {
                val selAt = rule.range.first + rule.groupValues[1].indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                val sels = rule.groupValues[1].split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                val known = sels.filter { it in setOf("@once", ":root", "body", ".surface", ".card", ".button", ".focus", ".live") || it.removePrefix(".") in PARTS && it.startsWith(".") }
                (sels - known.toSet()).forEach { notes += Note(line(selAt), "theme.n_selector", it.take(40)) }
                if (known.isEmpty()) continue
                var at = rule.range.first + rule.groupValues[1].length + 1
                for (raw in rule.groupValues[2].split(';')) {
                    val propLine = line(at + raw.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)); at += raw.length + 1
                    if (raw.isBlank()) continue
                    val prop = raw.substringBefore(':').trim().lowercase(); val v = raw.substringAfter(':', "").replace(Regex("\\s+"), " ").trim()
                    for (sel in known) {
                        fun bad() { notes += Note(propLine, "theme.n_value", "$prop: ${v.take(40)}") }
                        fun unknown() { notes += Note(propLine, "theme.n_property", prop.take(40)) }
                        fun color(use: (Int) -> Unit) { val c = color(v); if (c == null) bad() else use(c or (0xFF shl 24)) }
                        fun number(lo: Float, hi: Float, use: (Float) -> Unit) { val n = Regex("-?\\d*\\.?\\d+").find(v)?.value?.toFloatOrNull(); if (n == null) bad() else use(n.coerceIn(lo, hi)) }
                        val isBg = prop == "background" || prop == "background-color" || prop == "background-image"
                        when {
                            sel == "@once" && prop == "name" -> t = t.copy(name = v.trim('"', '\'', ' ').take(40))
                            (sel == "@once" || sel == ":root") && (prop == "layout" || prop == "--layout") -> LAYOUTS[v.lowercase().trim('"')]?.let { t = t.copy(layout = it) } ?: bad()
                            sel == ":root" && prop == "--accent" -> color { t = t.copy(accent = it) }
                            sel == ":root" && prop == "--accent-text" -> color { accentText = it }
                            sel == "body" && isBg -> background(v)?.let { (b, a, g) -> t = t.copy(base = b, angle = a, glows = g) } ?: bad()
                            sel == "body" && prop == "color" -> color { t = t.copy(text = it) }
                            sel == "body" && prop == "font-family" -> FONTS.firstOrNull { f -> v.lowercase().split(',').any { it.trim(' ', '"', '\'').let { x -> x == f || f == "system" && x in setOf("system-ui", "sans-serif") } } }
                                ?.let { t = t.copy(font = it) } ?: bad()
                            sel == ".surface" && isBg -> color { t = t.copy(surface = it) }
                            sel == ".surface" && (prop == "backdrop-filter" || prop == "-webkit-backdrop-filter") -> t = t.copy(glass = v.contains("blur"))
                            sel == ".card" && prop == "border-radius" -> number(0f, 60f) { t = t.copy(radius = it.toInt()) }
                            sel == ".button" && prop == "border-radius" -> number(0f, 999f) { t = t.copy(buttonRadius = it.toInt()) }
                            sel == ".button" && isBg -> color { t = t.copy(button = it) }
                            sel == ".button" && prop == "color" -> color { t = t.copy(onButton = it) }
                            sel == ".focus" && prop in setOf("outline-color", "border-color") -> color { t = t.copy(focus = it) }
                            sel == ".focus" && (prop == "transform" || prop == "scale") -> number(1f, 1.3f) { t = t.copy(focusScale = it) }
                            sel == ".live" && isBg -> color { t = t.copy(live = it) }
                            sel.removePrefix(".") in PARTS && prop == "display" -> t = t.copy(hidden = if (v.lowercase() == "none") t.hidden + sel.removePrefix(".") else t.hidden - sel.removePrefix("."))
                            else -> unknown()
                        }
                    }
                }
            }
            if (src.isNotBlank() && clean.count { it == '{' } != clean.count { it == '}' }) notes += Note(line(clean.length), "theme.n_brace", "")
            return Result(readable(t, accentText, notes), notes)
        }

        /** Keeps every pair of colours that carries words legible, whatever was asked for. */
        private fun readable(t0: MyTheme, accentText: Int?, notes: MutableList<Note>): MyTheme {
            var t = t0
            if (lum(t.text) < 0.55) { t = t.copy(text = WHITE); notes += Note(0, "theme.n_text", "") } // the TV's screens are dark: words are light
            fun brightest(m: MyTheme): Int { var c = m.base[0]; for (y in 0..8) for (x in 0..15) m.colorAt(x / 15f, y / 8f).let { if (lum(it) > lum(c)) c = it }; m.glows.forEach { g -> m.colorAt(g.x.coerceIn(0f, 1f), g.y.coerceIn(0f, 1f)).let { if (lum(it) > lum(c)) c = it } }; return c }
            var dark = false
            while (Theme.contrast(t.text, brightest(t)) < 4.5) { dark = true; t = t.copy(base = t.base.map { shade(it, .88f) }, glows = t.glows.map { it.copy(color = shade(it.color, .88f)) }) }
            if (dark) notes += Note(0, "theme.n_background", "")
            var s = t.surface
            while (Theme.contrast(t.text, s) < 4.5) s = shade(s, .88f)
            if (s != t.surface) { t = t.copy(surface = s); notes += Note(0, "theme.n_surface", "") }
            var l = t.live
            while (Theme.contrast(WHITE, l) < 4.5) l = shade(l, .92f)
            val on = accentText?.takeIf { Theme.contrast(it, t.accent) >= 4.5 } ?: ink(t.accent)
            return t.copy(live = l, onAccent = on, onButton = t.onButton?.takeIf { Theme.contrast(it, t.buttonFill) >= 4.5 })
        }

        /** White or near-black on [fill], whichever reads better. */
        @JvmStatic fun ink(fill: Int): Int {
            val best = if (Theme.contrast(WHITE, fill) >= Theme.contrast(DARK, fill)) WHITE else DARK
            return if (Theme.contrast(best, fill) >= 4.5) best else 0xFF shl 24 // a mid tone: only true black is clear enough
        }

        @JvmStatic fun hex(c: Int): String = "#%06x".format(c and 0xFFFFFF).let { if (c ushr 24 == 0xFF) it else it + "%02x".format(c ushr 24) }

        /** #rgb, #rrggbb, #rrggbbaa, rgb(), rgba(), white, black or transparent, as ARGB; null for anything else. */
        @JvmStatic fun color(s: String): Int? {
            val v = s.trim().lowercase()
            if (v == "white") return WHITE
            if (v == "black") return 0xFF shl 24
            if (v == "transparent") return 0
            if (v.startsWith("#")) {
                val h = v.drop(1); if (!h.all { it in '0'..'9' || it in 'a'..'f' }) return null
                val f = when (h.length) { 3, 4 -> h.map { "$it$it" }.joinToString(""); 6, 8 -> h; else -> return null }.padEnd(8, 'f').toLong(16)
                return (((f and 0xFF) shl 24) or (f ushr 8)).toInt()
            }
            val m = Regex("rgba?\\(([^)]*)\\)").matchEntire(v) ?: return null
            val p = m.groupValues[1].split(',', ' ', '/').filter { it.isNotBlank() }
            if (p.size !in 3..4) return null
            val c = p.take(3).map { x -> x.removeSuffix("%").toFloatOrNull()?.let { if (x.endsWith("%")) it * 2.55f else it }?.toInt()?.coerceIn(0, 255) ?: return null }
            val a = if (p.size == 4) p[3].removeSuffix("%").toFloatOrNull()?.let { if (p[3].endsWith("%")) it / 100 else it }?.coerceIn(0f, 1f) ?: return null else 1f
            return ((a * 255).toInt() shl 24) or (c[0] shl 16) or (c[1] shl 8) or c[2]
        }

        /** A plain colour, or up to four radial-gradient(...) lights over a linear-gradient(...) or a colour. */
        private fun background(v: String): Triple<List<Int>, Float, List<Glow>>? {
            var base: List<Int>? = null; var angle = 180f; val glows = ArrayList<Glow>()
            for (layer in split(v)) {
                val fn = layer.substringBefore('(').trim().lowercase()
                if (fn == "linear-gradient" || fn == "radial-gradient") {
                    var args = split(layer.substringAfter('(').substringBeforeLast(')'))
                    if (args.isEmpty()) return null
                    val head = args[0].lowercase()
                    if (fn == "linear-gradient") {
                        if (head.endsWith("deg") || head.startsWith("to ")) {
                            angle = if (head.endsWith("deg")) head.removeSuffix("deg").trim().toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
                                else when (head) { "to top" -> 0f; "to right" -> 90f; "to left" -> 270f; "to bottom right", "to right bottom" -> 120f; "to bottom left", "to left bottom" -> 240f; "to top right", "to right top" -> 60f; "to top left", "to left top" -> 300f; else -> 180f }
                            args = args.drop(1)
                        }
                        base = args.map { stop(it)?.first?.or(0xFF shl 24) ?: return null }.take(5).ifEmpty { return null }
                    } else {
                        var x = .5f; var y = .5f
                        if (stop(args[0]) == null) {
                            Regex("at\\s+(\\S+)(?:\\s+(\\S+))?").find(head)?.let { m -> x = place(m.groupValues[1], "left", "right"); y = place(m.groupValues[2], "top", "bottom") }
                            args = args.drop(1)
                        }
                        val c = args.firstOrNull()?.let { stop(it) } ?: return null
                        val end = args.last().let { stop(it) } ?: return null
                        if (glows.size < 4) glows += Glow(x.coerceIn(-.5f, 1.5f), y.coerceIn(-.5f, 1.5f), (end.second ?: .6f).coerceIn(.05f, 1.5f), c.first)
                    }
                } else base = listOf((color(layer) ?: return null) or (0xFF shl 24))
            }
            return Triple(base ?: if (glows.isEmpty()) return null else listOf(0xFF0B0B10.toInt()), angle, glows)
        }

        private fun place(s: String, lo: String, hi: String) = when (s) { lo -> 0f; hi -> 1f; "center", "" -> .5f; else -> s.removeSuffix("%").toFloatOrNull()?.takeIf { it.isFinite() }?.div(100) ?: .5f }

        /** "#abc 40%" → the colour and its place. */
        private fun stop(s: String): Pair<Int, Float?>? {
            val m = Regex("^(.*?)(?:\\s+(-?[\\d.]+)%)?$").find(s.trim()) ?: return null
            return color(m.groupValues[1])?.to(m.groupValues[2].toFloatOrNull()?.div(100))
        }

        /** Splits at the commas outside brackets. */
        private fun split(s: String): List<String> {
            val out = ArrayList<String>(); var depth = 0; var from = 0
            s.forEachIndexed { i, c -> if (c == '(') depth++ else if (c == ')') depth-- else if (c == ',' && depth == 0) { out += s.substring(from, i); from = i + 1 } }
            out += s.substring(from)
            return out.map { it.trim() }.filter { it.isNotEmpty() }
        }

        private fun ch(c: Int, shift: Int) = ((c ushr shift) and 255).toFloat()
        private fun mix(a: Float, b: Float, f: Float) = a + (b - a) * f
        private fun rgb(r: Float, g: Float, b: Float) = (0xFF shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
        private fun shade(c: Int, f: Float) = (c and (0xFF shl 24)) or (rgb(ch(c, 16) * f, ch(c, 8) * f, ch(c, 0) * f) and 0xFFFFFF)
        private fun lum(c: Int): Double = Theme.contrast(c, 0xFF shl 24) * .05 - .05
        private fun num(f: Float) = if (f == f.toInt().toFloat()) "${f.toInt()}" else "%.2f".format(java.util.Locale.ROOT, f)
        private fun pct(f: Float) = "${Math.round(max(-50f, f * 100))}%"

        private fun t(name: String, layout: String, accent: Long, base: String, surface: Long, radius: Int, font: String, extra: MyTheme.() -> MyTheme = { this }): MyTheme {
            val (b, a, g) = background(base)!!
            return MyTheme(name, layout, accent.toInt(), ink(accent.toInt()), accent.toInt(), 1.12f, b, a, g, surface.toInt(), radius = radius, font = font).let { if (layout == "tvos") it.copy(focusScale = 1.22f, glass = true) else it }.extra()
        }

        /** Ready-made themes to start from. */
        @JvmStatic val TEMPLATES: List<MyTheme> = listOf(
            t("Aurora", "material", 0xFF7DF0C8, "radial-gradient(circle at 82% 8%, #1fae8ecc, transparent 55%), radial-gradient(circle at 12% 30%, #3551d6b3, transparent 60%), linear-gradient(170deg, #0a1430, #06101c)", 0xFF17263A, 30, "outfit"),
            t("Neon", "tvos", 0xFFFF4FD8, "radial-gradient(circle at 88% 90%, #7a1cffb3, transparent 55%), radial-gradient(circle at 8% 10%, #0077ff99, transparent 50%), #090714", 0xFF1B1230, 14, "outfit") { copy(focus = 0xFF39F3FF.toInt()) },
            t("Stadium", "minimal", 0xFF9BE84A, "radial-gradient(circle at 50% 0%, #d9ffb040, transparent 45%), linear-gradient(180deg, #14532d, #07210f)", 0xFF12331D, 18, "outfit") { copy(focus = WHITE) },
            t("Sakura", "material", 0xFFFFB3CB, "radial-gradient(circle at 90% 15%, #d9587fa6, transparent 55%), radial-gradient(circle at 5% 95%, #8a3d7a99, transparent 55%), linear-gradient(160deg, #3a1a2e, #1c0f1c)", 0xFF41243A, 36, "quicksand"),
            t("Coffee", "tvos", 0xFFE8B27A, "radial-gradient(circle at 75% 20%, #8a552e99, transparent 60%), linear-gradient(150deg, #2e1f16, #140d09)", 0xFF33241A, 22, "serif"),
            t("Midnight", "minimal", 0xFFFFFFFF, "#000000", 0xFF141414, 12, "system") { copy(hidden = setOf("greeting")) },
            t("Lagoon", "tvos", 0xFF5CD6E8, "radial-gradient(circle at 20% 90%, #0c8f9eb3, transparent 60%), linear-gradient(200deg, #0f3f56, #061722)", 0xFF12313F, 28, "quicksand"),
            t("Sunset", "material", 0xFFFFC46B, "radial-gradient(circle at 78% 85%, #f0643cb3, transparent 55%), radial-gradient(circle at 20% 10%, #6b2fa699, transparent 60%), linear-gradient(180deg, #2a1440, #3b1226)", 0xFF43203C, 32, "outfit"),
        ).map { parse(it.css()).theme }
    }
}
