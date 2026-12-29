package tech.kousozo.tahoetv.core

import dadb.AdbAuthException

import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket

/** The one way ONCE is put on a TV, shared by the phone and the computer: check room, switch off the chosen apps, send
 *  the APK, install, make it Home, make sure it really runs, then personalise. Every stage can be repeated safely, so a
 *  dropped Wi-Fi reconnects and carries on instead of failing. Blocking: run it off the main thread. */
class Installer(private var tv: TvAdb, private val reconnect: () -> TvAdb, private val events: Events,
                private val answers: (String) -> Boolean = { probe(it) == null }) {
    enum class Stage { Check, Clean, Send, Install, Home, Verify, Personal }
    enum class State { Waiting, Running, Done, Warn, Failed, Skipped }

    interface Events {
        /** [progress] is 0..1 while sending, null when a stage can't be measured. */
        fun stage(stage: Stage, state: State, progress: Float? = null)
        /** One technical line for the details list. */
        fun log(line: String)
    }

    class Plan(
        val apk: File,
        val disable: List<String> = emptyList(),
        val disableStock: Boolean = true,
        val config: Map<String, String> = emptyMap(),
        val pair: Boolean = false,
        val adguard: Boolean = false,
    )

    /** [off]: packages this install switched off (for Restore). [stockReturned]: ONCE did not run, the TV has its own Home back. */
    class Result(val off: Set<String>, val home: Boolean, val stockReturned: Boolean, val token: String?, val tv: TvAdb)

    private val off = linkedSetOf<String>()
    /** What this install has switched off so far: after a failure it still belongs to Restore. */
    val switchedOff: Set<String> get() = off

    fun run(plan: Plan): Result {
        if (tv.sdk < TvAdb.MIN_SDK) {
            // too old for the launcher: tidying up still helps
            Stage.entries.filter { it != Stage.Clean }.forEach { events.stage(it, State.Skipped) }
            stage(Stage.Clean) { clean(plan.disable) }
            dns(plan)
            return Result(off, home = false, stockReturned = false, token = null, tv = tv)
        }
        val sha = Checksum.sha256(plan.apk)
        val same = stage(Stage.Check) { retry { check(it, plan.apk, sha) } }
        if (plan.disable.isEmpty()) events.stage(Stage.Clean, State.Skipped) else stage(Stage.Clean) { clean(plan.disable) }
        if (same) {
            events.log("APK yang sama sudah terpasang, tidak dikirim lagi")
            events.stage(Stage.Send, State.Skipped); events.stage(Stage.Install, State.Skipped)
            retry { it.forgetSent(sha.take(TAG)) } // an earlier try may have lost the line before tidying up
        } else put(plan.apk, sha)
        val home = stage(Stage.Home, warn = { !it }) { retry { it.makeHome(events::log, plan.disableStock) { p -> off += p } == TvAdb.PKG } }
        var returned = false; var works = home
        if (home) stage(Stage.Verify, warn = { !it }) {
            retry { runs(it) }.also { ok -> works = ok; if (!ok) returned = retry { giveBackStock(it) } }
        } else events.stage(Stage.Verify, State.Skipped)
        retry { it.settled() }
        val token = stage(Stage.Personal) {
            val r = retry { it.configure(plan.config, plan.pair) }
            events.log("${r.optInt("updated")} setelan tersimpan")
            dns(plan)
            r.optString("token").takeIf { t -> t.isNotEmpty() }
        }
        if (!home) retry { it.sh("am start -n ${TvAdb.PKG}/${TvAdb.CLS}.Home") } // the TV keeps its own Home: ONCE offers there to answer the Home button instead, one OK
        return Result(off, works, returned, token, tv)
    }

    // ---------------------------------------------------------------- stages
    /** True when the TV already has exactly this APK. Throws [InstallProblem.NoSpace] before anything is changed. */
    private fun check(t: TvAdb, apk: File, sha: String): Boolean {
        t.sh("input keyevent KEYCODE_WAKEUP") // a TV in standby shows its screensaver, not Home
        if (t.installedSha() == sha) return true
        val need = apk.length() * 5 / 2 // the copy being sent, the installed one, and its compiled code
        if (t.freeBytes().let { it in 0 until need }) {
            events.log("Ruang kurang, membersihkan cache aplikasi…")
            t.sh("pm trim-caches ${need * 2}") // caches only, never app data
        }
        val free = t.freeBytes()
        if (free in 0 until need) throw InstallException(InstallProblem.NoSpace, "${free / MB} MB < ${need / MB} MB")
        return false
    }

    private fun clean(pkgs: List<String>) = pkgs.filterNot(TvAdb::protectedPkg).forEach { pkg ->
        val ok = retry { "disabled" in it.sh("pm disable-user --user 0 $pkg") }
        events.log((if (ok) "✓ dimatikan " else "! tidak bisa dimatikan ") + tv.label(pkg))
        if (ok) off += pkg
    }

    /** Send + install as one repeatable unit: after a dropped connection only what is missing is done again. */
    private fun put(apk: File, sha: String) {
        var sending = true
        var shown = -1 // percent; a repeated piece doesn't make it go back
        val tag = sha.take(TAG)
        try {
            // a reinstall starts with a working Home: an earlier install may have left the stock launcher off
            retry { t -> val o = t.disabled(); t.ownHomes().filter { it in o }.forEach { t.sh("pm enable $it") } }
            retry { t ->
                if (t.installedSha() == sha) { t.forgetSent(tag); return@retry } // the install finished just before the connection dropped
                sending = true
                events.stage(Stage.Send, State.Running)
                if (t.remoteSha(tag) != sha) {
                    streaming = true
                    t.send(apk, tag) { p -> heard = System.nanoTime(); (p * 100).toInt().let { if (it > shown) { shown = it; events.stage(Stage.Send, State.Running, p) } } }
                    streaming = false
                    val got = t.remoteSha(tag)
                    if (got != null && got != sha) { t.forgetSent(tag); shown = -1; throw IOException("checksum") } // damaged on the way: send it again
                }
                events.stage(Stage.Send, State.Done)
                sending = false
                events.stage(Stage.Install, State.Running)
                t.installSent(tag)
            }
            events.stage(Stage.Send, State.Done); events.stage(Stage.Install, State.Done)
            events.log("ONCE terpasang")
        } catch (e: Throwable) {
            events.stage(if (sending) Stage.Send else Stage.Install, State.Failed); throw e
        }
        retry { it.removeOld(events::log) }
    }

    /** ONCE is in front and still alive a little later. An unreadable foreground counts as fine if the process lives. */
    private fun runs(t: TvAdb): Boolean {
        fun alive() = t.sh("pidof ${TvAdb.PKG}").trim().isNotEmpty()
        fun front() = t.foregroundApp().let { it == null || it == TvAdb.PKG }
        repeat(5) {
            Thread.sleep(pause)
            if (alive() && front()) { Thread.sleep(pause * 5 / 3); return alive() && front() }
        }
        return false
    }

    private fun giveBackStock(t: TvAdb): Boolean {
        val have = t.packages(); val stock = t.ownHomes().filter { it in have }
        (stock + off).distinct().forEach { t.sh("pm enable $it") } // the tidied apps too: on some TVs one of them is part of Home
        val comp = stock.firstNotNullOfOrNull { t.homeActivity(it) } ?: return false.also { events.log("! launcher bawaan tidak ditemukan") }
        t.setHome(comp); t.sh("input keyevent KEYCODE_HOME")
        off.clear()
        events.log("! ONCE belum bisa tampil di TV ini, launcher bawaan dikembalikan")
        return true
    }

    private fun dns(plan: Plan) {
        if (!plan.adguard) return
        if (tv.sdk < 28) { events.log("! DNS AdGuard butuh Android 9 ke atas, dilewati"); return } // private DNS came with Android 9
        retry { it.sh("settings put global private_dns_specifier dns.adguard-dns.com"); it.sh("settings put global private_dns_mode hostname") }
        events.log("DNS AdGuard aktif")
    }

    // ---------------------------------------------------------------- plumbing
    private fun <T> stage(s: Stage, warn: (T) -> Boolean = { false }, block: () -> T): T {
        events.stage(s, State.Running)
        return try { block().also { events.stage(s, if (warn(it)) State.Warn else State.Done) } }
        catch (e: Throwable) { events.stage(s, State.Failed); throw e }
    }

    @Volatile private var heard = 0L
    @Volatile private var streaming = false // bytes should be moving
    @Volatile private var hungUp: TvAdb? = null // the line the guard closed: whatever the library throws on it means "lost"

    /** When the network vanishes, a waiting command hears nothing at all. So while the line is quiet, knock on the TV's
     *  door now and then; after three knocks without an answer, hang up, which lets [retry] reconnect. A TV that does
     *  answer but takes no more bytes for ten pauses (it restarted, the old line is dead) gets a new line too. */
    private fun <T> watched(t: TvAdb, block: () -> T): T {
        heard = System.nanoTime(); streaming = false
        val guard = kotlin.concurrent.thread(isDaemon = true, name = "tv-guard") {
            var missed = 0
            try {
                while (missed < 3) {
                    Thread.sleep(pause)
                    val quiet = (System.nanoTime() - heard) / 1_000_000
                    if (streaming && quiet > pause * 10) break
                    missed = if (quiet < pause || answers(t.host)) 0 else missed + 1
                }
                hungUp = t; t.close()
            } catch (_: InterruptedException) {}
        }
        try { return block() } finally { guard.interrupt() }
    }

    private fun <T> retry(block: (TvAdb) -> T): T {
        var tries = 0
        var broken = false
        while (true) try {
            if (broken) { tv.close(); tv = reconnect(); broken = false; events.log("Tersambung lagi") }
            return watched(tv) { block(tv) }
        } catch (e: Exception) {
            // only a lost connection is worth repeating; "no space" or "wrong signature" will not change. While Wi-Fi is
            // away the TV looks switched off, so "unreachable" on the way back is still a lost connection.
            val away = e is InstallException && broken && (e.problem == InstallProblem.Unreachable || e.problem == InstallProblem.DebugOff)
            if ((e !is IOException && hungUp !== tv) || (e is InstallException && !away) || e is AdbAuthException) throw e
            if (++tries > 5) throw InstallException(InstallProblem.Lost, e.message, e)
            events.log("Koneksi ke TV terputus, mencoba lagi ($tries)…")
            broken = true
            Thread.sleep(pause * tries)
        }
    }

    companion object {
        private const val MB = 1024 * 1024
        private const val TAG = 12 // of the checksum, names the file on the TV
        internal var pause = 3000L // tests shorten it

        /** Opens the TV, and turns every failure into a reason the user can act on. */
        fun connect(host: String, keyDir: File): TvAdb {
            probe(host)?.let { throw InstallException(it) }
            return try { TvAdb.connect(host, keyDir) } catch (e: Exception) {
                // the port answered but the session never opened: the "Allow USB debugging?" question is still unanswered
                throw if (e is IOException) InstallException(InstallProblem.NotAllowed, e.message, e) else e
            }
        }

        /** null = the debugging port answers. */
        fun probe(host: String, port: Int = 5555): InstallProblem? = try {
            Socket().use { it.connect(InetSocketAddress(host, port), 2500) }; null
        } catch (e: ConnectException) {
            if ("refused" in e.message.orEmpty().lowercase()) InstallProblem.DebugOff else InstallProblem.Unreachable
        } catch (e: IOException) { InstallProblem.Unreachable }

        /** Turns what was switched off back on, removes ONCE, and returns to the TV's own Home. */
        fun restore(t: TvAdb, off: Set<String>, log: (String) -> Unit) {
            val have = t.packages()
            (off + t.ownHomes()).filter { it in have }.forEach { t.sh("pm enable $it"); log("✓ dinyalakan ${t.label(it)}") }
            t.sh("settings put global private_dns_mode opportunistic")
            t.sh("settings delete secure screensaver_components")
            (listOf(TvAdb.PKG) + TvAdb.OLD_PKGS).filter { it in have }.forEach { log("${t.label(it)}: " + t.sh("pm uninstall $it").trim()) }
            t.sh("input keyevent KEYCODE_HOME")
        }
    }
}

