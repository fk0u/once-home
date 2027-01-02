package tech.kousozo.tahoetv.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SupportersTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "README.en.md").exists() }

    @Test fun entriesAreValid() = Supporters.ALL.forEach { s ->
        assertTrue(s.name.isNotBlank() && s.name.none { it in "<>\"" }, "Bad name: ${s.name}")
        assertTrue(s.sponsor || (s.link.isEmpty() && s.logo.isEmpty()), "${s.name}: only sponsors have a link or logo")
        assertTrue(s.link.isEmpty() || Regex("https://[^\\s\"<>]+").matches(s.link), "${s.name}: the link must be https")
        if (s.logo.isNotEmpty()) assertNotNull(Supporters.logo(s), "${s.name}: no supporters/${s.logo}")
    }

    /** Regenerate after changing the list: ./gradlew :core:test -Dbrand.write=true */
    @Test fun readmesShowTheList() = mapOf("README.md" to "id", "README.en.md" to "en").forEach { (name, lang) ->
        val file = File(root, name); val text = file.readText()
        val start = "<!-- supporters:start -->\n"; val end = "\n<!-- supporters:end -->"
        assertTrue(start in text && end in text, "$name has no supporters block")
        val want = text.substringBefore(start) + start + Supporters.markdown(lang) + end + text.substringAfter(end)
        if (System.getProperty("brand.write") == "true") file.writeText(want)
        assertEquals(want, file.readText(), "$name is out of date: run ./gradlew :core:test -Dbrand.write=true")
        listOf(Supporters.GITHUB, Supporters.TRAKTEER).forEach { assertTrue(it in text, "$name does not link to $it") }
    }

    @Test fun fundingFileMatchesTheApp() {
        val yml = File(root, ".github/FUNDING.yml").readText()
        assertTrue(Supporters.TRAKTEER in yml)
        assertTrue("github: [${Supporters.GITHUB.substringAfterLast('/')}]" in yml)
    }

    @Test fun tiersInMarkdown() {
        val all = listOf(
            Supporters.Supporter("Ani"), Supporters.Supporter("Budi"),
            Supporters.Supporter("Acme", sponsor = true, link = "https://acme.test", logo = "acme.png"),
            Supporters.Supporter("Toko", sponsor = true),
        )
        assertEquals("Ani  ·  Budi", Supporters.names(all))
        assertEquals("""
            **Sponsors**

            - <a href="https://acme.test"><img src="core/src/main/resources/supporters/acme.png" alt="Acme" height="48"></a>
            - Toko

            **Supporters**

            Ani  ·  Budi
        """.trimIndent(), Supporters.markdown("en", all))
    }
}
