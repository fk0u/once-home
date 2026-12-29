package tech.kousozo.tahoetv

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import java.io.File
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.Scan
import tech.kousozo.tahoetv.core.TizenTv
import tech.kousozo.tahoetv.core.WebosTv

/** ONCE on LG (webOS) and Samsung (Tizen) TVs, packed and installed by this phone. Everything here blocks. */
object OtherTv {
    /** Samsung's certificate files, copied in from where the viewer picked them. Never leaves this phone, not even in a backup. */
    enum class Cert(val file: String) { Author("author.p12"), Distributor("distributor.p12"), Profile("device-profile.xml") }
    fun cert(c: Context, k: Cert) = File(File(c.noBackupFilesDir, "samsung").apply { mkdirs() }, k.file)
    fun keep(c: Context, k: Cert, u: Uri): Boolean = runCatching {
        val b = c.contentResolver.openInputStream(u)!!.use { i -> val b = ByteArray(200_001); var n = 0; while (n < b.size) { val r = i.read(b, n, b.size - n); if (r < 0) break; n += r }; b.copyOf(n) }
        require(b.size in 1..200_000); cert(c, k).writeBytes(b)
    }.isSuccess

    private fun files(c: Context, at: String): Map<String, ByteArray> = LinkedHashMap<String, ByteArray>().also { o ->
        fun walk(p: String) { val l = c.assets.list(p).orEmpty(); if (l.isEmpty()) o[p.removePrefix("$at/")] = c.assets.open(p).use { it.readBytes() } else l.forEach { walk("$p/$it") } }
        walk(at)
    }

    fun lg(c: Context, host: String, code: String, step: (String) -> Unit) {
        val ipk = WebosTv.ipk(files(c, "webos"))
        val key = WebosTv.key(host)
        val j = JSch(); try { j.addIdentity("tv", key, null, code.toByteArray()) } catch (e: JSchException) { throw WebosTv.Failed("lg.err_code") }
        val s = j.getSession(WebosTv.USER, host, WebosTv.SSH_PORT)
        s.setConfig("StrictHostKeyChecking", "no"); s.setConfig("PreferredAuthentications", "publickey")
        // TVs keep the SSH they were made with: also what has gone out of use since
        for ((k, old) in listOf("kex" to "diffie-hellman-group14-sha1,diffie-hellman-group-exchange-sha1,diffie-hellman-group1-sha1", "server_host_key" to "ssh-rsa", "PubkeyAcceptedAlgorithms" to "ssh-rsa",
            "cipher.s2c" to "aes128-cbc", "cipher.c2s" to "aes128-cbc", "mac.s2c" to "hmac-sha1", "mac.c2s" to "hmac-sha1")) {
            val now = JSch.getConfig(k).split(','); s.setConfig(k, (now + old.split(',')).distinct().joinToString(","))
        }
        try { s.connect(15_000) } catch (e: JSchException) { throw WebosTv.Failed(if ("auth" in "${e.message}".lowercase() || "passphrase" in "${e.message}".lowercase() || "USERAUTH" in "${e.message}") "lg.err_code" else "lg.err_connect") }
        try {
            WebosTv.install({ command, input, line ->
                val x = s.openChannel("exec") as ChannelExec
                x.setCommand(command)
                val out = x.inputStream; val to = if (input == null) null else x.outputStream
                x.connect(10_000); s.timeout = 180_000
                try {
                    if (to != null) { to.write(input); to.flush(); to.close() }
                    val r = out.bufferedReader(); while (true) { val l = r.readLine() ?: break; if (line(l)) return@install -1 }
                    for (i in 0 until 50) { if (x.isClosed) break; Thread.sleep(20) }
                    x.exitStatus
                } finally { x.disconnect() }
            }, ipk, step)
        } finally { s.disconnect() }
    }

    fun samsung(c: Context, host: String, password: String, second: String, step: (String) -> Unit) {
        val author = TizenTv.signer(cert(c, Cert.Author).readBytes(), password)
        val distributor = TizenTv.signer(cert(c, Cert.Distributor).readBytes(), second.ifEmpty { password })
        val wgt = TizenTv.wgt(TizenTv.files(files(c, "webos"), files(c, "tizen"), BuildConfig.VERSION_NAME), author, distributor)
        TizenTv.install(host, wgt, cert(c, Cert.Profile).takeIf { it.isFile }?.readBytes(), step)
    }
}

