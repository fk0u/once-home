package tech.kousozo.tahoetv.core

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityShareTest {
    private val dir = Files.createTempDirectory("share").toFile()
    private val mark = File(dir, "activity_shared")
    private var on = false
    private var now: ActivityShare.Now? = ActivityShare.Now("live", "RCTI")
    private var online = true
    private val sent = mutableListOf<ActivityShare.Now?>()
    private val source = object : ActivityShare.Source { override fun enabled() = on; override fun now() = this@ActivityShareTest.now }
    private fun sender() = ActivityShare.Sender(mark, source) { sent += it; online }

    @Test fun `says nothing until switched on, and nothing for Kids`() {
        val s = sender()
        s.look(0); assertTrue(sent.isEmpty()); assertFalse(mark.exists())
        on = true; now = null
        s.look(1); assertTrue(sent.isEmpty()); assertFalse(mark.exists())
    }

    @Test fun `sends a change at once and the same thing every five minutes`() {
        on = true; val s = sender()
        s.look(0); s.look(60_000); assertEquals(1, sent.size)
        now = ActivityShare.Now("app"); s.look(120_000); assertEquals(2, sent.size)
        s.look(120_000 + 299_000); assertEquals(2, sent.size)
        s.look(120_000 + 300_000); assertEquals(3, sent.size)
    }

    @Test fun `switching off deletes, and keeps trying across a restart`() {
        on = true; sender().look(0)
        on = false; online = false; sent.clear()
        sender().look(1); assertEquals(listOf<ActivityShare.Now?>(null), sent); assertTrue(mark.exists())
        online = true; val s = sender(); s.look(2); assertFalse(mark.exists())
        s.look(3); assertEquals(2, sent.size)
    }

    @Test fun `the server gets the state, and share false when it is off`() {
        val got = java.util.Collections.synchronizedList(ArrayList<org.json.JSONObject>())
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        val id = "share-test-" + System.nanoTime()
        server.createContext("/") { ex ->
            val body = ex.requestBody.use { String(it.readBytes()) }
            if (ex.requestURI.path == "/api/devices/activity" && id in body) got += org.json.JSONObject(body)
            val resp = """{"ok":true}""".toByteArray()
            ex.sendResponseHeaders(200, resp.size.toLong()); ex.responseBody.use { it.write(resp) }
        }
        server.start()
        val prev = ControlPlane.baseUrl
        try {
            ControlPlane.baseUrl = "http://127.0.0.1:${server.address.port}"
            val p = ControlPlane.DeviceProfile(deviceId = id, appRole = "tv_home", platform = "android_tv")
            assertTrue(ControlPlane.sendActivity(p, ActivityShare.Now("live", "RCTI")))
            assertTrue(ControlPlane.sendActivity(p, null))
            assertEquals(listOf("true live RCTI", "false  "), got.map { "${it.get("share")} ${it.optString("kind")} ${it.optString("title")}" })
        } finally { ControlPlane.baseUrl = prev; server.stop(0) }
    }
}
