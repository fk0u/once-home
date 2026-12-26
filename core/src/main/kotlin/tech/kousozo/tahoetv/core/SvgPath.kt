package tech.kousozo.tahoetv.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Reads the path data of an SVG ("M4 3h16v2H4z") and hands it over as plain moves, lines and curves in absolute
 *  coordinates, so the TV (android.graphics.Path) and the phone (Compose) draw the same shapes from one text. */
object SvgPath {
    interface Sink {
        fun move(x: Float, y: Float)
        fun line(x: Float, y: Float)
        fun cubic(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float)
        fun close()
    }

    /** Throws IllegalArgumentException on data it can't read: the shapes ship with ONCE and a test reads them all. */
    @JvmStatic
    fun walk(d: String, out: Sink) {
        val r = Reader(d)
        var x = 0.0; var y = 0.0; var sx = 0.0; var sy = 0.0 // the pen, and where this figure began
        var cx = 0.0; var cy = 0.0 // the last control point, for S
        var cmd = ' '; var last = ' '
        while (true) {
            val c = r.command()
            if (c != null) cmd = c else if (r.done()) return else require(cmd != ' ' && cmd != 'Z' && cmd != 'z') { "number without a command in $d" }
            val rel = cmd.isLowerCase(); val ox = if (rel) x else 0.0; val oy = if (rel) y else 0.0
            when (cmd.uppercaseChar()) {
                'M' -> { x = ox + r.num(); y = oy + r.num(); sx = x; sy = y; out.move(x.toFloat(), y.toFloat()); cmd = if (rel) 'l' else 'L'; last = 'M'; continue }
                'L' -> { x = ox + r.num(); y = oy + r.num(); out.line(x.toFloat(), y.toFloat()) }
                'H' -> { x = ox + r.num(); out.line(x.toFloat(), y.toFloat()) }
                'V' -> { y = oy + r.num(); out.line(x.toFloat(), y.toFloat()) }
                'C', 'S' -> {
                    val smooth = cmd.uppercaseChar() == 'S'; val chained = last == 'C' || last == 'S'
                    val x1 = if (!smooth) ox + r.num() else if (chained) 2 * x - cx else x
                    val y1 = if (!smooth) oy + r.num() else if (chained) 2 * y - cy else y
                    cx = ox + r.num(); cy = oy + r.num(); x = ox + r.num(); y = oy + r.num()
                    out.cubic(x1.toFloat(), y1.toFloat(), cx.toFloat(), cy.toFloat(), x.toFloat(), y.toFloat())
                }
                'Q' -> {
                    val qx = ox + r.num(); val qy = oy + r.num(); val ex = ox + r.num(); val ey = oy + r.num()
                    out.cubic((x + 2 * (qx - x) / 3).toFloat(), (y + 2 * (qy - y) / 3).toFloat(), (ex + 2 * (qx - ex) / 3).toFloat(), (ey + 2 * (qy - ey) / 3).toFloat(), ex.toFloat(), ey.toFloat())
                    x = ex; y = ey
                }
                'A' -> {
                    val rx = abs(r.num()); val ry = abs(r.num()); val turn = r.num(); val large = r.flag(); val sweep = r.flag()
                    val ex = ox + r.num(); val ey = oy + r.num()
                    arc(x, y, rx, ry, turn, large, sweep, ex, ey, out); x = ex; y = ey
                }
                'Z' -> { out.close(); x = sx; y = sy }
                else -> throw IllegalArgumentException("unknown command $cmd in $d")
            }
            last = cmd.uppercaseChar()
        }
    }

    /** An elliptical arc as cubic curves, at most a quarter turn each (SVG 1.1, appendix F.6). */
    private fun arc(x0: Double, y0: Double, rx0: Double, ry0: Double, turn: Double, large: Boolean, sweep: Boolean, x: Double, y: Double, out: Sink) {
        if (rx0 == 0.0 || ry0 == 0.0 || (x0 == x && y0 == y)) { out.line(x.toFloat(), y.toFloat()); return }
        val phi = turn * PI / 180; val cosP = cos(phi); val sinP = sin(phi)
        val dx = (x0 - x) / 2; val dy = (y0 - y) / 2
        val px = cosP * dx + sinP * dy; val py = -sinP * dx + cosP * dy
        val grow = max(1.0, sqrt(px * px / (rx0 * rx0) + py * py / (ry0 * ry0))); val rx = rx0 * grow; val ry = ry0 * grow
        val k = (if (large == sweep) -1 else 1) * sqrt(max(0.0, (rx * rx * ry * ry - rx * rx * py * py - ry * ry * px * px) / (rx * rx * py * py + ry * ry * px * px)))
        val mx = k * rx * py / ry; val my = -k * ry * px / rx
        val cx = cosP * mx - sinP * my + (x0 + x) / 2; val cy = sinP * mx + cosP * my + (y0 + y) / 2
        fun angle(ux: Double, uy: Double, vx: Double, vy: Double): Double {
            val a = acos(((ux * vx + uy * vy) / (sqrt(ux * ux + uy * uy) * sqrt(vx * vx + vy * vy))).coerceIn(-1.0, 1.0))
            return if (ux * vy - uy * vx < 0) -a else a
        }
        val from = angle(1.0, 0.0, (px - mx) / rx, (py - my) / ry)
        var span = angle((px - mx) / rx, (py - my) / ry, (-px - mx) / rx, (-py - my) / ry)
        if (!sweep && span > 0) span -= 2 * PI else if (sweep && span < 0) span += 2 * PI
        val n = max(1, ceil(abs(span) / (PI / 2) - 1e-9).toInt()); val step = span / n; val t = 4.0 / 3 * tan(step / 4)
        for (i in 0 until n) {
            val a = from + i * step; val b = a + step
            fun at(ex: Double, ey: Double) = Pair((cx + rx * ex * cosP - ry * ey * sinP).toFloat(), (cy + rx * ex * sinP + ry * ey * cosP).toFloat())
            val p1 = at(cos(a) - t * sin(a), sin(a) + t * cos(a)); val p2 = at(cos(b) + t * sin(b), sin(b) - t * cos(b))
            val e = if (i == n - 1) Pair(x.toFloat(), y.toFloat()) else at(cos(b), sin(b))
            out.cubic(p1.first, p1.second, p2.first, p2.second, e.first, e.second)
        }
    }

    private class Reader(private val s: String) {
        private var i = 0
        private fun skip() { while (i < s.length && (s[i].isWhitespace() || s[i] == ',')) i++ }
        fun done(): Boolean { skip(); return i >= s.length }
        fun command(): Char? { skip(); return if (i < s.length && s[i].isLetter()) s[i++] else null }
        fun flag(): Boolean { skip(); require(i < s.length && s[i] in "01") { "arc flag expected at $i in $s" }; return s[i++] == '1' }
        fun num(): Double {
            skip(); val from = i; var dot = false
            if (i < s.length && s[i] in "+-") i++
            while (i < s.length && (s[i].isDigit() || (s[i] == '.' && !dot))) { if (s[i] == '.') dot = true; i++ }
            return s.substring(from, i).toDoubleOrNull() ?: throw IllegalArgumentException("number expected at $from in $s")
        }
    }
}
