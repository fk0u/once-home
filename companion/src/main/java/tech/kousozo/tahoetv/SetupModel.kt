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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import tech.kousozo.tahoetv.core.InstallProblem
import tech.kousozo.tahoetv.core.Installer
import tech.kousozo.tahoetv.core.Scan
import tech.kousozo.tahoetv.core.Tidy
import tech.kousozo.tahoetv.core.TvAdb
import tech.kousozo.tahoetv.core.Web

/** Phone-only setup: find the TV on Wi-Fi → connect over network ADB → debloat → personalise → install the bundled
 *  launcher, make it Home, pair this phone → optionally switch debugging off. Also "restore" for a TV running Tahoe.
 *  Lives in a ViewModel so rotating the phone mid-install doesn't lose anything. */
class SetupModel(app: Application) : AndroidViewModel(app) {
    enum class Step { Scan, Guide, Connect, Info, Personal, Apply, Done, Restore, Tidy, Other }

    private val ctx get() = getApplication<Application>()
    private val prefs = app.getSharedPreferences("setup", 0)

    var step by mutableStateOf(Step.Scan); private set
    var host by mutableStateOf(prefs.getString("last_host", "").orEmpty())
    var scanning by mutableStateOf(false); private set
    var noWifi by mutableStateOf(false); private set
    val found = mutableStateListOf<Scan.Found>()
    var problem by mutableStateOf<InstallProblem?>(null); private set
    private var guideJob: Job? = null
    /** The guide knows which TV it is for and is watching its port. */
    var waiting by mutableStateOf(false); private set

    var tv: TvAdb? = null; private set
    var version by mutableStateOf<String?>(null); private set
    var installed = emptySet<String>(); private set
    var alreadyOff = emptySet<String>(); private set
    var apps = emptyList<String>(); private set
    var freeBytes by mutableStateOf(-1L); private set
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

    val stages = mutableStateMapOf<Installer.Stage, Installer.State>()
    var sent by mutableStateOf(0f); private set
    /** ONCE didn't run and the TV has its own Home back / ONCE runs but isn't Home yet: the Done page says so. */
    var stockReturned by mutableStateOf(false); private set
    var isHome by mutableStateOf(true); private set
    private var personalised = false
    val log = mutableStateListOf<String>()
    var tvLogSending by mutableStateOf(false); private set
    var tvLogResult by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set

    // "Make room on the TV": the same finding and connecting, then [Tidy] instead of an install
    /** The page was opened to make room, not to install. */
    var tidying by mutableStateOf(false); private set
    val tidyApps = mutableStateListOf<Tidy.App>()
    var room by mutableStateOf<Tidy.Room?>(null); private set
    /** The app (or "" for the caches, "*" for all) being worked on. */
    var tidyBusy by mutableStateOf<String?>(null); private set
    /** What to say under an app, by package; "" is the caches row. */
    val tidyNote = mutableStateMapOf<String, String>()

    init { scan() }

    // ---------------------------------------------------------------- 1. find the TV
    fun scan() {
        guideJob?.cancel(); problem = null
        step = Step.Scan
        if (scanning) return
        found.clear(); noWifi = wifiAddress(ctx) == null
        if (noWifi) return
        scanning = true
        viewModelScope.launch {
            Scan.run(wifiAddress(ctx)) { f -> viewModelScope.launch { found.add(f); found.sortBy { it.rank } } }
            scanning = false
        }
    }

    // ---------------------------------------------------------------- LG and Samsung: a guide, then the phone installs it
    var otherKind by mutableStateOf(Scan.Kind.Lg); private set
    /** "", or the step it is at: "pack", "send", "install", "open", "done". */
    var otherAt by mutableStateOf(""); private set
    /** An I18n key and what the TV said. */
    var otherError by mutableStateOf<Pair<String, String>?>(null); private set
    var duid by mutableStateOf(""); private set

    fun other(kind: Scan.Kind, ip: String = "") { otherKind = kind; otherAt = ""; otherError = null; duid = ""; host = ip; step = Step.Other }

