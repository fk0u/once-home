package tech.kousozo.tahoetv.core

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Device calls carry the install's id and the server's signed token; a rejected token is replaced once. */
class DeviceTokenTest {
    @Test
    fun registersOnceSendsHeadersAndReRegistersWhenTheServerRejectsTheToken() {
        val dir = Files.createTempDirectory("once-token").toFile()
        val registrations = AtomicInteger()
        val seen = Collections.synchronizedList(ArrayList<Pair<String?, String?>>())
        val rejectNext = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/devices/register") { ex ->
            val n = registrations.incrementAndGet()
            val resp = """{"ok":true,"device_token":"tok-$n","mode":"soft"}""".toByteArray()
            ex.sendResponseHeaders(200, resp.size.toLong()); ex.responseBody.use { it.write(resp) }
        }
        server.createContext("/api/devices/heartbeat") { ex ->
            seen += ex.requestHeaders.getFirst("X-Once-Device") to ex.requestHeaders.getFirst("X-Once-Token")
            val (code, body) = if (rejectNext.getAndSet(0) == 1) 401 to """{"error":"device_auth_required"}""" else 200 to """{"ok":true}"""
            val resp = body.toByteArray()
            ex.sendResponseHeaders(code, resp.size.toLong()); ex.responseBody.use { it.write(resp) }
        }
        server.start()
        val prev = ControlPlane.baseUrl
        try {
            ControlPlane.baseUrl = "http://127.0.0.1:${server.address.port}"
            ControlPlane.resetDeviceAuth()
            val id = ControlPlane.deviceId(dir)
            val profile = ControlPlane.DeviceProfile(deviceId = id, appRole = "tv_home", platform = "android_tv")
            assertNotNull(ControlPlane.heartbeat(dir, profile))
            assertNotNull(ControlPlane.heartbeat(dir, profile))
            assertEquals("registered once, then reused", 1, registrations.get())
            assertEquals(listOf(id to "tok-1", id to "tok-1"), seen.toList())
            assertEquals("$id tok-1", File(dir, "device_token").readText().trim())

            rejectNext.set(1)
            assertNotNull(ControlPlane.heartbeat(dir, profile))
            assertEquals(2, registrations.get())
            assertEquals(id to "tok-2", seen.last())
            assertTrue(File(dir, "device_token").readText().endsWith("tok-2"))
        } finally {
            ControlPlane.baseUrl = prev
            ControlPlane.resetDeviceAuth()
            server.stop(0)
            dir.deleteRecursively()
        }
    }
}
