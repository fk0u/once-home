package tech.kousozo.tahoetv.core

import dadb.AdbKeyPair
import dadb.Dadb
import java.io.File
import okio.source
import org.json.JSONObject

/** Everything the phone does to a TV over network ADB (port 5555), with the phone's own RSA key.
 *  Shared by the phone and desktop apps; the key lives in each app's own data dir.
 *  The first connection makes the TV show "Allow USB debugging?"; with "Always allow" ticked it never asks again.
 *  All calls block: run them off the main thread. */
class TvAdb internal constructor(val host: String, private val adb: Dadb) : AutoCloseable {
    val props = mutableMapOf<String, String>()

    /** Android 6 has no "shell v2" (the library's only shell): `exec:` runs the same command and returns its plain output. */
    fun sh(cmd: String): String =
        if (adb.supportsFeature("shell_v2")) adb.shell(cmd).allOutput else adb.open("exec:$cmd").use { it.source.readUtf8() }

    /** A command that keeps reading what we send ([TvPad]). */
    internal fun pipe(cmd: String) = adb.open("exec:$cmd")

    val sdk get() = props["ro.build.version.sdk"]?.toIntOrNull() ?: 0
    val model get() = listOf("ro.product.manufacturer", "ro.product.model").mapNotNull { props[it]?.takeIf { v -> v.isNotBlank() && v != "unknown" } }.joinToString(" ").ifEmpty { host }
    val release get() = props["ro.build.version.release"].orEmpty()
    val lowRam get() = props["ro.config.low_ram"] == "true"
    val serial get() = props["ro.serialno"].orEmpty()

    private fun pkgList(flags: String) =
        sh("pm list packages $flags").lines().filter { it.startsWith("package:") }.map { it.substring(8).trim() }.toSet()

    fun packages() = pkgList("")
    fun disabled() = pkgList("-d")

    fun installedVersion(): String? =
        (listOf(PKG) + OLD_PKGS).firstNotNullOfOrNull { p -> sh("dumpsys package $p | grep versionName").lines().firstOrNull { "versionName=" in it }?.substringAfter('=')?.trim() }

    /** Launchable TV apps (package names) from the LEANBACK_LAUNCHER intent. */
    fun tvApps(): List<String> =
        sh("cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER")
            .lines().map { it.trim() }.filter { it.startsWith("packageName=") }.map { it.substring(12) }
            .filter { it != PKG && it !in OLD_PKGS }.distinct()

