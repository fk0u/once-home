package tech.kousozo.tahoetv.core

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A notification sent while the device was offline arrives through the heartbeat and must reach the listener and be acknowledged. */
class ControlPlanePushTest {
    @Test
    fun notificationFromHeartbeatReachesListenerAndIsAcknowledged() {
        val dir = Files.createTempDirectory("tahoe-push").toFile()
        dir.deleteOnExit()
        val id = 910_001L
        val acks = Collections.synchronizedList(ArrayList<String>())
        val acked = CountDownLatch(1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/devices/heartbeat") { ex ->
            val resp = """{"ok":true,"notifications":[{"id":$id,"title":"Saat offline","body":"Pengumuman","kind":"info"}]}""".toByteArray()
            ex.sendResponseHeaders(200, resp.size.toLong()); ex.responseBody.use { it.write(resp) }
        }
        server.createContext("/api/push/stream") { ex -> ex.sendResponseHeaders(204, -1); ex.close() }
        server.createContext("/api/push/ack") { ex ->
            acks += ex.requestBody.readBytes().toString(Charsets.UTF_8)
            val resp = """{"ok":true}""".toByteArray()
            ex.sendResponseHeaders(200, resp.size.toLong()); ex.responseBody.use { it.write(resp) }
            acked.countDown()
        }
        server.start()
        val prev = ControlPlane.baseUrl
        val received = CountDownLatch(1)
        val titles = Collections.synchronizedList(ArrayList<String>())
        var stream: AutoCloseable? = null
        try {
            ControlPlane.baseUrl = "http://127.0.0.1:${server.address.port}"
            val profile = ControlPlane.DeviceProfile(deviceId = ControlPlane.deviceId(dir), appRole = "tv", platform = "android_tv")
            stream = ControlPlane.startPushStream(dir, profile, object : ControlPlane.PushListener {
                override fun onNotification(notification: ControlPlane.PushNotification) { titles += notification.title; received.countDown() }
            })
            assertTrue("the offline notification never reached the listener", received.await(10, TimeUnit.SECONDS))
            assertTrue("the notification was never acknowledged", acked.await(10, TimeUnit.SECONDS))
            assertEquals(listOf("Saat offline"), titles)
            assertTrue(acks.first().contains("\"notification_id\":$id"))
            assertEquals(id, ControlPlane.lastNotificationId(dir))
        } finally {
            stream?.close()
            ControlPlane.baseUrl = prev
            server.stop(0)
        }
    }
}
