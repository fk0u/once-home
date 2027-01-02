package tech.kousozo.tahoetv.core

import dadb.AdbConnectionClosedException
import dadb.AdbShellResponse
import dadb.Dadb
import dadb.SyncResult
import java.io.File
import java.lang.reflect.Proxy
import kotlin.test.*
import tech.kousozo.tahoetv.core.Installer.Stage
import tech.kousozo.tahoetv.core.Installer.State

class InstallerTest {
    /** A pretend TV: enough of the shell to install on, and it can drop the connection or fail on request. */
    private class FakeTv(val apk: File) {
        var installed: String? = null
        var sent: okio.Buffer? = null
        private val parts = HashMap<String, okio.Buffer>()
        private val remote get() = sent?.let { it.clone().sha256().hex() }
        var home = "com.google.android.tvlauncher"
        val off = mutableSetOf<String>()
        var freeKb = 900_000L
        var installOut = "Success"
        var dropPushes = 0
        var dropAfterInstall = false
        var runs = true
        var pushes = 0
        var trimmed = false
        var okPushes = 0; var bytes = 0L; var sdk = "28"

        var opened = 0; var stock = true
        var boss = "" // a maker's own launcher that outranks every installed app, whatever was chosen
        val homes = mutableListOf<String>()
        var guarded = false; var dropAfterOff = false
        var have = listOf("com.google.android.tvlauncher", "com.miui.tv.analytics")
        var mem = ""; val secure = mutableMapOf<String, String>(); val locked = mutableSetOf<String>()
        fun open(): TvAdb {
            opened++; var closed = false // a lost line stays lost: only a new connection works
            val adb = Proxy.newProxyInstance(Dadb::class.java.classLoader, arrayOf(Dadb::class.java)) { _, m, a ->
                if (closed && m.name in listOf("open", "shell", "push")) throw IllegalStateException("closed")
                try { when (m.name) {
                    "supportsFeature" -> sdk.toInt() >= 24 // shell v2 came with Android 7
                    "open" -> object : dadb.AdbStream {
                        override val source = okio.Buffer().writeUtf8(shell((a!![0] as String).also { check(it.startsWith("exec:")) }.removePrefix("exec:")))
                        override val sink = okio.Buffer()
                        override fun close() {}
                    }
                    "shell" -> AdbShellResponse(check(sdk.toInt() >= 24) { "no shell v2 on Android 6" }.let { "" } + shell(a!![0] as String), "", 0)
                    "close" -> { closed = true; hungUp.countDown(); null }
                    "push" -> {
                        if (hang) { hang = false; check(hungUp.await(5, java.util.concurrent.TimeUnit.SECONDS)) { "nobody hung up" }; throw IllegalStateException("closed") } // what the library really throws then
                        pushes++
                        val b = okio.Buffer(); (a!![0] as okio.Source).let { s -> while (s.read(b, 4096) > 0) Unit }
                        val len = b.size
                        if (pushes > okPushes && dropPushes-- > 0) throw AdbConnectionClosedException("gone", null)
                        parts[a[1] as String] = b; bytes += len; SyncResult.Success
                    }
                    else -> null
                } } catch (e: AdbConnectionClosedException) { closed = true; throw e }
            } as Dadb
            return TvAdb("tv", adb).also { it.props["ro.build.version.sdk"] = sdk }
        }

