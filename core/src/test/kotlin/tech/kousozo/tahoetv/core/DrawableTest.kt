package tech.kousozo.tahoetv.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The TV app runs from Android 6, whose reader of icon paths knows less than today's. */
class DrawableTest {
    /** "m7 7 10 10" moves and then draws a line. Android 6 only moves: the Bluetooth, tick and close icons came out broken. */
    @Test fun `every line in an icon has its own command`() {
        val number = Regex("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)")
        val files = File("../launcher/src/main/res").walk().filter { it.extension == "xml" && it.parentFile.name.startsWith("drawable") }.toList()
        assertTrue(files.size > 50)
        val bad = files.filter { f ->
            Regex("pathData=\"([^\"]*)\"").findAll(f.readText()).any { p -> Regex("[mM]([^a-zA-Z]*)").findAll(p.groupValues[1]).any { number.findAll(it.groupValues[1]).count() > 2 } }
        }
        assertEquals(emptyList(), bad.map { it.name })
    }
}