    private fun work(what: () -> Unit) {
        if (busy) return
        busy = true; otherError = null; otherAt = "pack"
        viewModelScope.launch(Dispatchers.IO) {
            val e = try { what(); null } catch (e: tech.kousozo.tahoetv.core.WebosTv.Failed) { e.code to e.detail } catch (e: tech.kousozo.tahoetv.core.TizenTv.Failed) { e.code to e.detail }
                catch (e: Exception) { tech.kousozo.tahoetv.core.DiagLog.error("othertv", "pasang", e); "lg.err_lost" to "" }
            withContext(Dispatchers.Main) { busy = false; otherError = e; if (e != null) otherAt = "" }
        }
    }
    private fun at(s: String) { viewModelScope.launch(Dispatchers.Main) { otherAt = s } }

    fun installLg(code: String) { val h = host.trim(); work { OtherTv.lg(ctx, h, code.trim(), ::at); at("done") } }
    fun installSamsung(password: String, second: String) { val h = host.trim(); work { OtherTv.samsung(ctx, h, password, second, ::at); at("done") } }
    fun readDuid() { val h = host.trim(); work { val d = tech.kousozo.tahoetv.core.TizenTv.duid(h); viewModelScope.launch(Dispatchers.Main) { duid = d; otherAt = "" } } }

    /** Shows how to turn debugging on, and moves on by itself the moment the TV's port opens. */
    fun guide(h: String = "") {
        step = Step.Guide; problem = null; guideJob?.cancel()
        waiting = h.isNotBlank()
        if (!waiting) return
        host = h
        guideJob = viewModelScope.launch {
            while (!withContext(Dispatchers.IO) { Scan.open(h) }) delay(2000)
            connect(h)
        }
    }