        var hang = false; private val hungUp = java.util.concurrent.CountDownLatch(1)
        var tcl = false; var autoStart = "ignore"; var saved = false
        private fun shell(c: String): String = when {
            c == "appops write-settings" -> { saved = true; "" }
            "APP_AUTO_START" in c && !tcl -> "Error: Unknown operation string: APP_AUTO_START"
            c == "appops set ${TvAdb.PKG} APP_AUTO_START allow" -> { autoStart = "allow"; "" }
            c == "appops get ${TvAdb.PKG} APP_AUTO_START" -> "APP_AUTO_START: $autoStart"
            c.startsWith("pm path") -> if (installed != null) "package:/data/app/once/base.apk" else ""
            c.startsWith("sha256sum '/data/local/tmp") -> remote?.let { "$it  /x" }.orEmpty()
            c.startsWith("sha256sum") -> installed?.let { "$it  /x" }.orEmpty()
            c.startsWith("wc -c") -> sent?.size?.toString().orEmpty()
            c.startsWith("cat /proc/meminfo") -> mem
            c.startsWith("cat /data/local/tmp/once-homes.txt") -> homes.joinToString("\n")
            c.startsWith("echo ") && "nohup" in c -> { guarded = true; "" }
            c == "rm -f /data/local/tmp/once-guard" -> { guarded = false; "" }
            c.startsWith("echo ") && c.endsWith(" >> /data/local/tmp/once-homes.txt") -> { homes += c.removePrefix("echo ").substringBefore(' '); "" }
            c.startsWith("cat ") -> { sent = (sent ?: okio.Buffer()).apply { c.removePrefix("cat ").substringBefore(" >>").split(" ").forEach { writeAll(parts.remove(it)!!) } }; "" }
            c.startsWith("rm -f") -> { sent = null; "" }
            c.startsWith("cmd ") && sdk == "23" -> "/system/bin/sh: cmd: not found"
            c.startsWith("pm set-home-activity") -> { if (sdk != "23") error("cmd exists"); home = "android"; "" }
            c == "input keyevent KEYCODE_HOME" -> { if (home == "android" && "com.google.android.tvlauncher" in off) home = TvAdb.PKG; "" }
            c.startsWith("df") -> "Filesystem 1K-blocks Used Available Use% Mounted on\n/dev/block/dm-0 5000000 100 $freeKb 98% /data"
            c.startsWith("pm trim-caches") -> { trimmed = true; "" }
            c.startsWith("pm install") -> {
                if (installOut == "Success") installed = remote
                if (dropAfterInstall) { dropAfterInstall = false; throw AdbConnectionClosedException("gone", null) }
                installOut
            }
            c.startsWith("pm disable-user") && c.substringAfterLast(' ') in locked -> "SecurityException: Cannot disable a protected package"
            c.startsWith("pm disable-user") -> { val p = c.substringAfterLast(' '); off += p; if (dropAfterOff && p in TvAdb.STOCK_LAUNCHERS) throw AdbConnectionClosedException("gone", null); "Package $p new state: disabled-user" }
            c.startsWith("pm enable") -> { off -= c.substringAfterLast(' '); "" }
            c.startsWith("settings get secure") -> secure[c.substringAfterLast(' ')] ?: "null"
            c == "pm list packages -d" -> off.joinToString("\n") { "package:$it" }
            c.startsWith("pm list packages") -> have.joinToString("\n") { "package:$it" }
            c.startsWith("cmd package set-home-activity") -> { home = c.substringAfterLast(' ').substringBefore('/'); "" }
            c.startsWith("cmd package resolve-activity --brief") -> if (stock) "com.google.android.tvlauncher/.MainActivity" else "No activity found"
            c.startsWith("cmd package resolve-activity") -> "packageName=" + if (boss.isNotEmpty() && boss !in off) boss else home
            c.startsWith("pidof") -> if (runs) "123" else ""
            c.startsWith("dumpsys activity") -> "topResumedActivity=ActivityRecord{1 u0 $home/.Home t1}"
            c.startsWith("am broadcast") -> "Broadcast completed: result=0, data=\"{\"updated\":2,\"token\":\"abc\"}\""
            else -> ""
        }
    }

    private class Seen : Installer.Events {
        val last = linkedMapOf<Stage, State>(); val sent = mutableListOf<Float>()
        override fun stage(stage: Stage, state: State, progress: Float?) { last[stage] = state; if (stage == Stage.Send) progress?.let { sent += it } }
        override fun log(line: String) {}
    }

    private val apk = File.createTempFile("once", ".apk").apply { writeBytes(ByteArray(300_000) { it.toByte() }); deleteOnExit() }
    private val seen = Seen()
    private fun install(tv: FakeTv, disable: List<String> = listOf("com.miui.tv.analytics")) =
        Installer(tv.open(), { tv.open() }, seen) { true }.run(Installer.Plan(apk, disable, config = mapOf("user_name" to "A"), pair = true))

    private val normalPause = Installer.pause
    @BeforeTest fun quick() { Installer.pause = 20 } // ten of these without news = a dead line, so not shorter than handling one piece takes
    @AfterTest fun normal() { Installer.pause = normalPause }

    @Test fun cleanInstallRunsEveryStage() {
        val tv = FakeTv(apk); val r = install(tv)
        assertTrue(r.home); assertEquals("abc", r.token)
        assertTrue("com.miui.tv.analytics" in r.off)
        assertEquals(Stage.entries.toSet(), seen.last.keys)
        assertTrue(seen.last.values.all { it == State.Done }, "${seen.last}")
        assertEquals(1f, seen.sent.last())
    }

