package tech.kousozo.tahoetv.core

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread
import kotlin.test.*

class OtherTvTest {
    private fun dir(p: String) = File("../$p").let { d -> d.walk().filter { it.isFile }.associate { it.relativeTo(d).path to it.readBytes() } }

    @Test fun `the package for LG unpacks to the app`() {
        val web = dir("webos/app"); val b = WebosTv.ipk(web)
        assertEquals("!<arch>\ndebian-binary   ", String(b, 0, 24))
        var at = 8; val parts = LinkedHashMap<String, ByteArray>()
        while (at < b.size) { val n = String(b, at + 48, 10).trim().toInt(); assertEquals("`\n", String(b, at + 58, 2)); parts[String(b, at, 16).trim()] = b.copyOfRange(at + 60, at + 60 + n); at += 60 + n + n % 2 }
        assertEquals(listOf("debian-binary", "control.tar.gz", "data.tar.gz"), parts.keys.toList()); assertEquals("2.0\n", String(parts.getValue("debian-binary")))
        val tar = GZIPInputStream(ByteArrayInputStream(parts.getValue("data.tar.gz"))).readBytes(); val got = HashMap<String, ByteArray>(); var p = 0
        while (tar[p] != 0.toByte()) {
            val h = tar.copyOfRange(p, p + 512); val sum = String(h, 148, 6).trim().toInt(8); for (k in 148..155) h[k] = 32; assertEquals(sum, h.sumOf { it.toInt() and 255 })
            val name = String(h, 0, 100).trimEnd('\u0000'); val n = String(h, 124, 11).toInt(8); if (h[156] == '0'.code.toByte()) got[name] = tar.copyOfRange(p + 512, p + 512 + n); p += 512 + (n + 511) / 512 * 512
        }
        for ((n, d) in web) assertContentEquals(d, got["usr/palm/applications/${WebosTv.APP}/$n"], n)
        assertTrue(WebosTv.APP in String(got.getValue("usr/palm/packages/${WebosTv.APP}/packageinfo.json")))
    }

    @Test fun `an LG TV takes the package or says why not`() {
        val ran = ArrayList<String>(); val steps = ArrayList<String>()
        fun tv(answer: String, size: Int = 3) = WebosTv.Shell { c, i, line -> ran += c + (i?.let { " <${it.size}" } ?: ""); if ("wc -c" in c) line("$size"); if ("dev/install" in c) for (l in answer.lines()) if (line(l)) break; 0 }
        WebosTv.install(tv("{\"returnValue\":true}\n{\"details\":{\"state\":\"installing\"}}\n{\"details\":\n{\"state\":\"installed\"}}"), ByteArray(3)) { steps += it }
        assertEquals(listOf("send", "install", "open"), steps); assertEquals("/bin/cat > \"/media/developer/temp/once.ipk\" <3", ran[1]); assertTrue(ran.last().contains("applicationManager/launch") && WebosTv.APP in ran.last())
        assertEquals("no space", assertFailsWith<WebosTv.Failed> { WebosTv.install(tv("{\"details\":{\"state\":\"FAILED\",\"reason\":\"no space\"}}"), ByteArray(3)) {} }.detail)
        assertEquals("lg.err_install", assertFailsWith<WebosTv.Failed> { WebosTv.install(tv("{\"returnValue\":false,\"errorText\":\"x\"}"), ByteArray(3)) {} }.code)
        assertEquals("lg.err_send", assertFailsWith<WebosTv.Failed> { WebosTv.install(tv("", 1), ByteArray(3)) {} }.code)
    }

    private val word = java.util.UUID.randomUUID().toString() // for certificates that live as long as the test
    private fun p12(name: String): ByteArray {
        val f = File.createTempFile("once", ".p12").apply { delete() }
        val k = File(System.getProperty("java.home"), "bin/keytool").path
        assertEquals(0, ProcessBuilder(k, "-genkeypair", "-alias", "a", "-keyalg", "RSA", "-keysize", "2048", "-dname", "CN=$name", "-storetype", "PKCS12", "-storepass", word, "-keystore", f.path).redirectErrorStream(true).start().also { it.inputStream.readBytes() }.waitFor())
        return f.readBytes().also { f.delete() }
    }

    @Test fun `the Samsung package carries two signatures that hold`() {
        val f = TizenTv.files(dir("webos/app"), dir("tizen/app"), "4.1.0-dev")
        assertTrue("version=\"4.1.0\"" in String(f.getValue("config.xml"))); assertTrue(String(f.getValue("index.html")).let { it.indexOf("tizen.js") in 1 until it.indexOf("\"boot.js") }); assertFalse("largeIcon.png" in f)
        val a = p12("Author"); assertEquals("tz.err_cert", assertFailsWith<TizenTv.Failed> { TizenTv.signer(a, word.reversed() + "x") }.code)
        val z = HashMap<String, ByteArray>(); ZipInputStream(ByteArrayInputStream(TizenTv.wgt(f, TizenTv.signer(a, word), TizenTv.signer(p12("Dist"), word)))).use { s -> while (true) { val e = s.nextEntry ?: break; z[e.name] = s.readBytes() } }
        assertEquals(f.keys + setOf("author-signature.xml", "signature1.xml"), z.keys)
        for ((n, count) in listOf("author-signature.xml" to f.size + 1, "signature1.xml" to f.size + 2)) assertEquals(count, holds(z, n), n)
        z["boot.js"] = "x".toByteArray(); assertEquals(-1, holds(z, "signature1.xml"), "a changed file breaks it")
    }

