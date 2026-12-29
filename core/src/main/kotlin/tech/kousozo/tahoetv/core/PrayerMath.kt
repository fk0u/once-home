package tech.kousozo.tahoetv.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** The day's prayer times worked out on the device from the place of the sun, so a TV without internet still has them.
 *  Same angles and the same names as api.aladhan.com, which the TV asks when it is online: the two agree to the minute
 *  (Asr within two), checked for every method and four seasons in PrayerMathTest. */
object PrayerMath {
    /** Fajr and Isha as degrees of the sun under the horizon; [ishaAfter] = minutes after Maghrib instead. The last four are the
     *  minutes a method adds to sunrise, noon, Asr and Maghrib. */
    private class Way(val fajr: Double, val isha: Double, val ishaAfter: Int = 0, val sunrise: Int = 0, val dhuhr: Int = 0, val asr: Int = 0, val maghrib: Int = 0)

    private val WAYS = mapOf(
        1 to Way(18.0, 18.0), 2 to Way(15.0, 15.0), 3 to Way(18.0, 17.0), 4 to Way(18.5, 0.0, 90), 5 to Way(19.5, 17.5), 7 to Way(17.7, 14.0),
        8 to Way(19.5, 0.0, 90), 9 to Way(18.0, 17.5), 10 to Way(18.0, 0.0, 90), 11 to Way(20.0, 18.0), 12 to Way(12.0, 12.0),
        13 to Way(18.0, 17.0, sunrise = -7, dhuhr = 5, asr = 4, maghrib = 7), 14 to Way(16.0, 15.0), 15 to Way(18.0, 18.0),
        16 to Way(18.2, 18.2, dhuhr = 3, maghrib = 3), 17 to Way(20.0, 18.0), 18 to Way(18.0, 18.0), 19 to Way(18.0, 17.0), 20 to Way(20.0, 18.0),
        21 to Way(19.0, 17.0, dhuhr = 5, maghrib = 5), 23 to Way(18.0, 18.0, maghrib = 5),
    )
    private const val TEHRAN = 7; private const val MOONSIGHTING = 15

    private fun s(d: Double) = sin(Math.toRadians(d))
    private fun c(d: Double) = cos(Math.toRadians(d))

    /** Declination in degrees and the equation of time in hours. */
    private fun sun(jd: Double): DoubleArray {
        val d = jd - 2451545.0
        val g = 357.529 + .98560028 * d; val q = 280.459 + .98564736 * d
        val l = q + 1.915 * s(g) + .020 * s(2 * g); val e = 23.439 - .00000036 * d
        val ra = Math.toDegrees(atan2(c(e) * s(l), c(l))) / 15
        return doubleArrayOf(Math.toDegrees(asin(s(e) * s(l))), mod(q / 15 - ra + 12, 24.0) - 12)
    }

    private fun mod(a: Double, b: Double) = a - b * floor(a / b)

    /** Imsak, Fajr, Sunrise, Dhuhr, Asr, Maghrib and Isha as "HH:mm" on the clock of [zone]. An unknown [method] counts as the Muslim World League's. */
    @JvmStatic
    fun day(lat: Double, lon: Double, date: LocalDate, zone: ZoneId, method: Int): LinkedHashMap<String, String> {
        val way = WAYS[method] ?: WAYS.getValue(3)
        val jd = date.toEpochDay() + 2440587.5 - lon / 360
        fun noon(t: Double) = 12 - sun(jd + t / 24)[1]
        /** When the sun stands [angle] degrees under the horizon, [side] -1 before noon and 1 after; null where it never does that day. */
        fun at(angle: Double, t: Double, side: Int): Double? {
            val dec = sun(jd + t / 24)[0]
            val x = (-s(angle) - s(dec) * s(lat)) / (c(dec) * c(lat))
            return if (abs(x) > 1) null else noon(t) + side * Math.toDegrees(acos(x)) / 15
        }
        val rise = at(.833, 6.0, -1) ?: 6.0; val set = at(.833, 18.0, 1) ?: 18.0 // a day without sunrise: six to six
        val night = mod(rise - set, 24.0)
        /** Near the poles the sky stays light: no further from the sun than the angle's part of the night. */
        fun within(v: Double?, from: Double, angle: Double, side: Int): Double {
            val most = night * angle / 60
            return if (v == null || side * (v - from) > most) from + side * most else v
        }
        val shadow = Math.toDegrees(atan(1 / (1 + tan(Math.toRadians(abs(lat - sun(jd + 13.0 / 24)[0]))))))
        val maghrib = (if (method == TEHRAN) at(4.5, 18.0, 1) else null) ?: set
        val fajr = if (method == MOONSIGHTING) rise - twilight(lat, date, 28.65, 19.44, 32.74, 48.10) / 60 else within(at(way.fajr, 5.0, -1), rise, way.fajr, -1)
        val isha = when {
            way.ishaAfter > 0 -> maghrib + way.ishaAfter / 60.0
            method == MOONSIGHTING -> set + twilight(lat, date, 25.60, 2.050, -9.210, 6.140) / 60
            else -> within(at(way.isha, 18.0, 1), set, way.isha, 1)
        }
        val off = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0 - lon / 15
        fun hm(t: Double, add: Int = 0): String { val m = mod(floor((t + off) * 60 + .5) + add, 1440.0).toInt(); return "%02d:%02d".format(java.util.Locale.ROOT, m / 60, m % 60) }
        return linkedMapOf("Imsak" to hm(fajr, -10), "Fajr" to hm(fajr), "Sunrise" to hm(rise, way.sunrise), "Dhuhr" to hm(noon(12.0), way.dhuhr),
            "Asr" to hm(at(-shadow, 13.0, 1) ?: (noon(12.0) + 3), way.asr), "Maghrib" to hm(maghrib, way.maghrib), "Isha" to hm(isha))
    }

    /** The Moonsighting Committee's minutes between the sun and the twilight, which follow the season instead of an angle. */
    private fun twilight(lat: Double, date: LocalDate, w: Double, x: Double, y: Double, z: Double): Double {
        fun k(v: Double) = 75 + v / 55 * abs(lat)
        val a = k(w); val b = k(x); val c = k(y); val d = k(z); val n = date.lengthOfYear()
        val day = Math.floorMod(if (lat >= 0) date.dayOfYear + 10 else date.dayOfYear - if (date.isLeapYear) 173 else 172, n)
        fun part(from: Double, to: Double, start: Int, len: Int) = from + (to - from) / len * (day - start)
        return when {
            day < 91 -> part(a, b, 0, 91); day < 137 -> part(b, c, 91, 46); day < 183 -> part(c, d, 137, 46)
            day < 229 -> part(d, c, 183, 46); day < 275 -> part(c, b, 229, 46); else -> part(b, a, 275, 91)
        }
    }
}