/** Why an install stopped, in words that lead to the next step (I18n "fix.<key>" = what happened, "fix.<key>_do" = what to do). */
enum class InstallProblem(val key: String) {
    Unreachable("unreachable"), DebugOff("debug_off"), NotAllowed("not_allowed"), Lost("lost"), NoSpace("no_space"),
    OtherSignature("signature"), Newer("newer"), Blocked("blocked"), TooOld("too_old"), Broken("broken"), Unknown("unknown");

    fun title(lang: String) = I18n.get(lang, "fix.$key")
    fun todo(lang: String) = I18n.get(lang, "fix.${key}_do")

    companion object {
        /** From `pm install` output. */
        fun ofInstall(out: String): InstallProblem = when {
            "INSUFFICIENT_STORAGE" in out || "not enough space" in out.lowercase() -> NoSpace
            "UPDATE_INCOMPATIBLE" in out || "INCONSISTENT_CERTIFICATES" in out || "SHARED_USER_INCOMPATIBLE" in out -> OtherSignature
            "VERSION_DOWNGRADE" in out -> Newer
            "USER_RESTRICTED" in out || "VERIFICATION" in out || "ABORTED" in out -> Blocked
            "OLDER_SDK" in out || "NO_MATCHING_ABIS" in out -> TooOld
            "PARSE_FAILED" in out || "INVALID_APK" in out -> Broken
            else -> Unknown
        }

        fun of(e: Throwable): InstallProblem = when (e) {
            is InstallException -> e.problem
            is AdbAuthException -> NotAllowed
            is IOException -> Lost
            else -> Unknown
        }
    }
}

class InstallException(val problem: InstallProblem, detail: String? = null, cause: Throwable? = null) : IOException(detail ?: problem.name, cause)

internal object Checksum {
    fun sha256(f: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
