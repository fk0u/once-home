package tech.kousozo.tahoetv

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import tech.kousozo.tahoetv.core.Scan
import tech.kousozo.tahoetv.core.TvAdb
import tech.kousozo.tahoetv.core.Web

/** Phone-only setup: find the TV on Wi-Fi → connect over network ADB → debloat → personalise → install the bundled
 *  launcher, make it Home, pair this phone → optionally switch debugging off. Also "restore" for a TV running Tahoe.
 *  Lives in a ViewModel so rotating the phone mid-install doesn't lose anything. */
class SetupModel(app: Application) : AndroidViewModel(app) {
    enum class Step { Scan, Connect, Info, Personal, Apply, Done, Restore }

    private val ctx get() = getApplication<Application>()
    private val prefs = app.getSharedPreferences("setup", 0)

    var step by mutableStateOf(Step.Scan); private set
    var host by mutableStateOf(prefs.getString("last_host", "").orEmpty())
    var scanning by mutableStateOf(false); private set
    var noWifi by mutableStateOf(false); private set
    val found = mutableStateListOf<Scan.Found>()
    var error by mutableStateOf<String?>(null); private set

    var tv: TvAdb? = null; private set
    var version by mutableStateOf<String?>(null); private set
    var installed = emptySet<String>(); private set
    var alreadyOff = emptySet<String>(); private set
    var apps = emptyList<String>(); private set
    val debloat = mutableStateMapOf<String, Boolean>()

    var name by mutableStateOf(prefs.getString("name", "").orEmpty())
    var city by mutableStateOf(prefs.getString("city", "").orEmpty())
    var place by mutableStateOf(prefs.getString("place", "").orEmpty()); private set
    private var lat = prefs.getString("lat", null)?.toDoubleOrNull()
    private var lon = prefs.getString("lon", null)?.toDoubleOrNull()
    private var region = prefs.getString("region", "").orEmpty()
    var avatar by mutableStateOf(prefs.getString("avatar", "").orEmpty())
    val dock = mutableStateListOf<String>()
    var gemini by mutableStateOf(prefs.getString("gemini", "").orEmpty())
    var youtube by mutableStateOf(prefs.getString("youtube", "").orEmpty())
    var tmdb by mutableStateOf(prefs.getString("tmdb", "").orEmpty())
    var adguard by mutableStateOf(prefs.getBoolean("adguard", false))
    var disableStock by mutableStateOf(true)

    val log = mutableStateListOf<String>()
    var tvLogSending by mutableStateOf(false); private set
    var tvLogResult by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set

    init { scan() }

    // ---------------------------------------------------------------- 1. find the TV
    fun scan() {
        if (scanning) return
        step = Step.Scan; found.clear(); noWifi = wifiAddress(ctx) == null
        if (noWifi) return
        scanning = true
        viewModelScope.launch {
            Scan.run(wifiAddress(ctx)) { f -> viewModelScope.launch { found.add(f); found.sortBy { !it.tahoe } } }
            scanning = false
        }
    }

