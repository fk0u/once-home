package tech.kousozo.tahoetv.core

import kotlin.test.*

class MyThemeTest {
    private fun parse(s: String?) = MyTheme.parse(s)

    @Test fun readsAWholeThemeWrittenAsPlainCss() {
        val (t, notes) = parse("""
            /* my { theme } */
            @once { name: "Senja Bola"; layout: flow; }
            :root { --accent: #FB6; }
            body { font-family: "Outfit", sans-serif; background: radial-gradient(circle at 80% 10%, #ff000080, transparent 40%), linear-gradient(90deg, #100, rgb(0, 0, 32)); }
            .surface { background: #222; backdrop-filter: blur(20px) }
            .card { border-radius: 12px }
            .button { background: #246; border-radius: 6px }
            .focus { outline-color: white; transform: scale(1.2) }
            .clock, .greeting { display: none }
        """)
        assertEquals(emptyList(), notes)
        assertEquals("Senja Bola", t.name); assertEquals("material", t.layout); assertEquals("outfit", t.font)
        assertEquals(0xFFFFBB66.toInt(), t.accent)
        assertEquals(listOf(0xFF110000.toInt(), 0xFF000020.toInt()), t.base); assertEquals(90f, t.angle)
        assertEquals(MyTheme.Glow(.8f, .1f, .4f, 0x80FF0000.toInt()), t.glows.single())
        assertTrue(t.glass); assertEquals(12, t.radius); assertEquals(6, t.buttonRadius); assertEquals(1.2f, t.focusScale)
        assertEquals(setOf("clock", "greeting"), t.hidden)
        assertEquals(0xFF110000.toInt(), t.copy(glows = emptyList()).colorAt(0f, .5f)); assertEquals(0xFF000020.toInt(), t.copy(glows = emptyList()).colorAt(1f, .5f))
    }

    @Test fun saysWhichLineItCouldNotUse() {
        val r = parse("body {\n  color: #fff;\n  margin: 0;\n}\n.sidebar { color: red }\n.card { border-radius: big }\n@once { layout: grid }")
        assertEquals(listOf(MyTheme.Note(3, "theme.n_property", "margin"), MyTheme.Note(5, "theme.n_selector", ".sidebar"),
            MyTheme.Note(6, "theme.n_value", "border-radius: big"), MyTheme.Note(7, "theme.n_value", "layout: grid")), r.notes)
        assertEquals("theme.n_brace", parse(".card { border-radius: 4px").notes.single().key)
    }

    @Test fun wordsStayReadableWhateverWasAskedFor() {
        val (t, notes) = parse("body { color: #222; background: #fff } .surface { background: #ffe } .live { background: #ff0 } :root { --accent: #fff; --accent-text: #eee } .button { background: #000; color: #111 }")
        for (y in 0..4) for (x in 0..4) assertTrue(Theme.contrast(t.text, t.colorAt(x / 4f, y / 4f)) >= 4.5)
        assertTrue(Theme.contrast(t.text, t.surface) >= 4.5); assertTrue(Theme.contrast(0xFFFFFFFF.toInt(), t.live) >= 4.5)
        assertTrue(Theme.contrast(t.onAccent, t.accent) >= 4.5); assertTrue(Theme.contrast(t.buttonInk, t.buttonFill) >= 4.5)
        assertEquals(listOf("theme.n_text", "theme.n_background", "theme.n_surface"), notes.map { it.key })
    }

    @Test fun templatesAreCleanAndSurviveBeingWrittenAndRead() {
        assertEquals(8, MyTheme.TEMPLATES.map { it.name }.toSet().size)
        MyTheme.TEMPLATES.forEach { t ->
            val r = parse(t.css())
            assertEquals(emptyList(), r.notes, t.name)
            assertEquals(t, r.theme, t.name)
        }
    }

    @Test fun junkNeverThrowsAndFallsBack() {
        for (s in listOf(null, "", "}}}{{{", "body{background:}", "body{background:linear-gradient()}", "body{background:url(http://x/y.png)}", "a".repeat(50_000), ":root{--accent:rgb(1,2)}", "@once{name:}")) parse(s).theme.colorAt(.3f, .3f)
        assertEquals(MyTheme().base, parse("body{background:url(http://x/y.png)}").theme.base)
        assertTrue(parse("body{background:radial-gradient(circle at NaN% Infinity%, #fff, transparent 40%), #000}").theme.glows.all { it.x.isFinite() && it.y.isFinite() })
        for (v in 0..255) { val c = (0xFF shl 24) or (v shl 16) or (v shl 8) or v; assertTrue(Theme.contrast(MyTheme.ink(c), c) >= 4.5, "grey $v") }
        assertEquals(480 * 270, MyTheme.TEMPLATES[0].paint(480, 270).size)
    }

    /** The template printed in docs/THEMES.md is one the TV fully understands. */
    @Test fun documentedTemplateIsUnderstood() {
        val doc = listOf("../docs/THEMES.md", "docs/THEMES.md").map { java.io.File(it) }.first { it.exists() }.readText()
        val r = parse(doc.substringAfter("```css\n").substringBefore("```"))
        assertEquals(emptyList(), r.notes)
        assertEquals("Aurora", r.theme.name); assertEquals("material", r.theme.layout); assertEquals(1, r.theme.glows.size); assertEquals(true, r.theme.glass)
    }
}
