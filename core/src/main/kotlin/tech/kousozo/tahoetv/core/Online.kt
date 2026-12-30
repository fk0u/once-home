package tech.kousozo.tahoetv.core

import java.net.HttpURLConnection
import java.net.URL

/** Whether the internet really answers. A phone or TV stays "connected" to a Wi-Fi whose line is dead, so the system's
 *  word alone isn't enough to tell the viewer that their internet is off. */
object Online {
    /** Independent of each other: a network that blocks one of them still has internet. */
    internal val HOSTS = listOf("https://www.gstatic.com/generate_204", "https://server-once.kousozo.tech/live.m3u", "https://raw.githubusercontent.com/")

    /** Blocks for at most about [timeoutMs]; any answer at all, an error page included, counts. */
    @JvmStatic @JvmOverloads fun probe(timeoutMs: Int = 5000, hosts: List<String> = HOSTS): Boolean {
        val ok = java.util.concurrent.atomic.AtomicBoolean()
        val done = java.util.concurrent.CountDownLatch(1) // not a CompletableFuture: Android 6 has none
        val left = java.util.concurrent.atomic.AtomicInteger(hosts.size)
        hosts.forEach { h ->
            Thread({
                runCatching {
                    val c = URL(h).openConnection() as HttpURLConnection
                    c.requestMethod = "HEAD"; c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs; c.useCaches = false; c.instanceFollowRedirects = false
                    try { if (c.responseCode > 0) { ok.set(true); done.countDown() } } finally { c.disconnect() }
                }
                if (left.decrementAndGet() == 0) done.countDown()
            }, "once-online").apply { isDaemon = true }.start()
        }
        done.await(timeoutMs + 1000L, java.util.concurrent.TimeUnit.MILLISECONDS)
        return ok.get()
    }
}
