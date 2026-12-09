package tech.kousozo.once.studio

import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class AutoTest {
    private val cfg = ChannelCfg(tzOffsetMin = 480, programs = listOf(Program("a", "A", "https://x/a.mp4", 1800), Program("b", "B", "https://x/b.mp4", 3600)))

    @Test fun fillsBackToBack() {
        val out = Auto.fill(cfg, LocalDate.of(2026, 12, 10), LocalTime.of(6, 0), LocalTime.of(9, 0), listOf("a", "b"), false)
        assertEquals(listOf("a", "b", "a", "b"), out.slots.map { it.program }) // 06:00 06:30 07:30 08:00 (last runs past 09:00)
        assertEquals("2026-12-09T22:00:00Z", out.slots.first().start.toString())
    }

    @Test fun repeatsADay() {
        val one = Auto.fill(cfg, LocalDate.of(2026, 12, 10), LocalTime.of(6, 0), LocalTime.of(7, 0), listOf("a"), false)
        assertEquals(6, Auto.repeatDay(one, LocalDate.of(2026, 12, 10), 2).slots.size)
    }

    @Test fun durations() {
        assertEquals(5400, parseDuration("1:30:00")); assertEquals(2700, parseDuration("45")); assertEquals("1:30:00", fmtDuration(5400))
    }

    @Test fun jsonRoundTrip() {
        val c = cfg.copy(daily = listOf(Daily("08:00", setOf(1, 2), "a")), filler = listOf("b"))
        assertEquals(c.copy(updatedAt = null), ChannelCfg.fromJson(c.toJson()).copy(updatedAt = null))
    }
}
