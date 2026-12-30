package tech.kousozo.tahoetv

import tech.kousozo.tahoetv.core.Brand
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import java.time.Instant
import tech.kousozo.tahoetv.core.LocalTv
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.kousozo.tahoetv.core.Scan
import tech.kousozo.tahoetv.core.TvLink

/** Five tabs: Beranda, TV Live, Remote (raised centre button), Kategori, Pasang (phone-only setup wizard). */
class MainActivity : ComponentActivity() {
    private val resumed = mutableIntStateOf(0)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Report.install(this)
        AppearancePrefs.load(this)
        Account.load(applicationContext)
        applySystemBars(true)
        if (isTelevisionOnly()) {
            val lang = tech.kousozo.tahoetv.core.Region.suggest(java.util.Locale.getDefault()).first
            setContent {
                TahoeTheme {
                    PhoneOnlyBlockedScreen(lang)
                }
            }
            return
        }
        if (b == null) { pairFrom(intent); shareFrom(intent); Shortcuts.open(intent) }
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        if (intent?.getBooleanExtra("open_update_modal", false) == true) {
            PushHelper.openUpdateModal(this)
        }
        Channels.loadFavs(this)
        Playback.loadPrefs(this)
        MirrorService.unhush(this)
        tech.kousozo.tahoetv.core.Sources.initCache(cacheDir)
        PhoneRegion.load(this)
        applyDebugExtras(intent)
        TvDiscovery.start(applicationContext)
        Shortcuts.publish(applicationContext)
        PushHelper.start(applicationContext)
        lifecycleScope.launch { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { Channels.followOnce() } } // channel 000's schedule, only while the app is on screen
        setContent {
            TahoeTheme {
                val darkBars = ThemePrefs.dark
                LaunchedEffect(darkBars) { applySystemBars(darkBars) }
                if (PhoneRegion.needsSetup) { Box(Modifier.fillMaxSize()) { Backdrop(null); WelcomeScreen(); UpdateModalDialog() /* a fix release is asked for even before onboarding is done */ }; return@TahoeTheme }
                val cfg = androidx.compose.ui.platform.LocalConfiguration.current
                val wide = cfg.screenWidthDp >= 600
                val board = cfg.screenWidthDp >= 1000
                val lang0 = PhoneRegion.language
                val tabs = listOf(
                    tech.kousozo.tahoetv.core.I18n.get(lang0, "nav.home") to Icons.Rounded.Home,
                    tech.kousozo.tahoetv.core.I18n.get(lang0, "nav.live_short") to Icons.Rounded.LiveTv,
                    tech.kousozo.tahoetv.core.I18n.get(lang0, "nav.remote") to Icons.Rounded.SettingsRemote,
                    tech.kousozo.tahoetv.core.I18n.get(lang0, "nav.watchlist") to Icons.Rounded.Bookmark,
                    tech.kousozo.tahoetv.core.I18n.get(lang0, "nav.profile") to Icons.Rounded.Person,
                )
                val rail = wide && !Nav.full && !Nav.inPip && Nav.page != "gamepad"
                androidx.activity.compose.BackHandler(Nav.canBack && !Nav.full && !Nav.inPip) { Nav.back() } // one step; only the first tab leaves the app
                Row(Modifier.fillMaxSize()) {
                if (rail) {
                    androidx.compose.material3.NavigationRail(
                        Modifier.width(if (board) 104.dp else 88.dp).fillMaxHeight().background(Tahoe.Surface.copy(alpha = 0.92f)).systemBarsPadding(),
                        containerColor = Color.Transparent,
                        contentColor = Tahoe.Text,
                        header = {
                            Column(
                                Modifier.padding(top = 16.dp, bottom = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                BrandTile(if (board) 44.dp else 40.dp)
                                Text("ONCE", color = Tahoe.Dim, fontSize = TypeScale.Caption, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
                            }
                        },
                    ) {
                        Spacer(Modifier.height(8.dp))
                        tabs.forEachIndexed { i, (label, icon) ->
                            val sel = Nav.tab == i
                            androidx.compose.material3.NavigationRailItem(
                                selected = sel,
                                onClick = { Nav.tab = i; Nav.detail = null; Nav.page = null },
                                icon = { Icon(icon, null, modifier = Modifier.size(if (board) 26.dp else 24.dp)) },
                                label = { Text(label, fontSize = if (board) TypeScale.Label else TypeScale.Label, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                    selectedIconColor = Tahoe.Accent,
                                    selectedTextColor = Tahoe.Text,
                                    indicatorColor = Tahoe.Accent.copy(alpha = 0.18f),
                                    unselectedIconColor = Tahoe.Dim,
                                    unselectedTextColor = Tahoe.Dim,
                                ),
                            )
                            Spacer(Modifier.height(if (board) 8.dp else 4.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        val arcadeOn = Nav.page == "arcade"
                        androidx.compose.material3.NavigationRailItem(
                            selected = arcadeOn,
                            onClick = { Nav.detail = null; Nav.page = "arcade" },
                            icon = { Icon(Icons.Rounded.SportsEsports, null, modifier = Modifier.size(if (board) 26.dp else 24.dp)) },
                            label = { Text("Arcade", fontSize = if (board) TypeScale.Label else TypeScale.Label, fontWeight = if (arcadeOn) FontWeight.SemiBold else FontWeight.Medium) },
                            colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                selectedIconColor = Color(0xFFFF4FA3),
                                selectedTextColor = Tahoe.Text,
                                indicatorColor = Color(0xFFFF4FA3).copy(alpha = 0.22f),
                                unselectedIconColor = Tahoe.Dim,
                                unselectedTextColor = Tahoe.Dim,
                            ),
                        )
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Tahoe.Stroke))
                }
                val twoPane = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840 && !Nav.full && !Nav.inPip
                val rtlDir = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
                var lastDetail by remember { mutableStateOf<LocalTv.Entry?>(null) }
                if (Nav.detail != null) lastDetail = Nav.detail
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    // the playing channel (or the hero channel on Beranda) tints the whole app, like album art in a music app
                    val tintLogo = rememberNetImage(Playback.entry?.channel?.logo) // Figma: flat canvas unless something plays
                    Backdrop(tintLogo?.let { dominantColor(it) })
                    AnimatedContent(
                        Nav.tab,
                        transitionSpec = {
                            if (ThemePrefs.reduceMotion) fadeIn(tween(200)) togetherWith fadeOut(tween(200))
                            else fadeIn(tween(tech.kousozo.tahoetv.core.Brand.MOTION_FAST, easing = EaseOutTahoe)) togetherWith
                                fadeOut(tween(160, easing = EaseOutTahoe))
                        },
                        label = "tab",
                    ) { t ->
                        when (t) {
                            0 -> HomeScreen(resumed.intValue) { Nav.page = "notifications" }
                            1 -> LiveScreen()
                            2 -> RemoteScreen()
                            3 -> WatchlistScreen()
                            else -> ProfileScreen()
                        }
                    }
                    // pages pushed over the tabs (settings, history, categories, install on TV): slide in like a sheet
                    val kept = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                    var lastPage by remember { mutableStateOf<String?>(null) }
                    if (Nav.page != null) lastPage = Nav.page
                    OverlayVisibility(
                        Nav.page != null,
                        enter = if (ThemePrefs.reduceMotion) fadeIn(tween(200))
                        else slideInHorizontally(tween(tech.kousozo.tahoetv.core.Brand.MOTION_SHEET, easing = EaseDrawerTahoe)) { rtlDir * it },
                        exit = if (ThemePrefs.reduceMotion) fadeOut(tween(200))
                        else slideOutHorizontally(tween(280, easing = EaseDrawerTahoe)) { rtlDir * it },
                    ) { lastPage?.let { p -> kept.SaveableStateProvider(p) { NavPage(p) } } } // Back finds a page where it was left
                    // ≥ 840 dp: the details open as a side pane next to the list instead of covering it (#41)
                    if (!twoPane) {
                        OverlayVisibility(
                            Nav.detail != null,
                            enter = if (ThemePrefs.reduceMotion) fadeIn(tween(200))
                            else slideInVertically(tween(tech.kousozo.tahoetv.core.Brand.MOTION_SHEET, easing = EaseDrawerTahoe)) { it / 6 } +
                                fadeIn(tween(tech.kousozo.tahoetv.core.Brand.MOTION_FAST, easing = EaseOutTahoe)),
                            exit = if (ThemePrefs.reduceMotion) fadeOut(tween(200))
                            else slideOutVertically(tween(280, easing = EaseDrawerTahoe)) { it / 6 } +
                                fadeOut(tween(180, easing = EaseOutTahoe)),
                        ) { lastDetail?.let { e -> ChannelScreen(e) { Nav.detail = null } } }
                    }
                    if (!Nav.full && !Nav.inPip && Nav.page == null) Column(Modifier.align(Alignment.BottomCenter)) {
                        MiniPlayer(Nav.tab != 1 || Nav.detail != null)
                        if (!rail) Dock(tabs, Nav.tab, { Nav.tab = it; Nav.detail = null })
                    }
                    PushBannerBar(onOpenInbox = { Nav.page = "notifications" }, modifier = Modifier.align(Alignment.TopCenter))
                    UpdateModalDialog()
                    WhatsNewDialog()
                    CodePairDialog()
                }
                if (twoPane) {
                    AnimatedVisibility(
                        Nav.detail != null,
                        enter = if (ThemePrefs.reduceMotion) fadeIn(tween(200))
                        else slideInHorizontally(tween(tech.kousozo.tahoetv.core.Brand.MOTION_SHEET, easing = EaseDrawerTahoe)) { rtlDir * it } +
                            fadeIn(tween(tech.kousozo.tahoetv.core.Brand.MOTION_FAST, easing = EaseOutTahoe)),
                        exit = if (ThemePrefs.reduceMotion) fadeOut(tween(200))
                        else slideOutHorizontally(tween(280, easing = EaseDrawerTahoe)) { rtlDir * it } +
                            fadeOut(tween(180, easing = EaseOutTahoe)),
                    ) {
                        lastDetail?.let { e ->
                            Box(Modifier.width(420.dp).fillMaxHeight().background(Tahoe.Bg)) { ChannelScreen(e) { Nav.detail = null } }
                        }
                    }
                }
                }
            }
        }
    }

    /** Status/navigation bar icons follow the active theme (#41). */
    private fun applySystemBars(dark: Boolean) {
        val t = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        runCatching { enableEdgeToEdge(style, style) }
            .onFailure { tech.kousozo.tahoetv.core.DiagLog.error("app", "enableEdgeToEdge", it) }
    }

    override fun onResume() { super.onResume(); Nav.inPip = isInPictureInPictureMode; resumed.intValue++ }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Playback.entry != null && !Playback.paused && android.os.Build.VERSION.SDK_INT >= 26) {
            runCatching {
                enterPictureInPictureMode(
                    android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(android.util.Rational(16, 9))
                        .build()
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        Nav.inPip = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            Nav.tab = 1
            Nav.detail = null
        } else if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            Playback.stop() // the little window was closed (✕), not expanded: the stream ends with it
        }
    }

    /** Live TV pauses when leaving unless Picture-in-Picture is active (#63); a PiP window that was closed ends the stream. */
    override fun onStop() {
        super.onStop()
        MobileLivePreview.stop()
        // an activity in PiP stays started; being stopped while the flag is still set means the PiP window was dismissed
        if (Nav.inPip || isInPictureInPictureMode) { Nav.inPip = false; Playback.stop(); return }
        // with the system media controls the picture can go while the sound carries on, like a music app; pausing stays the default
        Playback.pause()
    }

    override fun onDestroy() {
        if (isFinishing) {
            MobileLivePreview.release()
            Playback.release()
            TvDiscovery.stop()
            PushHelper.stop()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pairFrom(intent)
        shareFrom(intent)
        Shortcuts.open(intent)
        applyDebugExtras(intent)
        if (intent.getBooleanExtra("open_update_modal", false)) PushHelper.openUpdateModal(this)
    }

    /** Debug-only intent extras so adb can jump to themes, tabs, and sub-pages on a real device (real data only). */
    private fun applyDebugExtras(i: Intent?) {
        if (i == null || (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return
        i.getStringExtra("theme")?.let { th ->
            when (th.lowercase()) {
                "light" -> { ThemePrefs.mode = tech.kousozo.tahoetv.core.Theme.Mode.LIGHT; ThemePrefs.highContrast = false }
                "dark" -> { ThemePrefs.mode = tech.kousozo.tahoetv.core.Theme.Mode.DARK; ThemePrefs.highContrast = false }
                "hc", "high_contrast" -> { ThemePrefs.mode = tech.kousozo.tahoetv.core.Theme.Mode.DARK; ThemePrefs.highContrast = true }
                "system" -> { ThemePrefs.mode = tech.kousozo.tahoetv.core.Theme.Mode.SYSTEM; ThemePrefs.highContrast = false }
            }
        }
        if (i.hasExtra("tab")) {
            Nav.tab = i.getIntExtra("tab", 0).coerceIn(0, 4)
            Nav.page = null; Nav.detail = null; Nav.full = false; WelcomeDebug.step = 0; Channels.debugOffline = false
        }
        i.getStringExtra("play")?.let { name -> // a channel by its name, once the list is there
            WelcomeDebug.step = 0; Nav.tab = 1; Nav.page = null; Nav.detail = null; Nav.full = i.getBooleanExtra("full", false)
            var tries = 0
            fun go() {
                val e = Channels.entries?.firstOrNull { it.name.equals(name, ignoreCase = true) }
                if (e != null) Playback.play(this, e) else if (++tries < 60) window.decorView.postDelayed(::go, 1_000)
                else tech.kousozo.tahoetv.core.DiagLog.error("live", "tidak ada di daftar: $name")
            }
            go()
        }
        i.getStringExtra("page")?.let { pg ->
            WelcomeDebug.step = 0; Channels.debugOffline = false; Nav.detail = null; Nav.full = false
            when (pg) {
                "onboarding1" -> WelcomeDebug.step = 1
                "onboarding2" -> WelcomeDebug.step = 2
                "onboarding3" -> WelcomeDebug.step = 3
                "offline" -> { Channels.debugOffline = true; Nav.tab = 1; Nav.page = null }
                "channel" -> {
                    Nav.detail = Channels.entries?.firstOrNull()
                    Nav.page = null
                }
                "player_portrait" -> {
                    Nav.tab = 1; Nav.page = null; Nav.full = false
                    Channels.entries?.firstOrNull()?.let { Nav.playUrl = it.channel.url; Playback.play(this, it) }
                }
                "player_landscape" -> {
                    Nav.tab = 1; Nav.page = null; Nav.full = true
                    Channels.entries?.firstOrNull()?.let { Nav.playUrl = it.channel.url; Playback.play(this, it) }
                }
                else -> Nav.page = pg
            }
        }
    }

    /** Photos or videos shared from another app: show them on the TV. Also the "Showing on TV" notification. */
    private fun shareFrom(i: Intent?) {
        if (i == null) return
        val uris: List<Uri> = when (i.action) {
            Intent.ACTION_SEND -> listOfNotNull(androidx.core.content.IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> androidx.core.content.IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }.filter { it.scheme == "content" && it.authority != "$packageName.fileprovider" } // never ONCE's own private files on another app's word
        val link = if (i.action == Intent.ACTION_SEND && uris.isEmpty()) i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() } else null
        if (uris.isEmpty() && link == null && !i.getBooleanExtra("open_show", false)) return
        Nav.detail = null; Nav.full = false; Nav.page = "showtv"
        if (uris.isNotEmpty()) ShowOnTv.start(this, uris) else if (link != null) LinkToTv.send(this, link)
    }

    /** Opened from the TV's pairing QR (http://<tv-ip>:8765/?code=123456): pair with that TV right away. */
    private fun pairFrom(i: Intent?) {
        val u = i?.data ?: return
        val host = u.host ?: return
        val code = u.getQueryParameter("code")?.takeIf { it.length == 6 && it.all(Char::isDigit) } ?: return
        if (u.port != 8765) return
        Toast.makeText(this, tech.kousozo.tahoetv.core.I18n.get(PhoneRegion.language, "pair.connecting", host), Toast.LENGTH_SHORT).show()
        Thread {
            val err = runCatching {
                TvLink.pairWithInfo(host, code, PhoneRegion.language, android.os.Build.MODEL.orEmpty())
            }.fold({ res ->
                Sync.recordPaired(this, host, res); null
            }, { it.message ?: "gagal" })
            runOnUiThread {
                if (err == null) { Nav.remote() } // straight to the remote
                val msg = if (err == null) tech.kousozo.tahoetv.core.I18n.get(PhoneRegion.language, "pair.connected")
                    else tech.kousozo.tahoetv.core.I18n.get(PhoneRegion.language, "pair.connect_failed", err)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    /** Prevents the Phone & Tablet app from exposing phone/tablet workflows when sideloaded onto Android TV. */
    private fun isTelevisionOnly(): Boolean {
        val uiMode = (getSystemService(UI_MODE_SERVICE) as? android.app.UiModeManager)?.currentModeType
            ?: (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK)
        return uiMode == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
            (packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK) &&
                !packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN))
    }
}

@Composable
private fun PhoneOnlyBlockedScreen(lang: String) {
    val ctx = LocalContext.current
    val activity = ctx as? android.app.Activity
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0F)).padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Tahoe.Surface)
                .border(1.dp, Color(0xFF2A2E42), RoundedCornerShape(20.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.Rounded.Smartphone, null, tint = Tahoe.Accent, modifier = Modifier.size(44.dp))
            Text(tech.kousozo.tahoetv.core.I18n.get(lang, "guard.phone_only_title"),
                fontSize = TypeScale.Headline, fontWeight = FontWeight.Bold, color = Tahoe.Text, modifier = Modifier.a11yHeading())
            Text(tech.kousozo.tahoetv.core.I18n.get(lang, "guard.phone_only_body"),
                fontSize = TypeScale.Body, color = Tahoe.Dim)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button({
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(tech.kousozo.tahoetv.core.ControlPlane.baseUrl))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    activity?.finishAndRemoveTask()
                }) {
                    Text(tech.kousozo.tahoetv.core.I18n.get(lang, "guard.open_downloads"))
                }
                OutlinedButton({ activity?.finishAndRemoveTask() }) {
                    Text(tech.kousozo.tahoetv.core.I18n.get(lang, "guard.close"))
                }
            }
        }
    }
}

