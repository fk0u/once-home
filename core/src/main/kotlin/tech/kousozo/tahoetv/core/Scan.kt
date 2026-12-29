package tech.kousozo.tahoetv.core

import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Finds TVs on the same Wi-Fi: every host in the /24 is asked on the ports TVs answer. 5555 = network ADB (needed for
 *  setup), 8765 = ONCE already installed (confirmed via its public /info), 6466 = Android TV's own remote service, so a TV
 *  whose debugging is still off shows up too and the app can explain the next step. LG and Samsung are named as such. */
object Scan {
    enum class Kind { AndroidTv, Samsung, Lg }
    data class Found(val ip: String, val name: String?, val version: String?, val adb: Boolean, val tahoe: Boolean, val kind: Kind = Kind.AndroidTv) {
        val label get() = label("id")
        val status get() = status("id")
        /** Lower first: ready to install, then ONCE already there, then "turn debugging on", then other systems. */
        val rank get() = when { kind != Kind.AndroidTv -> 3; adb && !tahoe -> 0; tahoe -> 1; else -> 2 }

        fun label(lang: String): String {
            val host = if (name.isNullOrBlank() || name == ip) I18n.get(lang, "scan.device") else name.replace(Regex("\\.(lan|local|home)$"), "")
            return "$host · $ip"
        }

        fun status(lang: String): String = when {
            kind == Kind.Samsung -> I18n.get(lang, "scan.samsung")
            kind == Kind.Lg -> I18n.get(lang, "scan.lg")
            !tahoe && !adb -> I18n.get(lang, "scan.debug_off")
            tahoe && adb -> I18n.get(lang, "scan.ready", version ?: "")
            tahoe -> I18n.get(lang, "scan.enable_adb", version ?: "")
            else -> I18n.get(lang, "scan.adb_ready")
        }
    }

    fun isIp(s: String) = s.trim().split('.').let { p -> p.size == 4 && p.all { o -> o.length in 1..3 && o.all { it in '0'..'9' } && o.toInt() <= 255 } }

    /** This machine's LAN IPv4 (first non-loopback, site-local), e.g. "192.168.18.20". Android passes its Wi-Fi address instead. */
    fun localAddress(): String? = java.net.NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual }
        .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress

    /** ~4 s for 254 addresses: an unused address costs one 400 ms wait per port, so many are asked at once. */
    suspend fun run(me: String?, found: (Found) -> Unit) = withContext(Dispatchers.IO.limitedParallelism(160)) {
        me ?: return@withContext
        val base = me.substringBeforeLast('.') + "."
        val own = runCatching { java.net.NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.mapTo(HashSet()) { it.hostAddress } }.getOrDefault(HashSet()) + me
        coroutineScope {
            (1..254).map { base + it }.filter { it !in own }.map { ip ->
                async {
                    val open = PORTS.map { p -> async { p.takeIf { open(ip, p) } } }.awaitAll().filterNotNull()
                    if (open.isNotEmpty()) identify(ip, open)?.let(found)
                }
            }.awaitAll()
        }
    }

    private val PORTS = listOf(5555, 8765, 6466, 8001, 3000)

    private fun identify(ip: String, open: List<Int>): Found? {
        val adb = 5555 in open
        val info = if (8765 in open) info(ip) else null
        if (adb || info != null || 6466 in open) {
            val name = info?.optString("model")?.takeIf { it.isNotBlank() }?.let { DeviceBook.name(it) } ?: castName(ip) ?: runCatching { InetAddress.getByName(ip).canonicalHostName }.getOrNull()
            return Found(ip, name, info?.optString("version"), adb, info != null)
        }
        if (8001 in open) json("http://$ip:8001/api/v2/")?.optJSONObject("device")?.takeIf { it.optString("type").contains("Samsung", true) || it.optString("OS") == "Tizen" }
            ?.let { return Found(ip, it.optString("name").ifBlank { "Samsung" }, null, adb = false, tahoe = false, kind = Kind.Samsung) }
        // LG's TV control port greets with this exact text; a developer's web server on 3000 does not
        if (3000 in open && get("http://$ip:3000/")?.trim().equals("Hello world", ignoreCase = true)) return Found(ip, "LG webOS", null, adb = false, tahoe = false, kind = Kind.Lg)
        return null
    }

    /** The name the owner gave the TV (Cast), nicer than an IP. */
    private fun castName(ip: String): String? = json("http://$ip:8008/setup/eureka_info?params=name")?.optString("name")?.takeIf { it.isNotBlank() }

    private fun get(url: String, wait: Int = 1500): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 800; c.readTimeout = wait
        try { c.inputStream.bufferedReader().use { r ->
            val all = StringBuilder(); val b = CharArray(8192); val until = System.nanoTime() + 3_000_000_000
            while (all.length < 262_144 && System.nanoTime() < until) { val n = r.read(b); if (n < 0) break; all.append(b, 0, n) } // a stranger's endless or dripping page must not fill the memory or hold up the scan
            all.toString()
        } } finally { c.disconnect() }
    }.getOrNull()
    private fun json(url: String, wait: Int = 1500): JSONObject? = runCatching { JSONObject(get(url, wait)!!) }.getOrNull()

    // ONCE up to 4.0.9 answers after more than 4 s where the router does not know the phone's name (PlainServerSocket)
    private fun info(ip: String): JSONObject? = json("http://$ip:8765/info", 7000)?.takeIf { it.optString("app") == "tahoe" }

    fun open(ip: String, port: Int = 5555) = runCatching { Socket().use { it.connect(InetSocketAddress(ip, port), 400) } }.isSuccess
}