    @Test fun tclsGuardIsToldToSpareOnce() {
        val tcl = FakeTv(apk).apply { tcl = true }; assertTrue(install(tcl).home)
        assertEquals("allow", tcl.autoStart); assertTrue(tcl.saved)
        assertTrue(Tidy(FakeTv(apk).apply { this.tcl = true }.open()).keepOnce()) // a TV set up before
        assertFalse(Tidy(FakeTv(apk).open()).keepOnce())                         // another maker's: no such permission, no harm
    }

    @Test fun droppedWifiReconnectsAndFinishes() {
        val tv = FakeTv(apk).apply { dropPushes = 2 }
        assertTrue(install(tv).home); assertEquals(3, tv.pushes); assertEquals(3, tv.opened)
    }

    @Test fun wifiAwayForAWhileIsWaitedOut() {
        val tv = FakeTv(apk).apply { dropPushes = 1 }; var away = 3
        val r = Installer(tv.open(), { if (away-- > 0) throw InstallException(InstallProblem.Unreachable) else tv.open() }, seen) { true }.run(Installer.Plan(apk))
        assertTrue(r.home)
    }

    @Test fun wifiGoneForGoodSaysTheConnectionDropped() {
        val tv = FakeTv(apk).apply { dropPushes = 1 }
        val e = assertFailsWith<InstallException> { Installer(tv.open(), { throw InstallException(InstallProblem.Unreachable) }, seen) { true }.run(Installer.Plan(apk)) }
        assertEquals(InstallProblem.Lost, e.problem); assertEquals(State.Failed, seen.last[Stage.Send])
    }

    @Test fun dropRightAfterInstallIsNotSentAgain() {
        val tv = FakeTv(apk).apply { dropAfterInstall = true }
        assertTrue(install(tv).home); assertEquals(1, tv.pushes)
    }

    @Test fun sameApkIsNotSentAgain() {
        val tv = FakeTv(apk).apply { installed = Checksum.sha256(apk) }
        install(tv)
        assertEquals(0, tv.pushes); assertEquals(State.Skipped, seen.last[Stage.Send])
    }

    @Test fun fullTvStopsBeforeAnythingChanges() {
        val tv = FakeTv(apk).apply { freeKb = 10 }
        assertEquals(InstallProblem.NoSpace, assertFailsWith<InstallException> { install(tv) }.problem)
        assertTrue(tv.trimmed); assertTrue(tv.off.isEmpty()); assertEquals(0, tv.pushes)
    }

    @Test fun refusedInstallNamesTheReasonAndIsNotRepeated() {
        val tv = FakeTv(apk).apply { installOut = "Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match]" }
        assertEquals(InstallProblem.OtherSignature, assertFailsWith<InstallException> { install(tv) }.problem)
        assertEquals(1, tv.pushes); assertEquals(State.Failed, seen.last[Stage.Install])
    }

    @Test fun blackScreenGivesTheTvItsHomeBack() {
        val tv = FakeTv(apk).apply { runs = false }
        val r = install(tv)
        assertFalse(r.home); assertTrue(r.stockReturned)
        assertEquals("com.google.android.tvlauncher", tv.home)
        assertTrue(TvAdb.STOCK_LAUNCHERS.none { it in r.off })
    }

    @Test fun thePhoneGoneHalfwayLeavesTheTvAGuard() {
        val own = "com.maker.launcher"
        val tv = FakeTv(apk).apply { boss = own; have = have + own; dropAfterOff = true }
        assertFailsWith<InstallException> { Installer(tv.open(), { throw InstallException(InstallProblem.Unreachable) }, seen) { true }.run(Installer.Plan(apk)) }
        assertTrue(tv.guarded, "a launcher is off and nobody is left to switch it on")
        val fine = FakeTv(apk).apply { boss = own; have = have + own }
        assertTrue(install(fine).home); assertFalse(fine.guarded)
    }

