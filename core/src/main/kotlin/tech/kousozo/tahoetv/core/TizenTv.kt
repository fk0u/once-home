package tech.kousozo.tahoetv.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Puts ONCE on a Samsung TV from a phone. The TV must be in Developer Mode with this phone's address in it, and it takes only what is
 *  signed with a certificate its owner made with their own Samsung account; ONCE has none and can't make one. */
object TizenTv {
    const val APP = "OnceTVid01.ONCE"
    const val PORT = 26101

    class Failed(val code: String, val detail: String = "") : IOException("$code $detail")

    /** Who signs: a key and the certificates that vouch for it, from a .p12 file. */
    class Signer(internal val key: PrivateKey, internal val chain: List<ByteArray>)

    fun signer(p12: ByteArray, password: String): Signer = try {
        val k = KeyStore.getInstance("PKCS12").apply { load(ByteArrayInputStream(p12), password.toCharArray()) }
        val a = k.aliases().toList().first { k.isKeyEntry(it) }
        Signer(k.getKey(a, password.toCharArray()) as PrivateKey, k.getCertificateChain(a).map { it.encoded })
    } catch (e: Exception) { throw Failed("tz.err_cert") }

    /** The files of the Samsung app: what tizen/package.sh does. [web] is webos/app, [own] is tizen/app. */
    fun files(web: Map<String, ByteArray>, own: Map<String, ByteArray>, version: String): Map<String, ByteArray> {
        val plain = version.substringBefore('-')
        val f = (web - "largeIcon.png" + own).toSortedMap()
        fun edit(n: String, a: String, b: String) { val s = String(f.getValue(n)); require(a in s) { n }; f[n] = s.replace(a, b).toByteArray() }
        edit("config.xml", "version=\"0.0.0\"", "version=\"$plain\"")
        edit("index.html", "<script src=\"boot.js\"></script>", "<script src=\"\$WEBAPIS/webapis/webapis.js\"></script>\n<script src=\"tizen.js\"></script>\n<script src=\"boot.js\"></script>")
        f["appinfo.json"] = "{\"version\":\"$version\"}".toByteArray()
        return f
    }

    /** A signed .wgt: the author's signature over every file, then the distributor's over those and the author's. */
    fun wgt(files: Map<String, ByteArray>, author: Signer, distributor: Signer): ByteArray {
        val a = files + ("author-signature.xml" to sign(files, author, "AuthorSignature", "author"))
        val all = a + ("signature1.xml" to sign(a, distributor, "DistributorSignature", "distributor"))
        val o = ByteArrayOutputStream()
        ZipOutputStream(o).use { z -> for ((n, b) in all) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return o.toByteArray()
    }

    // W3C "XML Digital Signatures for Widgets". Written in canonical form from the start, so what is signed is what is in the file.
    internal fun sign(files: Map<String, ByteArray>, by: Signer, id: String, role: String): ByteArray {
        fun digest(b: ByteArray) = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-512").digest(b))
        fun ref(uri: String, extra: String, b: ByteArray) = "<Reference URI=\"$uri\">$extra<DigestMethod Algorithm=\"http://www.w3.org/2001/04/xmlenc#sha512\"></DigestMethod><DigestValue>${digest(b)}</DigestValue></Reference>"
        fun prop(name: String, body: String) = "<SignatureProperty Id=\"$name\" Target=\"#$id\">$body</SignatureProperty>"
        val inside = "<SignatureProperties xmlns:dsp=\"http://www.w3.org/2009/xmldsig-properties\">" +
            prop("profile", "<dsp:Profile URI=\"http://www.w3.org/ns/widgets-digsig#profile\"></dsp:Profile>") +
            prop("role", "<dsp:Role URI=\"http://www.w3.org/ns/widgets-digsig#role-$role\"></dsp:Role>") + prop("identifier", "<dsp:Identifier></dsp:Identifier>") + "</SignatureProperties></Object>"
        val ns = " xmlns=\"http://www.w3.org/2000/09/xmldsig#\""
        val refs = files.entries.joinToString("") { ref(path(it.key), "", it.value) } +
            ref("#prop", "<Transforms><Transform Algorithm=\"http://www.w3.org/2006/12/xml-c14n11\"></Transform></Transforms>", "<Object$ns Id=\"prop\">$inside".toByteArray())
        val info = "<CanonicalizationMethod Algorithm=\"http://www.w3.org/2001/10/xml-exc-c14n#\"></CanonicalizationMethod>" +
            "<SignatureMethod Algorithm=\"http://www.w3.org/2001/04/xmldsig-more#rsa-sha512\"></SignatureMethod>$refs</SignedInfo>"
        val value = Base64.getEncoder().encodeToString(Signature.getInstance("SHA512withRSA").run { initSign(by.key); update("<SignedInfo$ns>$info".toByteArray()); sign() })
        val certs = by.chain.joinToString("") { "<X509Certificate>${Base64.getEncoder().encodeToString(it)}</X509Certificate>" }
        return ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<Signature$ns Id=\"$id\"><SignedInfo>$info<SignatureValue>$value</SignatureValue>" +
            "<KeyInfo><X509Data>$certs</X509Data></KeyInfo><Object Id=\"prop\">$inside</Signature>").toByteArray()
    }

