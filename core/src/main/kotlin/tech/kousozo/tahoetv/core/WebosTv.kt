package tech.kousozo.tahoetv.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream
import org.json.JSONObject

/** Puts ONCE on an LG TV from a phone, the way LG's own tool does it from a computer: the TV's Developer Mode app hands out a key
 *  (locked with the six characters on its screen), and with it the TV takes a package over SSH. */
object WebosTv {
    const val APP = "tech.kousozo.once.webos"
    const val SSH_PORT = 9922
    const val USER = "prisoner"
    private const val PLACE = "/media/developer/temp"

    /** One command on the TV. [input] is what it reads; [line] sees its answer and says true when that is enough. Returns the exit code, -1 if stopped. */
    fun interface Shell { fun run(command: String, input: ByteArray?, line: (String) -> Boolean): Int }

    /** [code] is an [I18n] key; [detail] is what the TV itself said. */
    class Failed(val code: String, val detail: String = "") : IOException("$code $detail")

    /** The TV's key, still locked. Blocks. */
    fun key(host: String): ByteArray {
        val c = java.net.URL("http://$host:9991/webos_rsa").openConnection() as java.net.HttpURLConnection
        try {
            c.connectTimeout = 5000; c.readTimeout = 8000
            val k = if (c.responseCode == 200) c.inputStream.use { it.readNBytesCompat(16_384) } else ByteArray(0)
            if ("PRIVATE KEY" !in String(k, Charsets.ISO_8859_1)) throw Failed("lg.err_key")
            return k
        } catch (e: Failed) { throw e } catch (e: IOException) { throw Failed("lg.err_key") } finally { c.disconnect() }
    }

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val o = ByteArrayOutputStream(); val b = ByteArray(4096)
        while (o.size() <= max) { val n = read(b); if (n < 0) return o.toByteArray(); o.write(b, 0, n) }
        return ByteArray(0)
    }

    /** Sends [ipk], installs it and opens it. [step]: "send", "install", "open". Blocks. */
    fun install(tv: Shell, ipk: ByteArray, step: (String) -> Unit) {
        step("send")
        val file = "$PLACE/once.ipk"; var size = ""
        tv.run("/bin/mkdir -p $PLACE", null) { false }
        tv.run("/bin/cat > \"$file\"", ipk) { false }
        tv.run("/usr/bin/wc -c < \"$file\"", null) { size += it; false }
        if (size.trim().toLongOrNull().let { it != null && it != ipk.size.toLong() }) throw Failed("lg.err_send", size.trim())
        step("install")
        var done = false; var said = ""
        luna(tv, "-i", "com.webos.appInstallService/dev/install", JSONObject().put("id", "com.ares.defaultName").put("ipkUrl", file).put("subscribe", true)) { o ->
            val d = o.optJSONObject("details"); val state = d?.optString("state").orEmpty()
            when {
                !o.optBoolean("returnValue", true) -> { said = o.optString("errorText").ifEmpty { o.optString("errorMessage") }; true }
                state.contains("FAILED", true) -> { said = d?.optString("reason").orEmpty().ifEmpty { state }; true }
                state.contains("installed", true) || state.startsWith("SUCCESS", true) -> { done = true; true }
                else -> false
            }
        }
        tv.run("/bin/rm -f \"$file\"", null) { false }
        if (!done) throw Failed("lg.err_install", said.take(200))
        step("open")
        luna(tv, "-n 1", "com.webos.applicationManager/launch", JSONObject().put("id", APP)) { true }
    }

    private fun luna(tv: Shell, mode: String, service: String, o: JSONObject, answer: (JSONObject) -> Boolean) {
        var part = ""
        tv.run("/usr/bin/luna-send-pub $mode luna://$service '$o'", null) { l ->
            part += l
            val j = runCatching { JSONObject(part) }.getOrNull()
            if (j == null) false else { part = ""; answer(j) }
        }
    }

    /** An .ipk of a web app: [files] by their path in it. The same shape as LG's ares-package makes. */
    fun ipk(files: Map<String, ByteArray>): ByteArray {
        val info = JSONObject(String(files.getValue("appinfo.json"))); val id = info.getString("id"); val version = info.getString("version")
        require(Regex("[a-z0-9.-]+").matches(id) && Regex("[0-9.]+").matches(version))
        val app = "usr/palm/applications/$id/"; val pack = "usr/palm/packages/$id/"
        val dirs = sortedSetOf<String>()
        fun up(p: String) { var i = p.indexOf('/'); while (i > 0) { dirs += p.substring(0, i + 1); i = p.indexOf('/', i + 1) } }
        val all = files.mapKeys { app + it.key } + (pack + "packageinfo.json" to JSONObject().put("id", id).put("version", version).put("app", id).toString().toByteArray())
        all.keys.forEach(::up)
        val control = "Package: $id\nVersion: $version\nSection: misc\nPriority: optional\nArchitecture: all\nInstalled-Size: ${all.values.sumOf { it.size }}\n" +
            "Maintainer: N/A <nobody@example.com>\nDescription: This is a webOS application.\nwebOS-Package-Format-Version: 2\nwebOS-Packager-Version: x.y.x\n"
        val o = ByteArrayOutputStream()
        o.write("!<arch>\n".toByteArray())
        fun part(name: String, b: ByteArray) { o.write(name.padEnd(16).toByteArray()); o.write("0".padEnd(12).toByteArray()); o.write("0     0     100644  ".toByteArray()); o.write(b.size.toString().padEnd(10).toByteArray()); o.write("`\n".toByteArray()); o.write(b); if (b.size % 2 == 1) o.write('\n'.code) }
        part("debian-binary", "2.0\n".toByteArray()); part("control.tar.gz", tar(emptySet(), mapOf("control" to control.toByteArray()))); part("data.tar.gz", tar(dirs, all))
        return o.toByteArray()
    }

    private fun tar(dirs: Set<String>, files: Map<String, ByteArray>): ByteArray {
        val o = ByteArrayOutputStream()
        GZIPOutputStream(o).use { z ->
            fun head(name: String, size: Int, dir: Boolean) {
                val n = name.toByteArray(); require(n.size <= 100) { name }
                val h = ByteArray(512); fun put(at: Int, s: String) { s.toByteArray().copyInto(h, at) }
                n.copyInto(h); put(100, if (dir) "0000755\u0000" else "0000644\u0000"); put(108, "0000000\u0000"); put(116, "0000000\u0000")
                put(124, "%011o\u0000".format(java.util.Locale.ROOT, size)); put(136, "00000000000\u0000"); put(148, "        "); put(156, if (dir) "5" else "0"); put(257, "ustar\u000000")
                put(148, "%06o\u0000 ".format(java.util.Locale.ROOT, h.sumOf { it.toInt() and 255 }))
                z.write(h)
            }
            dirs.forEach { head(it, 0, true) }
            for ((n, b) in files) { head(n, b.size, false); z.write(b); z.write(ByteArray((512 - b.size % 512) % 512)) }
            z.write(ByteArray(1024))
        }
        return o.toByteArray()
    }
}
