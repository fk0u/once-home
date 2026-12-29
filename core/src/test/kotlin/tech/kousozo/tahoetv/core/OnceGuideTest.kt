package tech.kousozo.tahoetv.core

import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnceGuideTest {
    private val xml = """<?xml version="1.0" encoding="UTF-8"?>
        <tv><channel id="once.000"><display-name>ONCE TV</display-name></channel>
        <programme start="20261219190000 +0000" stop="20261219200000 +0000" channel="once.000"><title>Sketsa</title></programme>
        <programme start="20261219200000 +0000" stop="20261219202500 +0000" channel="once.000"><title>Keluarga Cemara</title><desc>Episode 1</desc></programme>
        </tv>"""
    private val at = Instant.parse("2026-12-19T19:30:00Z")

    @AfterTest fun clean() = OnceGuide.clear()

    @Test fun answersFor000UnderAnyNameEvenBeforeTheOtherGuidesAreRead() {
        assertTrue(OnceGuide.set(OnceGuide.read(xml)))
        assertEquals(listOf("Sketsa", "Keluarga Cemara"), Epg.of(null).schedule("ONCE", at, "once.000").map { it.title })
        assertEquals("Sketsa", Epg.of(null).schedule("000 · ONCE TV", at, "once.000").first().title)
        assertEquals("Sketsa", Epg.of(null).schedule("ONCE", at, " ONCE.000 ").first().title)
        assertTrue(Epg.of(null).schedule("ONCE", at, "other").isEmpty())
        assertTrue(Epg.of(null).schedule("ONCE", at).isEmpty())
    }

    @Test fun finishedProgrammesDropOut() {
        OnceGuide.set(OnceGuide.read(xml))
        assertEquals(listOf("Keluarga Cemara"), Epg.of(null).schedule("ONCE", Instant.parse("2026-12-19T20:00:00Z"), "once.000").map { it.title })
    }

    @Test fun aBadAnswerKeepsTheOldRows() {
        OnceGuide.set(OnceGuide.read(xml))
        assertFalse(OnceGuide.set(OnceGuide.read("<html>502 Bad Gateway</html>")))
        assertFalse(OnceGuide.set(OnceGuide.read(xml))) // the same guide again is not a change
        assertEquals(2, OnceGuide.rows.size)
    }
}