/** Bumped when this phone gets paired from outside the Beranda card (QR link), so screens re-read host and token. */
object Pairing { var tick by mutableIntStateOf(0) }

/** Space for the floating tab bar, plus the mini-player when it shows, under scrolling content. */
val TabInset: androidx.compose.ui.unit.Dp
    @Composable get() = if (Playback.entry != null && (Nav.tab != 1 || Nav.detail != null)) 190.dp else 120.dp

// ============================================================================ Beranda

/** Beranda (redesign #60): a full-bleed hero for the channel you watch most recently (its colour tints the app),
 *  then rows like a music app: Terakhir ditonton, Favorit, Jelajahi chips, a bento of numbers, and your TV. */
@Composable
fun HomeScreen(resumeTick: Int, onOpenInbox: () -> Unit = {}) {
    val c = LocalContext.current
    val p = remember { Sync.prefs(c) }
    val scope = rememberCoroutineScope()
    val devState = remember(Pairing.tick) { Sync.devices(c) }
    var host by remember(Pairing.tick) { mutableStateOf(devState.active()?.host ?: p.getString("host", "").orEmpty()) }
    var paired by remember(Pairing.tick) { mutableStateOf((devState.active()?.token ?: p.getString("token", "").orEmpty()).isNotEmpty()) }
    var code by remember { mutableStateOf("") }
    var showPair by remember { mutableStateOf(false) }
    var showDevices by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showTvSettings by remember { mutableStateOf(false) }
    var showRecap by remember { mutableStateOf(false) }
    var notif by remember { mutableStateOf(p.getBoolean("notif", true)) }
    var media by remember { mutableStateOf(p.getBoolean("media", true)) }
    val granted = remember(resumeTick) {
        Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty()
            .contains(ComponentName(c, Sync::class.java).flattenToString())
    }
    val lang = PhoneRegion.language
    val name = remember { c.getSharedPreferences("setup", 0).getString("name", "").orEmpty() }
    val hello = tech.kousozo.tahoetv.core.I18n.greeting(lang, LocalTime.now().hour)
    LaunchedEffect(Unit) {
        if (host.isEmpty()) Scan.run(wifiAddress(c)) { f -> if (f.tahoe && host.isEmpty()) scope.launch { host = f.ip } }
    }
    LaunchedEffect(Unit) { Channels.load(c) }
    val entries = Channels.entries
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = Instant.now() } } // shows on now roll over at their end
    val recentWatched = Channels.recent(c)
    // hero: the playing channel, else it cycles every 4 s (or 12 s while live preview plays; off with reduced motion)
    val poolSource = recentWatched.ifEmpty { entries.orEmpty() }
    // highlights = channels with a source we can preview, so every hero channel gets its live picture
    val heroPool = poolSource.filter { MobileLivePreview.candidates(it).isNotEmpty() }.ifEmpty { poolSource }.take(4)
    var heroIdx by remember { mutableIntStateOf(0) }
    val hero = Playback.entry ?: heroPool.getOrNull(heroIdx % maxOf(1, heroPool.size)) ?: entries?.firstOrNull()
    val heroPreviewActive = MobileLivePreview.ready && hero != null && MobileLivePreview.activeUrl == hero.channel.url && Playback.entry == null
    val scroll = rememberScrollState()
    val heroVisible = scroll.value < with(androidx.compose.ui.platform.LocalDensity.current) { 260.dp.toPx() } // scrolled away: stop previewing (saves data and frames)
    LaunchedEffect(Unit) { MobileLivePreview.clearFailures() }
    LaunchedEffect(scroll.isScrollInProgress) {
        if (scroll.isScrollInProgress) MobileLivePreview.setScrolling(true) else { delay(350); MobileLivePreview.setScrolling(false) }
    }
    // the hero moves on only after its picture has played for a while (or has given up), never in the middle of connecting
    LaunchedEffect(heroPool.size, heroIdx, Playback.entry == null, ThemePrefs.reduceMotion, heroVisible) {
        if (Playback.entry != null || heroPool.size < 2 || ThemePrefs.reduceMotion || !heroVisible) return@LaunchedEffect
        val cur = heroPool.getOrNull(heroIdx % heroPool.size) ?: return@LaunchedEffect
        fun playing() = MobileLivePreview.ready && MobileLivePreview.activeUrl == cur.channel.url
        var waited = 0L
        while (waited < 9_000L && !playing() && MobileLivePreview.failedUrl != cur.channel.url && MobileLivePreview.canPreview(cur)) { delay(250); waited += 250 }
        delay(if (playing()) 10_000L else 3_500L)
        heroIdx = (heroIdx + 1) % heroPool.size
    }
    LaunchedEffect(hero) { Nav.hero = hero }

    val L = { k: String -> tech.kousozo.tahoetv.core.I18n.get(lang, k) }
    val wideHome = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720
    // nothing to show yet: a calm placeholder; nothing to show at all (offline): only room for the greeting
    val heroHeight = if (hero == null && Channels.failed) 112.dp else if (wideHome) 430.dp else 520.dp
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = TabInset),
        verticalArrangement = Arrangement.spacedBy(24.dp)) {
        // hero (Figma "Mobile / Home", 390 × 520; proportional 430 dp on tablets & smartboards)
        Box(Modifier.fillMaxWidth().height(heroHeight)) {
            androidx.compose.animation.Crossfade(
                hero,
                Modifier.fillMaxSize(),
                animationSpec = tween(if (ThemePrefs.reduceMotion) 200 else tech.kousozo.tahoetv.core.Brand.MOTION_SLOW, easing = EaseInOutTahoe),
                label = "hero",
            ) { curHero ->
            if (curHero != null) ChannelArt(curHero, Modifier.fillMaxSize(), logoScale = if (wideScreen) 1.7f else if (wideHome) 1.1f else 0.8f, logoTop = 128.dp, logoEnd = if (wideHome) 96.dp else null, // beside the text on a tablet, above it on a phone
                programme = nowOn(Channels.epg, curHero, now)?.title)
            }
            // ONE preview surface for the hero channel, edge to edge: the picture fills the whole hero (cropped at the sides), not a letterboxed strip
            if (hero != null) Box(Modifier.fillMaxSize()) {
                LivePreviewSurface(
                    hero,
                    owner = "home",
                    active = Nav.tab == 0 && Nav.page == null && Nav.detail == null && Playback.entry == null && heroVisible,
                    modifier = Modifier.fillMaxSize(),
                    fill = true,
                )
            }
            run {
                val scrimBrush = if (ThemePrefs.dark) {
                    Brush.verticalGradient(0f to Tahoe.Stage.copy(alpha = 0.7f), 0.22f to Tahoe.Stage.copy(alpha = 0.22f), 0.45f to Tahoe.Stage.copy(alpha = 0.5f), 0.75f to Tahoe.Stage.copy(alpha = 0.82f), 1f to Tahoe.Bg) // darker in the middle: the copy sits on a moving picture
                } else {
                    // Figma 30:823 Light theme scrim fading smoothly to #F6F7F9
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.30f to Color.Black.copy(alpha = 0.10f), 0.62f to Tahoe.Bg.copy(alpha = 0.40f), 1f to Tahoe.Bg)
                }
                Box(Modifier.fillMaxSize().background(scrimBrush))
            }
            androidx.compose.animation.Crossfade(
                hero,
                Modifier.fillMaxSize(),
                animationSpec = tween(if (ThemePrefs.reduceMotion) 200 else tech.kousozo.tahoetv.core.Brand.MOTION_SLOW, easing = EaseInOutTahoe),
                label = "hero-copy",
            ) { curHero ->
            Box(Modifier.fillMaxSize()) {
                if (curHero == null && !Channels.failed) HeroPlaceholder(Modifier.align(Alignment.BottomStart).padding(horizontal = if (wideHome) 36.dp else 20.dp, vertical = 40.dp))
                if (curHero != null) Column(
                    Modifier.align(Alignment.TopStart)
                        // the logo stands at the right on a tablet: its width + 96 dp from the edge + some air stays free
                        .padding(start = if (wideHome) 36.dp else 20.dp, end = if (wideScreen) 344.dp else if (wideHome) 264.dp else 20.dp, top = if (wideHome) 156.dp else 236.dp)
                        .widthIn(max = if (wideHome) 624.dp else androidx.compose.ui.unit.Dp.Unspecified),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val prog = nowOn(Channels.epg, curHero, now)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiveBadge(); Spacer(Modifier.width(8.dp))
                        Text(tech.kousozo.tahoetv.core.I18n.get(lang, "home.on_now_fmt", curHero.name), color = Color.White.copy(alpha = 0.85f), fontSize = TypeScale.Body, letterSpacing = 0.14.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(prog?.title ?: curHero.name, color = Color.White, fontSize = TypeScale.Display, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    (prog?.desc?.takeIf { it.isNotBlank() } ?: curHero.category.label(lang)).let {
                        Text(it, color = Color.White.copy(alpha = 0.85f), fontSize = TypeScale.Body, lineHeight = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillButton(L("home.watch"), Icons.Rounded.PlayArrow) { Nav.play(curHero) } // the one labelled action
                        val fav = curHero.channel.url in Channels.favs
                        RoundGlass(
                            if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, L("live.favorites_star"),
                            tint = if (fav) Tahoe.Bad else Color.White,
                            stateLabel = tech.kousozo.tahoetv.core.I18n.get(lang, if (fav) "a11y.favorited" else "a11y.not_favorited"),
                        ) { Channels.toggleFav(c, curHero) }
                    }
                }
            }
            }
            // top bar: greeting + question, search and notifications (48 dp icon buttons)
            val topIconTint = if (ThemePrefs.dark) Color.White else Tahoe.Text
            Row(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(hello + if (name.isNotEmpty()) ", $name" else "", color = Color.White.copy(alpha = 0.8f), fontSize = TypeScale.Body, letterSpacing = 0.14.sp,
                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(L("home.what_to_watch"), color = Color.White, fontSize = TypeScale.Headline, lineHeight = 25.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.a11yHeading())
                }
                RoundGlass(Icons.Rounded.Search, L("home.search_hint"), tint = topIconTint) { Nav.page = "search" }
                Box {
                    RoundGlass(Icons.Rounded.Notifications, tech.kousozo.tahoetv.core.I18n.get(lang, "home.notif_desc", PushHelper.unreadCount), tint = topIconTint) { onOpenInbox() }
                    if (PushHelper.unreadCount > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp).size(9.dp).clip(CircleShape).background(Tahoe.Warm))
                }
            }
            if (heroPreviewActive) {
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        L("preview.live_label"),
                        color = Color.White,
                        fontSize = TypeScale.Caption,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.62f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    RoundGlass(
                        if (MobileLivePreview.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        L(if (MobileLivePreview.muted) "preview.unmute" else "preview.mute"),
                        tint = Color.White,
                    ) { MobileLivePreview.toggleMute() }
                }
            }
            if (Playback.entry == null && heroPool.size > 1) Row(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 0.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                heroPool.indices.forEach { i ->
                    val on = i == heroIdx % heroPool.size
                    val w by androidx.compose.animation.core.animateDpAsState(
                        if (on) 24.dp else 6.dp,
                        tween(if (ThemePrefs.reduceMotion) 0 else tech.kousozo.tahoetv.core.Brand.MOTION_FAST, easing = EaseOutTahoe),
                        label = "dot",
                    )
                    Box(
                        Modifier.sizeIn(minWidth = 24.dp, minHeight = 48.dp)
                            .clickable(role = Role.Tab) { heroIdx = i }
                            .semantics {
                                selected = on
                                contentDescription = tech.kousozo.tahoetv.core.I18n.get(lang, "a11y.hero_slide_fmt", i + 1, heroPool.size, heroPool[i].name)
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Box(Modifier.height(6.dp).width(w).clip(RoundedCornerShape(3.dp)).background(if (on) Tahoe.Text else Tahoe.Faint))
                    }
                }
            }
        }

        // no TV yet, or pairing: first thing under the hero
        if (showPair || !paired) TvCard(host, { host = it }, paired, code, { code = it }, showPair, { showPair = it }, granted, notif, { notif = it; p.edit().putBoolean("notif", it).apply() },
            media, { media = it; p.edit().putBoolean("media", it).apply(); Sync.inst?.sendMedia() }, onScanQr = { showQrScanner = true }) { res ->
            Sync.recordPaired(c, host, res); code = ""; paired = true; showPair = false
        }

        // ONCE Arcade entertainment banner (built-in WebView games + Phone web controller/camera)
        // (tablets have Arcade in the side rail)
        if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600) Surface(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable(role = Role.Button) { Nav.page = "arcade" },
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF4FA3).copy(alpha = 0.45f)),
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(Color(0xFF1D1338), Color(0xFF132245), Color(0xFF0E2B3A))))
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFFF4FA3), Color(0xFF4F8CFF)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SportsEsports, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("ONCE Arcade", color = Color.White, fontWeight = FontWeight.Bold, fontSize = TypeScale.Headline)
                    Text(
                        L("home.arcade_sub"),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = TypeScale.Label,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }

        // category chips: Semua + categories with channels
        entries?.let { all ->
            val cats = LocalTv.Category.entries.map { k -> k to all.count { LocalTv.inCategory(it, k) } }.filter { it.second > 0 }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(L("live.all"), true) { Nav.category(null) }
                cats.forEach { (k, _) -> Chip(k.label(lang), false) { Nav.category(k) } }
            }
        }

        val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
        LaunchedEffect(resumeTick, Account.signedIn) { Account.checkHandoff(appCtx) }
        HandoffCard()
        val recent = recentWatched.ifEmpty { entries.orEmpty().take(8) }
        if (recent.isNotEmpty()) CardShelf(L(if (recentWatched.isEmpty()) "home.featured_channels" else "home.continue_watching"), recent, now) { Nav.category(null) }
        val favs = entries.orEmpty().filter { it.channel.url in Channels.favs }
        if (favs.isNotEmpty()) CardShelf(L("home.favorites"), favs, now) { Nav.category(null, favourites = true) }
        if (entries == null) { if (Channels.failed) OfflineState()
            else LinearProgressIndicator(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), color = Tahoe.Text, trackColor = Tahoe.Glass) }

        // pairing / TV card opens from the TV button
        val activeToken = devState.active()?.token ?: p.getString("token", "").orEmpty()
        if (showTvSettings && host.isNotBlank() && activeToken.isNotEmpty()) {
            TvSettingsSheet(host, activeToken) { showTvSettings = false }
        }
        if (showRecap) {
            RecapSheet { showRecap = false }
        }
        if (showQrScanner) {
            QrCodeScannerDialog(
                onScanned = { qr ->
                    showQrScanner = false
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching { TvLink.pairWithInfo(qr.host, qr.code, lang, android.os.Build.MODEL.orEmpty()) }
                        }
                        res.onSuccess { pr ->
                            Sync.recordPaired(c, qr.host, pr)
                            host = qr.host
                            code = ""
                            paired = true
                            showPair = false
                            if (qr.isSetup) showTvSettings = true
                        }
                        Toast.makeText(c, res.exceptionOrNull()?.message ?: tech.kousozo.tahoetv.core.I18n.get(lang, "pair.connected"), Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { showQrScanner = false },
            )
        }
        if (showDevices) TvDevicesSheet({ showDevices = false }, onScanQr = { showDevices = false; showQrScanner = true }) { pickedHost ->
            host = pickedHost
            showPair = true
        }



        if (paired && !showPair) Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tech.kousozo.tahoetv.core.I18n.get(lang, "home.your_tv"), fontSize = TypeScale.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).a11yHeading())
                if (activeToken.isNotEmpty()) {
                    RoundGlass(Icons.Rounded.Tune, tech.kousozo.tahoetv.core.I18n.get(lang, "tvset.open_full")) { showTvSettings = true }
                    Spacer(Modifier.width(8.dp))
                }
                RoundGlass(Icons.Rounded.Devices, tech.kousozo.tahoetv.core.I18n.get(lang, "connect.devices")) { showDevices = true }
            }
            GlassCard(onClick = { showPair = true }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Tahoe.Good.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Tv, null, tint = Tahoe.Good) }
                    Column(Modifier.weight(1f)) {
                        Text(devState.active()?.name?.ifBlank { null } ?: tech.kousozo.tahoetv.core.I18n.get(lang, "home.connected_tv"), fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold)
                        Text("$host · ${Sync.status.value}", color = Tahoe.Dim, fontSize = TypeScale.Label, fontFamily = Mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    RoundGlass(Icons.Rounded.SettingsRemote, tech.kousozo.tahoetv.core.I18n.get(lang, "nav.remote"), filled = true) { Nav.tab = 2 }
                }
            }
        }
    }
}

