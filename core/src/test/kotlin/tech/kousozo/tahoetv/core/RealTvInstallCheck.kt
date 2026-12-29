package tech.kousozo.tahoetv.core

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Installs on a real TV or emulator. Runs only when asked, for a TV you are allowed to change:
 *  ONCE_TV=127.0.0.1:5600 ONCE_APK=/path/launcher.apk ./gradlew :core:test --tests '*RealTvInstallCheck*' */
class RealTvInstallCheck {
    @Test
    fun installsOnTheGivenTv() {
        val at = System.getenv("ONCE_TV").orEmpty(); assumeTrue(at.isNotEmpty())
        val (host, port) = at.substringBefore(':') to at.substringAfter(':', "5555").toInt()
        val keys = File(System.getProperty("java.io.tmpdir"), "once-install-check")
        val t0 = System.currentTimeMillis(); var last = -1
        val out = File(System.getenv("ONCE_OUT") ?: File(keys, "log.txt").path).apply { absoluteFile.parentFile.mkdirs(); writeText("") }
        fun say(s: String) = out.appendText("%5.1fs %s\n".format((System.currentTimeMillis() - t0) / 1000.0, s))
        val serial = System.getenv("ONCE_SERIAL") // set: go through a computer's adb server at ONCE_TV to that device
        val connect = {
            if (serial == null) TvAdb.connect(host, keys, port)
            else TvAdb.open(serial, dadb.adbserver.AdbServer.createDadb(host, port, "host:transport:$serial", 8000, 300_000))
        }
        val answers = { _: String -> runCatching { java.net.Socket().use { s -> s.connect(java.net.InetSocketAddress(host, port), 1500); s.soTimeout = 1500 } }.isSuccess }
        val installer = Installer(connect(), connect, object : Installer.Events {
            override fun stage(stage: Installer.Stage, state: Installer.State, progress: Float?) {
                val p = ((progress ?: -1f) * 10).toInt()
                if (progress == null || p != last) { last = p; say("$stage $state ${progress?.let { "%.0f%%".format(it * 100) } ?: ""}") }
            }
            override fun log(line: String) = say("  $line")
        }, answers)
        try {
            val r = installer.run(Installer.Plan(File(System.getenv("ONCE_APK"))))
            say("home=${r.home} returned=${r.stockReturned} front=${r.tv.foregroundApp()}")
            assertTrue(r.home)
        } finally {
            if (System.getenv("ONCE_RESTORE") != null) connect().use { tv -> // also after a failure: the TV gets its own Home back
                Installer.restore(tv, installer.switchedOff, ::say)
                Thread.sleep(4000); say("after restore: front=${tv.foregroundApp()}")
                assertTrue(TvAdb.PKG !in tv.packages() && tv.foregroundApp() in TvAdb.STOCK_LAUNCHERS)
            }
        }
    }
}
