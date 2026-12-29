package tech.kousozo.tahoetv.core

import java.net.URI
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong
import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ServerHandshake
import org.json.JSONObject

/** Remote control of a TV running ONCE over its paired WebSocket (port 8765). Works without ADB, e.g. on TV boxes
 *  where ONCE was installed from a USB stick. Uses protocol v2 envelopes ([Protocol]) with v1 compatibility. */
class TvLink(
    val host: String,
    private val token: String,
    private val onState: (Boolean) -> Unit = {},
    /** The relay to fall back on when the TV can't be reached on the local network (null: LAN only). */
    private val tunnelBase: String? = null,
) {
    /** Latest {"t":"state"} from the TV: volume (0–100), muted, channel, channelId, number, playing, rev. */
    @Volatile var onTvState: (JSONObject) -> Unit = {}
    /** Latest typed [Protocol.SessionState] from the TV (#88). */
    @Volatile var onSessionState: (Protocol.SessionState) -> Unit = {}
    /** Latest state JSON observed over this link (for immediate display when switching screens). */
    @Volatile var lastTvState: JSONObject? = null
        private set
    /** Other messages from the TV, e.g. {"t":"send_log"} when "Kirim log" is pressed on the TV. */
    @Volatile var onCommand: (JSONObject) -> Unit = {}
    @Volatile private var ws: WebSocketClient? = null
    @Volatile private var wanted = false
    @Volatile private var peerProto = Protocol.VERSION
    @Volatile private var lastSessionRev = -1L
    private val seq = AtomicLong(0L)
    private class Waiting(val msg: String, val until: Long)
    private val pending = ConcurrentLinkedQueue<Waiting>()
    @Volatile private var peerCaps: Set<String> = emptySet()
    @Volatile private var tunnel: TunnelClient? = null
    @Volatile private var tunnelPeerAt = 0L
    private val viaTunnel get() = tunnel != null && System.currentTimeMillis() - tunnelPeerAt < 45_000L
    val connected get() = ws?.isOpen == true || viaTunnel
    /** True when the TV is reached through the relay rather than the local network. */
    val remote get() = ws?.isOpen != true && viaTunnel

    private fun nextId(): String = "c-${seq.incrementAndGet()}"

    /** Connects and keeps reconnecting (every 2 s) until [close]: the TV may be asleep, restarting, or Wi-Fi dropped. */
    fun open() {
        wanted = true; connect(); openTunnel()
        // the TV drops a link that says nothing for 5 s, and a held key needs the link right then
        synchronized(this) { if (beat == null) beat = timer.scheduleWithFixedDelay({ if (ws?.isOpen == true) runCatching { sendNow(Protocol.Ping(System.currentTimeMillis())) } }, PING_MS, PING_MS, java.util.concurrent.TimeUnit.MILLISECONDS) }
    }
    private var beat: java.util.concurrent.ScheduledFuture<*>? = null

    private fun openTunnel() {
        val base = tunnelBase ?: return
        if (tunnel != null) return
        val t = TunnelClient(base, token, "ctl", onFrame = { m -> val was = viaTunnel; tunnelPeerAt = System.currentTimeMillis(); if (!was && ws?.isOpen != true) { onState(true); flushPending() }; handle(m) }, onPeer = { hello() })
        tunnel = t
        t.open()
        Thread({
            while (wanted) { // reachable only through the relay: keep asking so we notice when the TV goes away
                if (ws?.isOpen != true) { if (!viaTunnel) hello() else tunnel?.send(Protocol.encode(Protocol.Ping(System.currentTimeMillis()), id = nextId()).toString()) }
                runCatching { Thread.sleep(15_000) }
            }
        }, "tahoe-tunnel-keepalive").apply { isDaemon = true }.start()
    }

    private fun hello() {
        tunnel?.send(Protocol.encode(Protocol.Hello(proto = Protocol.VERSION, role = "controller", caps = listOf("remote", "connect")), id = nextId()).toString())
    }

    /** Never throws: a bad address or a failing connect just retries, it must not crash the app. */
    private fun connect() {
        val c = synchronized(this) {
            if (!wanted || ws?.isOpen == true || dialing != null) return // not [connected]: the relay must not keep us off the Wi-Fi
            try { client() } catch (e: Exception) { null }?.also { dialing = it; ws = it }
        }
        if (c == null) { retry(); return }
        try { c.connect() } catch (e: Exception) { if (dialing === c) dialing = null; retry() }
    }

    /** The socket being opened; its onOpen or onClose always follows. */
    @Volatile private var dialing: WebSocketClient? = null

    private fun retry() { if (wanted) Thread { Thread.sleep(if (viaTunnel) 15_000 else 2000); connect() }.apply { isDaemon = true }.start() }

    private fun wsUri() = URI(wsBase(host))

    private fun client() = object : WebSocketClient(
        wsUri(),
        mapOf("Authorization" to "Bearer $token")
    ) {
            override fun onOpen(h: ServerHandshake) {
                if (dialing === this) dialing = null
                if (ws !== this) { close(); return } // closed while it was opening
                val hello = Protocol.encode(
                    Protocol.Hello(
                        proto = Protocol.VERSION,
                        role = "controller",
                        caps = listOf("remote", "connect"),
                    ),
                    id = nextId(),
                ).toString()
                sendRaw(hello)
                flushPending()
                onState(true)
            }
            override fun onMessage(m: String) = handle(m)
            override fun onClose(code: Int, reason: String, remote: Boolean) {
                if (dialing === this) dialing = null
                if (ws !== this) return // closed by us, or replaced
                onState(connected); retry()
            }
            override fun onError(e: Exception) {}
        }

    /** One frame from the TV, from either transport. */
    private fun handle(m: String) {
        val dec = Protocol.decode(m) ?: return
        when (val msg = dec.message) {
            is Protocol.Welcome -> { peerProto = msg.proto; peerCaps = msg.caps.toSet() }
            is Protocol.Ping -> sendRaw(Protocol.encode(Protocol.Pong(msg.nonce), id = nextId()).toString())
            is Protocol.Pong, is Protocol.Ack -> Unit
            is Protocol.Error -> onCommand(JSONObject(dec.envelope.body.toString()).put("t", "error"))
            is Protocol.DeviceState -> handleDeviceState(msg)
            is Protocol.SessionState -> handleSessionState(msg)
            Protocol.SendLog -> onCommand(JSONObject().put("t", "send_log"))
            else -> {
                val o = runCatching { JSONObject(m) }.getOrNull() ?: JSONObject(dec.envelope.body.toString())
                onCommand(o)
            }
        }
    }

    private fun handleDeviceState(ds: Protocol.DeviceState) {
        val s = ds.session
        val sessionToUse = if (s != null && s.rev > 0L && s.rev < lastSessionRev) null else s
        if (sessionToUse != null && sessionToUse.rev > lastSessionRev) lastSessionRev = sessionToUse.rev
        val stateJson = Protocol.toLegacyStateJson(ds, sessionToUse)
        lastTvState = stateJson
        onTvState(stateJson)
        if (sessionToUse != null) onSessionState(sessionToUse)
    }

    private fun handleSessionState(s: Protocol.SessionState) {
        if (s.rev > 0L && s.rev < lastSessionRev) return
        lastSessionRev = s.rev
        val prev = lastTvState
        val ds = Protocol.DeviceState(
            volume = prev?.optInt("volume", 0) ?: 0,
            muted = prev?.optBoolean("muted", false) ?: false,
            sleep = prev?.optInt("sleep", 0) ?: 0,
            session = s,
        )
        val stateJson = Protocol.toLegacyStateJson(ds, s)
        lastTvState = stateJson
        onTvState(stateJson)
        onSessionState(s)
    }

    @Synchronized fun close() { keyUp(); wanted = false; beat?.cancel(false); beat = null; dialing = null; val s = ws; ws = null; s?.close(); tunnel?.close(); tunnel = null; onState(false) }

    private fun sendRaw(msg: String): Boolean {
        val sock = ws
        if (sock != null && sock.isOpen) return runCatching { sock.send(msg); true }.getOrElse { false }
        val t = tunnel
        if (t != null && viaTunnel) { t.send(msg); return true } // off the local network: through the relay
        return false
    }

    private fun flushPending() {
        while (true) {
            val next = synchronized(pending) { pending.peek() } ?: break
            if (next.until >= System.currentTimeMillis() && !sendRaw(next.msg)) break
            synchronized(pending) { pending.poll() }
        }
    }

    /** Sends [o] now if connected, or queues up to 64 messages to flush once connected. One that waited longer than
     *  [keepMs] is dropped: a key pressed while the TV was away must not move it minutes later. */
    private fun send(o: JSONObject, keepMs: Long = Long.MAX_VALUE / 4) {
        val msg = o.toString()
        if (!sendRaw(msg)) {
            synchronized(pending) {
                while (pending.size >= MAX_PENDING) pending.poll()
                pending.offer(Waiting(msg, System.currentTimeMillis() + keepMs))
            }
            if (wanted && !connected) connect()
        }
    }

    private fun sendProtocol(msg: Protocol.Message, withLegacy: Boolean = true) =
        send(Protocol.encode(msg, id = nextId(), withLegacy = withLegacy))

    /** For what only makes sense right now (keys, volume, typing, power): waits just long enough for a link that is opening. */
    private fun sendLive(msg: Protocol.Message, withLegacy: Boolean = true) =
        send(Protocol.encode(msg, id = nextId(), withLegacy = withLegacy), LIVE_KEEP_MS)

    internal fun pendingCount(): Int = pending.size
    internal fun enqueueForTest(o: JSONObject, keepMs: Long = Long.MAX_VALUE / 4) = send(o, keepMs)
    /** How many queued messages would still be sent. */
    internal fun freshCount(): Int = System.currentTimeMillis().let { now -> pending.count { it.until >= now } }

    /** The TV can take pictures from this phone (older versions cannot take a profile photo). */
    val takesPictures get() = "picture" in peerCaps

    private class Hold(val key: String, val smart: Boolean, val at: Long) { @Volatile var task: java.util.concurrent.ScheduledFuture<*>? = null }
    @Volatile private var hold: Hold? = null

    /** Finger down on [k]. A TV that knows held keys repeats by itself until [keyUp], or until it hears nothing for
     *  half a second; an older one, or one reached through the relay, gets plain repeated presses from here. */
    @Synchronized fun keyDown(k: String) {
        keyUp()
        if (!KeyHold.repeats(k)) { key(k); return }
        val smart = "input2" in peerCaps && ws?.isOpen == true
        val h = Hold(k, smart, System.currentTimeMillis())
        hold = h
        if (smart) {
            sendNow(Protocol.KeyAction(k, "down"))
            h.task = timer.scheduleWithFixedDelay({ if (hold === h) sendNow(Protocol.KeyAction(k, "hold")) }, KeyHold.HEARTBEAT_MS, KeyHold.HEARTBEAT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        } else {
            key(k)
            if (k != "ok") h.task = timer.scheduleWithFixedDelay({ if (hold === h && (ws?.isOpen == true || viaTunnel && tunnel?.idle == true)) key(k) }, KeyHold.FIRST_REPEAT_MS, 130, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
    }

    internal val holding get() = hold != null

    /** Finger up. With [k], only when that is the key being held: with two fingers down, the first to lift ends its own. */
    @Synchronized fun keyUp(k: String? = null) {
        val h = hold ?: return
        if (k != null && h.key != k) return
        hold = null
        h.task?.cancel(false)
        if (h.smart) sendNow(Protocol.KeyAction(h.key, "up"))
    }

    private fun sendNow(msg: Protocol.Message) { sendRaw(Protocol.encode(msg, id = "", withLegacy = false).toString()) }

    /** ONCE's own cursor on this TV. Moves only over the local network: through the server it would lag. */
    fun pointer() = TvPointer({ ws?.hasBufferedData() == true }) { if (ws?.isOpen == true) sendNow(it) }

    /** up, down, left, right, ok, back, home, menu, apps, mute, settings, livetv, ch_up, ch_down, 0–9, play_pause, rewind, ffwd, enter (the keyboard's) */
    fun key(k: String) = sendLive(Protocol.Key(k))
    /** The phone's onboarding choices ([Viewer] JSON): the TV takes them and skips its own onboarding (#77). */
    fun viewer(json: String) = sendProtocol(Protocol.ViewerSync(json))
    /** Signs the TV in to the same account (see [Protocol.AccountLink]); an empty [token] signs it out. */
    fun account(url: String, token: String, email: String = "") = sendProtocol(Protocol.AccountLink(url, token, email), withLegacy = false)
    /** Delta or region sync patch ([Viewer.diff]) sent over an ordered link queue (#111). */
    fun viewerPatch(patch: JSONObject) = sendProtocol(Protocol.ViewerPatch(patch))
    fun launch(pkg: String) = sendProtocol(Protocol.Launch(pkg))
    fun url(u: String) = sendProtocol(Protocol.OpenUrl(u))
    fun ask(q: String) = sendProtocol(Protocol.Ask(q))
    fun volume(d: Int) = sendLive(Protocol.VolumeDelta(d))
    fun volumeSet(percent: Int) = sendLive(Protocol.VolumeSet(percent))
    /** Replaces the text of the focused field on the TV. */
    fun text(s: String) = sendLive(Protocol.TextInput(s))
    /** Standby ↔ wake. */
    fun power() = sendLive(Protocol.Power)
    /** Sleep timer in minutes, 0 = off. */
    fun sleep(minutes: Int) = sendProtocol(Protocol.Sleep(minutes))

    /** ONCE Connect (#88): tune a specific channel on the TV by stable channelId (fallback url). */
    @JvmOverloads
    fun sessionLoad(channelId: String, url: String = "", name: String = "", startAt: Long = 0L) =
        sendProtocol(Protocol.SessionLoad(channelId = channelId, url = url, name = name, startAt = startAt), withLegacy = false)
    fun sessionPlay() = sendLive(Protocol.SessionControl("play"), withLegacy = false)
    fun sessionPause() = sendLive(Protocol.SessionControl("pause"), withLegacy = false)
    fun sessionStop() = sendLive(Protocol.SessionControl("stop"), withLegacy = false)

    /** Why this phone can't be a mouse or gamepad for that TV right now ([why] is a text's key, null = it can), and whether ONCE's own cursor
     *  works there without network debugging: false = once allowed on the TV, null = never. */
    class PadState(val why: String?, val touch: Boolean? = null)

    /** What the TV shows for a phone that asked to connect: [HEX] is the code of the TV's own remote service, six of 0–9 and A–F, [DIGITS]
     *  is ONCE's. [NONE]: an older ONCE, which only takes OK on the TV. */
    enum class Code { NONE, DIGITS, HEX }
    class Asked(val id: String, val code: Code)
    /** The code is not on the TV any more: too many wrong ones, or it took too long. */
    class CodeGone : java.io.IOException()

    data class PairResult(val token: String, val id: String, val name: String, val role: String)

    data class QrPayload(
        val host: String,
        val code: String,
        val isSetup: Boolean = false,
        val port: Int = 8765,
    )

    companion object {
        private const val MAX_PENDING = 64
        private const val LIVE_KEEP_MS = 1500L
        private const val PING_MS = 3000L
        private val timer by lazy {
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "once-key-hold").apply { isDaemon = true } }
        }

        /** Sends a prepared JPEG to the TV on this Wi-Fi: [kind] "avatar" (profile photo), "wallpaper" or "photo".
         *  Blocks; throws with a message in [lang]. False when it was saved but the TV's Classic theme shows no wallpaper. */
        @JvmStatic @JvmOverloads
        fun uploadPicture(host: String, token: String, kind: String, jpeg: ByteArray, lang: String = "id"): Boolean {
            // a TV before 4.1 would file a profile photo under the slideshow and say it worked
            val known = try { (java.net.URL("${httpBase(host)}/photo/info").openConnection() as java.net.HttpURLConnection).run { connectTimeout = 5000; readTimeout = 5000; try { if (responseCode == 200) JSONObject(inputStream.use { it.readBytes().toString(Charsets.UTF_8) }) else null } finally { disconnect() } } }
                catch (e: java.io.IOException) { throw java.io.IOException(I18n.get(lang, "photo.lan")) } catch (e: org.json.JSONException) { null }
            if (known == null) throw java.io.IOException(I18n.get(lang, "photo.old_tv"))
            val c = java.net.URL("${httpBase(host)}/upload?kind=$kind&name=phone.jpg").openConnection() as java.net.HttpURLConnection
            try {
                c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 5000; c.readTimeout = 30_000
                c.setFixedLengthStreamingMode(jpeg.size)
                c.setRequestProperty("Authorization", "Bearer $token")
                c.setRequestProperty("Content-Type", "image/jpeg")
                val code = try { c.outputStream.use { it.write(jpeg) }; c.responseCode } catch (e: java.io.IOException) { throw java.io.IOException(I18n.get(lang, "photo.lan")) }
                if (code == 200) return kind != "wallpaper" || !known.optBoolean("classic")
                val why = runCatching { JSONObject(c.errorStream.use { it.readBytes().toString(Charsets.UTF_8) }).optString("code") }.getOrDefault("")
                throw java.io.IOException(when {
                    code == 401 -> I18n.get(lang, "pair.not_paired")
                    why == "profile" -> I18n.get(lang, "photo.err_profile")
                    why == "space" -> I18n.get(lang, "photo.err_space")
                    else -> I18n.get(lang, "photo.err_failed")
                })
            } finally { c.disconnect() }
        }
        /** The address of the TV's theme editor, good for an hour in this phone's browser. Blocking; IOException with words to show. */
        fun themeEditor(host: String, token: String, lang: String = "id"): String {
            val c = java.net.URL("${httpBase(host)}/theme/link").openConnection() as java.net.HttpURLConnection
            try {
                c.connectTimeout = 5000; c.readTimeout = 5000
                c.setRequestProperty("Authorization", "Bearer $token")
                val code = try { c.responseCode } catch (e: java.io.IOException) { throw java.io.IOException(I18n.get(lang, "photo.lan")) }
                if (code == 401) throw java.io.IOException(I18n.get(lang, "pair.not_paired"))
                val body = if (code != 200) "" else try { c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } } catch (e: java.io.IOException) { throw java.io.IOException(I18n.get(lang, "photo.lan")) }
                val url = runCatching { JSONObject(body).optString("url") }.getOrDefault("")
                if ("/theme#" !in url) throw java.io.IOException(I18n.get(lang, "photo.old_tv")) // a TV before 4.1
                return httpBase(host) + url.substring(url.indexOf("/theme#")) // the address this phone already reaches the TV on
            } finally { c.disconnect() }
        }
        @Volatile private var sharedLink: TvLink? = null

        /** One app-scoped ordered link per target (host, token), reused instead of throwaway sockets (#96). */
        @JvmStatic @Synchronized fun shared(host: String, token: String): TvLink {
            val h = host.trim()
            val cur = sharedLink
            if (cur != null && cur.host.trim() == h && cur.token == token) {
                if (!cur.connected) cur.open()
                return cur
            }
            cur?.close()
            return TvLink(h, token).also { it.open(); sharedLink = it }
        }

        internal fun httpBase(host: String): String {
            val h = host.trim()
            if (h.count { it == ':' } > 1 && !h.startsWith("[")) return "http://[$h]:8765" // a bare IPv6 address
            return if (h.startsWith("[") && h.endsWith("]") || ':' !in h) "http://$h:8765" else "http://$h"
        }

        internal fun wsBase(host: String): String = "ws" + httpBase(host).removePrefix("http") + "/ws"

        /** POST /pair with the 6-digit code shown on the TV. Returns [PairResult] (token + metadata), or throws. */
        @JvmOverloads
        fun pairWithInfo(host: String, code: String, lang: String = "id", deviceName: String = ""): PairResult {
            val base = httpBase(host)
            val body = JSONObject().put("code", code).apply {
                if (deviceName.isNotBlank()) put("deviceName", deviceName.trim())
            }.toString()
            val res = JSONObject(runCatching { Web.request("POST", "$base/pair", body, 5000) }
                .getOrElse { throw java.io.IOException(when {
                    "HTTP 429" in "${it.message}" -> I18n.get(lang, "pair.too_many")
                    "HTTP 4" in "${it.message}" -> I18n.get(lang, "pair.invalid_code")
                    else -> I18n.get(lang, "pair.unreachable")
                }) })
            val token = res.optString("token").ifEmpty { throw java.io.IOException(res.optString("error", I18n.get(lang, "pair.failed"))) }
            return PairResult(
                token = token,
                id = res.optString("id").ifBlank { host.trim() },
                name = res.optString("name").ifBlank { "ONCE" },
                role = res.optString("role").ifBlank { "owner" },
            )
        }

        /** Pairing on the same Wi-Fi (#180), step 1: the TV shows a code for [typeCode], or a question to answer with OK. With the [token] of a
         *  phone that is in already, it is about the keys in other apps, and null means there is nothing to type for them.
         *  Throws when the TV can't be reached, is not on this network, or has too many phones asking. Blocks. */
        @JvmStatic @JvmOverloads
        fun requestPair(host: String, deviceName: String, lang: String = "id", token: String? = null): Asked? {
            val body = JSONObject().put("deviceName", deviceName.trim()).put("code", true).toString()
            val res = JSONObject(runCatching { Web.request("POST", "${httpBase(host)}/pair/request", body, 15_000, token?.let { mapOf("Authorization" to "Bearer $it") }) }
                .getOrElse { throw java.io.IOException(if ("HTTP 4" in "${it.message}") I18n.get(lang, "pair.too_many") else I18n.get(lang, "pair.unreachable")) })
            if (res.has("state")) return null
            val id = res.optString("id").ifEmpty { throw java.io.IOException(res.optString("error", I18n.get(lang, "pair.failed"))) }
            return Asked(id, when (res.optString("kind")) { "hex" -> Code.HEX; "digits" -> Code.DIGITS; else -> Code.NONE })
        }

        /** Step 2, with the code from the TV; null = a wrong one. Throws [CodeGone], or when the TV can't be reached. Blocks. */
        @JvmStatic @JvmOverloads
        fun typeCode(host: String, id: String, code: String, token: String? = null): PairResult? {
            val res = try { JSONObject(Web.request("POST", "${httpBase(host)}/pair/code", JSONObject().put("id", id).put("code", code.trim().uppercase()).toString(), 10_000, token?.let { mapOf("Authorization" to "Bearer $it") })) }
                catch (e: java.io.IOException) { if ("HTTP 403" in "${e.message}") return null; if ("HTTP 410" in "${e.message}") throw CodeGone(); throw e }
            return result(res, host)
        }

        private fun result(o: JSONObject, host: String) =
            PairResult(o.optString("token"), o.optString("id").ifBlank { host.trim() }, o.optString("name").ifBlank { "ONCE" }, o.optString("role").ifBlank { "owner" })

        /** Or step 2 without it: "pending", "denied", "expired", or a [PairResult] once the viewer pressed OK on the TV. Blocks. */
        @JvmStatic
        fun pairStatus(host: String, id: String): Any {
            val res = JSONObject(Web.request("GET", "${httpBase(host)}/pair/status?id=" + java.net.URLEncoder.encode(id, "UTF-8"), null, 5000))
            return when (val st = res.optString("state")) {
                "approved" -> result(res, host)
                else -> st.ifBlank { "expired" }
            }
        }

        /** POST /pair with the 6-digit code shown on the TV. Returns the token, or throws with the TV's error. Blocks. */
        @JvmOverloads
        fun pair(host: String, code: String, lang: String = "id"): String = pairWithInfo(host, code, lang).token

        /** Parses a TV pairing/setup QR code URL (`http://<ip>:8765/?code=123456`, `/setup?code=123456`, or `tahoe://pair?...`). */
        @JvmStatic
        fun parseQrPayload(raw: String): QrPayload? {
            val s = raw.trim()
            if (s.isEmpty()) return null
            val uri = runCatching { URI(s) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme !in setOf("http", "https", "tahoe")) return null
            val params = HashMap<String, String>()
            uri.rawQuery.orEmpty().split('&').forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val k = runCatching { java.net.URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrNull().orEmpty()
                    val v = runCatching { java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrNull().orEmpty()
                    if (k.isNotEmpty()) params[k] = v
                }
            }
            val code = params["code"]?.trim().orEmpty()
            if (!code.matches(Regex("\\d{6}"))) return null
            val host = if (scheme == "tahoe") params["host"]?.trim().orEmpty() else uri.host?.trim().orEmpty()
            if (host.isEmpty()) return null
            val port = if (uri.port > 0) uri.port else (params["port"]?.toIntOrNull() ?: 8765)
            val isSetup = uri.path.orEmpty().contains("setup", ignoreCase = true) || params["setup"] == "1"
            return QrPayload(host = host, code = code, isSetup = isSetup, port = port)
        }

        @JvmStatic
        fun setupUrl(host: String, code: String? = null): String =
            "${httpBase(host)}/setup" + (code?.takeIf { it.matches(Regex("\\d{6}")) }?.let { "?code=$it" } ?: "")

        /** The TV's diagnostic report for "Send log" (GET /log). Blocks; throws when the TV can't be reached. */
        fun fetchLog(host: String, token: String): String =
            Web.get("${httpBase(host)}/log", 8000, mapOf("Authorization" to "Bearer $token"))

        /** Asks the TV (`GET /pad`). Blocks. */
        fun padState(host: String, token: String): PadState = try {
            val o = JSONObject(Web.get("${httpBase(host)}/pad", 4000, mapOf("Authorization" to "Bearer $token")))
            PadState(null, if (o.has("touch")) o.optBoolean("touch") else null)
        } catch (e: org.json.JSONException) { PadState(null)
        } catch (e: java.io.IOException) {
            val m = "${e.message}"
            PadState(when { "HTTP 403" in m -> "show.err_kids"; "HTTP 404" in m -> "pad.old"; "HTTP 401" in m -> "remote.not_paired_short"; else -> "pair.unreachable" })
        }

        /** Fetches the complete TV settings snapshot (`GET /settings`, secrets omitted). Blocks. */
        @JvmStatic
        @JvmOverloads
        fun fetchSettings(host: String, token: String, lang: String = "id"): TvSettings.Snapshot {
            val raw = runCatching { Web.get("${httpBase(host)}/settings", 8000, mapOf("Authorization" to "Bearer $token")) }
                .getOrElse { throw java.io.IOException(if ("HTTP 401" in "${it.message}") I18n.get(lang, "pair.not_paired") else I18n.get(lang, "pair.unreachable")) }
            return TvSettings.Snapshot.fromJson(JSONObject(raw))
        }

        /** Updates TV settings via `POST /settings` with bearer auth. Blocks. */
        @JvmStatic
        @JvmOverloads
        fun pushSettings(host: String, token: String, patch: JSONObject, lang: String = "id"): TvSettings.Snapshot {
            val raw = runCatching {
                Web.request("POST", "${httpBase(host)}/settings", patch.toString(), 8000, mapOf("Authorization" to "Bearer $token"))
            }.getOrElse { throw java.io.IOException(if ("HTTP 401" in "${it.message}") I18n.get(lang, "pair.not_paired") else I18n.get(lang, "pair.unreachable")) }
            val o = JSONObject(raw)
            return if (o.has("settings")) TvSettings.Snapshot.fromJson(o.getJSONObject("settings")) else fetchSettings(host, token, lang)
        }

        /** Fetches today's & 7-day Kids watch report (`GET /kids/report`). Blocks. */
        @JvmStatic
        fun fetchKidsReport(host: String, token: String): JSONObject =
            JSONObject(Web.get("${httpBase(host)}/kids/report", 8000, mapOf("Authorization" to "Bearer $token")))

        /** Sets a new 4-digit PIN for the TV's kids profile (forgotten PIN). Only a paired phone holds the token. Blocks. */
        @JvmOverloads
        fun setKidsPin(host: String, token: String, pin: String, lang: String = "id") {
            require(pin.matches(Regex("\\d{4}"))) { I18n.get(lang, "pair.pin_digits") }
            // Auth header avoids exposing the bearer token in URL logs
            runCatching { Web.request("POST", "${httpBase(host)}/kids_pin", JSONObject().put("pin", pin).toString(), 8000, mapOf("Authorization" to "Bearer $token")) }
                .getOrElse { throw java.io.IOException(if ("HTTP 401" in "${it.message}") I18n.get(lang, "pair.not_paired") else I18n.get(lang, "pair.unreachable")) }
        }
    }
}