    /** The guard's own words, run by a real shell with a pretend `pm`. */
    @Test fun theGuardSwitchesTheLaunchersBackOnUnlessTheInstallSettled() {
        val sh = listOf("/bin/sh", "/system/bin/sh").firstOrNull { File(it).canExecute() } ?: return // Windows
        fun play(after: (File) -> Unit): String {
            val dir = java.nio.file.Files.createTempDirectory("guard").toFile()
            listOf("pm", "input").forEach { n -> File(dir, n).apply { writeText("#!/bin/sh\necho $n \$* >> $dir/said\n"); setExecutable(true) } }
            File(dir, "once-homes.txt").writeText("com.maker.launcher\n")
            ProcessBuilder(sh, "-c", TvAdb.guardScript("abc", 1, dir.path)).apply { environment()["PATH"] = "$dir:" + System.getenv("PATH") }.start().waitFor()
            after(dir); Thread.sleep(2500)
            return File(dir, "said").takeIf { it.exists() }?.readText().orEmpty().also { dir.deleteRecursively() }
        }
        val said = play {}
        (TvAdb.STOCK_LAUNCHERS + "com.maker.launcher").forEach { assertTrue("pm enable $it\n" in said, said) }
        assertTrue("input keyevent KEYCODE_HOME" in said)
        assertEquals("", play { File(it, "once-guard").delete() }) // settled
        assertEquals("", play { File(it, "once-guard").writeText("newer") }) // another install took over
    }

    @Test fun aMakersOwnLauncherIsSwitchedOffToo() {
        val own = "com.polytron.mola.launcher"
        val tv = FakeTv(apk).apply { boss = own; have = have + own }
        val r = install(tv)
        assertTrue(r.home); assertTrue(own in r.off); assertTrue(own in tv.off)
        Installer.restore(tv.open(), emptySet()) {} // another phone, that knows nothing of this install
        assertEquals(emptySet(), tv.off - "com.miui.tv.analytics")
    }

    @Test fun aLauncherThatCannotBeSwitchedOffLeavesTheTvAsItWas() {
        val own = "com.maker.launcher"
        val tv = FakeTv(apk).apply { boss = own; have = have + own; locked += own }
        val r = install(tv)
        assertFalse(r.home); assertEquals(State.Warn, seen.last[Stage.Home])
        assertEquals(setOf("com.miui.tv.analytics"), r.off); assertEquals(setOf("com.miui.tv.analytics"), tv.off.toSet())
    }

    @Test fun partsTheTvNeedsAreNeverTakenForALauncher() {
        val own = "com.google.android.tungsten.setupwraith" // Google TV's setup answers Home until it is finished
        val tv = FakeTv(apk).apply { boss = own; have = have + own }
        assertFalse(install(tv).home); assertFalse(own in tv.off)
    }

    @Test fun noHomeAtAllIsNotCalledASuccess() {
        val r = install(FakeTv(apk).apply { runs = false; stock = false })
        assertFalse(r.home); assertFalse(r.stockReturned); assertEquals(State.Warn, seen.last[Stage.Verify])
    }

    @Test fun whatWasSwitchedOffIsKnownAfterAFailure() {
        val tv = FakeTv(apk).apply { dropPushes = 1 }
        val i = Installer(tv.open(), { throw InstallException(InstallProblem.Unreachable) }, seen) { true }
        assertFailsWith<InstallException> { i.run(Installer.Plan(apk, listOf("com.miui.tv.analytics"))) }
        assertEquals(setOf("com.miui.tv.analytics"), i.switchedOff)
    }

    @Test fun onlyRealAddressesCountAsOne() {
        assertTrue(Scan.isIp(" 192.168.1.20 ")); assertFalse(Scan.isIp("999.999.999.999")); assertFalse(Scan.isIp("192.168.1")); assertFalse(Scan.isIp("1.2.3.x"))
    }

    @Test fun aDropCarriesOnInsteadOfStartingOver() {
        val big = File.createTempFile("once", ".apk").apply { writeBytes(ByteArray(10_000_000) { (it * 31).toByte() }); deleteOnExit() }
        val tv = FakeTv(big).apply { okPushes = 10; dropPushes = 3 } // 512 KB each, joined on the TV every 8
        assertTrue(Installer(tv.open(), { tv.open() }, seen) { true }.run(Installer.Plan(big)).home)
        assertEquals(big.length() + 2 * 512 * 1024, tv.bytes) // only the unfinished 4 MB goes again
        assertEquals(Checksum.sha256(big), tv.installed)
        assertEquals(seen.sent.sorted(), seen.sent)
    }

    /** The phone's network is gone: the command never returns by itself. */
    @Test fun silentLineIsHungUpAndReconnected() {
        var alive = false; val tv = FakeTv(apk).apply { hang = true }
        val r = Installer(tv.open(), { alive = true; tv.open() }, seen) { alive }.run(Installer.Plan(apk))
        assertTrue(r.home); assertTrue(alive)
    }