/** Where the hero's badge, title and buttons will be, while the channel list loads. */
@Composable
private fun HeroPlaceholder(modifier: Modifier) {
    val a = if (ThemePrefs.reduceMotion) 0.12f else rememberInfiniteTransition(label = "wait").animateFloat(0.07f, 0.16f,
        androidx.compose.animation.core.infiniteRepeatable(tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "wait").value
    @Composable fun bone(w: Float, h: androidx.compose.ui.unit.Dp) = Box(Modifier.fillMaxWidth(w).height(h).clip(RoundedCornerShape(h / 2)).background(Tahoe.Text.copy(alpha = a)))
    Column(modifier.widthIn(max = 520.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) { bone(0.35f, 22.dp); bone(0.85f, 36.dp); bone(0.6f, 18.dp); bone(0.42f, 48.dp) }
}

/** Pairing + notification settings (was the "TV kamu" card). */
@Composable
private fun TvCard(host: String, setHost: (String) -> Unit, paired: Boolean, code: String, setCode: (String) -> Unit, open: Boolean, setOpen: (Boolean) -> Unit,
                   granted: Boolean, notif: Boolean, setNotif: (Boolean) -> Unit, media: Boolean, setMedia: (Boolean) -> Unit,
                   onScanQr: () -> Unit = {}, onPaired: (TvLink.PairResult) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = PhoneRegion.language
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tech.kousozo.tahoetv.core.I18n.get(lang, if (paired) "home.your_tv" else "tv.connect_title"), fontSize = TypeScale.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.a11yHeading())
        if (!paired && !open) {
            // a TV on this Wi-Fi is one tap away, no code and no typing
            TvDiscovery.discovered.take(3).forEach { f ->
                GlassCard(onClick = { CodePair.start(c, f.ip, f.name ?: "ONCE") { setHost(it); setOpen(true) } }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(Icons.Rounded.Tv, null, tint = Tahoe.Accent, modifier = Modifier.size(28.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.name ?: "ONCE", fontSize = TypeScale.Body, fontWeight = FontWeight.Bold)
                            Text(tech.kousozo.tahoetv.core.I18n.get(lang, "link.found_tv") + " · " + tech.kousozo.tahoetv.core.I18n.get(lang, "remote.tap_connect"), color = Tahoe.Dim, fontSize = TypeScale.Label)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Tahoe.Faint)
                    }
                }
            }
            // first visit: the two things people come for, in words
            val connect = @Composable {
                GlassCard {
                    Text(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.connect_desc"), color = Tahoe.Dim, fontSize = TypeScale.Label, lineHeight = 18.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SecondaryButton(tech.kousozo.tahoetv.core.I18n.get(lang, "profile.connect_tv"), Icons.Rounded.Tv) { Nav.page = "connect" } }
                        RoundGlass(Icons.Rounded.QrCodeScanner, tech.kousozo.tahoetv.core.I18n.get(lang, "qr.scan_btn"), size = 50.dp) { onScanQr() }
                    }
                }
            }
            if (!BuildConfig.TV_INSTALL) connect() else TwoColumns(spacing = 12.dp, left = {
                GlassCard {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { Nav.page = "setup" }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        TvArt(TvScene.Done, width = 104.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.install_on_tv"), color = Tahoe.Text, fontSize = TypeScale.Body, fontWeight = FontWeight.Bold)
                            Text(tech.kousozo.tahoetv.core.I18n.get(lang, "home.install_sub"), color = Tahoe.Dim, fontSize = TypeScale.Label, lineHeight = 18.sp)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Tahoe.Faint)
                    }
                }
            }, right = { connect() })
            return@Column
        }
        GlassCard {
            Text(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.pair_hint"), color = Tahoe.Dim, fontSize = TypeScale.Label)
            RoundGlass(Icons.Rounded.QrCodeScanner, tech.kousozo.tahoetv.core.I18n.get(lang, "qr.scan_btn")) { onScanQr() }
            Field(host, setHost, tech.kousozo.tahoetv.core.I18n.get(lang, "tv.host_hint"), KeyboardType.Uri)
            Field(code, { if (it.length <= 6) setCode(it.filter(Char::isDigit)) }, tech.kousozo.tahoetv.core.I18n.get(lang, "tv.code_hint"), KeyboardType.NumberPassword)
            PrimaryButton(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.connect"), enabled = host.isNotBlank() && code.length == 6, icon = Icons.Rounded.Link) {
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        runCatching { TvLink.pairWithInfo(host.trim(), code, lang, android.os.Build.MODEL.orEmpty()) }
                    }
                    r.onSuccess(onPaired)
                    Toast.makeText(c, r.exceptionOrNull()?.message ?: tech.kousozo.tahoetv.core.I18n.get(lang, "tv.connected_toast"), Toast.LENGTH_SHORT).show()
                }
            }
            HorizontalDivider(color = Tahoe.Stroke)
            if (!granted) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.notif_needed"), Modifier.weight(1f), fontSize = TypeScale.Body, color = Tahoe.Dim)
                TextButton({ c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.allow"), color = Tahoe.Text) }
            }
            SwitchRow(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.forward_notifs"), notif, setNotif)
            SwitchRow(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.show_media"), media, setMedia)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (host.isNotBlank()) RoundGlass(Icons.Rounded.SportsEsports, tech.kousozo.tahoetv.core.I18n.get(lang, "tv.open_gamepad")) {
                    c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("http://${host.trim()}:8765/")))
                }
                if (open) RoundGlass(Icons.Rounded.Close, tech.kousozo.tahoetv.core.I18n.get(lang, "tv.close")) { setOpen(false) }
            }
        }
    }
}