    /** Java's own checker of XML signatures: how many references hold, or -1. */
    private fun holds(z: Map<String, ByteArray>, name: String): Int {
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(ByteArrayInputStream(z.getValue(name)))
        val o = doc.getElementsByTagNameNS("*", "Object").item(0) as org.w3c.dom.Element; o.setIdAttribute("Id", true)
        val cert = java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(java.util.Base64.getDecoder().decode(doc.getElementsByTagNameNS("*", "X509Certificate").item(0).textContent)))
        val fac = javax.xml.crypto.dsig.XMLSignatureFactory.getInstance("DOM"); val c = javax.xml.crypto.dsig.dom.DOMValidateContext(cert.publicKey, doc.documentElement)
        val std = fac.uriDereferencer
        c.setProperty("org.jcp.xml.dsig.secureValidation", false)
        c.uriDereferencer = javax.xml.crypto.URIDereferencer { r, x -> if (r.uri.startsWith("#")) std.dereference(r, x) else javax.xml.crypto.OctetStreamData(ByteArrayInputStream(z.getValue(java.net.URLDecoder.decode(r.uri, "UTF-8")))) }
        val s = fac.unmarshalXMLSignature(c)
        return if (s.validate(c)) s.signedInfo.references.size else -1
    }

    @Test fun `a Samsung TV gets the file and installs it`() {
        fun num(s: String) = ByteBuffer.wrap(s.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).int
        for ((answer, code) in listOf("app_id[x] install start\napp_id[x] install completed\n" to null, "install failed[118, -12], reason: Check certificate error\n" to "tz.err_signed", "install failed[1]\n" to "lg.err_install")) ServerSocket(0).use { door ->
            val asked = ArrayList<String>(); var got = ByteArray(0)
            thread(isDaemon = true) { runCatching { door.accept().use { s ->
                val i = DataInputStream(s.getInputStream()); val sync = java.io.ByteArrayOutputStream(); var syncing = false
                fun say(c: String, a: Int, b: Int, d: ByteArray = ByteArray(0)) { s.getOutputStream().write(ByteBuffer.allocate(24 + d.size).order(ByteOrder.LITTLE_ENDIAN).putInt(num(c)).putInt(a).putInt(b).putInt(d.size).putInt(0).putInt(num(c).inv()).put(d).array()) }
                while (true) {
                    val h = ByteBuffer.wrap(ByteArray(24).also(i::readFully)).order(ByteOrder.LITTLE_ENDIAN); val c = h.int; val a = h.int; h.int; val n = h.int; val sum = h.int
                    val d = ByteArray(n).also(i::readFully); assertEquals(d.sumOf { it.toInt() and 255 }, sum)
                    when (c) {
                        num("CNXN") -> say("CNXN", 0x01000000, 4096, "device::".toByteArray())
                        num("OPEN") -> { val q = String(d).trimEnd('\u0000'); asked += q; say("OKAY", 50, a); syncing = q == "sync:"; sync.reset()
                            if (!syncing) { say("WRTE", 50, a, (if (q == "capability:") "\u0010\u0000secure_protocol:enabled\nsdk_toolpath:/opt/tools\n" else answer).toByteArray()); say("CLSE", 50, a) } }
                        num("WRTE") -> { sync.write(d); say("OKAY", 50, a); val b = sync.toByteArray(); if (syncing && b.size >= 8 && String(b, b.size - 8, 4) == "DONE") { got = b; say("WRTE", 50, a, "OKAY".toByteArray() + ByteArray(4)) } }
                    }
                }
            } } }
            val steps = ArrayList<String>(); val w = ByteArray(70_000) { it.toByte() }
            val e = runCatching { TizenTv.install("127.0.0.1", w, null, { steps += it }, door.localPort) }.exceptionOrNull()
            assertEquals(code, (e as? TizenTv.Failed)?.code, "$e"); assertEquals("shell:0 vd_appinstall OnceTVid01 /opt/tools/tmp/once.wgt", asked[2])
            val to = "/opt/tools/tmp/once.wgt,33206"; assertEquals("SEND", String(got, 0, 4)); assertEquals(to, String(got, 8, to.length)); assertEquals(w.size + 8 + to.length + 3 * 8 + 8, got.size)
            if (code == null) assertEquals("shell:0 was_execute OnceTVid01.ONCE", asked.last())
        }
        assertEquals("tz.err_connect", assertFailsWith<TizenTv.Failed> { TizenTv.install("127.0.0.1", ByteArray(1), null, {}, 1) }.code)
    }
}
