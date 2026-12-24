package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceBookTest {
    private fun box(d: String): FloatArray {
        val b = floatArrayOf(99f, 99f, -99f, -99f)
        SvgPath.walk(d, object : SvgPath.Sink {
            private fun add(x: Float, y: Float) { b[0] = minOf(b[0], x); b[1] = minOf(b[1], y); b[2] = maxOf(b[2], x); b[3] = maxOf(b[3], y) }
            override fun move(x: Float, y: Float) = add(x, y)
            override fun line(x: Float, y: Float) = add(x, y)
            override fun cubic(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) = add(x, y)
            override fun close() {}
        })
        return b
    }

    @Test fun every_device_has_a_remote_and_a_shape() {
        val forms = setOf("tv", "stick", "box", "stb", "projector"); val states = setOf("tested", "users", "should", "untested")
        assertEquals(DeviceBook.devices.size, DeviceBook.devices.map { it.id }.toSet().size)
        for (d in DeviceBook.devices) {
            assertTrue(DeviceBook.remotes.any { it.id == d.remote }, "${d.id}: no remote \"${d.remote}\"")
            assertTrue(d.form in forms, "${d.id}: form ${d.form}"); assertTrue(d.status in states, "${d.id}: status ${d.status}")
            assertTrue(d.makers.isNotEmpty() || d.models.isNotEmpty(), "${d.id} can never be recognised")
            assertEquals(d.makers.map { it.trim().lowercase() }, d.makers, "${d.id}: makers are compared in small letters")
        }
        for (f in forms) box(DeviceBook.glyph("form-$f"))
    }

    @Test fun keys_can_be_drawn_and_told_apart() {
        for (k in DeviceBook.kinds.values) {
            assertTrue(k.glyph != null || k.text != null || k.app != null || k.fill != 0 || k.help == "move", "${k.name} has no sign")
            k.glyph?.let { val b = box(DeviceBook.glyph(it)); assertTrue(b[0] >= 0 && b[1] >= 0 && b[2] <= 24 && b[3] <= 24 && b[2] - b[0] > 8, "$it: ${b.toList()}") }
            k.app?.let { id -> assertNotNull(AppPack.all.firstOrNull { it.id == id }, "${k.name}: no app \"$id\" in the pack") }
            for (l in listOf("en", "id", "zh", "ja", "ar")) assertTrue(I18n.get(l, "rk.${k.help}").let { it.isNotBlank() && !it.startsWith("rk.") }, "$l: rk.${k.help}")
        }
        val codes = DeviceBook.kinds.values.flatMap { it.codes }
        assertEquals(emptyList(), codes.groupBy { it }.filter { it.value.size > 1 }.keys.toList(), "a key code belongs to one key")
    }

    @Test fun every_remote_fits_its_body() {
        val wrong = ArrayList<String>()
        for (r in DeviceBook.remotes) {
            for (n in listOf("up", "down", "left", "right", "ok", "back")) assertTrue(r.has(n), "${r.id} has no $n")
            assertTrue(r.h / r.w in 2.2f..5.5f, "${r.id}: ${r.w} x ${r.h}")
            val flat = r.keys.filter { it.shape != DeviceBook.Shape.SIDE_UPPER && it.shape != DeviceBook.Shape.SIDE_LOWER }
            for (k in flat) if (k.x < 1f || k.y < 1f || k.x + k.w > r.w - 1f || k.y + k.h > r.h - 1f) wrong.add("${r.id}: ${k.kind.name} leaves the remote")
            val apart = flat.filter { it.shape !in setOf(DeviceBook.Shape.DOWN, DeviceBook.Shape.LEFT, DeviceBook.Shape.RIGHT, DeviceBook.Shape.OK) } // the ring once
            for (i in apart.indices) for (j in i + 1 until apart.size) {
                val a = apart[i]; val b = apart[j]
                val dx = minOf(a.x + a.w, b.x + b.w) - maxOf(a.x, b.x); val dy = minOf(a.y + a.h, b.y + b.h) - maxOf(a.y, b.y)
                val far = kotlin.math.hypot(a.x + a.w / 2 - b.x - b.w / 2, a.y + a.h / 2 - b.y - b.h / 2) >= (minOf(a.w, a.h) + minOf(b.w, b.h)) / 2 - 0.3f
                val round = listOf(a, b).any { it.shape == DeviceBook.Shape.ROUND || it.shape == DeviceBook.Shape.UP } // circles may share a corner of their boxes
                if (dx > 0.01f && dy > 0.01f && !(round && far)) wrong.add("${r.id}: ${a.kind.name} and ${b.kind.name} overlap by $dx x $dy")
            }
        }
        assertEquals(emptyList(), wrong, wrong.joinToString("\n"))
    }

    @Test fun known_models_are_recognised() {
        fun id(maker: String, model: String) = DeviceBook.find(maker, model)?.id
        assertEquals("mi-tv-stick", id("Xiaomi", "MiTV-AESP0"))
        assertEquals("xiaomi-tv-box-s-3", id("Xiaomi", "MiTV-AFMU0"))
        assertEquals("xiaomi-tv", id("Xiaomi", "MiTV-MOOQ3"))
        assertEquals("indihome-hg680", id("Fiberhome", "HG680-FJ"))
        assertEquals("indihome-hg680", id("rockchip", "HG680P"))
        assertEquals("indihome-b860h", id("ZTE", "B860H V5.0"))
        assertEquals("myrepublic-b866v2", id("ZTE", "B866V2FA V3.3"))
        assertEquals("bravia", id("Sony", "BRAVIA 4K UR2"))
        assertEquals("tcl", id("TCL", "Smart TV Pro"))
        assertEquals("tcl", id("TCL", "BeyondTV"))
        assertEquals("hisense", id("Hisense", "SmartTV 4K"))
        assertEquals("changhong", id("Changhong", "AI PONT"))
        assertEquals("toshiba", id("Toshiba", "Toshiba_TV"))
        assertEquals("polytron-tv", id("Polytron", "4K PA Smart TV"))
        assertEquals("polytron-box", id("POLYTRON", "PDB-F2"))
        assertEquals("realme-stick", id("realme", "4K Google TV Stick"))
        assertEquals("realme-tv", id("realme", "AI PONT"))
        assertEquals("chromecast-google-tv", id("Google", "Chromecast"))
        assertEquals("tv-box", id("Amlogic", "X96max"))
        assertNull(DeviceBook.find("unknown", "AOSP TV on x86"))
        assertNull(DeviceBook.find(null, null))
    }

    @Test fun names_are_the_ones_on_the_box() {
        assertEquals("Mi TV Stick", DeviceBook.name("Xiaomi", "MiTV-AESP0"))
        assertEquals("Google sdk_tv", DeviceBook.name("Google", "sdk_tv"))
        assertEquals("Acme TV", DeviceBook.name("Acme", "Acme TV"))
        assertEquals("sdk_tv", DeviceBook.name("unknown", "sdk_tv")); assertEquals("Mi TV Stick", DeviceBook.name("Xiaomi MiTV-AESP0")); assertEquals("Ruang tamu", DeviceBook.name("Ruang tamu")); assertEquals("", DeviceBook.name(null, null))
    }

    @Test fun the_guide_lists_every_device() {
        val doc = java.io.File("../docs/DEVICES.md").readText()
        assertEquals(emptyList(), DeviceBook.devices.filter { "| ${it.name} |" !in doc }.map { it.id })
    }

    @Test fun a_key_code_finds_its_key() {
        val r = DeviceBook.remote("xiaomi")
        assertEquals("ok", DeviceBook.key(r, 66)?.kind?.name)
        assertEquals("volup", DeviceBook.key(r, 24)?.kind?.name)
        assertNull(DeviceBook.key(r, 7)); assertEquals("0", DeviceBook.kind(7)?.name); assertNull(DeviceBook.kind(9999))
        assertEquals("standard", DeviceBook.remote("nope").id)
    }
}