/** Artwork for a channel: a real photo of the show on now (when the web has one), else the channel's colour as a deep gradient;
 *  the logo (playlist, Wikipedia or web) sits on a white tile. */
@Composable
fun ChannelArt(e: LocalTv.Entry, modifier: Modifier, logoScale: Float = 1f, logoTop: androidx.compose.ui.unit.Dp? = null, programme: String? = null,
               logoEnd: androidx.compose.ui.unit.Dp? = null) {
    val logo = rememberChannelLogo(e)
    val snapshot = rememberSnapshot(e)
    val photo = snapshot ?: rememberProgrammePhoto(e, programme)
    val tint = logo?.let { dominantColor(it) } ?: categoryTint(e.category)
    Box(modifier.background(Brush.linearGradient(listOf(tint.copy(alpha = 0.95f), Color(Brand.LAKE_DEEP), Tahoe.Stage))),
        contentAlignment = if (logoEnd != null) Alignment.CenterEnd else if (logoTop != null) Alignment.TopCenter else Alignment.Center) {
        androidx.compose.animation.AnimatedVisibility(photo != null, enter = androidx.compose.animation.fadeIn(tween(tech.kousozo.tahoetv.core.Brand.MOTION_SLOW)),
            exit = androidx.compose.animation.fadeOut(tween(200)), modifier = Modifier.matchParentSize()) {
            if (photo != null) Box(Modifier.fillMaxSize()) {
                Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.35f)))))
            }
        }
        // with a photo the logo shrinks into a small badge so the picture is the star
        val size = if (photo != null) 0.5f else logoScale
        val tileMod = if (photo != null) Modifier.align(Alignment.BottomEnd).padding(12.dp) else if (logoEnd != null) Modifier.padding(end = logoEnd) else if (logoTop != null) Modifier.padding(top = logoTop) else Modifier
        Box(tileMod.size(132.dp * size, 88.dp * size).clip(RoundedCornerShape(18.dp * size.coerceAtLeast(0.6f))).background(logoTile(logo)), contentAlignment = Alignment.Center) {
            if (logo != null) Image(logo, null, Modifier.padding(16.dp * size).fillMaxSize(), contentScale = ContentScale.Fit)
            else Text(e.name.take(3).uppercase(), color = Color(Brand.CANVAS), fontSize = (22 * size).sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Figma "Channel Card" (280 × 158 artwork): LIVE badge, channel name, programme progress; title and "category · N min left" below. */
@Composable
fun ChannelCard(e: LocalTv.Entry, now: Instant, modifier: Modifier = Modifier) {
    val lang = PhoneRegion.language
    val prog = nowOn(Channels.epg, e, now)
    val playingHere = Playback.entry?.channel?.url == e.channel.url
    Column(
        modifier.width(280.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button) { Nav.play(e) }
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(280.dp, 158.dp)
                .clip(RoundedCornerShape(18.dp))
                .then(
                    when {
                        playingHere -> Modifier.border(2.dp, Tahoe.Accent, RoundedCornerShape(18.dp))
                        ThemePrefs.highContrast -> Modifier.border(2.dp, Tahoe.Stroke, RoundedCornerShape(18.dp))
                        else -> Modifier
                    }
                ),
        ) {
            ChannelArt(e, Modifier.fillMaxSize(), logoScale = 0.62f, programme = prog?.title)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                LiveBadge()
                if (playingHere) {
                    Row(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .border(1.dp, Tahoe.Accent.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        NowPlayingIndicator(playing = !Playback.paused)
                        Text(tech.kousozo.tahoetv.core.I18n.get(lang, "live.badge_playing"), color = Tahoe.Accent, fontSize = TypeScale.Caption, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(e.name, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 16.dp), color = Color.White, fontSize = TypeScale.Headline, lineHeight = 25.sp,
                letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val frac = prog?.let { (now.epochSecond - it.start.epochSecond).toFloat() / maxOf(1L, it.stop.epochSecond - it.start.epochSecond) } ?: 0f
            KeepLtr {
                ProgressBar(if (prog != null) frac else 0f, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth())
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(prog?.title ?: e.name, fontSize = TypeScale.Body, lineHeight = 23.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val left = prog?.let { java.time.Duration.between(now, it.stop).toMinutes().coerceAtLeast(0) }
            Text(e.category.label(lang) + (left?.let { " · " + tech.kousozo.tahoetv.core.I18n.get(lang, "tv.cc_min_left", it.toString()) } ?: " · LIVE"),
                fontSize = TypeScale.Body, lineHeight = 18.sp, letterSpacing = 0.14.sp, color = Tahoe.Dim, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/** Section of channel cards with a "Lihat semua" link (Figma "Continue watching"). */
@Composable
private fun CardShelf(title: String, items: List<LocalTv.Entry>, now: Instant, onAll: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val lang = PhoneRegion.language
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).a11yHeading(), fontSize = TypeScale.Headline, lineHeight = 25.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onAll)
                .semantics { contentDescription = tech.kousozo.tahoetv.core.I18n.get(lang, "home.see_all_fmt", title) }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(tech.kousozo.tahoetv.core.I18n.get(lang, "home.see_all"),
                color = Tahoe.Dim, fontSize = TypeScale.Body, letterSpacing = 0.14.sp, fontWeight = FontWeight.Medium)
        }
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items, key = { it.channel.url }) { e -> ChannelCard(e, now) }
    }
}

@Composable
private fun SectionHeader(title: String, onAll: () -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(title, fontSize = TypeScale.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.a11yHeading())
    IconButton(onClick = onAll, modifier = Modifier.size(48.dp)) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, tech.kousozo.tahoetv.core.I18n.get(PhoneRegion.language, "home.see_all_fmt", title), tint = Tahoe.Dim,
            modifier = Modifier.size(22.dp))
    }
}

/** Tinted glass card for a category: icon, LIVE badge, label, channel count. Opens TV Live filtered to it. */
@Composable
fun CategoryCard(k: LocalTv.Category, count: Int, modifier: Modifier, big: Boolean = false) {
    val lang = PhoneRegion.language
    val tint = categoryTint(k)
    Box(modifier.clip(RoundedCornerShape(22.dp))
        .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.30f), Color(0xFF0C0E14))))
        .border(1.dp, Brush.verticalGradient(listOf(tint.copy(alpha = 0.55f), Color.White.copy(alpha = 0.04f))), RoundedCornerShape(22.dp))
        .clickable { Nav.category(k) }.padding(16.dp)) {
        Text("● LIVE", Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(6.dp)).background(LiveFill).padding(horizontal = 8.dp, vertical = 2.dp),
            color = Color.White, fontSize = TypeScale.Caption, fontWeight = FontWeight.Bold)
        Icon(categoryIcon(k), null, tint = tint, modifier = Modifier.align(if (big) Alignment.Center else Alignment.TopEnd).size(if (big) 64.dp else 26.dp))
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(k.label(lang), fontSize = if (big) TypeScale.Headline else TypeScale.Body, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tech.kousozo.tahoetv.core.I18n.get(lang, "home.channel_count", count), fontSize = TypeScale.Label, color = tint, fontWeight = FontWeight.SemiBold)
        }
    }
}

