package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DockPinsTest {
    private val music = DockPins.Module("onmusic", "music.tv", listOf("music.tv"))
    private val games = DockPins.Module("karkade", "games.new", listOf("games.new", "games.old"))
    private val modules = listOf(music, games)
    private val full = listOf("live", "a", "b", "c", "d", "e") // six slots on a 1080p TV, saved before Music existed

    @Test fun musicOnAFullDockCanBeTakenOff() {
        val pins = DockPins.pins(full, emptyList(), modules)
        assertTrue("music.tv" in pins, "its menu offers to take it off only when it is in this list")
        pins.remove("music.tv")
        val off = DockPins.off(pins, modules)
        assertEquals(listOf("onmusic"), off)
        assertFalse("music.tv" in DockPins.pins(pins, off, modules), "it stays off")
    }

    @Test fun anEarlierPackageKeepsItsPlaceAndShowsOnce() =
        assertEquals(listOf("live", "games.new", "a", "music.tv"), DockPins.pins(listOf("live", "games.old", "a", "games.new"), emptyList(), modules))

    @Test fun pinnedAgainItIsNoLongerOff() =
        assertEquals(listOf("karkade"), DockPins.off(listOf("live", "music.tv"), modules))
}