    // ---------------------------------------------------------------- 2. connect (TV shows "Allow USB debugging?")
    fun connect(h: String = host) {
        if (h.isBlank()) return
        host = h.trim(); prefs.edit().putString("last_host", host).apply()
        guideJob?.cancel(); step = Step.Connect; problem = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                tv?.close()
                val t = open(host)
                installed = t.packages(); alreadyOff = t.disabled(); apps = t.tvApps()
                val v = t.installedVersion(); val free = t.freeBytes()
                withContext(Dispatchers.Main) {
                    if (step != Step.Connect) { Thread { t.close() }.start(); return@withContext } // left the page meanwhile
                    tv = t; version = v; freeBytes = free; personalised = false
                    debloat.clear()
                    TvAdb.CATALOG.filter { it.pkg in installed && !TvAdb.protectedPkg(it.pkg) && it.pkg !in alreadyOff }
                        .forEach { debloat[it.pkg] = it.default }
                    dock.clear()
                    dock.addAll(prefs.getString("dock", "com.google.android.youtube.tv,com.netflix.ninja,com.spotify.tv.android")!!
                        .split(',').filter { it in apps })
                    if (tidying) { step = Step.Tidy; readTidy() } else step = Step.Info
                }
            } catch (e: Exception) {
                val why = InstallProblem.of(e)
                withContext(Dispatchers.Main) {
                    if (step != Step.Connect) return@withContext // left the page meanwhile
                    if (why == InstallProblem.DebugOff) guide(host) else problem = why
                }
            }
        }
    }

    private fun open(h: String) = Installer.connect(h, java.io.File(ctx.filesDir, "adb"))

    fun back() { when (step) { Step.Personal -> step = Step.Info; Step.Info, Step.Connect, Step.Guide, Step.Tidy, Step.Other -> scan(); else -> {} } }
    fun next() { personalised = true; step = Step.Personal }
    fun review() { step = Step.Info }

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
    /** Safe to call again after a failure: the installer only does what is still missing. */
    fun apply() {
        val t = tv ?: return
        if (busy) return
        prefs.edit().putString("name", name.trim()).putString("city", city.trim()).putString("avatar", avatar.trim())
            .putString("dock", dock.joinToString(",")).putString("gemini", gemini.trim()).putString("youtube", youtube.trim())
            .putString("tmdb", tmdb.trim()).putBoolean("adguard", adguard).apply()
        val cfg = buildMap {
            fun set(k: String, v: String) { v.trim().takeIf { it.isNotEmpty() }?.let { put(k, it) } }
            set("user_name", name); set("city", city); set("province", region)
            if (lat != null && lon != null) { put("latitude", "$lat"); put("longitude", "$lon") }
            set("avatar_url", avatar)
            // a quick update keeps the Dock as arranged on the TV
            if (version == null || personalised) set("dock", dock.joinToString(","))
            set("gemini_key", gemini); set("youtube_key", youtube); set("tmdb_key", tmdb)
        }
        val disable = debloat.filterValues { it }.keys.toList()
        step = Step.Apply; log.clear(); stages.clear(); sent = 0f; busy = true; problem = null
        viewModelScope.launch(Dispatchers.IO) {
            val key = "disabled_" + t.serial
            val events = object : Installer.Events {
                override fun stage(stage: Installer.Stage, state: Installer.State, progress: Float?) {
                    viewModelScope.launch(Dispatchers.Main) { stages[stage] = state; progress?.let { sent = it } }
                }
                override fun log(line: String) = say(line)
            }
            val installer = Installer(t, { open(host).also { n -> viewModelScope.launch(Dispatchers.Main) { tv = n } } }, events)
            try {
                val r = installer.run(Installer.Plan(bundledLauncher(ctx), disable, disableStock, cfg, pair = true, adguard = adguard))
                val record = prefs.getStringSet(key, emptySet())!! + r.off
                prefs.edit().putStringSet(key, if (r.stockReturned) record - TvAdb.STOCK_LAUNCHERS.toSet() else record).apply()
                r.token?.let { token ->
                    Sync.prefs(ctx).edit().putString("host", host).putString("token", token).apply()
                    Sync.inst?.connect()
                }
                withContext(Dispatchers.Main) { stockReturned = r.stockReturned; isHome = r.home; step = Step.Done }
            } catch (e: Exception) {
                say("✗ ${e.message}")
                // whatever was switched off before the stop still belongs to Restore
                prefs.edit().putStringSet(key, prefs.getStringSet(key, emptySet())!! + installer.switchedOff).apply()
                withContext(Dispatchers.Main) { problem = InstallProblem.of(e) }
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

    // ---------------------------------------------------------------- make room
    /** Straight to the TV this phone already knows; any other TV is one Back away. */
    fun openTidy() { tidying = true; Sync.devices(ctx).active()?.host?.takeIf { it.isNotBlank() }?.let(::connect) ?: scan() }
    fun leaveTidy() { tidying = false; scan() }

    private fun tidy(what: String, work: suspend (Tidy) -> Unit) {
        val t = tv ?: return
        if (tidyBusy != null) return
        tidyBusy = what; problem = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val d = Tidy(t); work(d)
                val apps = d.apps(); val r = d.room()
                withContext(Dispatchers.Main) { tidyApps.clear(); tidyApps.addAll(apps); room = r }
            } catch (e: Exception) { withContext(Dispatchers.Main) { problem = InstallProblem.of(e) } }
            finally { withContext(Dispatchers.Main) { tidyBusy = null } }
        }
    }

    fun readTidy() { tidyApps.clear(); tidyNote.clear(); room = null; tidy("*") { it.keepOnce() } }

    /** Off or on, one after the other; what ONCE switched off is remembered per TV, so Restore TV brings it back too. */
    fun setTidy(pkgs: List<String>, on: Boolean) = tidy(pkgs.singleOrNull() ?: "*") { d ->
        val key = "disabled_" + tv!!.serial
        for (p in pkgs) {
            val say = if (on) { if (d.on(p)) null else "tidy.refused" } else when (d.off(p)) { Tidy.Off.Done -> null; Tidy.Off.Needed -> "tidy.needed"; Tidy.Off.Refused -> "tidy.refused" }
            val was = prefs.getStringSet(key, emptySet())!!
            if (say == null) prefs.edit().putStringSet(key, if (on) was - p else was + p).apply()
            withContext(Dispatchers.Main) { if (say == null) tidyNote.remove(p) else tidyNote[p] = say }
        }
    }

    fun trimCaches() = tidy("") { d -> d.trim(); withContext(Dispatchers.Main) { tidyNote[""] = "tidy.trimmed" } }

    // ---------------------------------------------------------------- restore
    fun restore() {
        val t = tv ?: return
        step = Step.Restore; log.clear(); busy = true; problem = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val key = "disabled_" + t.serial
                Installer.restore(t, prefs.getStringSet(key, emptySet())!!, ::say)
                prefs.edit().remove(key).apply()
                say("✓ Selesai")
            } catch (e: Exception) { say("✗ ${e.message}"); withContext(Dispatchers.Main) { problem = InstallProblem.of(e) } }
            finally { withContext(Dispatchers.Main) { busy = false } }
        }
    }

    private fun say(s: String) { viewModelScope.launch(Dispatchers.Main) { log.add(s) } }

    override fun onCleared() { tv?.let { t -> Thread { t.close() }.start() } }
}