fun categoryIcon(k: LocalTv.Category?): ImageVector = when (k?.name) {
    null -> Icons.Rounded.GridView; "Near" -> Icons.Rounded.Place; "National" -> Icons.Rounded.Flag; "Tvri" -> Icons.Rounded.CellTower
    "Local" -> Icons.Rounded.LocationCity; "News" -> Icons.Rounded.Newspaper; "Religious" -> Icons.Rounded.Mosque; "Kids" -> Icons.Rounded.ChildCare
    "Sports" -> Icons.Rounded.SportsSoccer; "Movies" -> Icons.Rounded.Movie; "Entertainment" -> Icons.Rounded.TheaterComedy
    "Documentary" -> Icons.Rounded.Public; "Music" -> Icons.Rounded.MusicNote; "Lifestyle" -> Icons.Rounded.Restaurant; "Vod" -> Icons.Rounded.VideoLibrary
    else -> Icons.Rounded.LiveTv
}

/** Every tint is a shade around the brand accent so the grid stays one family. */
fun categoryTint(k: LocalTv.Category): Color = Color(Brand.CATEGORY_TINTS[k.ordinal % Brand.CATEGORY_TINTS.size])

/** Bottom sheet listing saved paired TVs (switch active / rename / forget) and mDNS-discovered receivers (#88, #37). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvDevicesSheet(onDismiss: () -> Unit, onScanQr: (() -> Unit)? = null, onPickUnpaired: (String) -> Unit) {
    val c = LocalContext.current
    val lang = PhoneRegion.language
    LaunchedEffect(Unit) { TvDiscovery.start(c) }
    var state by remember(Pairing.tick) { mutableStateOf(Sync.devices(c)) }
    var renaming by remember { mutableStateOf<tech.kousozo.tahoetv.core.PairedDevices.Device?>(null) }
    var renameText by remember { mutableStateOf("") }

    renaming?.let { dev ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(tech.kousozo.tahoetv.core.I18n.get(lang, "connect.rename")) },
            text = { Field(renameText, { renameText = it }, dev.name) },
            confirmButton = {
                TextButton({
                    val updated = state.rename(dev.id, renameText)
                    state = updated
                    Sync.saveDevices(c, updated)
                    renaming = null
                }) { Text(tech.kousozo.tahoetv.core.I18n.get(lang, "connect.rename"), color = Tahoe.Accent) }
            },
            dismissButton = {
                TextButton({ renaming = null }) { Text(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.close"), color = Tahoe.Dim) }
            },
        )
    }

    ModalBottomSheet(onDismiss, containerColor = Tahoe.Surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tech.kousozo.tahoetv.core.I18n.get(lang, "connect.devices"), fontSize = TypeScale.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).a11yHeading())
                if (onScanQr != null) RoundGlass(Icons.Rounded.QrCodeScanner, tech.kousozo.tahoetv.core.I18n.get(lang, "qr.scan_btn"), onClick = onScanQr)
            }
            state.devices.forEach { d ->
                val isActive = state.active()?.id == d.id
                GlassCard(onClick = {
                    val updated = state.select(d.id)
                    state = updated
                    Sync.saveDevices(c, updated)
                    onDismiss()
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Tv, null, tint = if (isActive) Tahoe.Good else Tahoe.Dim, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.name, fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(d.host + if (isActive) " · ${tech.kousozo.tahoetv.core.I18n.get(lang, "connect.active")}" else "",
                                color = if (isActive) Tahoe.Good else Tahoe.Dim, fontSize = TypeScale.Label, fontFamily = Mono)
                        }
                        IconButton({ renameText = d.name; renaming = d }) {
                            Icon(Icons.Rounded.Edit, tech.kousozo.tahoetv.core.I18n.get(lang, "connect.rename"), tint = Tahoe.Dim)
                        }
                        IconButton({
                            val updated = state.remove(d.id)
                            state = updated
                            Sync.saveDevices(c, updated)
                        }) {
                            Icon(Icons.Rounded.DeleteOutline, tech.kousozo.tahoetv.core.I18n.get(lang, "connect.forget"), tint = Tahoe.Bad)
                        }
                    }
                }
            }
            val knownHosts = state.devices.mapTo(HashSet()) { it.host }
            val extra = TvDiscovery.discovered.filter { it.ip !in knownHosts }
            if (extra.isNotEmpty()) {
                Text(tech.kousozo.tahoetv.core.I18n.get(lang, "connect.discovered"), fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold, color = Tahoe.Dim, modifier = Modifier.padding(top = 8.dp))
                extra.forEach { f ->
                    GlassCard(onClick = { CodePair.start(c, f.ip, f.name ?: "ONCE") { ip -> onPickUnpaired(ip) }; onDismiss() }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.WifiFind, null, tint = Tahoe.Accent, modifier = Modifier.size(20.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.name ?: "ONCE", fontSize = TypeScale.Body, fontWeight = FontWeight.Medium)
                                Text(f.ip, color = Tahoe.Dim, fontSize = TypeScale.Label, fontFamily = Mono)
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Tahoe.Dim)
                        }
                    }
                }
            }
        }
    }
}

/** Theme, high contrast, reduced motion and live preview; saved in the "ui" preferences (#41). */
object AppearancePrefs {
    fun load(c: android.content.Context) {
        val p = c.getSharedPreferences("ui", 0)
        ThemePrefs.mode = tech.kousozo.tahoetv.core.Theme.Mode.of(p.getString("theme", null))
        ThemePrefs.highContrast = p.getBoolean("high_contrast", false)
        val osNoAnim = runCatching { android.provider.Settings.Global.getFloat(c.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
        ThemePrefs.reduceMotion = p.getBoolean("reduce_motion", false) || osNoAnim
        MobileLivePreview.enabled = p.getBoolean("live_preview", true)
        MobileLivePreview.allowCellular = p.getBoolean("preview_cellular", false)
    }
    fun save(c: android.content.Context) = c.getSharedPreferences("ui", 0).edit()
        .putString("theme", ThemePrefs.mode.name)
        .putBoolean("high_contrast", ThemePrefs.highContrast)
        .putBoolean("reduce_motion", ThemePrefs.reduceMotion)
        .putBoolean("live_preview", MobileLivePreview.enabled)
        .putBoolean("preview_cellular", MobileLivePreview.allowCellular)
        .apply()
}

@Composable
internal fun AppearanceCard() {
    val c = LocalContext.current
    val lang = PhoneRegion.language
    fun t(k: String) = tech.kousozo.tahoetv.core.I18n.get(lang, k)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t("ui.appearance"), fontSize = TypeScale.Headline, fontWeight = FontWeight.Bold)
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(tech.kousozo.tahoetv.core.Theme.Mode.SYSTEM to "ui.theme_system", tech.kousozo.tahoetv.core.Theme.Mode.DARK to "ui.theme_dark",
                    tech.kousozo.tahoetv.core.Theme.Mode.LIGHT to "ui.theme_light").forEach { (m, k) ->
                    androidx.compose.material3.FilterChip(ThemePrefs.mode == m, { ThemePrefs.mode = m; AppearancePrefs.save(c) }, { Text(t(k)) },
                        Modifier.heightIn(min = 48.dp))
                }
            }
            SwitchRow(t("ui.high_contrast"), ThemePrefs.highContrast) { ThemePrefs.highContrast = it; AppearancePrefs.save(c) }
            SwitchRow(t("ui.reduce_motion"), ThemePrefs.reduceMotion) { ThemePrefs.reduceMotion = it; AppearancePrefs.save(c) }
        }
        // extra channel languages (#71): iptv-org per-language playlists on top of the chosen countries
        Text(t("ui.channel_languages"), fontSize = TypeScale.Headline, fontWeight = FontWeight.Bold)
        GlassCard {
            Text(t("ui.channel_languages_sub"), color = Tahoe.Dim, fontSize = TypeScale.Label)
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val v = PhoneRegion.viewer
                tech.kousozo.tahoetv.core.Region.channelLanguages().forEach { l ->
                    val on = l in v.channelLanguages
                    val name = java.util.Locale.forLanguageTag(l).let { it.getDisplayLanguage(it) }.ifBlank { l }
                    androidx.compose.material3.FilterChip(on, {
                        PhoneRegion.save(c, v.copy(channelLanguages = if (on) v.channelLanguages - l else v.channelLanguages + l))
                    }, { Text(name) }, Modifier.heightIn(min = 48.dp))
                }
            }
        }
    }
}