    // ---------------------------------------------------------------- 2. connect (TV shows "Allow USB debugging?")
    fun connect(h: String = host) {
        if (h.isBlank()) return
        host = h.trim(); prefs.edit().putString("last_host", host).apply()
        step = Step.Connect; error = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                tv?.close()
                val t = TvAdb.connect(host, java.io.File(ctx.filesDir, "adb"))
                installed = t.packages(); alreadyOff = t.disabled(); apps = t.tvApps()
                val v = t.installedVersion()
                withContext(Dispatchers.Main) {
                    tv = t; version = v
                    debloat.clear()
                    TvAdb.CATALOG.filter { it.pkg in installed && !TvAdb.protectedPkg(it.pkg) && it.pkg !in alreadyOff }
                        .forEach { debloat[it.pkg] = it.default }
                    dock.clear()
                    dock.addAll(prefs.getString("dock", "com.google.android.youtube.tv,com.netflix.ninja,com.spotify.tv.android")!!
                        .split(',').filter { it in apps })
                    step = Step.Info
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { error = e.message ?: e.toString() }
            }
        }
    }

    fun back() { step = when (step) { Step.Personal -> Step.Info; Step.Info, Step.Connect -> Step.Scan; else -> step } }
    fun next() { step = Step.Personal }

    /** Dock choices: apps still enabled after debloat (no point docking PatchWall we're about to switch off). */
    val dockChoices get() = apps.filter { debloat[it] != true && it !in alreadyOff }

    fun toggleDock(pkg: String): Boolean {
        if (pkg in dock) { dock.remove(pkg); return true }
        if (dock.size >= 7) return false
        dock.add(pkg); return true
    }

    fun geocode() {
        val q = city.trim().ifEmpty { return }
        place = "Mencari…"
        viewModelScope.launch(Dispatchers.IO) {
            val r = Web.geocode(q)
            withContext(Dispatchers.Main) {
                if (r == null) { place = "Kota tidak ditemukan"; return@withContext }
                lat = r.lat; lon = r.lon; city = r.name; place = r.label; region = r.region
                prefs.edit().putString("lat", "$lat").putString("lon", "$lon").putString("place", place).putString("region", region).apply()
            }
        }
    }

    // ---------------------------------------------------------------- 5. apply
    fun apply() {
        val t = tv ?: return
        prefs.edit().putString("name", name.trim()).putString("city", city.trim()).putString("avatar", avatar.trim())
            .putString("dock", dock.joinToString(",")).putString("gemini", gemini.trim()).putString("youtube", youtube.trim())
            .putString("tmdb", tmdb.trim()).putBoolean("adguard", adguard).apply()
        val disable = debloat.filterValues { it }.keys.toList()
        step = Step.Apply; log.clear(); busy = true; error = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val key = "disabled_" + t.serial
                val record = prefs.getStringSet(key, emptySet())!!.toMutableSet()
                for (pkg in disable) {
                    if (TvAdb.protectedPkg(pkg)) continue
                    val ok = "disabled" in t.sh("pm disable-user --user 0 $pkg")
                    say((if (ok) "✓ dimatikan " else "✗ ") + t.label(pkg))
                    if (ok) record += pkg
                }
                prefs.edit().putStringSet(key, record).apply()

                if (t.sdk >= 26) {
                    // A reinstall starts clean: the stock launcher back on first (an earlier install, or a removed ONCE,
                    // may have left it disabled), so the TV always has a working Home while ONCE installs.
                    TvAdb.STOCK_LAUNCHERS.filter { it in t.disabled() }.forEach { t.sh("pm enable $it"); say("✓ Launcher bawaan dinyalakan lagi: ${t.label(it)}") }
                    t.installLauncher(bundledLauncher(ctx), ::say)
                    say("✓ ONCE terpasang")
                    val home = t.makeHome(::say, disableStock)
                    if (disableStock && home == TvAdb.PKG) record += TvAdb.STOCK_LAUNCHERS
                    prefs.edit().putStringSet(key, record).apply()
                    say(if (home == TvAdb.PKG) "✓ ONCE jadi Home" else "! Home masih $home (cek manual)")

                    val cfg = buildMap {
                        name.trim().takeIf { it.isNotEmpty() }?.let { put("user_name", it) }
                        city.trim().takeIf { it.isNotEmpty() }?.let { put("city", it) }
                        region.takeIf { it.isNotEmpty() }?.let { put("province", it) }
                        if (lat != null && lon != null) { put("latitude", "$lat"); put("longitude", "$lon") }
                        avatar.trim().takeIf { it.isNotEmpty() }?.let { put("avatar_url", it) }
                        if (dock.isNotEmpty()) put("dock", dock.joinToString(","))
                        gemini.trim().takeIf { it.isNotEmpty() }?.let { put("gemini_key", it) }
                        youtube.trim().takeIf { it.isNotEmpty() }?.let { put("youtube_key", it) }
                        tmdb.trim().takeIf { it.isNotEmpty() }?.let { put("tmdb_key", it) }
                    }
                    if (home == TvAdb.PKG && !healthy(t)) {
                        // ONCE is Home but isn't running in front (black screen, crash or freeze on this TV): give the
                        // TV its own launcher back at once. The TV log is sent only if the user taps "Send TV log".
                        val stock = TvAdb.STOCK_LAUNCHERS.filter { it in t.packages() }
                        stock.forEach { t.sh("pm enable $it") }
                        val comp = stock.firstNotNullOfOrNull { pkg ->
                            t.sh("cmd package resolve-activity --brief --components -a android.intent.action.MAIN -c android.intent.category.HOME $pkg")
                                .lines().map { it.trim() }.lastOrNull { it.startsWith("$pkg/") }
                        }
                        if (comp != null) {
                            t.sh("cmd package set-home-activity $comp")
                            t.sh("input keyevent KEYCODE_HOME")
                            record -= TvAdb.STOCK_LAUNCHERS.toSet(); prefs.edit().putStringSet(key, record).apply()
                            say("! ONCE belum bisa jalan normal di TV ini. Launcher bawaan dikembalikan; ONCE tetap ada di daftar aplikasi. Tekan \"Kirim log TV\" agar kami bisa memperbaikinya.")
                        } else {
                            say("! ONCE belum bisa jalan normal di TV ini, dan launcher bawaan tidak ditemukan. Tekan \"Pulihkan TV ke bawaan\" atau \"Kirim log TV\".")
                        }
                    }
                    val res = t.configure(cfg, pair = true)
                    say("✓ Personalisasi tersimpan (${res.optInt("updated")} setelan)")
                    res.optString("token").takeIf { it.isNotEmpty() }?.let { token ->
                        Sync.prefs(ctx).edit().putString("host", host).putString("token", token).apply()
                        Sync.inst?.connect()
                        say("✓ HP ini tersambung ke TV (notifikasi & musik)")
                    }
                } else say("! Android TV ini terlalu lama untuk launcher ONCE (butuh 8.0+). Hanya debloat.")
                if (adguard) {
                    t.sh("settings put global private_dns_specifier dns.adguard-dns.com")
                    t.sh("settings put global private_dns_mode hostname")
                    say("✓ DNS AdGuard aktif")
                }
                withContext(Dispatchers.Main) { step = Step.Done }
            } catch (e: Exception) {
                say("✗ Berhenti: ${e.message}")
                withContext(Dispatchers.Main) { error = e.message }
            } finally { withContext(Dispatchers.Main) { busy = false } }
        }
    }

    fun disableDebugging(done: () -> Unit) {
        val t = tv ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { t.sh("settings put global adb_enabled 0") } // the connection drops right after
            withContext(Dispatchers.Main) { done() }
        }
    }

    /** After install: ONCE's process is alive and its Home is the resumed activity within ~15 s, and stays alive. */
    private fun healthy(t: TvAdb): Boolean {
        repeat(5) {
            Thread.sleep(3000)
            val up = t.sh("pidof ${TvAdb.PKG}").trim().isNotEmpty()
            val front = t.foregroundApp() == TvAdb.PKG
            if (up && front) {
                Thread.sleep(5000) // still alive a little later (crash loops die within seconds)
                return t.sh("pidof ${TvAdb.PKG}").trim().isNotEmpty() && t.foregroundApp() == TvAdb.PKG
            }
        }
        return false
    }

    // ---------------------------------------------------------------- TV log
    /** Pulls the TV's recent log (ONCE lines, crashes, freezes, memory kills only) over the open ADB link and sends it
     *  to the ONCE team as a "user" report, for TVs that show a black screen and can't open ONCE's own Send log. */
    fun sendTvLog() {
        val t = tv ?: return
        if (tvLogSending) return
        tvLogSending = true; tvLogResult = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pkg = TvAdb.PKG
                val head = listOf("ro.product.manufacturer", "ro.product.model", "ro.build.version.release", "ro.build.fingerprint", "ro.config.low_ram")
                    .joinToString("\n") { it + "=" + t.sh("getprop $it").trim() }
                val home = "home=" + t.homePackage()
                val mem = t.sh("cat /proc/meminfo | head -3").trim()
                val exits = t.sh("dumpsys activity exit-info $pkg | head -80").trim()
                val lines = t.sh("logcat -d -b main,system,crash -v time -t 6000 | grep -iE '$pkg|tv\\.clean|AndroidRuntime|FATAL|ANR in|lowmemorykiller|am_kill|DEBUG   :|WindowManager.*($pkg|Home)' | tail -n 1500")
                val text = listOf(head, home, mem, "--- exit-info", exits, "--- logcat", lines).joinToString("\n")
                val profile = PushHelper.profile(getApplication()).copy(deviceModel = t.sh("getprop ro.product.model").trim(), osVersion = t.sh("getprop ro.build.version.release").trim(), appRole = "tv_home", platform = "android_tv")
                val ok = tech.kousozo.tahoetv.core.ControlPlane.sendReport(profile, "user", "TV log via phone · " + t.sh("getprop ro.product.model").trim(), text)
                val r = tech.kousozo.tahoetv.core.I18n.get(PhoneRegion.language, if (ok) "setup.tv_log_sent" else "setup.tv_log_fail")
                withContext(Dispatchers.Main) { tvLogResult = r }
            } catch (e: Exception) { withContext(Dispatchers.Main) { tvLogResult = "✗ ${e.message}" } }
            finally { withContext(Dispatchers.Main) { tvLogSending = false } }
        }
    }

    // ---------------------------------------------------------------- restore
    fun restore() {
        val t = tv ?: return
        step = Step.Restore; log.clear(); busy = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val key = "disabled_" + t.serial
                val record = prefs.getStringSet(key, emptySet())!! + TvAdb.STOCK_LAUNCHERS
                record.filter { it in installed }.forEach { t.sh("pm enable $it"); say("✓ dinyalakan ${t.label(it)}") }
                t.sh("settings put global private_dns_mode opportunistic")
                t.sh("settings delete secure screensaver_components")
                say(t.sh("pm uninstall ${TvAdb.PKG}; ${TvAdb.OLD_PKGS.joinToString("; ") { "pm uninstall $it" }}").trim() + " (uninstall ONCE)")
                t.sh("input keyevent KEYCODE_HOME")
                prefs.edit().remove(key).apply()
                say("✓ Selesai")
            } catch (e: Exception) { say("✗ ${e.message}") }
            finally { withContext(Dispatchers.Main) { busy = false } }
        }
    }

    private fun say(s: String) { viewModelScope.launch(Dispatchers.Main) { log.add(s) } }

    override fun onCleared() { tv?.let { t -> Thread { t.close() }.start() } }
}
