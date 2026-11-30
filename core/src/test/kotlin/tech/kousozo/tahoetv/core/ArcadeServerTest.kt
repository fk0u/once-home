package tech.kousozo.tahoetv.core

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcadeServerTest {
    @After
    fun tearDown() {
        ArcadeServer.stop()
    }

    @Test
    fun servesDisplayControllerAndStateRelay() {
        val base = ArcadeServer.ensureRunning(0)
        assertTrue(base.startsWith("http://127.0.0.1:"))

        val html = URL(base).readText()
        assertTrue("Display page should contain Tahoe Arcade", html.contains("Tahoe Arcade"))
        assertTrue("Display page should include Lucky Grab", html.contains("Lucky Grab", ignoreCase = true))
        assertTrue("Display page should include Tahoe Dance", html.contains("Tahoe Dance"))

        val ctrl = URL("${base}c").readText()
        assertTrue("Controller page should contain Tahoe Controller", ctrl.contains("Tahoe Controller"))

        val post = (URL("${base}api/input").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            outputStream.use { it.write("""{"player":"Budi","type":"select_game","game":"claw"}""".toByteArray()) }
        }
        assertEquals(200, post.responseCode)

        val info = JSONObject(URL("${base}api/info").readText())
        assertEquals("claw", info.getString("game"))
        assertTrue(info.getJSONArray("players").toString().contains("Budi"))
    }
}