/** Standalone AnimatedVisibility helper outside RowScope/ColumnScope to avoid implicit receiver ambiguity. */
@Composable
private fun OverlayVisibility(
    visible: Boolean,
    enter: androidx.compose.animation.EnterTransition,
    exit: androidx.compose.animation.ExitTransition,
    content: @Composable androidx.compose.animation.AnimatedVisibilityScope.() -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = enter, exit = exit, content = content)
}

/** Region & language (moved from Beranda to Pengaturan, #179): reopens the first-run setup. */
@Composable
internal fun RegionCard() {
    val lang = PhoneRegion.language
    GlassCard(onClick = { Playback.stop(); PhoneRegion.reset() }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(tech.kousozo.tahoetv.core.Region.flag(PhoneRegion.code), fontSize = TypeScale.Title)
            Column(Modifier.weight(1f)) {
                Text(tech.kousozo.tahoetv.core.I18n.get(lang, "home.region_language"), fontSize = TypeScale.Body, fontWeight = FontWeight.SemiBold)
                Text(tech.kousozo.tahoetv.core.Region.name(PhoneRegion.code, lang) + " · " +
                    (tech.kousozo.tahoetv.core.OnboardingText.LANGUAGE_NAMES[lang] ?: lang) +
                    " · " + PhoneRegion.viewer.countries.let { l -> l.take(5).joinToString(" ") { tech.kousozo.tahoetv.core.Region.flag(it) } + if (l.size > 5) " +${l.size - 5}" else "" },
                    color = Tahoe.Dim, fontSize = TypeScale.Label, maxLines = 1)
            }
            RoundGlass(Icons.Rounded.SwapHoriz, tech.kousozo.tahoetv.core.I18n.get(lang, "home.change")) { Playback.stop(); PhoneRegion.reset() }
        }
    }
}