private fun t(key: String, vararg a: Any) = I18n.get(PhoneRegion.language, key, *a)

/** The whole way on one page: what to do on the TV, step by step, and then the button that does the rest. */
@Composable
internal fun OtherTvGuide(m: SetupModel, back: () -> Unit) {
    val c = LocalContext.current; val lg = m.otherKind == Scan.Kind.Lg
    var code by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }; var second by remember { mutableStateOf("") }
    var have by remember { mutableStateOf(OtherTv.Cert.entries.filter { OtherTv.cert(c, it).isFile }.toSet()) }
    var picking by remember { mutableStateOf(OtherTv.Cert.Author) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null && OtherTv.keep(c, picking, u)) have = have + picking }
    val ip = Scan.isIp(m.host.trim())
    val ready = !m.busy && ip && if (lg) code.length == 6 else OtherTv.Cert.Author in have && OtherTv.Cert.Distributor in have && pass.isNotEmpty()
    val go = { if (ready) { if (lg) m.installLg(code) else m.installSamsung(pass, second) } }

    Frame(if (m.otherAt == "done") 3 else 1, if (m.otherAt == "done") TvScene.Done else TvScene.Guide, if (lg) t("lg.title") else t("tz.title"), if (lg) t("lg.sub") else t("tz.sub"), onBack = back, action = {
        if (m.otherAt == "done") PrimaryButton(t("common.done"), icon = Icons.Rounded.Check) { back() }
        else if (m.busy) Row(Modifier.fillMaxWidth().height(54.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Tahoe.Accent, strokeWidth = 2.5.dp); Text(t("lg.at_" + m.otherAt.ifEmpty { "pack" }), color = Tahoe.Dim, fontSize = TypeScale.Body)
        } else PrimaryButton(t("lg.install"), enabled = ready, icon = Icons.Rounded.Download) { go() }
    }) {
        if (m.otherAt == "done") { Text(t("lg.done"), color = Tahoe.Text, fontSize = TypeScale.Body, lineHeight = 22.sp); return@Frame }
        m.otherError?.let { (k, said) ->
            GlassCard { Column(Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t(k), color = Tahoe.Bad, fontSize = TypeScale.Body, lineHeight = 22.sp)
                if (said.isNotBlank()) Text(said, color = Tahoe.Dim, fontSize = TypeScale.Label)
            } }
        }
        val phone = wifiAddress(c) ?: "–"
        val steps = if (lg) (1..5).map { t("lg.s$it") } else listOf(t("tz.s1"), t("tz.s2", phone), t("tz.s3"), t("tz.s4"), t("tz.s5"), t("tz.s6"))
        steps.forEachIndexed { i, s -> GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(Tahoe.Accent), contentAlignment = Alignment.Center) { Text("${i + 1}", color = Tahoe.OnAccent, fontWeight = FontWeight.Bold, fontSize = TypeScale.Body) }
                Text(s, color = Tahoe.Text, fontSize = TypeScale.Body, lineHeight = 22.sp, modifier = Modifier.weight(1f))
            }
        } }
        Field(m.host, { m.host = it }, t("setup.ip_field"), KeyboardType.Uri)
        if (lg) {
            Field(code, { v -> code = v.filter { it.isLetterOrDigit() }.take(6) }, t("lg.code"), KeyboardType.Password, send = go) // no suggestions, and case counts
            Text(t("lg.note"), color = Tahoe.Dim, fontSize = TypeScale.Label, lineHeight = 19.sp)
        } else {
            SecondaryButton(t("tz.duid"), Icons.Rounded.Tag) { if (ip && !m.busy) m.readDuid() }
            if (m.duid.isNotEmpty()) SelectionContainer { Text(m.duid, color = Tahoe.Text, fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold) }
            OtherTv.Cert.entries.forEach { k ->
                LinkRow(if (k in have) Icons.Rounded.CheckCircle else Icons.Rounded.UploadFile, k.file, t(if (k in have) "tz.have" else if (k == OtherTv.Cert.Profile) "tz.optional" else "tz.pick"), if (k in have) Tahoe.Good else Tahoe.Accent) { picking = k; pick.launch(arrayOf("*/*")) }
            }
            Field(pass, { pass = it }, t("tz.pass"), secret = true); Field(second, { second = it }, t("tz.pass2"), secret = true, send = go)
            Text(t("tz.note"), color = Tahoe.Dim, fontSize = TypeScale.Label, lineHeight = 19.sp)
        }
    }
}