    @Test fun deadLineToAnAnsweringTvIsReplaced() {
        val tv = FakeTv(apk).apply { hang = true } // the TV answers the door, but the old line takes no more bytes
        assertTrue(Installer(tv.open(), { tv.open() }, seen) { true }.run(Installer.Plan(apk)).home)
    }

    @Test fun damagedLeftoversAreThrownAway() {
        val tv = FakeTv(apk).apply { sent = okio.Buffer().write(ByteArray(1000)) } // right name, wrong bytes
        install(tv); assertEquals(Checksum.sha256(apk), tv.installed)
    }

    @Test fun androidSixGetsHomeWithoutCmd() {
        val tv = FakeTv(apk).apply { sdk = "23" }
        assertTrue(install(tv).home); assertEquals(TvAdb.PKG, tv.home)
    }

    @Test fun oldTvIsOnlyTidied() {
        val tv = FakeTv(apk).apply { sdk = "22" }; val adb = tv.open()
        val r = Installer(adb, { adb }, seen) { true }.run(Installer.Plan(apk, listOf("com.miui.tv.analytics")))
        assertFalse(r.home); assertEquals(0, tv.pushes); assertEquals(setOf("com.miui.tv.analytics"), r.off)
    }

    @Test fun readsForegroundOnOldAndNewAndroid() {
        assertEquals("tech.kousozo.once.home", TvAdb.frontOf("  mResumedActivity: ActivityRecord{3f u0 tech.kousozo.once.home/tv.clean.home.Home t5}"))
        assertEquals("com.x", TvAdb.frontOf("    topResumedActivity=ActivityRecord{3f u10 com.x/.Main t5}\n  ResumedActivity: ActivityRecord{1 u0 com.y/.M t5}"))
        assertNull(TvAdb.frontOf("mResumedActivity: null"))
    }

    @Test fun readsFreeSpace() {
        assertEquals(1024L * 2048, TvAdb.freeOf("Filesystem 1K-blocks Used Available Use% Mounted on\n/dev/block/platform/very/long\n 5000 2952 2048 60% /data"))
        assertEquals(-1L, TvAdb.freeOf("df: not found"))
    }

    @Test fun everyProblemHasWords() = Region.LANGUAGES.forEach { l -> InstallProblem.entries.forEach { p ->
        assertNotEquals("fix.${p.key}", p.title(l)); assertNotEquals("fix.${p.key}_do", p.todo(l))
    } }

    @Test fun closedPortMeansDebuggingIsOff() {
        assertEquals(InstallProblem.DebugOff, Installer.probe("127.0.0.1", 1)) // a reserved port nothing listens on, unlike a just-freed one
    }

    // ---------------------------------------------------------------- make room on a TV that is already set up
    private val feedback = "com.google.android.feedback"; private val katniss = "com.google.android.katniss"

    @Test fun tidySwitchesOffAndOnAgain() {
        val tv = FakeTv(apk).apply { have = have + listOf(feedback, katniss, "com.netflix.ninja") }
        val d = Tidy(tv.open())
        assertEquals(listOf("com.miui.tv.analytics", feedback, katniss), d.apps().map { it.bloat.pkg }) // only what the list names
        assertEquals(Tidy.Off.Done, d.off(feedback)); assertEquals(setOf(feedback), tv.off.toSet())
        assertFalse(d.apps().first { it.bloat.pkg == feedback }.on)
        assertTrue(d.on(feedback)); assertTrue(tv.off.isEmpty())
        d.trim(); assertTrue(tv.trimmed)
    }

    @Test fun tidyLeavesAloneWhatTheTvUses() {
        val tv = FakeTv(apk).apply { have = have + listOf(feedback, katniss) }
        val d = Tidy(tv.open())
        tv.secure["enabled_accessibility_services"] = "a.b/.C:$katniss/.Reader"
        assertEquals(Tidy.Off.Needed, d.off(katniss))
        assertEquals(Tidy.Off.Needed, d.off("com.netflix.ninja")) // someone's own app: never on the list
        assertEquals(Tidy.Off.Needed, d.off("com.google.android.gms"))
        tv.locked += feedback
        assertEquals(Tidy.Off.Refused, d.off(feedback)) // the TV said no: not reported as done
        assertTrue(tv.off.isEmpty())
    }