    private fun path(n: String) = n.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    /** Sends [wgt], installs it and opens it. [profile]: Samsung's device-profile.xml, when there is one. [step]: "send", "install", "open". Blocks. */
    fun install(host: String, wgt: ByteArray, profile: ByteArray?, step: (String) -> Unit, port: Int = PORT) = Sdb(host, port).use { tv ->
        val home = tv.can()["sdk_toolpath"]?.takeIf { Regex("/[\\w/.-]+").matches(it) } ?: "/home/owner/share/tmp/sdk_tools"
        step("send")
        if (profile != null) runCatching { tv.push("$home/device-profile.xml", profile) } // only some TVs want it
        val file = "$home/tmp/once.wgt"; tv.push(file, wgt)
        step("install")
        val said = tv.ask("shell:0 vd_appinstall ${APP.substringBefore('.')} $file").trim()
        if (!said.contains("install completed", true)) throw Failed(if (Regex("signature|certif|118", RegexOption.IGNORE_CASE).containsMatchIn(said)) "tz.err_signed" else "lg.err_install", said.lines().lastOrNull { it.isNotBlank() }.orEmpty().take(200))
        step("open")
        runCatching { tv.ask("shell:0 was_execute $APP") }
    }

    /** The TV's own number, which its certificate has to carry. Blocks. */
    fun duid(host: String, port: Int = PORT): String = Sdb(host, port).use { it.ask("shell:0 getduid").trim().lines().last().trim().take(64) }

    /** Samsung's debug bridge: the same messages as Android's old one. */
    private class Sdb(host: String, port: Int) : Closeable {
        private val s = Socket()
        private val i: DataInputStream
        private var next = 1
        private class Msg(val cmd: Int, val a: Int, val b: Int, val data: ByteArray)

        init {
            try {
                s.connect(InetSocketAddress(host, port), 5000); s.soTimeout = 15_000; s.tcpNoDelay = true
                i = DataInputStream(s.getInputStream().buffered())
                send(CNXN, 0x01000000, MAX, "host::\u0000".toByteArray())
                if (read().cmd != CNXN) throw IOException("no greeting")
            } catch (e: IOException) { s.close(); throw Failed("tz.err_connect") }
        }

        private fun send(cmd: Int, a: Int, b: Int, d: ByteArray = ByteArray(0)) {
            val h = java.nio.ByteBuffer.allocate(24 + d.size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            h.putInt(cmd).putInt(a).putInt(b).putInt(d.size).putInt(d.sumOf { it.toInt() and 255 }).putInt(cmd.inv()).put(d)
            s.getOutputStream().write(h.array())
        }

        private fun read(): Msg {
            val h = ByteArray(24).also(i::readFully); val b = java.nio.ByteBuffer.wrap(h).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val cmd = b.int; val x = b.int; val y = b.int; val n = b.int
            if (n !in 0..1_048_576) throw IOException("size")
            return Msg(cmd, x, y, ByteArray(n).also(i::readFully))
        }

        private inner class Stream(service: String) {
            val me = next++; var peer = 0; val got = ByteArrayOutputStream(); var open = true
            init { send(OPEN, me, 0, "$service\u0000".toByteArray()); until { peer != 0 || !open }; if (!open) throw IOException("refused: $service") }
            fun until(done: () -> Boolean) {
                while (!done()) {
                    val m = read(); if (m.b != me) continue
                    when (m.cmd) { OKAY -> { peer = m.a; free = true }; WRTE -> { got.write(m.data); send(OKAY, me, m.a) }; CLSE -> { open = false; free = true } }
                }
            }
            private var free = true
            fun write(d: ByteArray) {
                var at = 0
                while (at < d.size) { val n = minOf(MAX, d.size - at); free = false; send(WRTE, me, peer, d.copyOfRange(at, at + n)); until { free }; if (!open) throw IOException("closed"); at += n }
            }
            fun close() { if (open) send(CLSE, me, peer) }
        }

        fun ask(service: String): String {
            s.soTimeout = 120_000 // an install takes a while and says little
            val x = Stream(service); x.until { !x.open }
            return x.got.toString("UTF-8")
        }

        fun can(): Map<String, String> = runCatching {
            ask("capability:").drop(2).lines().filter { ':' in it }.associate { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
        }.getOrDefault(emptyMap())

        fun push(path: String, d: ByteArray) {
            fun part(id: String, n: Int, b: ByteArray = ByteArray(0)) = id.toByteArray() + java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(n).array() + b
            val x = Stream("sync:"); val to = "$path,33206".toByteArray()
            x.write(part("SEND", to.size, to))
            for (at in d.indices step 32_768) { val c = d.copyOfRange(at, minOf(d.size, at + 32_768)); x.write(part("DATA", c.size, c)) }
            x.write(part("DONE", (System.currentTimeMillis() / 1000).toInt()))
            x.until { x.got.size() >= 8 || !x.open }
            val said = x.got.toString("UTF-8"); x.close()
            if (!said.startsWith("OKAY")) throw Failed("lg.err_send", said.drop(8).take(200))
        }

        override fun close() = s.close()
    }

    private const val MAX = 4096
    private const val CNXN = 0x4e584e43
    private const val OPEN = 0x4e45504f
    private const val OKAY = 0x59414b4f
    private const val CLSE = 0x45534c43
    private const val WRTE = 0x45545257
}
