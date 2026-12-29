package tech.kousozo.tahoetv.core

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PrayerMathTest {
    private fun min(t: String) = t.substringBefore(':').toInt() * 60 + t.substringAfter(':').toInt()

    /** Every method in the picker, four seasons, against what api.aladhan.com answered. */
    @Test fun `agrees with the online times to the minute`() {
        val rows = javaClass.getResourceAsStream("/prayer-reference.csv")!!.bufferedReader().readLines()
        val names = rows[0].removePrefix("# ").substringBefore(" - ").split(',').drop(6)
        val seen = HashSet<Int>()
        for (row in rows.drop(1).filter { it.isNotBlank() }) {
            val f = row.split(','); val method = f[4].toInt(); seen += method
            val got = PrayerMath.day(f[1].toDouble(), f[2].toDouble(), LocalDate.parse(f[5], DateTimeFormatter.ofPattern("dd-MM-yyyy")), ZoneId.of(f[3]), method)
            assertEquals(names, got.keys.toList())
            names.forEachIndexed { i, name ->
                val off = abs(min(got.getValue(name)) - min(f[6 + i])).let { minOf(it, 1440 - it) }
                val most = if (name == "Asr") 2 else if (method == 15 && name in setOf("Fajr", "Imsak", "Isha")) 1 else 0
                assertTrue(off <= most, "${f[0]} ${f[5]} method $method $name: ${got[name]} instead of ${f[6 + i]}")
            }
        }
        assertEquals(Prayer.METHODS.map { it.id }.toSet(), seen)
    }

    @Test fun `every city has its day in order, and so has a place without a sunset`() {
        for (c in CountryCatalog.suggestedCities("ID")) for (month in 1..12) {
            val t = PrayerMath.day(c.lat, c.lon, LocalDate.of(2027, month, 15), ZoneId.of(c.zoneId), 20).values.map(::min)
            assertEquals(t.sorted(), t, "${c.city} $month: $t")
        }
        val north = PrayerMath.day(69.65, 18.96, LocalDate.of(2027, 6, 21), ZoneId.of("Europe/Oslo"), 3)
        assertTrue(north.values.all { Regex("\\d\\d:\\d\\d").matches(it) }, "$north")
    }

    @Test fun `forty Indonesian cities, found without internet`() {
        val all = CountryCatalog.suggestedCities("ID")
        assertEquals(40, all.size); assertEquals(40, all.map { it.city }.toSet().size)
        assertEquals("Samarinda", CountryCatalog.find("samar", "ID").single().city)
        assertEquals(setOf("Depok", "Bekasi", "Bogor", "Bandung"), CountryCatalog.find("jawa barat", "ID").map { it.city }.toSet())
        assertEquals("Jakarta", all.first().city)
        for (c in all) assertTrue(LocalTv.nearKeywords(c.region).isNotEmpty() || c.region in setOf("Kalimantan Utara"), c.region)
    }
}