    @Test fun tidyReadsTheRoomLeft() {
        val tv = FakeTv(apk).apply { mem = "MemTotal:        1000000 kB\nMemFree:           50000 kB\nMemAvailable:     300000 kB\nCached:           200000 kB" }
        val d = Tidy(tv.open())
        assertEquals(300_000L * 1024, d.room().ram); assertEquals(1_000_000L * 1024, d.room().ramOf); assertEquals(900_000L * 1024, d.room().disk)
        tv.mem = tv.mem.replace("MemAvailable:     300000 kB\n", "") // old kernels
        assertEquals(250_000L * 1024, d.room().ram)
        tv.mem = ""; assertEquals(-1L, d.room().ram)
    }

    /** Per brand: what goes at a first install, and what must stay although its name sounds harmless. Names as found on real TVs. */
    @Test fun everyBrandKeepsItsInputsRemoteAndUpdates() {
        val brands = mapOf(
            "TCL" to (listOf("com.tcl.bi", "com.tcl.esticker", "com.tcl.tvweishi", "tv.samba.ssm") to
                listOf("com.tcl.tv", "com.tcl.tvinput", "com.tcl.suspension", "com.tcl.keyhelp", "com.tcl.system.server", "com.tcl.autopair", "com.tcl.tcl_bt_rcu_service",
                    "com.tcl.ttvs", "com.tcl.initsetup", "com.tcl.settings", "com.tcl.factory.view", "com.tcl.inputmethod.international")),
            "Xiaomi" to (listOf("com.xiaomi.statistic", "com.mitv.cloudcontrol") to listOf("com.xiaomi.android.tvsetup.partnercustomizer")),
            "Skyworth and Coocaa" to (listOf("com.smartdevice.recordactivation", "com.tianci.ad", "com.coocaa.messageprovider") to
                listOf("com.mediatek.wwtv.tvcenter", "com.mediatek.tvinput", "com.mediatek.tv.service", "com.mediatek.autopair", "com.smartdevice.factory")),
            "Changhong" to (listOf("com.homwee.store", "tv.anoki.acr.controller") to listOf("com.mediatek.tis", "com.cltv.mal")),
            "Hisense and Toshiba" to (listOf("com.hisense.service.ad", "com.hisense.hitv.das", "com.hisense.storemode") to listOf("com.mediatek.tv.agent")),
            "Sony" to (listOf("com.sonyericsson.idd.agent", "com.sony.dtv.demomode") to listOf("com.sony.dtv.tvinput.external", "com.mediatek.tvinput")),
            "Philips" to (listOf("org.droidtv.candeebug", "org.droidtv.gel") to listOf("org.droidtv.tvinput", "com.mediatek.tvinput")),
        )
        brands.forEach { (brand, p) ->
            val (go, stay) = p
            val tv = FakeTv(apk).apply { have = go + stay + listOf("com.google.android.tvlauncher", "com.netflix.ninja") }; val d = Tidy(tv.open())
            assertEquals(go.toSet(), d.apps().filter { it.bloat.default }.map { it.bloat.pkg }.toSet(), brand)
            stay.forEach { assertTrue(TvAdb.protectedPkg(it), "$brand: $it"); assertEquals(Tidy.Off.Needed, d.off(it), "$brand: $it") }
            go.forEach { assertEquals(Tidy.Off.Done, d.off(it), "$brand: $it") }
            assertEquals(go.toSet(), tv.off.toSet(), brand)
            go.forEach { assertTrue(d.on(it)) }; assertTrue(tv.off.isEmpty(), brand)
        }
    }

    /** The apps' list and tools/debloat.sh's are two files. "Safe" must mean the same in both; the script may know less. */
    @Test fun listAgreesWithTheScript() {
        val f = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "debloat-list.txt") }.first { it.exists() }
        val script = f.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { l -> l.split('|').map { it.trim() } }.filter { it[1] != "home" }.associate { it[0] to it[1] }
        val app = TvAdb.CATALOG.associateBy { it.pkg }
        assertEquals(script.filterValues { it == "safe" }.keys, app.filterValues { it.safe }.keys)
        assertEquals(emptySet(), script.keys - app.keys)
        assertEquals(TvAdb.CATALOG.size, app.size) // no package twice
        // what only the apps offer: the phone shows each one with what you lose, the script is often run without reading
        assertEquals(setOf("com.google.android.katniss", "com.google.android.apps.mediashell", "com.mitv.milinkservice"), app.keys - script.keys)
        TvAdb.CATALOG.forEach { if (it.safe) assertTrue(it.default, it.pkg); assertFalse(TvAdb.protectedPkg(it.pkg), it.pkg) }
    }
}