    /** App labels as shown on the TV (best effort; falls back to the package name). */
    fun label(pkg: String): String = KNOWN[pkg] ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }

    // ---------------------------------------------------------------- install pieces (driven by [Installer])
    /** SHA-256 of a file on the TV; null when it isn't there or the TV has no sha256sum. */
    private fun sha(path: String): String? =
        sh("sha256sum ${quote(path)} 2>/dev/null").trim().substringBefore(' ').takeIf { Regex("[0-9a-f]{64}").matches(it) }

    fun remoteSha(tag: String): String? = sha(sentPath(tag))
    fun installedSha(): String? = sh("pm path $PKG").lines().firstOrNull { it.startsWith("package:") }?.substring(8)?.trim()?.let(::sha)

    /** Room on the TV's data partition in bytes, -1 when the TV doesn't say. */
    fun freeBytes(): Long = freeOf(sh("df -k /data"))

    /** Sends in pieces and carries on where an earlier try stopped, so weak Wi-Fi gets there in the end. [tag] (the start of
     *  the APK's SHA-256) names the file on the TV: what an older version left behind is never continued. */
    fun send(apk: File, tag: String, progress: (Float) -> Unit) {
        val to = sentPath(tag); val part = "$to.part"
        sh("for f in $DIR/once-*.apk* $DIR/tahoe.apk; do [ \"\$f\" = $to ] || rm -f \"\$f\"; done")
        val total = apk.length()
        fun onTv() = sh("wc -c < $to 2>/dev/null").trim().toLongOrNull() ?: 0L
        var have = onTv()
        if (have > total) { sh("rm -f $to"); have = 0 }
        java.io.RandomAccessFile(apk, "r").use { f ->
            while (have < total) {
                val n = minOf(PIECE, total - have).toInt()
                var sent = have
                val bytes = ByteArray(n); f.seek(have); f.readFully(bytes)
                // The library sends without waiting for the TV to say it kept up, and a flooded TV freezes the line for good
                // (seen about once in ten sends). A push does end with an answer, so small pushes keep the two in step.
                val crumbs = bytes.indices.step(CRUMB).map { i -> "$part${i / CRUMB}" to okio.Buffer().write(bytes, i, minOf(CRUMB, n - i)) }
                crumbs.forEach { (path, data) ->
                    val len = data.size; val before = sent; var read = 0L
                    // push reports a full disk as a result, not as an exception
                    val r = adb.push(object : okio.ForwardingSource(data) { // each bit that leaves counts, so slow Wi-Fi is not taken for a dead line
                        override fun read(sink: okio.Buffer, byteCount: Long) = super.read(sink, byteCount).also { if (it > 0) { read += it; progress((before + read).toFloat() / total) } }
                    }, path, 420 /* 0644 */, System.currentTimeMillis())
                    if (r is dadb.SyncResult.Failure) full(to, "$r")
                    sent += len
                }
                val parts = crumbs.joinToString(" ") { it.first }
                val out = sh("cat $parts >> $to; rm -f $parts")
                have = onTv()
                if (have != sent) full(to, "$out ($have/$sent)")
            }
        }
    }

    private fun full(to: String, why: String): Nothing {
        sh("rm -f $to $to.part*")
        throw InstallException(if ("space" in why.lowercase()) InstallProblem.NoSpace else InstallProblem.Unknown, why)
    }

    fun forgetSent(tag: String) { sh("rm -f ${sentPath(tag)} ${sentPath(tag)}.part*") }

    fun installSent(tag: String) {
        val r = sh("pm install -r -g ${sentPath(tag)}").trim()
        forgetSent(tag)
        if ("Success" !in r) throw InstallException(InstallProblem.ofInstall(r), r)
    }

    fun removeOld(log: (String) -> Unit) = packages().let { have -> OLD_PKGS.filter { it in have }.forEach { sh("pm uninstall $it"); log("Versi lama ($it) diganti") } }

    fun homeActivity(pkg: String): String? =
        if (sdk < 24) "$pkg/.MainActivity".takeIf { pkg in packages() } // nothing to ask there; Google's launchers all use this name
        else sh("cmd package resolve-activity --brief --components -a android.intent.action.MAIN -c android.intent.category.HOME $pkg")
            .lines().map { it.trim() }.lastOrNull { it.startsWith("$pkg/") }

    /** Grants, Home, stock launcher, screensaver. Returns the package that now answers Home; [off] hears what was switched off for it. */
    fun makeHome(log: (String) -> Unit, disableStock: Boolean, off: (String) -> Unit = {}): String {
        listOf( // one command per call: chained pm commands can stop after the first
            "pm grant $PKG android.permission.WRITE_SECURE_SETTINGS",
            "pm grant $PKG android.permission.ACCESS_FINE_LOCATION",
            "pm grant $PKG android.permission.RECORD_AUDIO",
            "appops set $PKG SYSTEM_ALERT_WINDOW allow",
            "appops set $PKG GET_USAGE_STATS allow",
            "appops set $PKG REQUEST_INSTALL_PACKAGES allow", // OTA from Pusat Kontrol → Tentang
            "settings put secure screensaver_components $PKG/$CLS.Lock",
            "settings put secure screensaver_enabled 1",
        ).forEach { sh(it) }
        if (keepRunning()) log("Penjaga memori TCL: ONCE boleh tetap berjalan")
        log("Izin diberikan, screensaver dipasang")
        val mine = "$PKG/$CLS.Home"
        setHome(mine)
        var home = homePackage()
        if (home != PKG && disableStock) {
            val have = packages(); val gone = mutableListOf<String>()
            guard()
            fun switchOff(p: String): Boolean {
                remember(p) // first, so that a lost line can't leave a launcher off that nobody knows about
                sh("pm disable-user --user 0 $p")
                val ok = p in disabled()
                log(if (ok) "Launcher bawaan dimatikan: $p" else "! TV menolak mematikan launcher bawaan: $p")
                if (ok) gone += p
                return ok
            }
            STOCK_LAUNCHERS.filter { it in have }.forEach(::switchOff)
            home = homePackage()
            // A maker's own launcher asks for a higher priority than an installed app may have: Android opens it without asking, whatever was chosen
            var tries = 3
            while (home != PKG && home in have && !protectedPkg(home) && tries-- > 0 && switchOff(home)) { setHome(mine); home = homePackage() }
            if (home == PKG) gone.forEach(off)
            else gone.forEach { sh("pm enable $it"); log("Dinyalakan lagi: $it") } // it didn't help: leave the TV as it was
        }
        sh("input keyevent KEYCODE_HOME")
        return home
    }

    /** TCL's Safety Guard closes every app behind another one ("tguard-kill"), and keeps Android from starting it again: the Home
     *  button and the phone's remote then stop answering. It spares apps with TCL's own auto-start permission. True when this TV
     *  has that permission and ONCE now holds it; other TVs don't know the word and change nothing. */
    fun keepRunning(): Boolean {
        sh("appops set $PKG $AUTO_START allow")
        sh("appops write-settings") // Android saves these only every half hour: a TV unplugged before that forgot them all
        return Regex("$AUTO_START: allow").containsMatchIn(sh("appops get $PKG $AUTO_START"))
    }

    /** From here on the TV may have no working Home, and the phone may be gone the next second. So the TV itself waits:
     *  without [settled] within four minutes it switches its launchers back on. A newer call replaces the older one. */
    private fun guard() { sh(guardScript(java.util.UUID.randomUUID().toString().take(8), GUARD_S)) }
    /** The install ended with a Home that works: the TV stops waiting. */
    fun settled() { sh("rm -f $GUARD") }

    /** The launchers this TV may have had before ONCE: the known ones, and what [makeHome] noted on the TV itself, so any phone or computer can restore it. */
    fun ownHomes(): List<String> =
        (STOCK_LAUNCHERS + sh("cat $HOMES 2>/dev/null").lines().map { it.trim() }.filter { Regex("[\\w.]+\\.[\\w.]+").matches(it) }).distinct()
    private fun remember(pkg: String) { if (pkg !in ownHomes()) sh("echo $pkg >> $HOMES") }

    /** Android 6 has no `cmd`, but its `pm` knows the same word. */
    fun setHome(activity: String) { sh("${if (sdk < 24) "pm" else "cmd package"} set-home-activity $activity") }

    fun homePackage(): String {
        if (sdk < 24) { // no `cmd` to ask on Android 6: press Home and see who answers ("android" is the "which one?" question)
            sh("input keyevent KEYCODE_HOME"); Thread.sleep(Installer.pause / 2)
            return foregroundApp() ?: "?"
        }
        return sh("cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.HOME")
            .lines().map { it.trim() }.firstOrNull { it.startsWith("packageName=") }?.substring(12) ?: "?"
    }

    /** Push settings to the launcher (Config receiver; only the shell may send it). Returns the receiver's JSON. */
    fun configure(values: Map<String, String>, pair: Boolean): JSONObject {
        val cmd = StringBuilder("am broadcast -n $PKG/$CLS.Config")
        values.forEach { (k, v) -> cmd.append(" --es ").append(k).append(' ').append(quote(v)) }
        if (pair) cmd.append(" --ez pair true")
        val out = sh(cmd.toString())
        val i = out.indexOf("data=\"")
        return if (i < 0) JSONObject() else JSONObject(out.substring(i + 6, out.lastIndexOf('"')))
    }

    // ---------------------------------------------------------------- remote + mirror
    /** One PNG frame of the TV screen (~0.3–1 s on a TV stick). ponytail: screencap polling, h264 screenrecord stream if fps matters. */
    fun screencap(): ByteArray = adb.open("exec:screencap -p").use { it.source.readByteArray() }
    fun key(code: String) { sh("input keyevent $code") }
    fun tap(x: Int, y: Int) { sh("input tap $x $y") }
    fun text(s: String) { sh("input text " + quote(s.replace(" ", "%s"))) }
    fun foregroundApp(): String? = frontOf(sh("dumpsys activity activities | grep -i ResumedActivity"))

    override fun close() { runCatching { adb.close() } }

    /** [default]: ticked during a first install. [safe]: only reports, ads or promos, so nothing anyone opens goes away. */
    data class Bloat(val pkg: String, val id: String, val en: String, val default: Boolean, val safe: Boolean = false) {
        fun what(lang: String) = if (lang.startsWith("id")) id else en
    }

    companion object {
        /** Launcher app ID (registered in Android Developer Console). Its classes keep the `tv.clean.home` namespace,
         *  so components are written in full: "$PKG/$CLS.Home". */
        const val PKG = "tech.kousozo.once.home"
        const val CLS = "tv.clean.home"
        /** Earlier launcher app IDs (tv.clean.home up to 2.6.0, then Tahoe TV); replaced (uninstalled) when the new one is installed. */
        val OLD_PKGS = listOf("tv.clean.home", "tech.kousozo.tahoetv.launcher")
        const val MIN_SDK = 23 // the launcher's minSdk (Android 6 set-top boxes)
        private const val AUTO_START = "APP_AUTO_START"
        private const val DIR = "/data/local/tmp"
        private const val HOMES = "$DIR/once-homes.txt"
        private const val GUARD = "$DIR/once-guard"
        private const val GUARD_S = 240
        internal fun guardScript(id: String, seconds: Int, dir: String = DIR) =
            "echo $id > $dir/once-guard; nohup sh -c 'sleep $seconds; [ \"\$(cat $dir/once-guard 2>/dev/null)\" = $id ] || exit 0; " +
                "for p in ${STOCK_LAUNCHERS.joinToString(" ")} \$(cat $dir/once-homes.txt 2>/dev/null); do pm enable \$p; done; " +
                "rm -f $dir/once-guard; input keyevent KEYCODE_HOME' >/dev/null 2>&1 </dev/null &"
        private const val PIECE = 4L * 1024 * 1024 // joined on the TV, and the step a resumed install continues from
        private const val CRUMB = 512 * 1024
        private fun sentPath(tag: String) = "$DIR/once-$tag.apk"

        /** Android up to 11 prints `mResumedActivity`, newer ones `topResumedActivity` or `ResumedActivity`. */
        internal fun frontOf(dump: String): String? = Regex("u\\d+ ([\\w.]+)/").find(dump)?.groupValues?.get(1)

        /** The "available" column of `df -k` (1K blocks); a long device name can wrap onto its own line. */
        internal fun freeOf(df: String): Long =
            Regex("(\\d+)\\s+(\\d+)\\s+(\\d+)\\s+\\d+%").findAll(df).lastOrNull()?.groupValues?.get(3)?.toLongOrNull()?.times(1024) ?: -1

        val STOCK_LAUNCHERS = listOf("com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx",
            "com.google.android.leanbacklauncher") // the last one: Android 6 and 7

        /** Blocking. Waits up to 5 minutes, so there is time to accept the prompt on the TV. */
        fun connect(host: String, keyDir: File, port: Int = 5555): TvAdb {
            val dir = keyDir
            val priv = File(dir, "adbkey"); val pub = File(dir, "adbkey.pub")
            if (!priv.exists()) { dir.mkdirs(); AdbKeyPair.generate(priv, pub) }
            return open(host, Dadb.create(host, port, AdbKeyPair.read(priv, pub), 8000, 300_000)) // `pm install` can be silent for minutes on a slow TV; [Installer] notices a dead line sooner
        }

        internal fun open(host: String, adb: Dadb): TvAdb {
            val tv = TvAdb(host, adb)
            tv.sh("echo ok") // forces the handshake (and the TV's auth prompt)
            listOf("ro.product.model", "ro.product.manufacturer", "ro.build.version.release", "ro.build.version.sdk",
                "ro.config.low_ram", "ro.serialno", "ro.product.device").forEach { tv.props[it] = tv.sh("getprop $it").trim() }
            return tv
        }

        fun quote(s: String) = "'" + s.replace("'", "'\\''") + "'"

        /** The makers' own plumbing with names that sound harmless: the Input button, HDMI, the remote's pairing and keys, the
         *  updater, and a service whose absence made a TV restart over and over. */
        private val MAKERS_OWN = setOf("com.tcl.tv", "com.tcl.suspension", "com.tcl.keyhelp", "com.tcl.system.server", "com.tcl.ttvs",
            "com.tcl.initsetup", "com.tcl.settings", "com.xiaomi.android.tvsetup.partnercustomizer", "com.cltv.mal")

        /** Never disabled: the TV may not boot or work without them (same rule as tools/disable.sh). */
        fun protectedPkg(p: String): Boolean {
            if (p in setOf("android", "com.android.systemui", "com.android.shell", "com.android.phone", "com.android.settings",
                    "com.android.tv.settings", "com.android.vending", "com.google.android.gms", "com.google.android.gsf",
                    "com.google.android.inputmethod.latin", "com.google.android.tv.remote.service",
                    "com.google.android.tungsten.setupwraith", PKG) + OLD_PKGS) return true
            if (p in MAKERS_OWN) return true
            // the TV's inputs, network, remote and web pages: switching one of these off can cost the picture or a start
            if (listOf("permissioncontroller", "packageinstaller", "ext.services", "ext.shared", "modulemetadata", "tvinput", ".tv.input", "networkstack",
                    "captiveportal", "webview", "trichrome", "inputmethod", "talkback", "location.fused", "autopair", "rcu").any { it in p }
                || listOf("com.google.android.overlay.", "com.android.bluetooth", "com.mediatek.", "com.droidlogic.", "com.amlogic.", "com.realtek.").any { p.startsWith(it) }) return true
            if (p.startsWith("com.android.providers."))
                return listOf(".calendar", ".contacts", ".userdictionary", ".blockednumber").none { p.endsWith(it) }
            val l = p.lowercase()
            return "factory" in l || ".fac." in l // never touch factory menus
        }

        /** Curated list: only installed ones are shown. The makers' packages come from lists tried on real TVs (see
         *  THIRD_PARTY_NOTICES.md): on five sets or more, and hardly ever marked "keep this one". */
        val CATALOG = listOf(
            Bloat("com.miui.tv.analytics", "Pengirim data pemakaian Xiaomi", "Xiaomi usage reports", true, true),
            Bloat("tv.alphonso.alphonso_eula", "Pengenal tontonan untuk iklan (Alphonso)", "Recognises what you watch, for ads (Alphonso)", true, true),
            Bloat("com.google.android.feedback", "Pengirim masukan ke Google", "Sends feedback to Google", true, true),
            Bloat("com.google.android.tv.bugreportsender", "Pengirim laporan gangguan ke Google", "Sends bug reports to Google", true, true),
            Bloat("com.google.android.tvrecommendations", "Baris rekomendasi di Beranda bawaan", "Recommendation rows of the stock Home", true, true),
            Bloat("com.mitv.tvhome.michannel", "Baris promosi Xiaomi", "Xiaomi promo rows", true, true),
            Bloat("com.xm.webcontent", "Konten web promosi Xiaomi", "Xiaomi web promos", true, true),
            Bloat("com.mitv.tvhome.atv", "PatchWall, halaman film Xiaomi", "PatchWall, Xiaomi's film page", true),
            Bloat("com.mitv.videoplayer", "Pemutar video Xiaomi", "Xiaomi's video player", true),
            Bloat("com.mitv.download.service", "Pengunduh Xiaomi", "Xiaomi's downloader", true),
            Bloat("com.tcl.usercenter", "Pusat akun TCL", "TCL user center", true),
            Bloat("com.tcl.tvweishi", "Pembersih TCL yang beriklan", "TCL's cleaner, with ads", true),
            Bloat("com.google.android.youtube.tvmusic", "YouTube Music", "YouTube Music", false),
            Bloat("com.google.android.videos", "Google TV (dulu Play Film)", "Google TV (was Play Movies)", false),
            Bloat("com.google.android.play.games", "Google Play Game", "Google Play Games", false),
            Bloat("com.google.android.backdrop", "Screensaver foto Google", "Google's photo screensaver", false),
            Bloat("com.google.android.apps.tv.dreamx", "Screensaver foto Google TV", "Google TV's photo screensaver", false),
            Bloat("com.google.android.katniss", "Asisten Google (tombol mikrofon)", "Google Assistant (the microphone button)", false),
            Bloat("com.google.android.apps.mediashell", "Chromecast bawaan", "Built-in Chromecast", false),
            Bloat("com.mitv.milinkservice", "Miracast Xiaomi", "Xiaomi's Miracast", false),
            // Google and the makers' silent installers
            Bloat("android.autoinstalls.config.google.gtvpai", "Pemasang diam-diam aplikasi mitra Google", "Silently installs Google's partner apps", true, true),
            Bloat("android.autoinstalls.config.tcl.device", "Pemasang diam-diam aplikasi mitra TCL", "Silently installs TCL's partner apps", true, true),
            Bloat("android.autoinstalls.config.xiaomi.amelie", "Pemasang diam-diam aplikasi mitra Xiaomi", "Silently installs Xiaomi's partner apps", true, true),
            Bloat("android.autoinstalls.config.sony.bravia", "Pemasang diam-diam aplikasi mitra Sony", "Silently installs Sony's partner apps", true, true),
            Bloat("android.autoinstalls.config.skyworth", "Pemasang diam-diam aplikasi mitra Skyworth", "Silently installs Skyworth's partner apps", true, true),
            Bloat("com.android.tv.feedbackconsent", "Permintaan izin kirim masukan", "Asks for consent to send feedback", true, true),
            Bloat("com.google.android.leanbacklauncher.recommendations", "Baris rekomendasi di Beranda Android TV lama", "Recommendation rows of the old Android TV Home", true, true),
            // What watches the screen, on many brands
            Bloat("tv.samba.ssm", "Pengenal tontonan untuk iklan (Samba TV)", "Recognises what you watch, for ads (Samba TV)", true, true),
            Bloat("tv.samba.ssm.ui", "Halaman persetujuan Samba TV", "Samba TV's consent pages", true, true),
            Bloat("tv.anoki.acr.anokiacroptin", "Pengenal tontonan untuk iklan (Anoki)", "Recognises what you watch, for ads (Anoki)", true, true),
            Bloat("tv.anoki.acr.controller", "Pengatur pengenal tontonan Anoki", "Anoki's controller for the same", true, true),
            Bloat("tv.inscape.tvclient.inscapeacr", "Pengenal tontonan untuk iklan (Inscape)", "Recognises what you watch, for ads (Inscape)", true, true),
            // TCL
            Bloat("com.tcl.bi", "Pengirim data pemakaian TCL", "TCL usage reports", true, true),
            Bloat("com.tcl.logkit", "Pengumpul dan pengirim log TCL", "Collects and uploads TCL logs", true, true),
            Bloat("com.tcl.waterfall.overseas", "Halaman promosi film TCL", "TCL's film promo pages", true, true),
            Bloat("com.tcl.tv.tclhome_passive", "Pengirim konten TCL ke Beranda bawaan", "Pushes TCL content to the stock Home", true, true),
            Bloat("com.tcl.esticker", "Stiker demo toko TCL", "TCL's shop demo stickers", true, true),
            Bloat("com.tcl.messagebox", "Kotak pesan dan promo TCL", "TCL's messages and promos", true),
            Bloat("com.tcl.ocean.instructions", "Buku panduan TCL di TV", "TCL's on-screen manual", true),
            Bloat("com.tcl.repairguide", "Panduan perbaikan TCL", "TCL's repair guide", true),
            Bloat("com.tcl.guard", "Pembersih dan pengelola aplikasi TCL", "TCL's cleaner and app manager", false),
            Bloat("com.tcl.channelplus", "Saluran gratis beriklan TCL", "TCL's free channels with ads", false),
            // Xiaomi
            Bloat("com.xiaomi.statistic", "Pengirim statistik Xiaomi", "Xiaomi statistics upload", true, true),
            Bloat("com.miui.analytics", "Pelacak pemakaian MIUI", "MIUI usage tracker", true, true),
            Bloat("com.xiaomi.floatingframe", "Promo melayang Xiaomi", "Xiaomi's floating promos", true, true),
            Bloat("com.mitv.shoplugin", "Promo belanja Xiaomi", "Xiaomi's shopping promos", true, true),
            Bloat("com.mitv.tvhome.oemtab", "Baris iklan di Beranda bawaan Xiaomi", "Ad row of Xiaomi's stock Home", true, true),
            Bloat("com.mitv.cloudcontrol", "Pengirim aplikasi dari jauh milik Xiaomi", "Lets Xiaomi push apps to the TV", true, true),
            Bloat("com.xiaomi.mitv.tvpush.tvpushservice", "Notifikasi promosi Xiaomi", "Xiaomi's promo notifications", true, true),
            Bloat("com.mitv.tvhome.mitvplus", "Mi TV+, saluran beriklan Xiaomi", "Mi TV+, Xiaomi's channels with ads", true),
            Bloat("com.xiaomi.mitv.tvmanager", "Pembersih Xiaomi (TV Manager)", "Xiaomi's cleaner (TV Manager)", true),
            Bloat("com.xiaomi.gamecenter.sdk.service.mibox", "Layanan pusat game Xiaomi", "Xiaomi's game centre service", true),
            Bloat("com.xiaomi.mitv.handbook", "Buku panduan Xiaomi di TV", "Xiaomi's on-screen manual", true),
            Bloat("com.xiaomi.mitv.shop", "Toko Xiaomi", "Xiaomi's shop", true),
            Bloat("com.xiaomi.mimusic2", "Pemutar musik Xiaomi", "Xiaomi's music player", false),
            Bloat("com.xiaomi.mitv.calendar", "Kalender Xiaomi", "Xiaomi's calendar", false),
            // Skyworth and Coocaa; their boards are in Sharp, Panasonic, Motorola and Realme TVs too
            Bloat("com.smartdevice.leanbacklauncher.customizer", "Baris promosi Skyworth di Beranda bawaan", "Skyworth's promo rows on the stock Home", true, true),
            Bloat("com.smartdevice.acr.recommendation", "Pengenal tontonan untuk iklan (Skyworth)", "Recognises what you watch, for ads (Skyworth)", true, true),
            Bloat("com.smartdevice.recordactivation", "Pelapor aktivasi TV Skyworth", "Reports the TV's activation to Skyworth", true, true),
            Bloat("com.smartdevice.aftersale", "Layanan purnajual Skyworth yang bisa memasang aplikasi", "Skyworth's after-sales service, which can install apps", true, true),
            Bloat("com.smartdevice.epopplayer", "Video promo toko Skyworth", "Skyworth's shop promo videos", true, true),
            Bloat("com.smartdevice.common.demonow", "Mode demo toko Skyworth", "Skyworth's shop demo", true, true),
            Bloat("com.coocaa.demonow.lightining", "Mode demo toko Coocaa", "Coocaa's shop demo", true, true),
            Bloat("com.coocaa.messageprovider", "Pesan promosi Coocaa", "Coocaa's promo messages", true, true),
            Bloat("com.tianci.ad", "Iklan saat TV Coocaa menyala dan mati", "Ads when a Coocaa TV starts and stops", true, true),
            Bloat("com.tianci.push", "Notifikasi promosi Coocaa", "Coocaa's promo notifications", true, true),
            Bloat("com.tianci.autoinstaller", "Pemasang diam-diam aplikasi promosi Coocaa", "Silently installs Coocaa's promoted apps", true, true),
            Bloat("com.smartdevice.recommendation", "Baris rekomendasi Coocaa", "Coocaa's recommendation rows", true),
            Bloat("com.Smartdevice.emanual", "Buku panduan Skyworth di TV", "Skyworth's on-screen manual", true),
            // Changhong and CHiQ
            Bloat("com.homwee.store", "Toko aplikasi Changhong; Play Store tetap ada", "Changhong's app store; the Play Store stays", true),
            Bloat("com.homwee.help", "Buku panduan Changhong di TV", "Changhong's on-screen manual", true),
            // Hisense and Toshiba
            Bloat("com.hisense.service.ad", "Layanan iklan Hisense", "Hisense's ad service", true, true),
            Bloat("com.hisense.business.ad", "Iklan belanja Hisense", "Hisense's shopping ads", true, true),
            Bloat("com.hisense.hitv.das", "Pengirim data pemakaian Hisense", "Hisense usage reports", true, true),
            Bloat("com.hisense.platformreport", "Pelapor sistem Hisense", "Hisense system reports", true, true),
            Bloat("com.hisense.logupload", "Pengirim log Hisense", "Uploads Hisense logs", true, true),
            Bloat("com.hisense.service.message", "Notifikasi promosi Hisense", "Hisense's promo notifications", true, true),
            Bloat("com.hisense.demonstrate", "Video demo toko Hisense", "Hisense's shop demo videos", true, true),
            Bloat("com.hisense.storemode", "Mode demo toko Hisense", "Hisense's shop demo", true, true),
            Bloat("com.hisense.electronictutorial", "Buku panduan Hisense di TV", "Hisense's on-screen manual", true),
            // Sony
            Bloat("com.sonyericsson.idd.agent", "Pengirim data pemakaian Sony", "Sony usage reports", true, true),
            Bloat("com.sony.dtv.discovery", "Baris rekomendasi Sony", "Sony's recommendation bar", true, true),
            Bloat("com.sony.dtv.sonytab", "Halaman promosi Sony di Beranda bawaan", "Sony's promo page on the stock Home", true, true),
            Bloat("com.sony.dtv.multiscreendemo", "Demo toko Sony", "Sony's shop demo", true, true),
            Bloat("com.sony.dtv.demomode", "Mode demo toko Sony", "Sony's shop demo mode", true, true),
            Bloat("com.sony.dtv.demosupport", "Pendukung demo toko Sony", "Support for Sony's shop demo", true, true),
            Bloat("com.sony.dtv.demosystemsupport", "Pendukung sistem demo toko Sony", "System support for Sony's shop demo", true, true),
            Bloat("com.sony.dtv.sonyselect", "Toko aplikasi pilihan Sony", "Sony's app recommendations", true),
            Bloat("com.sony.dtv.imanual", "Buku panduan Sony di TV", "Sony's on-screen manual", true),
            // Philips
            Bloat("org.droidtv.candeebug", "Pengirim data tontonan Philips", "Uploads what you watch on a Philips TV", true, true),
            Bloat("org.droidtv.gel", "Pengumpul data pemakaian Philips", "Collects Philips usage data", true, true),
            Bloat("org.droidtv.nettvrecommender", "Rekomendasi Philips", "Philips recommendations", true, true),
            Bloat("org.droidtv.recommendation", "Baris rekomendasi Philips", "Philips recommendation rows", true, true),
        )

        /** Friendly names for the dock picker; anything else shows its last package segment. */
        val KNOWN = mapOf(
            "com.google.android.youtube.tv" to "YouTube", "com.netflix.ninja" to "Netflix",
            "com.spotify.tv.android" to "Spotify", "com.tiktok.tv" to "TikTok", "com.vidio.android.tv" to "Vidio",
            "com.live_streaming_tv.online_tv" to "BitTV", "com.amazon.amazonvideo.livingroom" to "Prime Video",
            "com.disney.disneyplus" to "Disney+", "com.android.vending" to "Play Store", "com.google.android.youtube.tvmusic" to "YouTube Music",
            "com.google.android.videos" to "Google TV", "com.mitv.dream" to "Mi Screensaver", "com.mitv.tvhome.atv" to "PatchWall",
            "nextapp.fx" to "FX File Explorer", "app.tvtoolbox" to "TV Toolbox", "com.nuvio.tv" to "Nuvio", "com.tailscale.ipn" to "Tailscale",
            "com.yablio.sendfilestotv" to "Send Files to TV", "com.google.android.apps.mediashell" to "Chromecast",
        )
    }
}
