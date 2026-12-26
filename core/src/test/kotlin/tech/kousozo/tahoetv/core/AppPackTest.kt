package tech.kousozo.tahoetv.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppPackTest {
    /** The corners a path reaches (end points only: the curves stay inside their controls' box, checked loosely). */
    private class Box : SvgPath.Sink {
        var x0 = 99f; var y0 = 99f; var x1 = -99f; var y1 = -99f; var n = 0; var closed = 0
        private fun add(x: Float, y: Float) { x0 = minOf(x0, x); y0 = minOf(y0, y); x1 = maxOf(x1, x); y1 = maxOf(y1, y); n++ }
        override fun move(x: Float, y: Float) = add(x, y)
        override fun line(x: Float, y: Float) = add(x, y)
        override fun cubic(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) = add(x, y)
        override fun close() { closed++ }
    }

    private fun box(d: String) = Box().also { SvgPath.walk(d, it) }

    @Test fun every_app_can_be_drawn() {
        assertTrue(AppPack.all.size >= 90, "the pack has ${AppPack.all.size} apps")
        for (a in AppPack.all) {
            assertTrue((a.path == null) != (a.mark == null), "${a.id}: a shape or letters, one of the two")
            a.path?.let { p ->
                val b = box(p)
                assertTrue(b.x0 >= 0f && b.y0 >= 0f && b.x1 <= 24f && b.y1 <= 24f, "${a.id} leaves the 24 x 24 box: ${b.x0} ${b.y0} ${b.x1} ${b.y1}")
                assertTrue(b.closed > 0 && maxOf(b.x1 - b.x0, b.y1 - b.y0) >= 15f, "${a.id} is too small or open")
            }
            a.mark?.let { assertTrue(it.length in 2..5, "${a.id}: ${it.length} letters") }
        }
    }

    @Test fun ids_packages_and_names_belong_to_one_app() {
        val apps = AppPack.all
        assertEquals(apps.size, apps.map { it.id }.toSet().size)
        for (list in listOf(apps.flatMap { it.pkgs }, apps.flatMap { it.names })) assertEquals(emptyList(), list.groupBy { it }.filter { it.value.size > 1 }.keys.toList())
        for (a in apps) for (n in a.names) assertEquals(n.trim().lowercase(), n, "${a.id}: names are compared in small letters")
    }

    @Test fun marks_and_names_can_be_read_in_every_style() {
        for (a in AppPack.all) for (s in AppPack.STYLES) {
            val p = AppPack.paint(a, s); val ground = AppPack.mix(p.a, p.b, 0.35)
            assertTrue(AppPack.contrast(p.ink, ground) >= 3.0, "${a.id} $s mark ${AppPack.contrast(p.ink, ground)}")
            assertTrue(AppPack.contrast(p.name, ground) >= 3.0, "${a.id} $s name ${AppPack.contrast(p.name, ground)}")
        }
    }

    @Test fun apps_are_found_by_package_then_by_name() {
        assertEquals("youtube", AppPack.find("com.google.android.youtube.tv", "YouTube")?.id)
        assertEquals("youtube-kids", AppPack.find("com.google.android.youtube.tvkids", "YouTube Kids")?.id)
        assertEquals("apple-tv", AppPack.find("com.apple.atve.sony.appletv", "Apple TV")?.id)
        assertEquals("hotstar", AppPack.find("in.startv.hotstar.dplus", null)?.id)
        assertEquals("vidio", AppPack.find("com.example.tvbrand.build", " Vidio ")?.id)
        assertNull(AppPack.find("com.example.app", "Not YouTube at all"))
        assertNull(AppPack.find(null, null))
        assertNotNull(AppPack.find("com.android.tv.settings", "Setelan"))
    }

    @Test fun path_data_is_read_as_svg_does() {
        val b = box("M2,3 h4v5 l-1-1 -1 1H2z")
        assertEquals(listOf(2f, 3f, 6f, 8f), listOf(b.x0, b.y0, b.x1, b.y1)); assertEquals(1, b.closed)
        // a circle written as two half arcs comes back to where it began and spans its diameter
        val pts = ArrayList<Pair<Float, Float>>()
        SvgPath.walk("M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0z", object : SvgPath.Sink {
            override fun move(x: Float, y: Float) { pts += x to y }
            override fun line(x: Float, y: Float) { pts += x to y }
            override fun cubic(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) { pts += x to y }
            override fun close() {}
        })
        assertTrue(abs(pts.last().first - 2f) < 0.01f && abs(pts.last().second - 12f) < 0.01f)
        assertTrue(pts.any { abs(it.second - 22f) < 0.01f } && pts.any { abs(it.second - 2f) < 0.01f }, "$pts")
        assertTrue(runCatching { SvgPath.walk("M1 1 X2 2", Box()) }.isFailure)
        assertTrue(runCatching { SvgPath.walk("4 4", Box()) }.isFailure)
    }
}
