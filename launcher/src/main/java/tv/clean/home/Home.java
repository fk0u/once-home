package tv.clean.home;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.*;
import android.content.pm.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.input.InputManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.widget.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.ControlPlane;
import tech.kousozo.tahoetv.core.DockGrid;

/** ONCE home, tvOS 26 style: full-bleed editorial hero, top bar chips, macOS-style dock with magnification,
 *  Launchpad (games shelf + all apps), sheets (weather, prayer, control center, assistant, pairing).
 *  Focus is a model driven by our own key handling: row -1 = top bar chips, row 0 = dock, row >= 1 = Launchpad rows. */
public class Home extends Activity implements tv.clean.home.theme.Host {
    static Home live;
    final RemoteController remote = new RemoteController(this);

    static final class App {
        String pkg, label; Drawable banner; Intent launch; int color; boolean system, game;
        boolean icon; // banner is a square app icon (Mac look), drawn on its own transparent corners
        Drawable card; // Material Flow's app row: the real TV banner, or one drawn in the app's own colours
        Drawable own; // the app's own TV banner, null without one
        Drawable real; // the same, or the pack's while the app wears it: kept when a look redraws [banner] (Material Flow's brand pills)
        boolean builtin; // Music / Karkade, installed or not
        boolean port; // one of the TV's own HDMI or AV ports, not an app: [pkg] is HomeDock.PORT and the input's id
        AppInstaller.App module; // a built-in module (Music, Karkade) that is not installed yet: dimmed, OK installs it
    }

    final Handler ui = new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    int W, H, dockSize, cols, rawCols;
    float padLeft, padTop;
    float M, tileW, tileH, gap, padTileW, padTileH, padGap, padStep;
    FrameLayout root, dockLayer, pad, padRowsView;
    Hero hero;
    View dockBand, padScrim, transition;
    TextView greeting, clock, tooltip, padTitle, padSub;
    LinearLayout chips;
    final List<LinearLayout> chipViews = new ArrayList<>();
    LinearLayout heroAction; ImageView heroActionIcon; TextView heroActionText;
    final List<Runnable> chipActions = new ArrayList<>();
    final List<App> dock = new ArrayList<>(), all = new ArrayList<>();
    final List<Tile> dockTiles = new ArrayList<>();
    final List<List<App>> padRows = new ArrayList<>();
    final List<List<Tile>> padTiles = new ArrayList<>();
    final List<Float> padRowTop = new ArrayList<>();
    // Focus rows: -2 top bar chips, -1 hero action button, 0 dock, >= 1 Launchpad rows.
    int row = 0, col = 0, lastDockCol = 0, chipCol = 0, firstPadRow = 1;
    /** True from entering a profile until the first D-pad press: the home shows the date and weather, no app is chosen. */
    boolean idle = true;
    int lastPadRow = 1, lastPadCol = 0, lastStripCol = 0; // D1: where focus was in the launchpad and the "on now" strip
    Tile focused;
    Sheet sheet; View sheetView;
    Lock.Profiles profiles; // boot "who's watching" screen
    JSONObject weather, phoneMedia;
    long phoneMediaAt; // elapsedRealtime when the phone last said where its song is
    String launchedKidsAppLabel;
    long launchedKidsAtMs;
    List<Trending.Video> trending = new ArrayList<>(), netflix = new ArrayList<>(), served = new ArrayList<>();
    int trendIndex;
    Companion companion;
    boolean gamepad, pendingCenterKey;
    AutoCloseable pushStream;
    long bootStartMs;
    BroadcastReceiver timeTickReceiver, packageReceiver;
    private HdmiWatch hdmi;
    InputManager.InputDeviceListener inputListener;

    // ---------------------------------------------------------------- lifecycle

    private static boolean redrawing;
    /** Our own redraw after a change of look: the same person is still watching, so nobody is asked who it is. */
    @Override public void recreate() {
        redrawing = profiles == null;
        View open = sheetView != null ? sheetView : left;
        if (!(open instanceof Pengaturan)) for (View v : under) if (v instanceof Pengaturan) { open = v; break; }
        if (open instanceof Pengaturan) ((Pengaturan) open).again(); // changed from Settings: Settings opens again
        super.recreate();
    }

    @Override protected void onCreate(Bundle b) {
        if (Rescue.needed(this)) { super.onCreate(b); startActivity(new Intent(this, Rescue.class)); finish(); return; } // kept closing: a plain page instead of a black screen
        Ui.applyTheme(this); // accent, focus ring and corner radius of the chosen look, for every screen
        if (Skin.on(this) == null) GlassDrawable.skin(skinFor(this)); // only the default tvOS look is liquid glass; the others (and Lite) draw flat
        super.onCreate(b);
        Foreground.watch(this);
        Logos.init(getCacheDir());
        bootStartMs = android.os.SystemClock.elapsedRealtime();
        if (TvGuard.blockIfNotTv(this)) return;
        Diag.install(this);
        DeviceProfiler.refresh(this);
        live = this;
        Cfg.p(this); // runtime settings from the phone setup app
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        if (PushHelper.isTv(this)) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && !PushHelper.isTv(this)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("asked_notif", false)) {
            prefs.edit().putBoolean("asked_notif", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 901);
        }
        PushHelper.scheduleBackgroundPoll(this);
        if (Cfg.p(this).getBoolean("crash_reports", true)) ControlPlane.flushCrash(PushHelper.profile(this)); // the last run's crash, once
        if (Cfg.p(this).getBoolean("crash_reports", true)) ExitReports.flush(this, PushHelper.profile(this)); // freezes / native crashes, Android 11+
        PushHelper.shareActivity(this);
        pushStream = ControlPlane.startPushStream(getFilesDir(), PushHelper.profile(this), new ControlPlane.PushListener() {
            @Override public void onNotification(ControlPlane.PushNotification n) {
                PushHelper.showSystemNotification(Home.this, n);
                ui.post(() -> {
                    PushHelper.showInAppBanner(Home.this, "ONCE", n.getTitle(), n.getBody());
                    if (n.getForceModal() && !n.getActionUrl().isEmpty()) {
                        About.dailyCheck(Home.this);
                    }
                });
            }
            @Override public void onPolicyUpdated(ControlPlane.UpdatePolicy policy, ControlPlane.ChannelOverrides overrides) {
                if (policy.getForceModal() || policy.getMinVersionCode() > tech.kousozo.tahoetv.core.TahoeVersion.VERSION_CODE) {
                    ui.post(() -> About.dailyCheck(Home.this));
                }
            }
        });
        About.dailyCheck(this);
        Live.fetch(this, l -> { if ((contentFirst(this) || first != null) && hero != null && !isDestroyed()) renderHero(); }, e -> {}, () -> {}); // load channels + check every server now, so Live TV starts instantly (content first lays them out as they come)
        dockSize = Math.max(4, Math.min(7, getResources().getInteger(R.integer.dock_size)));
        rawCols = Math.max(4, Math.min(7, getResources().getInteger(R.integer.columns)));
        cols = DockGrid.effectiveCols(rawCols, TvViewer.simpleMode(this));
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        Ui.direction(root);
        setContentView(root);
        root.post(() -> {
            W = root.getWidth(); H = root.getHeight();
            if (W <= 0 || H <= 0) { // started behind another app or with the screen off: not laid out yet, and 0 crashed the wallpaper and the shelf (v4.0.7)
                android.util.DisplayMetrics dm = getResources().getDisplayMetrics(); W = dm.widthPixels; H = dm.heightPixels;
            }
            build();
            tech.kousozo.tahoetv.core.DeviceProfile.recordStartupMs(android.os.SystemClock.elapsedRealtime() - bootStartMs);
            loadApps();
            hero.showWall(false);
            refreshData(false);
            companion = new Companion(this, remote);
            companion.startAll();
            SystemRemote.get(this); // its key takes a slow TV a second or two: made now, not while a phone waits
            if ("cast".equals(getIntent().getStringExtra("open_for"))) { getIntent().removeExtra("open_for"); openCast(); } // the ONCE Cast app started this Home
        });
        timeTickReceiver = new BroadcastReceiver() { public void onReceive(Context c, Intent i) { tick(); Reminder.checkFilms(Home.this); RemoteWatch.minute(Home.this); } }; // looks once a day, however long the TV stays on Home
        registerReceiver(timeTickReceiver, new IntentFilter(Intent.ACTION_TIME_TICK));
        IntentFilter pf = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED); pf.addAction(Intent.ACTION_PACKAGE_CHANGED); pf.addDataScheme("package");
        packageReceiver = new BroadcastReceiver() { public void onReceive(Context c, Intent i) { ui.removeCallbacks(reload); ui.postDelayed(reload, 2000); } };
        registerReceiver(packageReceiver, pf);
        hdmi = HdmiWatch.start(this);
        inputListener = new InputManager.InputDeviceListener() {
            public void onInputDeviceAdded(int id) { checkGamepad(); }
            public void onInputDeviceRemoved(int id) { held = 0; checkGamepad(); } // a phone that drops out never says it let go
            public void onInputDeviceChanged(int id) {}
        };
        InputManager im = (InputManager) getSystemService(INPUT_SERVICE);
        if (im != null) im.registerInputDeviceListener(inputListener, ui);
    }

    final Runnable reload = () -> HomeDock.loadApps(this);

    private boolean warming;
    /** Loads just the channel list in the background (once) so the hero has channels to preview before Live TV was ever opened. */
    void warmChannels() {
        if (warming || (Live.cached != null && !Live.cached.isEmpty())) return;
        warming = true;
        Live.fetch(this, true, l -> {
            warming = false;
            if (!isFinishing() && !isDestroyed() && sheet == null && profiles == null && row <= 0) render(false);
            if (mediaHome != null) onDark(mediaHome::refresh);
            if ((contentFirst(this) || first != null) && !isFinishing() && !isDestroyed()) renderHero();
            if (Bola.first(this) && !Cfg.lite(this) && Live.epg == null) ui.postDelayed(this::warmGuide, 5000);
        }, e -> { }, () -> warming = false);
    }

    /** Football first: the guide knows which channel has each match on Home. Read once, after Home has settled; not in Lite. */
    private void warmGuide() {
        if (isDestroyed() || Live.epg != null) return;
        Live.fetch(this, false, l -> {}, e -> { if (!isDestroyed() && sheet == null && profiles == null) render(false); }, () -> {});
    }

    private boolean resumed;
    boolean isResumedNow() { return resumed; }

    /** The live picture (and its sound) may play only while the home screen is in front, set up, and past the profile picker. */
    boolean previewAllowed() { return resumed && TvViewer.done(this) && profiles == null; }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (!TvGuard.isAndroidTv(this)) return;
        if (LiveTv.made != null) LiveTv.made.finishAndRemoveTask(); // the Home button left it behind in its own task: let go of its player and memory
        updateFocusBlocking();
        Acct.checkHandoff(this, this::buildChips);
        // first run (#77): onboarding until it's done, also after Home was pressed in the middle of it
        if (!TvViewer.done(this) && Onboarding.open == null && !prefs.getBoolean("must_update", false)) startActivity(new android.content.Intent(this, Onboarding.class)); // a pending fix release comes first
        if (hero == null) return;
        HomeDock.flushKidsAppUsage(this);
        awake(); tick(); checkGamepad(); markRunning();
        warmChannels();
        DefaultHome.back(this);
        if (classicTv) ui.postDelayed(() -> { if (resumed && classicTv) classicPlay(); }, 300); // onPause stopped the TV: pick the channel up again
        if (TvViewer.done(this) && profiles == null && sheet == null) ui.postDelayed(() -> { if (resumed && sheet == null && profiles == null) DefaultHome.maybeAskOnce(this); }, 4000);
        if (kids()) HomeSettingsBridge.enforceKidsAllowance(this);
        if (transition != null) { // coming back from an app: shrink launch overlay back to its tile, or fade if gone
            View t = transition; transition = null;
            LaunchOverlay ov = launchOverlay; launchOverlay = null;
            if (Ui.motion(this) == 0 || t.getAlpha() == 0f) { // reduced motion, or Home never stopped (a dialog-style app): nothing to shrink
                if (ov != null) ov.cancelAnim();
                t.setLayerType(View.LAYER_TYPE_NONE, null);
                root.removeView(t);
            } else {
                Tile from = ov != null ? ov.tileRef.get() : null;
                boolean tileAlive = from != null && from.image != null
                        && from.image.isAttachedToWindow() && from.image.isShown()
                        && from.image.getWidth() > 0 && from.image.getHeight() > 0;
                if (tileAlive) {
                    from.image.getLocationInWindow(launchLoc);
                    if (launchLoc[0] + ov.tileW > 0f && launchLoc[0] < W
                            && launchLoc[1] + ov.tileH > 0f && launchLoc[1] < H) {
                        ov.setTileLocation(launchLoc[0], launchLoc[1]);
                    } else {
                        tileAlive = false;
                    }
                }
                if (tileAlive) {
                    ov.startReturn(Ui.dur(this, RETURN_MS), () -> root.removeView(t));
                } else {
                    if (ov != null) ov.cancelAnim();
                    t.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                    t.animate().alpha(0f).setDuration(Ui.fade(this, Ui.MED)).withEndAction(() -> {
                        t.setLayerType(View.LAYER_TYPE_NONE, null);
                        root.removeView(t);
                    }).start();
                    dockLayer.setTranslationY(Ui.dp(this, 24)); dockLayer.setAlpha(0f);
                    dockLayer.animate().translationY(0f).alpha(1f).setDuration(Ui.fade(this, Ui.SLOW)).setInterpolator(Ui.out()).start();
                }
            }
        }
        refreshData(false);
        Lean.reap(this); // the app the viewer just left: suspend it
        if (mediaHome != null && mediaHome.getVisibility() == View.VISIBLE) mediaHome.onOpened(); // clock + greeting are for now
        if (previewAllowed()) { renderHero(); classicAuto(0); } // back from onboarding or an app: the live picture starts again
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Lean.trim(this, level);
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) tech.kousozo.tahoetv.core.DiagLog.add("app", "memori menipis (level " + level + ") · " + Lean.mem());
    }

    @Override protected void onStop() {
        super.onStop();
        Rescue.hidden(this, TvViewer.done(this));
        if (hero != null) hero.releasePreview(); // behind an app: give the video decoder and its buffers back (1 GB sticks)
        // Home is hidden now: the launch overlay becomes the app's card, ready to shrink back into its tile on return
        if (launchOverlay != null && transition != null) transition.setAlpha(1f);
    }

    @Override protected void onPause() {
        resumed = false;
        if (hero != null) hero.stopPreview();
        ui.removeCallbacks(quiet); ui.removeCallbacks(secondTick); ui.removeCallbacks(trendTick); // no clock or carousel redraws behind an app
        if (mediaHome != null) mediaHome.pause(); // behind an app or LiveTv: no clock/greeting work off screen
        super.onPause();
    }

    @Override protected void onDestroy() {
        Live.leaveGuide(this);
        if (sheet != null) sheet.onClose(); // what a page listens to ends with it
        if (timeTickReceiver != null) { try { unregisterReceiver(timeTickReceiver); } catch (IllegalArgumentException ignored) {} timeTickReceiver = null; }
        if (hdmi != null) { hdmi.stop(); hdmi = null; }
        if (packageReceiver != null) { try { unregisterReceiver(packageReceiver); } catch (IllegalArgumentException ignored) {} packageReceiver = null; }
        if (inputListener != null) {
            InputManager im = (InputManager) getSystemService(INPUT_SERVICE);
            if (im != null) { try { im.unregisterInputDeviceListener(inputListener); } catch (IllegalArgumentException ignored) {} }
            inputListener = null;
        }
        ui.removeCallbacksAndMessages(null);
        if (hero != null) hero.releasePreview();
        remote.cancelSleep();
        if (companion != null) companion.stopAll();
        if (pushStream != null) { try { pushStream.close(); } catch (Exception ignored) {} }
        if (live == this) live = null;
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (root != null) {
            root.post(() -> {
                if (root.getWidth() <= 0 || root.getHeight() <= 0) return; // hidden: keep the size it was built with
                W = root.getWidth();
                H = root.getHeight();
                applyLayoutMetrics();
                applyTextScale();
                buildChips();
                loadApps();
            });
        }
    }

    // ---------------------------------------------------------------- layout

    float dp(float v) { return Ui.dp(this, v); }

    FrameLayout.LayoutParams at(float x, float y, float w, float h) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w < 0 ? -2 : (int) w, h < 0 ? -2 : (int) h);
        p.leftMargin = (int) x; p.topMargin = (int) y; return p;
    }

    void build() {
        applyLayoutMetrics();
        hero = new Hero(this, W, Math.max(1, getResources().getInteger(R.integer.wallpaper_minutes)));
        root.addView(hero, new FrameLayout.LayoutParams(-1, -1));
        onDark(() -> mediaHome = new MediaHome(this, W));
        mediaHome.setVisibility(View.INVISIBLE); // shown only while the ONCE Live app is open
        root.addView(mediaHome, new FrameLayout.LayoutParams(-1, -1));

        // Top bar: greeting left, chips + clock right.
        greeting = Ui.eyebrow(this, Ui.TEXT_2);
        if (tv.clean.home.theme.Variant.kids(this)) { greeting.setAllCaps(false); greeting.setLetterSpacing(0); greeting.setTextColor(Ui.TEXT); greeting.setTypeface(Ui.font(this, 700)); } // Kids: a big friendly title
        greeting.setMaxLines(1); greeting.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(greeting, at(M, dp(Ui.SAFE_TOP + 12), W * 0.45f, -1)); // never reaches the chips on its right
        chips = new LinearLayout(this); chips.setGravity(Gravity.CENTER_VERTICAL);
        clock = Ui.text(this, 26, 300, Ui.TEXT);
        LinearLayout right = topBar = new LinearLayout(this); right.setGravity(Gravity.CENTER_VERTICAL);
        right.addView(chips);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2); cl.leftMargin = (int) dp(18);
        right.addView(clock, cl);
        FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        rl.topMargin = (int) dp(Ui.SAFE_TOP); rl.rightMargin = (int) M;
        root.addView(right, rl);

        heroAction = new LinearLayout(this); heroAction.setGravity(Gravity.CENTER_VERTICAL);
        heroAction.setPadding((int) dp(16), (int) dp(10), (int) dp(20), (int) dp(10));
        heroAction.setBackground(new GlassDrawable(dp(22), Ui.GLASS, dp(1)));
        heroAction.setClickable(true);
        heroAction.setFocusable(false); heroAction.setFocusableInTouchMode(false);
        heroAction.setOnClickListener(v -> heroActivate());
        heroActionIcon = Ui.icon(this, R.drawable.ic_play, 18, Ui.TEXT);
        heroActionText = Ui.text(this, 15, 600, Ui.TEXT); heroActionText.setPadding((int) dp(10), 0, 0, 0);
        heroAction.addView(heroActionIcon); heroAction.addView(heroActionText);
        LinearLayout.LayoutParams hal = new LinearLayout.LayoutParams(-2, -2); hal.topMargin = (int) dp(22);
        hero.block.addView(heroAction, hal);
        heroAction.setPivotX(0); // tvOS lift grows away from the text edge, not past it
        hero.block.setClipChildren(false); hero.setClipChildren(false);

        // Dock (macOS style): centred glass shelf, tiles magnify toward the focused one.
        applyLayoutMetrics();
        dockLayer = new FrameLayout(this);
        dockLayer.setClipChildren(false); dockLayer.setClipToPadding(false);
        root.setClipChildren(false);
        root.addView(dockLayer, new FrameLayout.LayoutParams(-1, -1));
        dockBand = new View(this);
        dockBand.setBackground(new GlassDrawable(dp(26), 0x52141417, dp(1)));
        dockLayer.addView(dockBand, at(0, 0, 10, 10));
        tooltip = Ui.text(this, 13, 600, Ui.TEXT);
        tooltip.setPadding((int) dp(12), (int) dp(6), (int) dp(12), (int) dp(6));
        tooltip.setBackground(new GlassDrawable(dp(14), Ui.GLASS_STRONG, dp(1)));
        tooltip.setAlpha(0);
        dockLayer.addView(tooltip, new FrameLayout.LayoutParams(-2, -2));

        liveStrip = new LiveStrip(this);
        dockLayer.addView(liveStrip, new FrameLayout.LayoutParams(-2, -2));
        if (FirstHome.wanted(this)) { first = new FirstHome(this); root.addView(first, root.indexOfChild(dockLayer) + 1, new FrameLayout.LayoutParams(-1, -1)); if (tv.clean.home.theme.Variant.light(this) || !contentFirst(this) || Flow.on(this) || Cfg.plain(this)) hero.setScrims(false); } // v1 drafts and Material Flow: the wallpaper as it is
        else if (minimal(this)) { clean = Look.dot(this) ? new NothingHome(this) : new CleanHome(this); root.addView(clean, root.indexOfChild(dockLayer) + 1, new FrameLayout.LayoutParams(-1, -1)); }

        // Launchpad
        padScrim = new View(this);
        if (Flow.on(this)) padScrim.setBackground(Flow.sheet()); else // Material Flow: the apps screen on plum with blobs
        padScrim.setBackgroundColor(macLook(this) ? 0xC70A0A10 : 0xFA050508); // Mac: Launchpad dims the wallpaper instead of hiding it; // near-solid: the launcher home must not show through the Apps screen padScrim.setAlpha(0); padScrim.setVisibility(View.GONE);
        padScrim.setClickable(true);
        padScrim.setFocusable(false); padScrim.setFocusableInTouchMode(false);
        padScrim.setOnClickListener(v -> {
            if (row >= 1) {
                row = 0; col = Math.min(col, Math.max(0, dock.size() - 1));
                render(true);
            }
        });
        root.addView(padScrim, new FrameLayout.LayoutParams(-1, -1));
        pad = new FrameLayout(this); pad.setAlpha(0); pad.setVisibility(View.GONE); pad.setClipChildren(false);
        root.addView(pad, new FrameLayout.LayoutParams(-1, -1));
        padTitle = Ui.text(this, Ui.HEADLINE, 600, Ui.TEXT);
        padTitle.setText(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_apps_title"));
        pad.addView(padTitle, at(112 * (W / 1920f), 64 * (W / 1920f), -1, -1));
        padSub = Ui.text(this, 19, 500, Ui.a(0x9E, Ui.TEXT)); padSub.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 19 * (W / 1920f) * 1.15f);
        padSub.setText(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.apps_hint"));
        pad.addView(padSub, at(112 * (W / 1920f), 128 * (W / 1920f), -1, -1));
        if (Flow.on(this)) { // Material Flow: a small "Apps" kicker, "All apps" big, the hint under it
            float fs = W / 1920f; String lg = TvViewer.get(this).getLanguage();
            TextView kick = Ui.text(this, 26, 500, Flow.TEXT2); kick.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 28 * fs * Ui.textScale(this));
            kick.setText(tech.kousozo.tahoetv.core.I18n.get(lg, "tv.mh_tab_apps"));
            pad.addView(kick, at(108 * fs, 112 * fs, -1, -1));
            padTitle.setText(tech.kousozo.tahoetv.core.I18n.get(lg, "tv.v2_all_apps"));
            padTitle.setTypeface(Ui.font(this, 800));
            padTitle.setLayoutParams(at(104 * fs, 150 * fs, -1, -1)); padSub.setLayoutParams(at(108 * fs, 258 * fs, -1, -1));
        }
        if (macLook(this) && !TvViewer.simpleMode(this)) { // Launchpad: title and hint centred over the grid
            padTitle.setGravity(Gravity.CENTER); padSub.setGravity(Gravity.CENTER);
            padTitle.setLayoutParams(at(0, 64 * (W / 1920f), W, -1)); padSub.setLayoutParams(at(0, 128 * (W / 1920f), W, -1));
        }
        padRowsView = new FrameLayout(this); padRowsView.setClipChildren(false);
        pad.addView(padRowsView, new FrameLayout.LayoutParams(-1, -1));
        applyLayoutMetrics();
        applyTextScale();

        boolean again = redrawing; redrawing = false;
        if (Lock.Profiles.pickerOn(this) && !again) showProfiles(); // boot: "Siapa yang menonton?" only when there is more than one profile
        else { String sp = again ? prefs.getString("profile", "main") : Lock.Profiles.startProfile(this, prefs.getString("profile", "main")); ui.post(() -> { enterProfile(sp); Pengaturan.comeBack(this); }); }
        Splash.show(this, root, () -> {}); // animated start-up, once per launch of the launcher
        buildChips();
        tick();
        updateFocusBlocking();
    }

    /** "Siapa yang menonton?": owner (with last app), guest, kids. Leaving the kids profile takes its PIN; choosing it
     *  the first time creates one. Also opened from Control Center ("Ganti profil"). */
    void showProfiles() {
        if (profiles != null) return;
        themeShow(false);
        closeSheet();
        String[] last = HomeDock.recentApp(this);
        Drawable lastIcon = null;
        if (last != null) try { ApplicationInfo ai = getPackageManager().getApplicationInfo(last[0], 0); lastIcon = ai.loadBanner(getPackageManager()); if (lastIcon == null) lastIcon = ai.loadIcon(getPackageManager()); } catch (Exception ignored) {}
        String current = prefs.getString("profile", "main");
        profiles = new Lock.Profiles(this, last == null || kids() ? null : last[1], lastIcon, current, p -> {
            Runnable go = () -> enterProfile(p);
            String lang = TvViewer.get(this).getLanguage();
            tech.kousozo.tahoetv.core.MathGate.Mode mode = Kids.gateMode(this);
            if (kids() && !p.equals(Kids.PROFILE)) verifyAdult(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_exit_kids"), go);
            else if (p.equals(Kids.PROFILE) && mode != tech.kousozo.tahoetv.core.MathGate.Mode.MATH && !Kids.hasPin(this)) createPin(go, this::closeSheet);
            else go.run();
        });
        root.addView(profiles, new FrameLayout.LayoutParams(-1, -1));
        profiles.start();
        pendingCenterKey = false;
        updateFocusBlocking();
    }

    void enterProfile(String p) {
        closeSheet();
        prefs.edit().putString("profile", p).apply();
        Lock.Profiles v = profiles; profiles = null;
        if (v != null) v.unlock(() -> root.removeView(v));
        pendingCenterKey = false;
        updateFocusBlocking();
        row = 0; idle = true; tick(); buildChips(); loadApps(); hero.refreshWallpaperSettings(); render(false);
        if (mc()) { mediaHome.refresh(); mediaHome.focusFirst(); }
        maybeWhatsNew();
        maybeCheckUpdate();
        classicAuto(0);
        ui.postDelayed(() -> { if (resumed && sheet == null && profiles == null) DefaultHome.maybeAskOnce(this); }, 3000);
    }

    private boolean whatsNewChecked;

    boolean updateAvailable() { return tech.kousozo.tahoetv.core.UpdateSchedule.available(prefs.getString("upd_latest", ""), About.version(this)); }

    /** Asks for the latest release at most once a day; a newer one puts an Update chip on Home. Quiet on any failure. */
    void maybeCheckUpdate() {
        checkVersionPolicy();
        final boolean must = prefs.getBoolean("must_update", false); // a required update is waiting to be shown ("Later" clears this)
        if (kids() && !must) return;
        final long now = System.currentTimeMillis();
        if (!must && !tech.kousozo.tahoetv.core.UpdateSchedule.due(prefs.getLong("upd_checked", 0L), now)) return;
        final String cur = About.version(this);
        Net.bg.execute(() -> {
            try {
                tech.kousozo.tahoetv.core.Updates.Release r = tech.kousozo.tahoetv.core.Updates.latest();
                boolean nu = tech.kousozo.tahoetv.core.Updates.newer(r.getVersion(), cur) && r.hasAnyAsset(About.ASSETS);
                // a fix release (3.8.0 → 3.8.1) is offered even in the middle of onboarding; it can be put off
                boolean force = nu && tech.kousozo.tahoetv.core.ControlPlane.isMandatory(cur, tech.kousozo.tahoetv.core.TahoeVersion.VERSION_CODE, r)
                        && tech.kousozo.tahoetv.core.ControlPlane.shouldShowUpdateModal(getFilesDir(), cur, tech.kousozo.tahoetv.core.TahoeVersion.VERSION_CODE, r); // not within a day of "Later"
                prefs.edit().putLong("upd_checked", now).putString("upd_latest", nu ? r.getVersion() : "").putBoolean("must_update", force || prefs.getBoolean("policy_block", false)).apply(); // never undo an admin block
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    if (force) {
                        if (Onboarding.open != null) Onboarding.open.finish();
                        if (sheet == null) openSheet(new About.UpdateModal(this, r, true));
                    } else if (row != -2 && sheet == null && profiles == null) buildChips(); // not while the chip row is being navigated
                });
            } catch (Exception offline) { /* asked again at the next start */ }
        });
    }

    /** The admin can switch off old versions (minimum / blocked list on once.kousozo.tech): this one then must update.
     *  Asked at every start; offline or no newer release = carry on as usual. */
    void checkVersionPolicy() {
        final String cur = About.version(this);
        Net.bg.execute(() -> {
            tech.kousozo.tahoetv.core.VersionPolicy.Rule rule = tech.kousozo.tahoetv.core.VersionPolicy.fetch("tv");
            boolean block = tech.kousozo.tahoetv.core.VersionPolicy.blocks(rule, cur);
            if (rule != null) prefs.edit().putBoolean("policy_block", block).apply(); // offline keeps the last answer
            if (!block) return;
            try {
                tech.kousozo.tahoetv.core.Updates.Release r = tech.kousozo.tahoetv.core.Updates.latest();
                if (!tech.kousozo.tahoetv.core.Updates.newer(r.getVersion(), cur) || !r.hasAnyAsset(About.ASSETS)) return;
                prefs.edit().putString("upd_latest", r.getVersion()).putBoolean("must_update", true).apply();
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    if (!rule.getMessage().isEmpty()) toast(rule.getMessage());
                    if (Onboarding.open != null) Onboarding.open.finish();
                    if (!(sheet instanceof About.UpdateModal && ((About.UpdateModal) sheet).locked)) { // replaces an ordinary (dismissable) update modal too
                        if (sheet != null) closeSheet();
                        openSheet(new About.UpdateModal(this, r, true, true));
                    }
                });
            } catch (Exception offline) { /* asked again at the next start */ }
        });
    }

    /** After the launcher was updated, show the new version's release notes once (a fresh install just records its version). */
    void maybeWhatsNew() {
        if (whatsNewChecked || kids()) return;
        whatsNewChecked = true;
        final String cur = About.version(this);
        switch (tech.kousozo.tahoetv.core.WhatsNew.decide(prefs.getString("whatsnew_seen", null), cur)) {
            case RECORD_ONLY: prefs.edit().putString("whatsnew_seen", cur).apply(); return;
            case NOTHING: return;
            default: break;
        }
        Net.bg.execute(() -> {
            try {
                tech.kousozo.tahoetv.core.Updates.Release r = tech.kousozo.tahoetv.core.Updates.latest();
                if (!tech.kousozo.tahoetv.core.WhatsNew.notesApply(r.getVersion(), cur)) { prefs.edit().putString("whatsnew_seen", cur).apply(); return; } // no notes for this build
                runOnUiThread(() -> {
                    if (sheet != null || profiles != null) { whatsNewChecked = false; return; } // busy: ask again next time
                    About a = new About(this); a.showReleased(r); openSheet(a);
                });
            } catch (Exception offline) { /* tried again at the next start */ }
        });
    }

    /** New PIN for the kids profile: type it, type it again. */
    void createPin(Runnable ok, Runnable cancel) {
        String lang = TvViewer.get(this).getLanguage();
        openSheet(new ParentalSheets.PinPad(this, tech.kousozo.tahoetv.core.I18n.get(lang, "tv.pin_set_title"),
                tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_pin_create_hint"), (pad, first) ->
                openSheet(new ParentalSheets.PinPad(this, tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_pin_repeat_title"),
                        tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_pin_repeat_hint"), (pad2, again) -> {
                    if (!again.equals(first)) { pad2.fail(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_pin_mismatch")); return; }
                    Kids.setPin(this, first);
                    closeSheet(); ok.run();
                }, () -> { closeSheet(); cancel.run(); })), () -> { closeSheet(); cancel.run(); }));
    }

    /** Verifies adult identity using configured Kids gate mode: PIN, Math challenge, or PIN + Math (#47). */
    void verifyAdult(String title, Runnable ok) {
        tech.kousozo.tahoetv.core.MathGate.Mode mode = Kids.gateMode(this);
        if (mode == tech.kousozo.tahoetv.core.MathGate.Mode.MATH) {
            verifyMath(title, ok);
            return;
        }
        if (!Kids.hasPin(this)) {
            if (mode == tech.kousozo.tahoetv.core.MathGate.Mode.PIN_AND_MATH) verifyMath(title, ok);
            else ok.run();
            return;
        }
        Runnable nextStep = mode == tech.kousozo.tahoetv.core.MathGate.Mode.PIN_AND_MATH ? () -> verifyMath(title, ok) : ok;
        verifyPin(title, nextStep, mode == tech.kousozo.tahoetv.core.MathGate.Mode.PIN);
    }

    /** Adult math challenge sheet with difficulty selection and lockout protection (#47). */
    void verifyMath(String title, Runnable ok) {
        openSheet(new ParentalSheets.MathPad(this, title, Kids.mathDifficulty(this), ok, this::backSheet));
    }

    /** Asks for the kids PIN; [ok] runs only when it's right. Progressive delays slow brute-force guessing. */
    void verifyPin(String title, Runnable ok) { verifyPin(title, ok, true); }

    void verifyPin(String title, Runnable ok, boolean allowMathBackup) {
        String lang = TvViewer.get(this).getLanguage();
        Runnable[] lock = new Runnable[1];
        boolean[] refreshMsg = {true};
        ParentalSheets.PinPad sheet = new ParentalSheets.PinPad(this, title, tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_pin_prompt"), (pad, pin) -> {
            if (Kids.pinLockLeftMs(this) > 0) { refreshMsg[0] = true; lock[0].run(); return; }
            if (Kids.checkPin(this, pin)) { Kids.clearPinBackoff(this); closeSheet(); ok.run(); return; }
            int sec = Kids.recordWrongPin(this);
            pad.fail(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_pin_wait", String.valueOf(sec)));
            refreshMsg[0] = false;
            lock[0].run();
        }, this::backSheet); // cancelled: the screen that asked
        if (allowMathBackup) {
            sheet.withBackup(tech.kousozo.tahoetv.core.I18n.get(lang, "kids.math_backup"), () -> verifyMath(title, ok));
        }
        lock[0] = () -> {
            long left = Kids.pinLockLeftMs(this);
            if (left <= 0) {
                sheet.setEnabled(true); sheet.setAlpha(1f);
                sheet.status(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_pin_prompt"), false);
                return;
            }
            sheet.setEnabled(false); sheet.setAlpha(0.6f);
            if (refreshMsg[0]) {
                long sec = (left + 999) / 1000;
                sheet.status(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_pin_locked", String.valueOf(sec)), true);
            }
            refreshMsg[0] = true;
            ui.postDelayed(() -> {
                if (!sheet.isAttachedToWindow()) return;
                lock[0].run();
            }, Math.min(left, 1000L));
        };
        openSheet(sheet);
        if (Kids.pinLockLeftMs(this) > 0) lock[0].run();
    }

    boolean guest() { return "guest".equals(prefs.getString("profile", "main")); }
    boolean kids() { return Kids.PROFILE.equals(prefs.getString("profile", "main")); }

    int padPerRow = 5;

    void applyLayoutMetrics() {
        boolean simple = TvViewer.simpleMode(this);
        M = dp(56);
        cols = DockGrid.effectiveCols(rawCols, simple);
        String style = style(this);
        boolean compact = "compact".equals(style) && !simple;
        padPerRow = compact ? 8 : 5; // Compact: eight One UI icons per row instead of the Figma five
        boolean classic = "classic".equals(style) && !simple;
        tileW = dp(simple ? 146 : compact ? 104 : classic ? 92 : 118);
        gap = dp(simple ? 18 : compact ? 12 : classic ? 8 : 16);
        tileH = tileW * 9 / 16;
        if (macLook(this) && !simple) { tileW = tileH = dp(64); gap = dp(10); }
        if ("tvos".equals(Cfg.p(this).getString("home_style", "tvos")) && tv.clean.home.theme.Variant.kids(this) && !simple) { int n = Math.max(dock.size(), HomeDock.dockSlotCap(this)); /* the dock may not be loaded yet: size for its cap */ tileW = Math.min(tileW * 1.2f, (W - 2 * M - dp(32) - (n - 1) * gap) / n); tileH = tileW * 9 / 16; } // Kids: bigger banners, still inside the screen
        if (compact) { tileW = tileH = dp(70); gap = dp(16); } // One UI: an app bar of squircle icons
        if (classic) { gap = dp(20); tileW = (W - 2 * dp(56) - 4 * gap) / 5f; tileH = tileW * 0.56f; } // Classic 2013: five glossy tiles across the screen // Mac: small square app icons, like a real MacBook Dock
        // the Figma "TV / Aplikasi" grid: 300 x 170 tiles, 32 apart, rows 40 apart, label below, on the 1920 grid
        float fs = W / 1920f;
        padGap = 32 * fs;
        padTileW = (compact ? 210 : 300) * fs;
        padTileH = (compact ? 119 : 170) * fs;
        padLeft = 112 * fs; padTop = 200 * fs;
        padStep = padTileH + 81 * fs;
        if (macLook(this) && !simple) { // Mac: a Launchpad grid of big square icons, seven to a row, centred
            padPerRow = 7; padTileW = padTileH = 150 * fs; padGap = 74 * fs;
            padLeft = (W - 7 * padTileW - 6 * padGap) / 2f; padTop = 220 * fs;
            padStep = padTileH + 96 * fs;
        }
        if (compact) { // One UI apps screen: a dense, left-aligned grid of squircle icons, eight to a row
            padTileW = padTileH = 132 * fs; padGap = (W - 2 * 112 * fs - 8 * padTileW) / 7f;
            padLeft = 112 * fs; padTop = 210 * fs; padStep = padTileH + 92 * fs;
        }
        if (Flow.on(this)) { // Material Flow "Semua Aplikasi": eight blob icons to a row, names below
            padPerRow = 8; padTileW = padTileH = 182 * fs; padGap = (W - 2 * 104 * fs - 8 * padTileW) / 7f;
            padLeft = 104 * fs; padTop = 320 * fs; padStep = padTileH + 108 * fs;
        }
    }

    /** Home look: "tvos" (default, glass), "compact" (smaller tiles, more per row), "classic" (bigger tiles, solid panels). */
    /** The surface skin of the chosen look. Lite mode on the default look falls back to flat warm panels. */
    static int skinFor(android.content.Context c) { return skinFor(Cfg.p(c).getString("home_style", "tvos"), Cfg.lite(c)); }
    static int skinFor(String style, boolean lite) {
        switch (style) {
            case "material": return GlassDrawable.MATERIAL;
            case "classic": return GlassDrawable.FLAT2013;
            case "compact": return GlassDrawable.ONEUI;
            case "mac": return GlassDrawable.MAC;
            case "minimal": case "nothing": return GlassDrawable.LITE;
            default: return lite ? GlassDrawable.LITE : GlassDrawable.GLASS;
        }
    }

    static String style(android.content.Context c) { String s = Cfg.p(c).getString("home_style", "tvos"); return "minimal".equals(s) || "nothing".equals(s) || "material".equals(s) || "mac".equals(s) ? "tvos" : s; } // Minimal, Material and Mac share the tvOS layout, with their own surfaces and chrome

    /** Minimal (#272): only the wallpaper, a clock/date/weather/prayer block above the dock, and a profile + Control Center pill. */
    static boolean minimal(android.content.Context c) { String s = Cfg.p(c).getString("home_style", "tvos"); return "minimal".equals(s) || "nothing".equals(s); }

    void applyTextScale() {
        boolean simple = TvViewer.simpleMode(this);
        float ts = Ui.textScale(this); // Settings → Display → text size applies to the Home chrome too
        if (greeting != null) greeting.setTextSize((simple ? 15f : tv.clean.home.theme.Variant.kids(this) ? 36f : 12f) * ts); // Kids: the greeting is the big title
        if (clock != null) clock.setTextSize((simple ? 30f : 26f) * Acct.clockScale(this) * ts);
        if (heroActionText != null) heroActionText.setTextSize((simple ? 18f : 15f) * ts);
        if (tooltip != null) tooltip.setTextSize((simple ? 16f : 13f) * ts);
        if (padTitle != null) padTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, (Flow.on(this) ? 78 : 46 * 1.08f) * (W / 1920f) * (Flow.on(this) ? ts : 1f)); // Material Flow: "All apps" big, with Display → text size
    }

    void applySimpleMode() {
        if ("material".equals(Cfg.p(this).getString("home_style", "tvos"))) { recreate(); return; } // Material Flow is a whole skin (Home, apps, Settings): rebuild it for the new mode
        applyLayoutMetrics();
        applyTextScale();
        buildChips();
        loadApps();
        render(false);
    }

    void buildChips() {
        String lang = TvViewer.get(this).getLanguage();
        chips.removeAllViews(); chipViews.clear(); chipActions.clear();
        // Weather sits under the date in the hero; prayer, guide, Arcade, assistant and phone pairing live in Control Center.
        musicChip = phoneMedia == null ? null : addChip(R.drawable.ic_music, "", this::openControl);
        if (musicChip != null) musicChip.setContentDescription(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_chip_music"));
        if (gamepad) addChip(R.drawable.ic_gamepad_2, null, () -> { if (row == 0) lastDockCol = col; openPad(); }).setContentDescription(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_chip_gamepad"));
        if (!kids()) { // a console or player that is on: its name, one press away
            List<CleanHome.Inputs.Input> on = CleanHome.Inputs.live(this);
            if (!on.isEmpty()) {
                String nm = on.get(0).title(); if (on.size() > 1) nm += " +" + (on.size() - 1);
                addChip(on.get(0).icon(), nm.length() > 18 ? nm.substring(0, 17) + "…" : nm, () -> CleanHome.Inputs.pick(this))
                        .setContentDescription(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.clean_inputs") + ", " + on.get(0).label);
            }
        }
        { // another device of the account was watching something: offer to carry on here
            tech.kousozo.tahoetv.core.Handoff h = kids() || guest() ? null : Acct.pending;
            if (h != null) {
                String nm = h.getName().length() > 16 ? h.getName().substring(0, 15) + "…" : h.getName(); // short: the chip row is tight
                LinearLayout cc = addChip(R.drawable.ic_play, nm, () -> { // just the name: "Continue" is in the description, the row has no room for more
                    android.content.Intent li = new android.content.Intent(this, LiveTv.class);
                    if (!h.getChannelId().isEmpty()) li.putExtra("channelId", h.getChannelId());
                    if (!h.getUrl().isEmpty()) li.putExtra("url", h.getUrl());
                    start(li);
                });
                if (!h.getDevice().isEmpty()) cc.setContentDescription(tech.kousozo.tahoetv.core.AccountText.get(lang, "continue_here", h.getName()) + ", " + tech.kousozo.tahoetv.core.AccountText.get(lang, "continue_from", h.getDevice()));
            }
        }
        if (!kids() && updateAvailable()) // a newer release was found by the daily check: one tap opens About, where OK installs it
            addChip(R.drawable.ic_download, null, () -> openSheet(new About(this))).setContentDescription(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_chip_update"));
        // tvOS 26 top bar: a Control Center button, then the profile photo, which switches profiles.
        addChip(R.drawable.ic_toggles, null, this::openControl).setContentDescription(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.control_center"));
        LinearLayout av = new LinearLayout(this);
        av.setPadding((int) dp(3), (int) dp(3), (int) dp(3), (int) dp(3));
        av.setBackground(minimal(this) ? null : new GlassDrawable(dp(20), Ui.GLASS, dp(1)));
        av.addView(Avatar.view(this, 30, !guest() && !kids()));
        av.setContentDescription(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.cc_switch_profile"));
        av.setClickable(true);
        av.setFocusable(false); av.setFocusableInTouchMode(false);
        av.setOnClickListener(v -> showProfiles());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.leftMargin = (int) dp(8);
        chips.addView(av, lp); chipViews.add(av); chipActions.add(this::showProfiles);
        updateChips();
        chipCol = Math.min(chipCol, chipViews.size() - 1);
        if (clean != null) clean.buildPills(); // the profile photo and the network name may have changed
    }

    LinearLayout addChip(int icon, String text, Runnable action) {
        LinearLayout c = new LinearLayout(this); c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding((int) dp(12), (int) dp(8), (int) dp(text == null ? 12 : 15), (int) dp(8));
        if (minimal(this)) c.setBackground(null);
        else if ("classic".equals(style(this))) { android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setCornerRadius(dp(8)); g.setColor(0xCC1C1613); c.setBackground(g); }
        else c.setBackground(new GlassDrawable(dp(18), Ui.GLASS, dp(1)));
        c.setClickable(true);
        c.setFocusable(false); c.setFocusableInTouchMode(false);
        c.setOnClickListener(v -> action.run());
        ImageView i = Ui.icon(this, icon, 18, Ui.TEXT); i.setTag("i");
        c.addView(i);
        if (text != null) {
            TextView t = Ui.text(this, TvViewer.simpleMode(this) ? 17 : 14, 500, Ui.TEXT); t.setText(text); t.setTag("t");
            t.setPadding((int) dp(8), 0, 0, 0);
            c.addView(t);
            c.setContentDescription(text);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.leftMargin = (int) dp(8);
        chips.addView(c, lp); chipViews.add(c); chipActions.add(action);
        return c;
    }

    LinearLayout musicChip, topBar;
    /** The Clean look (#272): its own home screen over the wallpaper layer; null in every other look. */
    CleanHome clean;
    /** Content first (the v2 drafts) in Mac, Ringkas, Material, Clean and Classic: its own home screen; null otherwise. */
    FirstHome first;
    boolean firstOn() { return first != null && !mcOpen && row < 1 && sheet == null && profiles == null; }

    /** Content first: Home's own chrome steps aside while FirstHome is up; it hides under the launchpad and ONCE Live. */
    void firstChrome(boolean inPad, boolean wasBlocked) {
        boolean up = !mcOpen && !inPad;
        if (up) {
            greeting.setVisibility(View.INVISIBLE); topBar.setVisibility(View.GONE); hero.block.setVisibility(View.INVISIBLE);
            dockLayer.setVisibility(View.GONE); tooltip.setAlpha(0);
            if (classicLine != null) classicLine.setVisibility(View.GONE);
        } // covered (launchpad, ONCE Live): render() and launcherChrome() already set the top bar for that screen
        first.setVisibility(up ? View.VISIBLE : View.INVISIBLE);
        if (firstOn() && (wasBlocked || first.findFocus() == null)) first.focusLast(); // back from the launchpad or a sheet
    }
    boolean cleanOn() { return clean != null && !mcOpen && sheet == null && profiles == null && !classicTv; }

    /** Clean: Home's own chrome stays out of sight; the glow look hides the wallpaper too. */
    void cleanChrome() {
        if (clean == null || mcOpen) return;
        greeting.setVisibility(View.GONE); topBar.setVisibility(View.GONE); hero.block.setVisibility(View.GONE);
        dockLayer.setVisibility(View.GONE); tooltip.setAlpha(0);
        if (minBox != null) minBox.setVisibility(View.GONE);
        hero.setVisibility(Cfg.cleanWall(this) && !Look.dot(this) ? View.VISIBLE : View.INVISIBLE); hero.setScrims(false); // Clean lays its own light shade
        clean.setVisibility(View.VISIBLE);
    }
    LinearLayout minBox; TextView minGreet, minClock, minDate, minInfo;

    /** Minimal: wallpaper only, the time block above the dock, the chips joined into one pill at the top left. */
    void minimalChrome() {
        if (first != null) return; // content first: FirstHome has its own clock
        if (clean != null) { cleanChrome(); clean.refresh(); return; }
        android.content.SharedPreferences c = Cfg.p(this);
        String pos = c.getString("min_pos", "left"), pill = c.getString("min_pill", "left");
        float size = "s".equals(c.getString("min_size", "m")) ? 60 : "l".equals(c.getString("min_size", "m")) ? 124 : 88;
        if (minBox == null) {
            minBox = new LinearLayout(this); minBox.setOrientation(LinearLayout.VERTICAL);
            minGreet = Ui.text(this, 22, 500, Ui.TEXT_2);
            minClock = Ui.text(this, 88, 200, Ui.TEXT); minClock.setIncludeFontPadding(false);
            minDate = Ui.text(this, 22, 600, Ui.TEXT); minInfo = Ui.text(this, 18, 500, Ui.TEXT_2);
            for (TextView t : new TextView[]{minGreet, minClock, minDate, minInfo}) t.setShadowLayer(dp(8), 0, 0, 0x88000000);
            minBox.addView(minGreet, new LinearLayout.LayoutParams(-1, -2)); minBox.addView(minClock, new LinearLayout.LayoutParams(-1, -2)); minBox.addView(minDate, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-1, -2); il.topMargin = (int) dp(6); minBox.addView(minInfo, il);
            root.addView(minBox, 1, new FrameLayout.LayoutParams((int) (W - 2 * M), -2, Gravity.BOTTOM | Gravity.START)); // fixed width: a later, longer date never gets cut
            chips.setPadding((int) dp(4), (int) dp(4), (int) dp(4), (int) dp(4));
            chips.setBackground(new GlassDrawable(dp(26), Ui.GLASS, dp(1)));
        }
        greeting.setVisibility(View.INVISIBLE); clock.setVisibility(View.GONE);
        // the chips pill: top left (default) or top right
        FrameLayout.LayoutParams tl = (FrameLayout.LayoutParams) topBar.getLayoutParams();
        int pg = Gravity.TOP | ("right".equals(pill) ? Gravity.END : Gravity.START);
        if (tl.gravity != pg) { tl.gravity = pg; tl.leftMargin = "right".equals(pill) ? 0 : (int) M; tl.rightMargin = "right".equals(pill) ? (int) M : 0; topBar.setLayoutParams(tl); }
        // the time block: bottom left above the dock (default), centred over the wallpaper, or top left under the pill
        int dockTop = dockTiles.isEmpty() ? (int) (H * 0.8f) : ((FrameLayout.LayoutParams) dockTiles.get(0).getLayoutParams()).topMargin;
        FrameLayout.LayoutParams bl = (FrameLayout.LayoutParams) minBox.getLayoutParams();
        boolean centre = "center".equals(pos), top = "top".equals(pos);
        int g = centre ? Gravity.CENTER : top ? Gravity.TOP | Gravity.START : Gravity.BOTTOM | Gravity.START;
        int tm = top ? (int) dp(Ui.SAFE_TOP + 72) : 0;
        int bm = centre ? (H - dockTop) / 2 : top ? 0 : (int) (H - dockTop + tileH * 0.3f + dp(60)); // clear of the magnified dock and its name label
        int lm = centre ? 0 : (int) M;
        if (bl.gravity != g || bl.topMargin != tm || bl.bottomMargin != bm || bl.leftMargin != lm) { bl.gravity = g; bl.topMargin = tm; bl.bottomMargin = bm; bl.leftMargin = lm; minBox.setLayoutParams(bl); }
        int tg = centre ? Gravity.CENTER_HORIZONTAL : Gravity.START;
        for (TextView t : new TextView[]{minGreet, minClock, minDate, minInfo}) if (t.getGravity() != tg) t.setGravity(tg);
        float cs = size * Acct.clockScale(this) * Ui.textScale(this);
        if (Math.abs(minClock.getTextSize() - cs * getResources().getDisplayMetrics().scaledDensity) > 1) minClock.setTextSize(cs);
        String lang = TvViewer.get(this).getLanguage();
        java.util.TimeZone tz = Prayer.tz(this);
        minClock.setText(clock.getText());
        boolean greet = Acct.greeting(this) && c.getBoolean("min_greet", false);
        if (greet) { // its own switch, under the one for every theme
            minGreet.setText(tech.kousozo.tahoetv.core.I18n.greeting(lang, Calendar.getInstance(tz).get(Calendar.HOUR_OF_DAY), guest() || kids() ? "" : Cfg.s(this, "user_name", R.string.user_name)));
        }
        minGreet.setVisibility(greet ? View.VISIBLE : View.GONE);
        SimpleDateFormat df = new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.forLanguageTag(lang)); df.setTimeZone(tz);
        String hijri = c.getBoolean("min_hijri", true) ? Hijri.today(lang, tz) : "";
        minDate.setText(df.format(new Date()) + (hijri.isEmpty() ? "" : "   ·   " + hijri));
        JSONObject cur = weather == null || !c.getBoolean("min_weather", true) ? null : weather.optJSONObject("current");
        String w = cur == null ? "" : Math.round(cur.optDouble("temperature_2m")) + "° " + Weather.text(this, cur.optInt("weather_code"));
        Object[] n = c.getBoolean("min_prayer", true) ? Prayer.next(this) : null;
        String p = n == null ? "" : prayerLine() + "  (" + Prayer.countdown(this, (Long) n[1]) + ")";
        minInfo.setText(w.isEmpty() ? p : p.isEmpty() ? w : w + "   ·   " + p);
        minInfo.setVisibility(minInfo.getText().length() == 0 ? View.GONE : View.VISIBLE);
    }

    void updateChips() {
        if (musicChip != null && phoneMedia != null) {
            TextView tv = musicChip.findViewWithTag("t");
            String t = phoneMedia.optString("title");
            if (tv != null) tv.setText(t);
            if (!t.isEmpty()) musicChip.setContentDescription(t);
        }
    }

    /** New prayer times: the hero's next-prayer line and an open Control Center pick them up. */
    void prayerLoaded() {
        updateChips(); renderHero();
        if (sheet instanceof Sheets.Control) ((Sheets.Control) sheet).refresh();
    }

    /** "Maghrib 17.58", or "" before the times are known. */
    String prayerLine() {
        String lang = TvViewer.get(this).getLanguage();
        Object[] n = Prayer.next(this);
        if (n == null) return "";
        SimpleDateFormat pf = new SimpleDateFormat(Acct.hm(this), Locale.forLanguageTag(lang));
        pf.setTimeZone(Prayer.tz(this));
        return Prayer.label(this, n[0]) + "  " + pf.format(new Date((Long) n[1]));
    }

    // ---------------------------------------------------------------- data

    private long lastRefreshMs;
    void refreshData(boolean force) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (!force && lastRefreshMs != 0 && now - lastRefreshMs < 60_000) return; // zapping in and out of apps: once a minute is plenty
        lastRefreshMs = now;
        Channel000.refresh(this, null);
        if (TvViewer.hasCity(this)) Weather.refresh(this, prefs, force, o -> { weather = o; updateChips(); renderHero(); }, ui);
        else weather = null; // onboarding without a city: no weather
        Prayer.fetchIfStale(this, () -> { Prayer.schedule(this); prayerLoaded(); }, ui);
        Reminder.rearm(this); Reminder.checkFilms(this);
        if (Bola.first(this)) Bola.look(this, false, () -> { if (!isDestroyed()) render(false); });
        AppInstaller.refreshCatalog(this); // download addresses of the built-in modules (Music, Karkade)
        served = Cfg.lite(this) ? new ArrayList<>() : Posters.cached(this);
        if (!Cfg.lite(this)) Posters.refresh(this, () -> { served = Posters.cached(this); renderHero(); }, ui);
        trending = Trending.cached(this);
        Trending.refresh(this, () -> { trending = Trending.cached(this); renderHero(); }, ui);
        netflix = Netflix.cached(this);
        Netflix.refresh(this, () -> { netflix = Netflix.cached(this); renderHero(); }, ui);
    }

    /** With seconds on, the clock redraws every second (only the clock: tick() does much more). */
    private final Runnable secondTick = new Runnable() { @Override public void run() { drawClock(); ui.postDelayed(this, 1000); } };

    private void drawClock() {
        if (clock == null) return;
        SimpleDateFormat cf = new SimpleDateFormat(Acct.clockPattern(this, !Cfg.lite(this)), Locale.forLanguageTag(TvViewer.get(this).getLanguage()));
        cf.setTimeZone(Prayer.tz(this));
        clock.setText(cf.format(new Date()));
        if (bigClock != null) bigClock.setText(clock.getText());
        if (minClock != null) minClock.setText(clock.getText());
        if (first != null) first.tick();
        if (clean != null) clean.drawTime();
        themeUpdate();
        if (Cfg.plain(this) && classicLine != null) classicInfo(); // Classic's time and weather line follows the clock
    }

    void tick() {
        if (clock == null || !resumed) return; // hidden: onResume ticks once on the way back
        String lang = TvViewer.get(this).getLanguage();
        Date now = new Date();
        java.util.TimeZone tz = Prayer.tz(this);
        drawClock();
        ui.removeCallbacks(secondTick);
        if (Acct.clockSeconds(this) && !Cfg.lite(this)) ui.postDelayed(secondTick, 1000);
        int h = Calendar.getInstance(tz).get(Calendar.HOUR_OF_DAY);
        String g = tech.kousozo.tahoetv.core.I18n.greeting(lang, h, guest() || kids() ? "" : Cfg.s(this, "user_name", R.string.user_name));
        if (tv.clean.home.theme.Variant.kids(this)) g = tech.kousozo.tahoetv.core.I18n.get(lang, "tv.greet_kids"); // Kids variation: "Halo, Kakak!"
        greeting.setText(Acct.greeting(this) ? g : "");
        updateChips();
        if (idle || row != 0 || focusedApp() == null) renderHero(); // at rest the hero is the greeting: its prayer countdown moves with the clock
        else if (minimal(this) && (minBox != null || clean != null)) minimalChrome(); // date and prayer countdown stay current while an app is focused
        if (!Prayer.today(this).equals(prefs.getString("prayer2_date", ""))) Prayer.fetchIfStale(this, this::prayerLoaded, ui);
    }

    // ---------------------------------------------------------------- apps (delegated to HomeDock)

    void loadApps() { HomeDock.loadApps(this); }
    void markRunning() { HomeDock.markRunning(this); }

    void populate(List<App> d, List<App> everything, String keep) {
        App was = focusedApp();
        if (keep != null && (was == null || !was.pkg.equals(keep))) keep = null; // focus moved since loadApps took its snapshot
        boolean keepWasDock = keep != null && find(keep, false) != null;
        for (Tile t : dockTiles) dockLayer.removeView(t);
        padRowsView.removeAllViews();
        dockTiles.clear(); padTiles.clear(); padRows.clear(); padRowTop.clear(); focused = null;
        dock.clear(); dock.addAll(d); all.clear(); all.addAll(everything);
        if (Cfg.plain(this)) { // Classic: a taskbar with every app, pinned ones first
            java.util.Set<String> pinned = new java.util.HashSet<>(); for (App a0 : d) pinned.add(a0.pkg);
            for (App a0 : everything) if (!pinned.contains(a0.pkg)) dock.add(a0);
        }

        // Dock geometry. Default: centred glass shelf. Compact (new-style smart TV): a plain row of rounded app tiles,
        // left-aligned under a row of channel cards. Classic (old smart-TV ribbon): flush tall tiles on a solid band at the bottom edge.
        String st = TvViewer.simpleMode(this) ? "tvos" : style(this);
        boolean cmp = "compact".equals(st), cls = "classic".equals(st), mac = macLook(this) && !TvViewer.simpleMode(this);
        float pad = cls ? 0 : mac ? dp(10) : dp(16), bandW = dock.size() * tileW + Math.max(0, dock.size() - 1) * gap + 2 * pad, bandH = tileH + 2 * pad;
        float bandX = (W - bandW) / 2, bandY = H - (mac ? dp(14) : dp(30)) - bandH;
        if (cmp) { bandW = Math.min(bandW, W - 2 * M); bandX = (W - bandW) / 2; bandY = H - dp(24) - bandH; } // Compact: a rounded app bar, centred
        if (cls) { bandX = 0; bandW = W; bandY = 0; bandH = H; } // Classic 2013: the whole screen is the glossy black stage (no live TV behind)
        classicStage(cls);
        dockBand.setBackground(cls ? null : cmp ? new GlassDrawable(dp(30), tv.clean.home.theme.Variant.light(this) ? 0xD9FFFFFF : 0x8C1A1A1E, dp(1)) : mac ? new GlassDrawable(dp(22), 0xB82C2C2E, dp(1)) : new GlassDrawable(dp(26), 0x52141417, dp(1)));
        FrameLayout.LayoutParams bl = (FrameLayout.LayoutParams) dockBand.getLayoutParams();
        bl.width = (int) bandW; bl.height = (int) bandH; bl.leftMargin = (int) bandX; bl.topMargin = (int) bandY;
        dockBand.setLayoutParams(bl);
        for (int i = 0; i < dock.size(); i++) {
            final int dockIdx = i;
            App appItem = dock.get(i);
            Tile t = cls ? new Tile(this, appItem, tileW, tileH, dp(6)) : cmp ? new Tile(this, appItem, tileW, tileH, dp(20)) : mac ? new Tile(this, appItem, tileW, tileH, dp(15)) : new Tile(this, appItem, tileW, tileH);
            t.setClickable(true);
            t.setFocusable(false); t.setFocusableInTouchMode(false);
            t.setOnClickListener(v -> { row = 0; col = dockIdx; render(true); launch(appItem.launch, appItem, t); });
            t.setOnLongClickListener(v -> { row = 0; col = dockIdx; render(true); openAppMenu(); return true; });
            dockLayer.addView(t, at((cls ? M : bandX) + pad + i * (tileW + gap), cls ? H * 0.56f : bandY + pad, tileW, tileH + (cls ? dp(40) : dp(16))));
            if (cls) { // 2013: the name in white under every tile
                TextView nm = Ui.text(this, 15, 700, Ui.TEXT); nm.setGravity(Gravity.CENTER); nm.setSingleLine(); nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
                nm.setText(appItem.label); nm.setTag("label");
                FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams((int) tileW, -2); nl.topMargin = (int) (tileH + dp(10)); t.addView(nm, nl);
            }
            dockTiles.add(t);
        }
        tooltip.bringToFront();

        // Launchpad rows: games shelf (if any), then everything.
        String lang = TvViewer.get(this).getLanguage();
        List<App> games = new ArrayList<>();
        for (App a : everything) if (a.game) games.add(a);
        float y = padTop;
        final int perRow = padPerRow; // Figma: five tiles per row (eight in Compact, seven in Mac)
        for (int i = 0; i < everything.size(); i += perRow) y = addPadRow(everything.subList(i, Math.min(everything.size(), i + perRow)), y);
        padRowsView.getLayoutParams().height = (int) (y + dp(40));
        padRowsView.requestLayout();
        if (Cfg.plain(this)) ui.post(this::renderHero); // Classic: the top shelf is up as soon as the menu is

        if (keep != null && (row == 0 || row >= 1)) { // focus follows the app a sheet just moved, pinned or unpinned
            boolean pinned = !keepWasDock && find(keep, false) != null; // just pinned from the launchpad: follow it to the dock
            boolean inPad = row >= 1 && !pinned;
            int[] at = find(keep, inPad);
            if (at == null) at = find(keep, !inPad);
            if (at != null) { row = at[0]; col = at[1]; }
        }
        clampFocus();
        HomeDock.markRunning(this);
        updateFocusBlocking();
        if (clean != null) clean.setApps(dock);
        render(false);
    }

        // populate footer continues directly into markRunning() above

    float addSection(String label, float y) {
        TextView t = Ui.eyebrow(this, Ui.TEXT_3); t.setText(label);
        padRowsView.addView(t, at(M, y, -1, -1));
        return y + dp(24);
    }

    float addPadRow(List<App> apps, float y) {
        final int padRowIdx = padRows.size() + 1;
        List<Tile> tiles = new ArrayList<>();
        for (int i = 0; i < apps.size(); i++) {
            final int colIdx = i;
            App appItem = apps.get(i);
            Tile t = new Tile(this, appItem, padTileW, padTileH, (appItem.icon ? 36 : 32) * (W / 1920f));
            t.setClickable(true);
            t.setFocusable(false); t.setFocusableInTouchMode(false);
            t.setOnClickListener(v -> { row = padRowIdx; col = colIdx; render(true); launch(appItem.launch, appItem, t); });
            t.setOnLongClickListener(v -> { row = padRowIdx; col = colIdx; render(true); openAppMenu(); return true; });
            padRowsView.addView(t, at(padLeft + i * (padTileW + padGap), y, padTileW, padTileH + 60 * (W / 1920f)));
            boolean inDock = false;
            for (App dk : dock) if (dk.pkg.equals(appItem.pkg)) { inDock = true; break; }
            TextView label = Ui.text(this, 21, 500, Ui.a(0xCC, Ui.TEXT));
            label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 21 * (W / 1920f) * 1.15f); label.setShadowLayer(0, 0, 0, 0);
            label.setSingleLine(); label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            // the app's real name (banners are not always lettered); a pin icon marks the ones in the Dock
            label.setText(inDock ? Ui.iconText(label, R.drawable.ic_pin, Ui.a(0xCC, Ui.TEXT), appItem.label) : appItem.label);
            label.setGravity(Gravity.CENTER); label.setTag("label");
            FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams((int) (padTileW + (appItem.icon ? padGap : 0)), -2); // Launchpad names may run under the gap
            if (appItem.icon) ll.leftMargin = (int) (-padGap / 2); ll.topMargin = (int) (padTileH + 16 * (W / 1920f));
            t.addView(label, ll);
            tiles.add(t);
        }
        padRows.add(new ArrayList<>(apps)); padTiles.add(tiles); padRowTop.add(y);
        return y + padStep;
    }

    void checkGamepad() {
        boolean has = false;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual()) continue;
            // The Mi remote also claims SOURCE_GAMEPAD; a real controller has a joystick and A/B buttons.
            boolean[] ab = d.hasKeys(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B);
            if ((d.getSources() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK && ab[0] && ab[1]) has = true;
        }
        if (has != gamepad && chips != null) { gamepad = has; buildChips(); render(false); }
    }

    // ---------------------------------------------------------------- focus

    int rows() { return padRows.size(); }
    int rowLen(int r) {
        if (r == STRIP && compactLook() && !posters().isEmpty()) return posters().size();
        if (r == STRIP) {
            int n = Live.cached == null ? 0 : Live.cached.size();
            if (Cfg.plain(this)) return Math.min(classicShelfCount(), n);
            return Math.min((!"tvos".equals(style(this)) || contentFirst(this)) && !TvViewer.simpleMode(this) ? 4 : 5, n == 0 ? 0 : n + stripLead().size()); // the matches stand before the channels
        }
        if (r == -2) return chipViews.size();
        if (r == -1) return dock.isEmpty() || minimal(this) || !part(tv.clean.home.theme.Part.HERO) ? 0 : 1; // no hero button in Minimal, or when the theme hides the hero
        return r == 0 ? dock.size() : r >= 1 && r <= padRows.size() ? padRows.get(r - 1).size() : 0;
    }

    void clampFocus() {
        if (row == STRIP) { col = DockGrid.clampCol(col, rowLen(STRIP)); return; }
        row = DockGrid.clampRow(row, dock.size(), rows());
        col = DockGrid.clampCol(col, rowLen(row));
    }

    /** Where an app sits: the launchpad first when pad, else the dock first; null if it's gone. */
    int[] find(String pkg, boolean pad) {
        if (!pad) { for (int i = 0; i < dock.size(); i++) if (dock.get(i).pkg.equals(pkg)) return new int[]{0, i}; return null; }
        for (int r = 0; r < padRows.size(); r++) { List<App> l = padRows.get(r); for (int c = 0; c < l.size(); c++) if (l.get(c).pkg.equals(pkg)) return new int[]{r + 1, c}; }
        return null;
    }

    /** The app at a dock (row 0) or launchpad (row >= 1) position, or null off the grid. */
    App appAt(int r, int c) {
        if (c < 0) return null;
        if (r == 0) return c < dock.size() ? dock.get(c) : null;
        if (r >= 1 && r <= padRows.size()) { List<App> l = padRows.get(r - 1); return c < l.size() ? l.get(c) : null; }
        return null;
    }

    App focusedApp() {
        if (row == 0) return col < dock.size() ? dock.get(col) : null;
        if (row >= 1 && row <= padRows.size()) { List<App> r = padRows.get(row - 1); return col < r.size() ? r.get(col) : null; }
        return null;
    }

    Tile focusedTile() {
        if (row == 0) return col < dockTiles.size() ? dockTiles.get(col) : null;
        if (row >= 1 && row <= padTiles.size()) { List<Tile> r = padTiles.get(row - 1); return col < r.size() ? r.get(col) : null; }
        return null;
    }

    /** Last horizontal direction (-1 left, +1 right, 0 none): the focus engine prefetches the next tile that way. */
    int travel;

    void move(int dr, int dc) {
        travel = dc;
        Ui.click(root);
        if (row == STRIP || (dc == 0 && stripAvailable() && ((row == -1 && dr > 0) || (row == 0 && dr < 0)))) {
            if (row == STRIP) {
                if (dc != 0) { int n = DockGrid.moveHorizontal(col, dc, rowLen(STRIP)); if (n == col) return; col = n; lastStripCol = n; }
                else if (dr < 0) { row = -1; col = 0; }
                else { row = 0; col = Math.min(lastDockCol, dock.size() - 1); }
            } else { if (row == 0) lastDockCol = col; row = STRIP; col = Math.min(lastStripCol, Math.max(0, rowLen(STRIP) - 1)); }
            render(true);
            return;
        }
        if (dc != 0) {
            int nextCol = DockGrid.moveHorizontal(col, dc, rowLen(row));
            if (nextCol == col) return; // ends never wrap or fall through
            col = nextCol;
        } else {
            int target = DockGrid.nextVerticalRow(row, dr, dock.size(), rowLen(-1), rows(), chipViews.size());
            if (target == -1 && rowLen(-1) == 0) target = dr < 0 ? (chipViews.isEmpty() ? row : -2) : 0; // no hero button: step over its row
            if (target == row || rowLen(target) == 0) return;
            if (row == -2) chipCol = col;
            if (row == 0) lastDockCol = col;
            if (row >= 1 && target < 1) { lastPadRow = row; lastPadCol = col; }
            col = DockGrid.targetColForRow(target, col, chipCol, lastDockCol, rowLen(target));
            row = target;
        }
        render(true);
        App fa = focusedApp();
        if (fa != null && focused != null) {
            focused.announceForAccessibility(fa.label);
        } else if (row == -1 && heroAction != null && heroAction.getContentDescription() != null) {
            heroAction.announceForAccessibility(heroAction.getContentDescription());
        } else if (row == -2 && col < chipViews.size()) {
            CharSequence cd = chipViews.get(col).getContentDescription();
            if (cd != null) chipViews.get(col).announceForAccessibility(cd);
        }
    }

    void openPad() { if (clean != null) { if (mcOpen) closeMediaCenter(); clean.openLibrary(); return; } if (rows() == 0) return; if (hero != null) hero.stopPreview(); if (row == 0) lastDockCol = col; row = Math.min(lastPadRow, rows()); col = DockGrid.clampCol(lastPadCol, rowLen(row)); firstPadRow = 1; render(true); }
    void toDock() { if (dock.isEmpty()) return; if (row >= 1) { lastPadRow = row; lastPadCol = col; } row = 0; col = Math.min(lastDockCol, dock.size() - 1); render(true); }

    void render(boolean animate) {
        if (hero == null) return;
        boolean wasBlocked = root.getDescendantFocusability() == ViewGroup.FOCUS_BLOCK_DESCENDANTS;
        updateFocusBlocking();
        if (mediaHome != null) { // the launchpad (and the plain launcher) replace the ONCE Live home: cross-fade instead of a hard cut
            boolean want = mcOpen && row < 1;
            if (want != (mediaHome.getVisibility() == View.VISIBLE)) {
                long d = Ui.dur(this, Ui.MED);
                mediaHome.animate().cancel();
                if (want) { mediaHome.setVisibility(View.VISIBLE); mediaHome.setAlpha(d > 0 ? 0f : 1f); if (d > 0) mediaHome.animate().alpha(1f).setDuration(d).start(); }
                else if (d > 0) mediaHome.animate().alpha(0f).setDuration(d).withEndAction(() -> { if (!(mcOpen && row < 1)) mediaHome.setVisibility(View.INVISIBLE); }).start();
                else mediaHome.setVisibility(View.INVISIBLE);
            }
        }
        if (mc() && row < 1 && wasBlocked && sheet == null && profiles == null) mediaHome.focusLast(); // back from the launchpad
        int ms = animate && Ui.motion(this) > 0 ? Ui.MED : 0;
        boolean inPad = row >= 1;
        if (row != 0) idle = false;
        if (!mcOpen) { // the Apps screen is a screen of its own: the launcher's greeting, chips, hero text and dock step out of sight, not just under a scrim
            int vis = inPad ? View.INVISIBLE : View.VISIBLE;
            boolean pl = Cfg.plain(this); greeting.setVisibility(pl || !part(tv.clean.home.theme.Part.GREETING) ? View.INVISIBLE : vis); ((View) chips.getParent()).setVisibility(vis); hero.block.setVisibility(pl || !part(tv.clean.home.theme.Part.HERO) ? View.INVISIBLE : vis); dockLayer.setVisibility(vis);
        }
        if (first != null) firstChrome(inPad, wasBlocked);

        // Chips and the hero action: tvOS focus = bright fill, dark content, slight lift.
        for (int i = 0; i < chipViews.size(); i++) focusPill(chipViews.get(i), row == -2 && col == i, ms);
        focusPill(heroAction, row == -1, ms);

        // Dock magnification: focused 1.25, neighbours 1.1, others 1 (Compact: focused 1.15 only; Classic: a small lift only).
        String dst = TvViewer.simpleMode(this) ? "tvos" : style(this);
        float fScale = "compact".equals(dst) ? 1.15f : "classic".equals(dst) ? 1.12f : 1.25f, nScale = "tvos".equals(dst) ? 1.1f : 1f;
        tech.kousozo.tahoetv.core.MyTheme own = Skin.on(this); if (own != null && "tvos".equals(dst)) { fScale = own.getFocusScale(); nScale = 1 + (fScale - 1) * 0.4f; }
        for (int i = 0; i < dockTiles.size(); i++) {
            int dist = row == 0 && !idle ? Math.abs(i - col) : 99;
            float s = dist == 0 ? fScale : dist == 1 ? nScale : 1f;
            Tile t = dockTiles.get(i);
            if (t.scale != s || (dist == 0) != (t == focused)) t.lift(s, dist == 0, ms);
        }
        if ((Cfg.plain(this) || compactLook()) && !dockTiles.isEmpty()) {
            float step = tileW + gap, room = compactLook() ? W - 2 * M - dp(32) : W - 2 * M - tileW * 0.2f;
            int c0 = row == 0 ? col : Math.min(lastDockCol, dockTiles.size() - 1);
            float shift = Math.max(0, Math.min((c0 + 1) * step - room + step, dockTiles.size() * step - room));
            for (Tile t : dockTiles) t.setTranslationX(-shift);
            if (Cfg.plain(this)) classicInfo();
        }
        Tile ft = focusedTile();
        if (row == 0 && ft != null && !idle && "tvos".equals(dst)) { // Compact / Classic: no floating name, like the new TV homes
            tooltip.setText(ft.app.label);
            tooltip.measure(0, 0);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) ft.getLayoutParams();
            float x = lp.leftMargin + tileW / 2 - tooltip.getMeasuredWidth() / 2f, y = lp.topMargin + tileH - tileH * 1.25f - dp(40);
            tooltip.animate().alpha(1).x(x).y(y).setDuration(ms).setInterpolator(Ui.out()).start();
        } else tooltip.animate().alpha(0).setDuration(Ui.fade(this, Ui.FAST)).start();

        // Launchpad tiles: lift + label for the focused one.
        for (List<Tile> rr : padTiles) for (Tile t : rr) {
            boolean f = t == ft && inPad;
            if (f != (t == focused) || (f && t.scale != 1.1f) || (!f && t.scale != 1f)) {
                t.setPivotY(t.h / 2);
                t.lift(f ? 1.1f : 1f, f, ms);
                View label = t.findViewWithTag("label");
                if (label != null) label.animate().alpha(f ? 1f : 0.85f).setDuration(ms).start();
            }
        }
        focused = idle ? null : ft;

        if (inPad) {
            int vis = Math.max(1, (int) ((H - padTop) / padStep));
            if (row < firstPadRow) firstPadRow = row;
            if (row >= firstPadRow + vis) firstPadRow = row - vis + 1;
        }
        float shift = inPad && firstPadRow > 1 ? -(padRowTop.get(firstPadRow - 1) - padTop) : 0;
        setPadVisible(inPad, ms);
        padRowsView.animate().translationY(inPad ? shift : dp(40)).setDuration(ms).setInterpolator(Ui.out()).start();
        dockLayer.animate().alpha(inPad ? 0 : 1).translationY(classicTv ? H : inPad ? dp(40) : 0).setDuration(ms).start();
        hero.block.animate().alpha(inPad ? 0 : 1).setDuration(ms).start();
        renderHero();
    }

    private final Runnable heroHide = () -> { if (row >= 1 && hero != null) hero.setVisibility(View.INVISIBLE); };

    /** Toggles Launchpad visibility so hidden overlay tiles never intercept home touches. */
    void setPadVisible(boolean show, int ms) {
        // E4: the scrim is 98 % opaque, but the full-screen hero art under it was still drawn every frame (GPU fill on
        // the stick: ~28 ms frames in the Apps screen). Hide it once the scrim is up, show it before the scrim fades.
        if (!show && hero != null) hero.setVisibility(View.VISIBLE);
        padScrim.removeCallbacks(heroHide); // a newer fade replaces the pending hide
        if (show && hero != null) {
            if (ms <= 0) hero.setVisibility(View.INVISIBLE);
            else padScrim.postDelayed(heroHide, ms);
        }
        for (View v : new View[]{padScrim, pad}) {
            v.animate().cancel();
            if (show) {
                v.setVisibility(View.VISIBLE);
                v.animate().alpha(1f).setDuration(ms).withEndAction(null).start();
            } else if (v.getVisibility() != View.GONE) {
                if (ms <= 0) {
                    v.setAlpha(0f);
                    v.setVisibility(View.GONE);
                } else {
                    v.animate().alpha(0f).setDuration(ms).withEndAction(() -> {
                        if (row < 1) v.setVisibility(View.GONE);
                    }).start();
                }
            }
        }
    }

    void focusPill(LinearLayout p, boolean f, int ms) {
        if (f && Ui.highContrast(this)) {
            p.setBackground(Ui.focusRing(this, dp(22)));
        } else {
            if (minimal(this) && chipViews.contains(p)) { // Minimal: chips sit inside one pill, only the focused one lights up
                p.setBackground(f ? new GlassDrawable(dp(22), Ui.a(0xF2, Ui.TEXT), dp(1)) : null);
            } else if ("classic".equals(style(this)) && chipViews.contains(p)) { // Classic keeps solid chips, focused = light fill
                android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(); gd.setCornerRadius(dp(8));
                gd.setColor(f ? Ui.a(0xF2, Ui.TEXT) : 0xCC1C1613); p.setBackground(gd);
            } else {
                GlassDrawable g = p.getBackground() instanceof GlassDrawable ? (GlassDrawable) p.getBackground() : new GlassDrawable(dp(22), Ui.GLASS, dp(1));
                g.fill(f ? Ui.a(0xF2, Ui.TEXT) : Ui.GLASS);
                p.setBackground(g);
            }
        }
        int c = f && !Ui.highContrast(this) ? Ui.INK : Ui.TEXT;
        for (int k = 0; k < p.getChildCount(); k++) {
            View v = p.getChildAt(k);
            if (v instanceof TextView) { ((TextView) v).setTextColor(c); ((TextView) v).setShadowLayer(0, 0, 0, 0); }
            else if (v instanceof ImageView && ((ImageView) v).getImageTintList() != null) ((ImageView) v).setImageTintList(Ui.tint(c));
        }
        long d = ms == 0 ? 0 : Ui.dur(this, Ui.FAST);
        p.animate().scaleX(f ? 1.08f : 1f).scaleY(f ? 1.08f : 1f).translationZ(f ? dp(8) : 0).setDuration(d).setInterpolator(Ui.out()).start();
    }

    // ---------------------------------------------------------------- hero

    LiveStrip liveStrip;
    MediaHome mediaHome; // the Figma Home (tabs, hero copy, continue-watching cards); native D-pad focus
    boolean mediaOn() { return mc() && row < 1 && sheet == null && profiles == null; }
    /** The ONCE Live app is open (the Figma home with tabs, hero and cards); otherwise this is the plain ONCE launcher. */
    boolean mcOpen;
    boolean mc() { return mediaHome != null && mcOpen; }

    /** The ONCE launcher's own chrome (greeting, chips, hero text, dock); the ONCE Live home replaces it while open. */
    private void launcherChrome(boolean show) {
        int v = show ? View.VISIBLE : View.GONE;
        greeting.setVisibility(v); ((View) chips.getParent()).setVisibility(v);
        hero.block.setVisibility(v); dockLayer.setVisibility(v);
        if (!show && liveStrip != null) liveStrip.hide();
        if (minBox != null) minBox.setVisibility(v); // Minimal's clock block belongs to the launcher Home, not to ONCE Live
        if (clean != null) { clean.setVisibility(v); if (!show) hero.setVisibility(View.VISIBLE); }
        if (bigClock != null) ((View) bigClock.getParent()).setVisibility(v); // so does Compact's big clock
        if (show && minimal(this)) minimalChrome();
    }

    /** Draws a piece of ONCE Live while Home may be on the light side of its look. */
    private void onDark(Runnable r) {
        if (mcOpen || !Skin.picture(true)) { r.run(); if (!mcOpen) Skin.picture(false); return; }
        Ui.applyTheme(this); r.run(); Skin.picture(false); Ui.applyTheme(this);
    }

    void openMediaCenter() {
        if (mediaHome == null || mcOpen) return;
        if (hero != null) { hero.stopPreview(); hero.setScrims(false); hero.context(null); }
        launcherChrome(false);
        mcOpen = true;
        if (Skin.picture(true)) Ui.applyTheme(this);
        updateFocusBlocking();
        mediaHome.refresh();
        mediaHome.onOpened();
        render(false);
        mediaHome.focusFirst();
    }

    void closeMediaCenter() {
        if (!mcOpen) return;
        mcOpen = false;
        if (Skin.picture(false)) Ui.applyTheme(this);
        if (hero != null) { hero.stopPreview(); hero.setScrims(!(first != null && (!contentFirst(this) || tv.clean.home.theme.Variant.light(this) || Flow.on(this)))); } // v1 drafts keep the wallpaper as it is
        launcherChrome(true);
        updateFocusBlocking();
        View f = getCurrentFocus(); if (f != null) f.clearFocus();
        render(false);
    }
    int ms0() { return Ui.motion(this) > 0 ? Ui.MED : 0; }
    /** Focus row of the "on now" shelf: sits between the hero button (-1) and the dock (0) but outside DockGrid's numbering. */
    static final int STRIP = -10;

    /** The shelf exists while the dock's Live TV tile is the selected app. */
    boolean classicTv; int classicCh;

    /** Classic: the TV behind the panel becomes full screen in place (no ONCE Live screen): the panel swipes down. */
    void enterClassicTv() { 
        if (Live.cached == null || Live.cached.isEmpty()) return;
        if (row == STRIP) classicCh = col + 1; else classicCh = Math.min(classicCh, Live.cached.size());
        classicTv = true;
        if (stage != null) stage.setVisibility(View.GONE); // the picture is behind the stage
        long d = Ui.dur(this, Ui.MED) > 0 ? Ui.MED : 220; // the one motion Classic keeps: a short swipe
        dockLayer.animate().translationY(H).setDuration(d).start();
        ((View) chips.getParent()).animate().translationY(-dp(140)).setDuration(d).start();
        clock.animate().alpha(0f).setDuration(d).start();
        classicPlay();
    }

    void exitClassicTv() { hideBanner.run(); classicNotice(null); if (classicCheck != null) ui.removeCallbacks(classicCheck); 
        classicTv = false;
        if (stage != null) stage.setVisibility(View.VISIBLE);
        long d = Ui.dur(this, Ui.MED) > 0 ? Ui.MED : 220;
        dockLayer.animate().translationY(0).setDuration(d).start();
        ((View) chips.getParent()).animate().translationY(0).setDuration(d).start();
        clock.animate().alpha(1f).setDuration(d).start();
        idle = false; if (row != STRIP) { row = 0; col = 0; } // focus on ONCE Live: OK goes straight back to the full-screen TV
        render(false); // the TV keeps playing, with sound, behind the panel
    }

    /** The broadcaster's own stream before mirrors: mirrors die quietly or loop a black / "channel down" video. */
    static java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> officialFirst(java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> in) {
        java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> a = new java.util.ArrayList<>(), b = new java.util.ArrayList<>();
        for (tech.kousozo.tahoetv.core.M3u.Channel c : in) {
            String u = c.getUrl().toLowerCase(java.util.Locale.ROOT);
            boolean official = u.contains("tvri.go.id")
                    || u.contains("kompas.tv") || u.contains("rctiplus") || u.contains("mncnow") || u.contains("metrotvnews") || u.contains("tvonenews");
            (official ? a : b).add(c);
        }
        a.addAll(b); return a;
    }

    boolean classicSkipAuto;
    /** Classic: like a TV from before 2020, turning it on (or coming back from an app) shows the broadcast itself, full screen. */
    void classicAuto(int tries) {
        // Classic 2013 no longer plays a channel behind the menu: it only waits for the channel list to fill the top shelf
        if (!Cfg.plain(this) || classicTv) return;
        if (Live.cached == null || Live.cached.isEmpty()) { if (tries < 30) ui.postDelayed(() -> classicAuto(tries + 1), 1000); return; }
        renderHero();
        if (true) return;
        if (classicSkipAuto) { classicSkipAuto = false; return; }
        if (!resumed || sheet != null || profiles != null || Live.cached == null || Live.cached.isEmpty()) {
            if (tries < 30) ui.postDelayed(() -> classicAuto(tries + 1), 1000); // channels still loading
            return;
        }
        row = 0; col = 0; enterClassicTv();
    }

    void classicZap(int dir) {
        if (Live.cached == null) return; // the list was dropped (low memory): nothing to zap through
        int n = Live.cached.size() + 1; // 000 is the ONCE channel
        classicCh = ((classicCh + dir) % n + n) % n;
        classicBanner();
        classicPlay();
    }

    /** Classic channel numbers: 000 is the ONCE channel (always plays), then the viewer's channels from 001. */
    java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> classicSources(int ch) {
        java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> src = new java.util.ArrayList<>();
        if (ch <= 0 || Live.cached == null || ch > Live.cached.size()) { // 000: the Studio schedule, the ONCE intro loop behind it
            tech.kousozo.tahoetv.core.M3u.Channel prog = Channel000.source();
            if (prog != null) src.add(prog);
            src.add(LiveTv.ONCE_CHANNEL.getChannel());
            return src;
        }
        tech.kousozo.tahoetv.core.LocalTv.Entry en = Live.cached.get(ch - 1);
        java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> raw = new java.util.ArrayList<>();
        raw.add(en.getChannel()); raw.addAll(en.getAlternates());
        src.addAll(officialFirst(tech.kousozo.tahoetv.core.SourceHealth.order(raw)));
        return src;
    }

    String classicName(int ch) { return ch <= 0 || Live.cached == null || ch > Live.cached.size() ? Channel000.name() : Live.cached.get(ch - 1).getName(); }

    String c000Url; // the channel-000 programme the player was given
    final Runnable c000Next = () -> { if (classicTv && classicCh == 0) Channel000.refresh(this, () -> { if (classicTv && classicCh == 0) classicPlay(); }, true); }; // a programme ended: on to the next one
    private void classicPlay() {
        if (classicCh == 0) { // the Studio schedule: fetch it, and follow it when the programme changes
            Channel000.refresh(this, () -> {
                tech.kousozo.tahoetv.core.M3u.Channel s = Channel000.source();
                String u = s == null ? LiveTv.ONCE_URL : s.getUrl();
                if (classicTv && classicCh == 0 && !u.equals(c000Url)) classicPlay();
            });
            ui.removeCallbacks(c000Next);
            long left = Channel000.remainingMs();
            if (left > 0) ui.postDelayed(c000Next, left + 1500);
            tech.kousozo.tahoetv.core.M3u.Channel s = Channel000.source();
            c000Url = s == null ? LiveTv.ONCE_URL : s.getUrl();
        }
        java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> src = classicSources(classicCh);
        hero.previewChannels(src);
        hero.livePreview.loud(true);
        classicNotice(null); classicBanner();
        final int ch = classicCh;
        ui.removeCallbacks(classicCheck);
        classicCheck = () -> { if (classicTv && classicCh == ch && !hero.livePreview.showing()) classicNotice(String.format(java.util.Locale.ROOT, "%03d  %s", ch, classicName(ch))); };
        ui.postDelayed(classicCheck, 15000);
    }

    LinearLayout classicBar; TextView classicNum, classicChName, classicMeta;
    final Runnable hideBanner = () -> { if (classicBar != null) classicBar.setVisibility(View.GONE); };
    /** Classic: the channel banner of a 2017 TV: big number, channel name, then date, time and weather, for 4 seconds. */
    void classicBanner() {
        if (classicBar == null) {
            classicBar = new LinearLayout(this); classicBar.setGravity(Gravity.CENTER_VERTICAL);
            classicBar.setPadding((int) dp(24), (int) dp(14), (int) dp(28), (int) dp(14));
            classicBar.setBackground(Ui.solidRound(0xF21B2A35, dp(6)));
            classicNum = Ui.text(this, 40, 700, 0xFFFFC233);
            LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
            classicChName = Ui.text(this, 22, 700, Ui.TEXT); classicMeta = Ui.text(this, 14, 500, 0xFFB8C4CC);
            col.addView(classicChName); col.addView(classicMeta);
            classicBar.addView(classicNum);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2); cl.leftMargin = (int) dp(20); classicBar.addView(col, cl);
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            bl.leftMargin = bl.rightMargin = (int) M; bl.bottomMargin = (int) dp(36);
            root.addView(classicBar, bl);
        }
        classicNum.setText(String.format(java.util.Locale.ROOT, "%03d", classicCh));
        String prog = classicCh == 0 ? Channel000.programTitle() : "";
        classicChName.setText(prog.isEmpty() ? classicName(classicCh) : classicName(classicCh) + "  ·  " + prog);
        String date = new java.text.SimpleDateFormat("EEEE, d MMMM", new java.util.Locale(TvViewer.get(this).getLanguage())).format(new java.util.Date());
        org.json.JSONObject cur = weather == null ? null : weather.optJSONObject("current");
        String w = cur == null ? "" : "   ·   " + Math.round(cur.optDouble("temperature_2m")) + "° " + Weather.text(this, cur.optInt("weather_code"));
        classicMeta.setText(date + "   ·   " + (clock == null ? "" : clock.getText()) + w);
        classicBar.setVisibility(View.VISIBLE); classicBar.bringToFront();
        ui.removeCallbacks(hideBanner); ui.postDelayed(hideBanner, 4000);
    }

    Runnable classicCheck; TextView classicMsg;
    /** Classic: a channel that will not play says so in big letters, instead of a black screen. null hides it. */
    void classicNotice(String channel) {
        if (channel == null) { if (classicMsg != null) classicMsg.setVisibility(View.GONE); return; }
        if (classicMsg == null) {
            classicMsg = Ui.text(this, 22, 600, Ui.TEXT); classicMsg.setSingleLine(false); classicMsg.setGravity(Gravity.CENTER);
            classicMsg.setPadding((int) dp(28), (int) dp(18), (int) dp(28), (int) dp(18));
            classicMsg.setBackground(Ui.solidRound(0xD9101010, dp(16)));
            root.addView(classicMsg, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        }
        classicMsg.setText(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.classic_unavailable", channel));
        classicMsg.setVisibility(View.VISIBLE); classicMsg.bringToFront();
    }

    /** Compact posters: popular on Netflix (TMDB) and trending on YouTube, interleaved; empty without those keys (channel cards then). */
    List<Trending.Video> posters() {
        if (Cfg.lite(this)) return Collections.emptyList(); // Lite: no poster row (big bitmaps on a 1 GB stick)
        if (!served.isEmpty()) return served.size() > 6 ? served.subList(0, 6) : served; // from the ONCE server, no keys needed
        List<Trending.Video> out = new ArrayList<>();
        for (int i = 0; out.size() < 6 && (i < netflix.size() || i < trending.size()); i++) {
            if (i < netflix.size()) out.add(netflix.get(i));
            if (i < trending.size() && out.size() < 6) out.add(trending.get(i));
        }
        return out;
    }

    void openPoster(int i) {
        List<Trending.Video> p = posters(); if (i >= p.size()) return;
        Trending.Video v = p.get(i);
        if (served.contains(v) ? "netflix".equals(v.channel) : netflix.contains(v)) { App a = null; for (App x : all) if (x.pkg.equals(Netflix.PKG)) a = x; if (a != null) launch(a); else toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_cannot_open")); }
        else start(Trending.watch(v.id), Trending.YT);
    }

    FrameLayout posterRow;
    /** The row of reference picture 2: one wide poster first, then narrower ones, each with its title under it. */
    void showPosters(int top, float h) {
        List<Trending.Video> p = posters();
        if (posterRow == null) { posterRow = new FrameLayout(this); posterRow.setClipChildren(false); dockLayer.addView(posterRow, new FrameLayout.LayoutParams(-1, -1)); }
        posterRow.setVisibility(View.VISIBLE);
        float g = dp(14), cap = dp(22), ph = h - cap, total = W - 2 * M;
        float wide = total * 0.42f, narrow = (total - wide - g * (p.size() - 1)) / Math.max(1, p.size() - 1);
        StringBuilder ids = new StringBuilder(); for (Trending.Video v : p) ids.append(v.id).append('|');
        if (!ids.toString().equals(posterRow.getTag())) { // new list (not just a new count): rebuild
            posterRow.setTag(ids.toString());
            posterRow.removeAllViews();
            float x = M;
            for (int i = 0; i < p.size(); i++) {
                float w = i == 0 ? wide : narrow;
                ImageView im = new ImageView(this); im.setScaleType(ImageView.ScaleType.CENTER_CROP);
                loadPoster(im, p.get(i).thumb, (int) w);
                im.setBackgroundColor(0xFF2C2C2E); Ui.clip(im, dp(14));
                posterRow.addView(im, at(x, top, w, ph));
                boolean lt = tv.clean.home.theme.Variant.light(this); // Light / Colourful: dark titles, no glow
                TextView t = Ui.text(this, 14, 600, lt ? 0xFF111318 : Ui.TEXT); t.setText(p.get(i).title); if (!lt) t.setShadowLayer(dp(6), 0, 0, 0x66000000);
                posterRow.addView(t, at(x + dp(4), top + ph + dp(4), w, -2));
                x += w + g;
            }
        }
        for (int i = 0; i < p.size(); i++) { // focus: a white ring and a small lift, like the dock
            View im = posterRow.getChildAt(i * 2);
            boolean f = row == STRIP && col == i;
            im.setForeground(f ? Ui.focusRing(this, dp(14)) : null);
            im.animate().scaleX(f ? 1.05f : 1f).scaleY(f ? 1.05f : 1f).setDuration(ms0()).start();
        }
    }

    /** Decodes a poster off the main thread, sampled down to about its on-screen width (low-end sticks: little heap). */
    void loadPoster(ImageView im, java.io.File f, int width) {
        Net.local.execute(() -> {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
            int sample = 1; while (o.outWidth / (sample * 2) >= width) sample *= 2;
            o = new android.graphics.BitmapFactory.Options(); o.inSampleSize = sample; o.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
            if (b != null) ui.post(() -> { if (im.isAttachedToWindow() || im.getParent() != null) im.setImageBitmap(b); });
        });
    }

    final Runnable compactPass = this::compactChrome;

    boolean compactLook() { return "compact".equals(style(this)) && !TvViewer.simpleMode(this); }

    TextView bigClock, bigDate, cardsLabel;
    /** Compact: a large clock in the middle of the wallpaper with the date and weather above it (no hero text). */
    void compactChrome() {
        if (!compactLook() || first != null) return;
        if (bigClock == null) {
            LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setGravity(Gravity.CENTER_HORIZONTAL);
            bigDate = Ui.text(this, 18, 500, Ui.TEXT); bigDate.setShadowLayer(dp(6), 0, 0, 0x66000000);
            bigClock = Ui.text(this, 120, 200, Ui.TEXT); bigClock.setIncludeFontPadding(false); bigClock.setShadowLayer(dp(10), 0, 0, 0x55000000);
            bigDate.setGravity(Gravity.CENTER); bigClock.setGravity(Gravity.CENTER);
            box.addView(bigDate, new LinearLayout.LayoutParams(-1, -2)); box.addView(bigClock, new LinearLayout.LayoutParams(-1, -2));
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP); bl.topMargin = (int) (H * 0.12f);
            root.addView(box, 1, bl);
            cardsLabel = Ui.text(this, 15, 600, Ui.TEXT); cardsLabel.setShadowLayer(dp(6), 0, 0, 0x66000000);
            dockLayer.addView(cardsLabel, at(M, 0, W - 2 * M, -2));
        }
        greeting.setVisibility(View.INVISIBLE); clock.setVisibility(View.GONE);
        hero.block.setVisibility(View.INVISIBLE);
        if (tv.clean.home.theme.Variant.light(this)) hero.setScrims(false); // the bright wallpaper as it is: no dark vignette
        if (tv.clean.home.theme.Variant.light(this)) { // Light / Colourful variations: dark ink on the bright wallpaper, no glow shadows
            bigClock.setTextColor(0xFF111318); bigDate.setTextColor(0xFF5B6170); cardsLabel.setTextColor(0xFF111318);
            bigClock.setShadowLayer(0, 0, 0, 0); bigDate.setShadowLayer(0, 0, 0, 0); cardsLabel.setShadowLayer(0, 0, 0, 0);
        }
        bigClock.setText(clock.getText());
        bigClock.setTextSize(posters().isEmpty() ? 120 : 72);
        org.json.JSONObject cur = weather == null ? null : weather.optJSONObject("current");
        String date = new SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag(TvViewer.get(this).getLanguage())).format(new Date());
        bigDate.setText(date + (cur == null ? "" : "   ·   " + Math.round(cur.optDouble("temperature_2m")) + "° " + Weather.text(this, cur.optInt("weather_code"))));
        cardsLabel.setText(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.compact_channels"));
        boolean pst = posterRow != null && posterRow.getVisibility() == View.VISIBLE;
        if (pst) cardsLabel.setText(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.compact_for_you"));
        if (pst && posterRow.getChildCount() > 0) { cardsLabel.setVisibility(View.VISIBLE); cardsLabel.setY(posterRow.getChildAt(0).getY() - dp(30)); }
        else if (liveStrip.getVisibility() == View.VISIBLE) { cardsLabel.setVisibility(View.VISIBLE); cardsLabel.setY(liveStrip.getY() - dp(30)); } else cardsLabel.setVisibility(View.GONE);
    }

    /** Width the theme's widget column takes beside the channel cards (0 when widgets are off, or in Mac where the Dock is low). */
    float widgetsRoom() {
        if (macLook(this) || TvViewer.simpleMode(this)) return 0;
        tv.clean.home.theme.Theme t = curTheme();
        if (!t.offered().contains(tv.clean.home.theme.Part.WIDGETS) || !part(tv.clean.home.theme.Part.WIDGETS)) return 0;
        String sz = tv.clean.home.theme.Widgets.size(this);
        return dp(230 * ("s".equals(sz) ? 0.85f : "l".equals(sz) ? 1.15f : 1f)) + dp(24);
    }

    /** How many poster cards fit on the Classic top shelf. */
    int classicShelfCount() { float cw = H * 0.29f * 0.68f, g = dp(22); return Math.max(1, (int) ((W - 2 * M + g) / (cw + g))); }

    View stage;
    /** Classic 2013: the glossy stage sits right above the wallpaper layer, under the top bar, shelf and tiles. */
    void classicStage(boolean on) {
        if (on && stage == null) { stage = new View(this); stage.setBackground(classicStage()); root.addView(stage, root.indexOfChild(hero) + 1, new FrameLayout.LayoutParams(-1, -1)); }
        else if (!on && stage != null) { root.removeView(stage); stage = null; }
    }

    TextView classicLine;
    /** Classic: one line over the panel: the focused app (or channel), then the time and the weather. */
    void classicInfo() {
        if (classicLine == null) {
            classicLine = Ui.text(this, 15, 700, 0xFFD6D9DE); // 2013: the shelf header ("Top Movies") sits over the posters
            dockLayer.addView(classicLine, at(M, H * 0.065f, W - 2 * M, -2));
        }
        App a = row == 0 ? focusedApp() : null;
        String name = a != null ? a.label : row == STRIP && Live.cached != null && col < Live.cached.size() ? Live.cached.get(col).getName() : ""; // Classic has no match cards
        String time = clock == null ? "" : clock.getText().toString(); // the same clock as the top corner (region time zone)
        org.json.JSONObject cur = weather == null ? null : weather.optJSONObject("current");
        String w = cur == null ? "" : "  ·  " + Math.round(cur.optDouble("temperature_2m")) + "° " + Weather.text(this, cur.optInt("weather_code"));
        String date = new java.text.SimpleDateFormat("EEE, d MMM", new java.util.Locale(TvViewer.get(this).getLanguage())).format(new java.util.Date());
        classicLine.setText((name.isEmpty() ? "" : name + "      ") + date + "  ·  " + time + w);
    }

    /** Football first: the next two matches lead the channel cards. */
    java.util.List<tech.kousozo.tahoetv.core.Football.Match> stripLead() { return Bola.lead(this, 2); }

    boolean stripAvailable() {
        if (dock.isEmpty() || Live.cached == null || Live.cached.isEmpty() || minimal(this) || !part(tv.clean.home.theme.Part.CHANNELS)) return false;
        if ((!"tvos".equals(style(this)) || contentFirst(this)) && !TvViewer.simpleMode(this)) return true; // Compact: the channel cards sit above every app
        int i = row == 0 ? col : Math.min(lastDockCol, dock.size() - 1);
        return i < dock.size() && dock.get(i).pkg.equals(LiveTv.PKG);
    }

    final Runnable trendTick = () -> { trendIndex++; renderHero(); };

    static boolean macLook(android.content.Context c) { return "mac".equals(Cfg.p(c).getString("home_style", "tvos")); }
    /** Mac and Compact (One UI) show every app as an icon instead of a banner. */
    static boolean iconLook(android.content.Context c) { String s = Cfg.p(c).getString("home_style", "tvos"); return "mac".equals(s) || "compact".equals(s); }

    // ---------------------------------------------------------------- theme components (theme/<id>/)

    tv.clean.home.theme.Theme theme;
    final java.util.List<tv.clean.home.theme.Component> themeParts = new ArrayList<>();

    /** Whether the current theme shows this part (its default, or the user's switch in Settings). */
    /** The Classic stage in the chosen variation; Linen decodes its photo at half size (RGB_565, under 1 MB). */
    ClassicStage classicStage() {
        String v = tv.clean.home.theme.Variant.of(this, "classic");
        Bitmap linen = null;
        if ("linen".equals(v)) try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inPreferredConfig = Bitmap.Config.RGB_565; o.inSampleSize = 2;
            linen = BitmapFactory.decodeResource(getResources(), R.drawable.theme_classic_linen, o);
        } catch (OutOfMemoryError | RuntimeException ignored) { }
        return new ClassicStage(H * 0.47f, v, linen);
    }

    /** The "content first" preference: Home leads with what's on (the v2 screen drafts) instead of the look's calm v1 layout. */
    static boolean contentFirst(android.content.Context c) { return Cfg.p(c).getBoolean("content_first", false) && !Look.dot(c); }

    boolean part(tv.clean.home.theme.Part p) {
        if (p == tv.clean.home.theme.Part.HERO && tv.clean.home.theme.Variant.kids(this) && !TvViewer.simpleMode(this)) return false; // Kids variation: no hero text
        if (p == tv.clean.home.theme.Part.WIDGETS && FirstHome.wanted(this)) return false; // the drafts' Home draws its own widgets
        if (contentFirst(this) && !TvViewer.simpleMode(this)) { // v2 drafts: what's on leads, apps follow, widgets step aside
            if (p == tv.clean.home.theme.Part.HERO || p == tv.clean.home.theme.Part.CHANNELS) return true;
            if (p == tv.clean.home.theme.Part.WIDGETS) return false;
        }
        return TvViewer.simpleMode(this) || curTheme().on(this, p);
    }

    tv.clean.home.theme.Theme curTheme() {
        String id = Cfg.p(this).getString("home_style", "tvos");
        if (theme == null || !theme.id().equals(id)) {
            for (tv.clean.home.theme.Component c : themeParts) c.detach(this);
            themeParts.clear();
            theme = tv.clean.home.theme.Theme.of(id);
            for (tv.clean.home.theme.Component c : theme.components()) { c.attach(this); themeParts.add(c); }
        }
        return theme;
    }

    /** Rebuild the theme's components (an option read at build time changed), then re-apply it. */
    void themeReset() {
        for (tv.clean.home.theme.Component c : themeParts) c.detach(this);
        themeParts.clear(); theme = null;
        themeSync();
    }

    /** Re-apply the theme: swap its components if it changed, then show or hide every part. */
    void themeSync() {
        curTheme();
        if (!minimal(this) && clock != null) clock.setVisibility(part(tv.clean.home.theme.Part.CLOCK) ? View.VISIBLE : View.GONE);
        themeShow(true);
        themeUpdate();
    }

    void themeShow(boolean want) {
        boolean free = want && sheet == null && profiles == null && row < 1 && !TvViewer.simpleMode(this) && (clean == null || clean.library == null);
        for (tv.clean.home.theme.Component c : themeParts)
            c.show(free && !mc() && part(c.part())); // the ONCE Live home has its own hero and cards: every part gives way to it
    }

    private final Runnable modulesDraw = () -> { themeUpdate(); if (sheetView instanceof ModuleBoard) ((ModuleBoard) sheetView).fill(); };
    private final Runnable sourcesDraw = () -> { if (row != -2 && sheet == null && profiles == null) buildChips(); modulesChanged(); }; // not while the chip row is being navigated
    /** Something at the TV's sockets was switched on or off; a port can flicker while a device starts. */
    void sourcesChanged() { ui.removeCallbacks(sourcesDraw); ui.postDelayed(sourcesDraw, 1500); }

    /** News, scores or rates came in: draw the modules again, once for all that came together. */
    void modulesChanged() { ui.removeCallbacks(modulesDraw); ui.postDelayed(modulesDraw, 150); }

    /** The modules beside Home, in the viewer's order: {type, heading, large line, second line, more lines…}. */
    @Override public List<String[]> modules() {
        List<String[]> out = new ArrayList<>();
        Modul.ask(this);
        for (tech.kousozo.tahoetv.core.Modules.Item i : Modul.shown(this)) {
            Modul.Card c = Modul.card(this, i); if (c.none()) continue; List<String> l = new ArrayList<>(Arrays.asList(i.getType(), c.head, c.big, c.sub)); l.addAll(c.lines);
            out.add(l.toArray(new String[0]));
        }
        return out;
    }

    void themeUpdate() { for (tv.clean.home.theme.Component c : themeParts) c.update(this); }

    // Host: what theme components may use
    @Override public android.content.Context ctx() { return this; }
    @Override public FrameLayout layer() { return root; }
    @Override public int floor() {
        if (clean != null) return (int) (clean.dockTop - clean.px(30));
        return dockTiles.isEmpty() ? (int) (H * 0.8f) : (int) (((FrameLayout.LayoutParams) dockTiles.get(0).getLayoutParams()).topMargin - tileH * 0.25f - dp(12));
    }
    @Override public float px(float v) { return dp(v); }
    @Override public int screenW() { return (int) W; }
    @Override public int screenH() { return (int) H; }
    @Override public int margin() { return (int) M; }
    @Override public String lang() { return TvViewer.get(this).getLanguage(); }
    @Override public TextView label(float size, int weight, int color) { return Ui.text(this, size, weight, color); }
    @Override public JSONObject weatherNow() { return weather == null ? null : weather.optJSONObject("current"); }
    @Override public JSONObject weatherDaily() { return weather == null ? null : weather.optJSONObject("daily"); }
    @Override public String weatherText(int code) { return Weather.text(this, code); }
    @Override public String nextPrayerLine() { return Prayer.next(this) == null ? "" : prayerLine(); }
    @Override public String nextPrayerCountdown() { Object[] n = Prayer.next(this); return n == null ? "" : Prayer.countdown(this, (Long) n[1]); }
    @Override public JSONObject phoneMedia() { return phoneMedia; }
    @Override public java.util.TimeZone zone() { return Prayer.tz(this); }

    /** What fills the screen behind the focused app: its colours and mark when ONCE draws it, else its own banner. */
    private Drawable backdrop(App a) { Drawable d = Pack.stage(this, a); return d != null ? d : a.icon ? null : a.banner; }

    void renderHero() {
        if (hero != null) themeSync();
        if (compactLook()) { ui.removeCallbacks(compactPass); ui.post(compactPass); } // after this pass has placed the cards; one pending pass at most
        if (hero == null) return;
        if (first != null && !mcOpen && row < 1) { // content first: FirstHome lays out the channels, apps and widgets itself
            ui.removeCallbacks(trendTick); liveStrip.hide(); if (posterRow != null) posterRow.setVisibility(View.GONE);
            hero.stopPreview(); hero.context(null); heroAction.setVisibility(View.GONE);
            first.refresh();
            return;
        }
        if (Cfg.plain(this) && !classicTv && row < 1 && !dockTiles.isEmpty()) { // Classic 2013: a still stage, the shelf always up top
            ui.removeCallbacks(trendTick);
            hero.stopPreview(); hero.block.setVisibility(View.INVISIBLE); heroAction.setVisibility(View.GONE);
            if (Live.cached == null || Live.cached.isEmpty() || !part(tv.clean.home.theme.Part.CHANNELS)) { liveStrip.hide(); return; }
            float ch = H * 0.29f, cw = ch * 0.68f, g = dp(22);
            FrameLayout.LayoutParams sp = (FrameLayout.LayoutParams) liveStrip.getLayoutParams();
            if (sp.topMargin != (int) (H * 0.13f)) { sp.leftMargin = (int) M; sp.topMargin = (int) (H * 0.13f); liveStrip.setLayoutParams(sp); }
            liveStrip.show(Live.cached, classicShelfCount(), cw, ch, g);
            liveStrip.setFocusIndex(row == STRIP ? col : -1, ms0());
            return;
        }
        if (mc() && row < 1) return; // the Figma Home drives the hero
        if (minimal(this)) { if (Skin.on(this) != null) hero.calm(true); // wallpaper only: no app artwork, previews, hero text or channel shelf
            ui.removeCallbacks(trendTick);
            liveStrip.hide(); if (posterRow != null) posterRow.setVisibility(View.GONE);
            hero.stopPreview(); hero.context(null);
            hero.block.setVisibility(View.INVISIBLE); heroAction.setVisibility(View.GONE);
            minimalChrome();
            return;
        }
        ui.removeCallbacks(trendTick);
        App a = idle ? null : row == 0 ? focusedApp() : (row == -1 || row == STRIP) && !dock.isEmpty() ? dock.get(Math.min(lastDockCol, dock.size() - 1)) : null;
        boolean cf = contentFirst(this) && !TvViewer.simpleMode(this);
        boolean hello = a == null && !cf && Acct.greeting(this) && part(tv.clean.home.theme.Part.GREETING) && !tv.clean.home.theme.Variant.kids(this); // at rest the greeting is the headline
        greeting.animate().alpha(hello ? 0f : 1f).setDuration(ms0()).start();
        hero.calm(a == null && !cf);
        if (cf) for (App d : dock) if (d.pkg.equals(LiveTv.PKG)) { a = d; break; } // content first: what's on leads
        heroAction.setVisibility(a == null || !part(tv.clean.home.theme.Part.HERO) ? View.GONE : View.VISIBLE);
        if (a != null && a.pkg.equals(Trending.YT) && !trending.isEmpty()) {
            hero.stopPreview();
            String lang = TvViewer.get(this).getLanguage();
            Trending.Video v = trending.get(trendIndex % trending.size());
            hero.context(v.thumb);
            hero.text(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_trending_yt", String.valueOf(trendIndex % trending.size() + 1)), v.title, v.channel + (v.views.isEmpty() ? "" : "  ·  " + v.views));
            String playVid = tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_play_video");
            heroActionIcon.setImageResource(R.drawable.ic_play); heroActionText.setText(playVid); heroAction.setContentDescription(playVid);
            if (row == 0 && !Cfg.lite(this)) ui.postDelayed(trendTick, 7000); // hold still while the button is focused
            return;
        }
        if (a != null && a.pkg.equals(Netflix.PKG) && !netflix.isEmpty()) {
            hero.stopPreview();
            String lang = TvViewer.get(this).getLanguage();
            Trending.Video v = netflix.get(trendIndex % netflix.size());
            hero.context(v.thumb);
            hero.text(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_netflix_pop", String.valueOf(trendIndex % netflix.size() + 1)), v.title, v.channel);
            String openNf = tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_open_netflix");
            heroActionIcon.setImageResource(R.drawable.ic_play); heroActionText.setText(openNf); heroAction.setContentDescription(openNf);
            if (row == 0 && !Cfg.lite(this)) ui.postDelayed(trendTick, 7000);
            return;
        }
        boolean onLive = a != null && a.pkg.equals(LiveTv.PKG) && Live.cached != null && !Live.cached.isEmpty() && (row == 0 || row == -1 || row == STRIP)
                || ((!"tvos".equals(style(this)) || cf) && !TvViewer.simpleMode(this) && Live.cached != null && !Live.cached.isEmpty() && row <= 0 && !mc());
        if (onLive && !part(tv.clean.home.theme.Part.CHANNELS)) onLive = false; // the theme (or the user) turned the channel list off
        if (onLive) {
            boolean cards = (!"tvos".equals(style(this)) || cf) && !TvViewer.simpleMode(this);
            float cw = cards ? (W - 2 * M - widgetsRoom() - (Cfg.plain(this) ? 5 : 3) * dp(14)) / (Cfg.plain(this) ? 6f : 4f) : Math.min(dp(170), (W - 2 * M - widgetsRoom() - 4 * dp(14)) / 5f), ch = cards ? cw * 9 / 16f : H * 0.11f;
            FrameLayout.LayoutParams sp = (FrameLayout.LayoutParams) liveStrip.getLayoutParams();
            // Above the magnified dock and its label: bigger tiles (simple mode, Classic) push the shelf up instead of under them
            int stripTop = (int) (H * 0.575f);
            if (!dockTiles.isEmpty()) {
                int dockTop = ((FrameLayout.LayoutParams) dockTiles.get(0).getLayoutParams()).topMargin;
                stripTop = (int) Math.min(stripTop, dockTop - tileH * 0.25f - dp(52) - ch - dp(10));
            }
            if (cards && !dockTiles.isEmpty()) { // Compact: size the cards to the room between the Watch button and the app row
                float top = Cfg.plain(this) ? H * 0.55f + dp(50) : compactLook() && !posters().isEmpty() ? H * 0.40f : H * 0.555f; // posters: taller row, smaller clock // below the hero's Watch button (it sits inside hero.block, so its own Y is not on this grid)
                float bottom = ((FrameLayout.LayoutParams) dockTiles.get(0).getLayoutParams()).topMargin - tileH * 0.15f - dp(14);
                ch = compactLook() && !posters().isEmpty() ? bottom - top : Math.max(dp(48), Math.min(ch, bottom - top)); cw = Math.min(cw, ch * 16 / 9f);
                stripTop = (int) (bottom - ch);
            }
            float actionBottom = heroAction.getVisibility() == View.VISIBLE && heroAction.getHeight() > 0 ? heroAction.getY() + heroAction.getHeight() : 0;
            if (TvViewer.simpleMode(this) || stripTop < actionBottom + dp(8)) { liveStrip.hide(); stripTop = -1; } // no room: the dock alone, nothing on top of the Watch button
            if (stripTop < 0) { /* hidden */ }
            else if (sp.leftMargin != (int) M || sp.topMargin != stripTop) { // no requestLayout on every D-pad move
                sp.leftMargin = (int) M; sp.topMargin = stripTop;
                liveStrip.setLayoutParams(sp);
            }
            if (Cfg.plain(this) && !dockTiles.isEmpty()) { // Classic 2013: the top shelf, poster cards over a reflective floor
                ch = H * 0.29f; cw = ch * 0.68f; stripTop = (int) (H * 0.12f);
                if (sp.topMargin != stripTop) { sp.leftMargin = (int) M; sp.topMargin = stripTop; liveStrip.setLayoutParams(sp); }
            }
            if (stripTop >= 0 && compactLook() && !posters().isEmpty()) { liveStrip.hide(); showPosters(stripTop, ch); } // Compact: posters instead of channel cards
            else if (stripTop >= 0) {
                if (posterRow != null) posterRow.setVisibility(View.GONE);
                liveStrip.lead(this, Cfg.plain(this) ? new java.util.ArrayList<>() : stripLead());
                liveStrip.show(Live.cached, Cfg.plain(this) ? (int) ((W - 2 * M + dp(22)) / (cw + dp(22))) : cards ? 4 : 5, cw, ch, Cfg.plain(this) ? dp(22) : dp(14));
                liveStrip.setFocusIndex(row == STRIP ? col : -1, ms0());
            }
        } else { liveStrip.hide(); if (posterRow != null) posterRow.setVisibility(View.GONE); }
        if (classicTv) return; // full-screen TV: the channel stays as zapped
        if (Cfg.plain(this)) { // Classic: live TV fills the screen behind the panel: the current channel unless a card is focused
            hero.block.setVisibility(View.INVISIBLE); heroAction.setVisibility(View.GONE);
            java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> src = classicSources(row == STRIP ? col + 1 : classicCh);
            hero.stopPreview(); // 2013: a still stage, the picture starts when a channel is chosen
            return;
        }
        if (a != null) hero.context(backdrop(a), a.pkg); // the focused app's own artwork fills the background
        else hero.context(null);
        App next = travel == 0 ? null : appAt(row, col + travel);
        if (next != null) hero.prefetch(backdrop(next), next.pkg); // predictive: ready before focus gets there
        if (a != null && a.pkg.equals(LiveTv.PKG)) {
            String lang = TvViewer.get(this).getLanguage();
            String sub = tech.kousozo.tahoetv.core.CountryCatalog.featuredSubtitle(
                    Live.cached != null ? Live.cached : Collections.emptyList(),
                    TvViewer.get(this).getCountry(), lang);
            java.util.List<tech.kousozo.tahoetv.core.LocalTv.Entry> chans = Live.cached; // a background reload can swap or clear it
            java.util.List<tech.kousozo.tahoetv.core.Football.Match> lead = row == STRIP && !Cfg.plain(this) ? stripLead() : new java.util.ArrayList<>();
            if (row == STRIP && col < lead.size()) { // a match: who plays, when, and where it airs
                tech.kousozo.tahoetv.core.Football.Match m = lead.get(col);
                hero.text(m.getLeague(), m.getName(), Sports.when(this, lang, m.getAt(), Prayer.tz(this)) + "  ·  " + Bola.place(this, Bola.where(this, m)));
                String act = tech.kousozo.tahoetv.core.I18n.get(lang, Bola.playing(m) ? "home.watch" : Reminder.has(this, "match|" + m.getId()) ? "remind.on" : "remind.me");
                heroActionIcon.setImageResource(Bola.playing(m) ? R.drawable.ic_play : R.drawable.ic_bell); heroActionText.setText(act); heroAction.setContentDescription(act);
                hero.stopPreview();
                return;
            }
            final int ci = col - lead.size();
            if (row == STRIP && chans != null && ci < chans.size()) { // a channel of the shelf is focused: the hero becomes that channel
                tech.kousozo.tahoetv.core.LocalTv.Entry en = chans.get(ci);
                hero.text(tech.kousozo.tahoetv.core.OnboardingText.INSTANCE.category(lang, en.getCategory()), en.getName(), sub);
                java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> raw1 = new java.util.ArrayList<>();
                raw1.add(en.getChannel()); raw1.addAll(en.getAlternates());
                java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> one = new java.util.ArrayList<>();
                for (tech.kousozo.tahoetv.core.M3u.Channel c1 : tech.kousozo.tahoetv.core.SourceHealth.order(raw1))
                    if (!c1.getDrm() && !tech.kousozo.tahoetv.core.Drm.isDash(c1.getUrl(), c1.getDrmType(), c1.getManifestType())) one.add(c1);
                String w1 = tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_watch_livetv");
                heroActionIcon.setImageResource(R.drawable.ic_play); heroActionText.setText(w1); heroAction.setContentDescription(en.getName());
                if (sheet == null && profiles == null && !one.isEmpty()) hero.previewChannels(one); else hero.stopPreview();
                return;
            }
            hero.text(tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_featured_badge"), "ONCE Live", sub);
            heroActionIcon.setImageResource(R.drawable.ic_play);
            String watchTxt = tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_watch_livetv");
            heroActionText.setText(watchTxt); heroAction.setContentDescription(watchTxt);
            // every playable source of the first channels, healthiest first: the preview walks through them until one plays
            java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> previewList = new java.util.ArrayList<>();
            if (Live.cached != null) {
                for (tech.kousozo.tahoetv.core.LocalTv.Entry en : Live.cached) {
                    java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> raw = new java.util.ArrayList<>();
                    raw.add(en.getChannel()); raw.addAll(en.getAlternates());
                    for (tech.kousozo.tahoetv.core.M3u.Channel c0 : officialFirst(tech.kousozo.tahoetv.core.SourceHealth.order(raw))) {
                        if (!c0.getDrm() && !tech.kousozo.tahoetv.core.Drm.isDash(c0.getUrl(), c0.getDrmType(), c0.getManifestType())) previewList.add(c0);
                    }
                    if (previewList.size() >= 6) break;
                }
            }
            if (row <= 0 && sheet == null && profiles == null && !previewList.isEmpty()) hero.previewChannels(previewList);
            else hero.stopPreview();
            return;
        }
        hero.stopPreview();
        if (a != null) {
            String lang = TvViewer.get(this).getLanguage();
            hero.text(tech.kousozo.tahoetv.core.I18n.get(lang, a.port && !HomeDock.cast(a) ? "tv.clean_inputs" : a.system ? "tv.home_sys_app" : "tv.home_dock_app"), a.label, tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_hold_ok_opts"));
            String openApp = tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_open_app", a.label);
            heroActionIcon.setImageResource(R.drawable.ic_play); heroActionText.setText(openApp); heroAction.setContentDescription(openApp);
            return;
        }
        // Idle: editorial date + weather + next prayer (+ phone music).
        String lang = TvViewer.get(this).getLanguage();
        JSONObject cur = weather == null ? null : weather.optJSONObject("current");
        SimpleDateFormat df = new SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag(lang));
        df.setTimeZone(Prayer.tz(this));
        String date = df.format(new Date());
        String w = cur == null ? "" : Math.round(cur.optDouble("temperature_2m")) + "° " + Weather.text(this, cur.optInt("weather_code"));
        Object[] n = Prayer.next(this);
        String p = n == null ? "" : tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_prayer_in", Prayer.label(this, n[0]), Prayer.countdown(this, (Long) n[1]));
        String meta = (phoneMedia != null ? phoneMedia.optString("title") + " — " + phoneMedia.optString("artist") + "  ·  " : "") + p;
        String city = Cfg.s(this, "city", R.string.city);
        if (hello && greeting.getText().length() > 0) { // "Selamat sore, Ani" with the date over it; weather, place and prayer in one line below
            StringBuilder line = new StringBuilder();
            for (String s : new String[]{w, city, meta}) if (s != null && !s.isEmpty()) line.append(line.length() == 0 ? "" : "  ·  ").append(s);
            hero.text(date, greeting.getText().toString(), line.toString());
            return;
        }
        // the weather sits right under the date; the city moves to the line below it
        hero.text(date, w.isEmpty() ? city : w, w.isEmpty() ? meta : city + (meta.isEmpty() ? "" : "  ·  " + meta));
    }

    void heroActivate() {
        if (dock.isEmpty()) return;
        int i = Math.min(lastDockCol, dock.size() - 1);
        if (contentFirst(this) && !TvViewer.simpleMode(this) && !minimal(this)) // content first: the hero is always ONCE Live, so is its Watch button
            for (int k = 0; k < dock.size(); k++) if (dock.get(k).pkg.equals(LiveTv.PKG)) { i = k; break; }
        App a = dock.get(i);
        if (a.pkg.equals(Trending.YT) && !trending.isEmpty()) { start(Trending.watch(trending.get(trendIndex % trending.size()).id), Trending.YT); return; }
        launch(a.launch, a, dockTiles.get(i));
    }

    // ---------------------------------------------------------------- launching

    void launch(App a) { launch(a.launch, a, focusedTile()); }

    /** A built-in module that is not installed: download and install it, then it opens from the same tile. */
    boolean installModule(App a) {
        if (a == null || a.module == null || a.module.installedPkg(this) != null) return false;
        AppInstaller.install(this, a.module, s -> toast(s));
        return true;
    }

    // J1/J2 launch + return (draft by Gemini 4 Neon, reviewed and reworked: the launch itself is the system clip reveal)
    private static final long RETURN_MS = 300L;
    private static final float BANNER_SCALE_DELTA = 0.22f;

    private final int[] launchLoc = new int[2];
    private LaunchOverlay launchOverlay;

    private void clearLaunchTransition() {
        if (launchOverlay != null) { launchOverlay.cancelAnim(); launchOverlay = null; }
        if (transition != null) {
            transition.animate().cancel();
            transition.setLayerType(View.LAYER_TYPE_NONE, null);
            root.removeView(transition);
            transition = null;
        }
    }

    private static final class LaunchOverlay extends android.view.ViewOutlineProvider
            implements android.animation.ValueAnimator.AnimatorUpdateListener, android.animation.Animator.AnimatorListener {
        final FrameLayout overlay;
        final ImageView banner;
        final java.lang.ref.WeakReference<Tile> tileRef;
        final float tileW, tileH, startRadius, screenW, screenH;
        float tileX, tileY, tileR, tileB, imgStartTx, imgStartTy;
        int clipL, clipT, clipR, clipB;
        float clipRadius, lastOpen, startOpen = 1f;
        android.animation.ValueAnimator anim;
        Runnable onEnd;
        boolean cancelled;

        LaunchOverlay(FrameLayout overlay, ImageView banner, Tile from,
                      float x, float y, float w, float h, float radius, float sw, float sh) {
            this.overlay = overlay;
            this.banner = banner;
            this.tileRef = new java.lang.ref.WeakReference<>(from);
            this.tileW = w;
            this.tileH = h;
            this.startRadius = radius;
            this.screenW = sw;
            this.screenH = sh;
            setTileLocation(x, y);
        }

        void setTileLocation(float x, float y) {
            tileX = x; tileY = y;
            tileR = x + tileW; tileB = y + tileH;
            imgStartTx = (x + tileW * 0.5f) - screenW * 0.5f;
            imgStartTy = (y + tileH * 0.5f) - screenH * 0.5f;
        }

        void setHardwareLayers(boolean on) {
            int type = on ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE;
            overlay.setLayerType(type, null);
            banner.setLayerType(type, null);
        }

        void apply(float open, float springOpen, float overlayAlpha) {
            float inv = 1f - open;
            clipL = Math.round(tileX * inv);
            clipT = Math.round(tileY * inv);
            clipR = Math.round(tileR + (screenW - tileR) * open);
            clipB = Math.round(tileB + (screenH - tileB) * open);
            clipRadius = startRadius * inv;
            overlay.invalidateOutline();

            float sInv = 1f - springOpen;
            banner.setTranslationX(imgStartTx * sInv);
            banner.setTranslationY(imgStartTy * sInv);
            float sc = 1f + BANNER_SCALE_DELTA * springOpen;
            banner.setScaleX(sc);
            banner.setScaleY(sc);
            banner.setAlpha(1f - 0.85f * open);
            overlay.setAlpha(overlayAlpha);
            lastOpen = open;
        }

        void startReturn(long durationMs, Runnable finish) {
            cancelAnim();
            cancelled = false;
            startOpen = lastOpen > 0f ? lastOpen : 1f;
            onEnd = finish;
            setHardwareLayers(true);
            anim = android.animation.ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(durationMs);
            anim.setInterpolator(Ui.out());
            anim.addUpdateListener(this);
            anim.addListener(this);
            anim.start();
        }

        void cancelAnim() {
            cancelled = true;
            android.animation.ValueAnimator a = anim;
            anim = null;
            if (a != null) {
                a.removeAllListeners();
                a.removeAllUpdateListeners();
                a.cancel();
            }
            setHardwareLayers(false);
        }

        @Override public void getOutline(View view, android.graphics.Outline outline) {
            outline.setRoundRect(clipL, clipT, clipR, clipB, clipRadius);
        }

        @Override public void onAnimationUpdate(android.animation.ValueAnimator va) {
            float p = va.getAnimatedFraction();
            float bp = p < 0f ? 0f : (p > 1f ? 1f : p);
            float open = startOpen * (1f - bp);
            apply(open, open, 1f - bp);
        }

        @Override public void onAnimationStart(android.animation.Animator a) {}
        @Override public void onAnimationRepeat(android.animation.Animator a) {}
        @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }

        @Override public void onAnimationEnd(android.animation.Animator a) {
            anim = null;
            setHardwareLayers(false);
            if (onEnd != null) {
                Runnable r = onEnd;
                onEnd = null;
                r.run();
            }
        }
    }

    /** The system reveals the app out of its tile; the waiting overlay lets Home shrink it back on return. */
    void launch(Intent intent, App a, Tile from) {
        if (installModule(a)) return;
        if (hero != null) hero.stopPreview();
        if (kids()) {
            tech.kousozo.tahoetv.core.KidsPolicy.EvalResult ev = Kids.evaluate(this);
            if (!ev.getAllowed()) {
                openSheet(new ParentalSheets.KidsBlocked(this, ev));
                return;
            }
            if (!LiveTv.PKG.equals(a.pkg)) {
                launchedKidsAppLabel = a.label;
                launchedKidsAtMs = System.currentTimeMillis();
            }
        }
        if (HomeDock.cast(a)) { openCast(); return; }
        if (a.port) { CleanHome.Inputs.open(this, a.pkg.substring(HomeDock.PORT.length())); return; } // the TV app shows it: nothing to shrink back or to suspend
        String reapable = LiveTv.PKG.equals(a.pkg) ? null : a.pkg; // recorded only once the app really started
        if (from == null || from.image == null || Ui.motion(this) == 0) { start(intent, reapable); return; }
        from.image.getLocationInWindow(launchLoc);
        float sw = from.w * from.scale, sh = from.h * from.scale;
        if (sw <= 0f || sh <= 0f) { start(intent, reapable); return; }
        clearLaunchTransition();

        FrameLayout t = new FrameLayout(this);
        t.setBackgroundColor(a.color | 0xFF000000);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (a.banner != null) {
            img.setImageDrawable(a.banner.getConstantState() == null ? a.banner : a.banner.getConstantState().newDrawable());
        }
        int iw = Math.round(sw), ih = Math.round(sh);
        img.setPivotX(iw * 0.5f);
        img.setPivotY(ih * 0.5f);
        float radius = dp(Ui.R_SMALL) * from.scale;
        Ui.clip(img, radius);
        t.addView(img, new FrameLayout.LayoutParams(iw, ih, android.view.Gravity.CENTER));

        LaunchOverlay ov = new LaunchOverlay(t, img, from, launchLoc[0], launchLoc[1], sw, sh, radius, W, H);
        t.setOutlineProvider(ov);
        t.setClipToOutline(true);
        ov.apply(0f, 0f, 1f);
        root.addView(t, at(0, 0, W, H));
        transition = t;
        launchOverlay = ov;

        // Opening: the window manager reveals the app's window out of the tile on its own thread (as native launchers do),
        // so the animation never competes with the app starting on a 1 GB stick (measured: ~0.7 s sooner to the first
        // frame than drawing it here). The overlay waits, invisible, and becomes the app's "card" once Home is hidden
        // (onStop), so returning can shrink it back into the tile (J2).
        ov.apply(1f, 1f, 1f);
        t.setAlpha(0f);
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeClipRevealAnimation(from.image, 0, 0, iw, ih).toBundle());
            Lean.opened(reapable);
        } catch (Exception e) {
            toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_cannot_open"));
            clearLaunchTransition();
        }
    }

    void start(Intent i) { start(i, null); }

    /** Many TVs have no such page, or only an empty stub. */
    boolean opens(Intent i) {
        android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(i, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && !r.activityInfo.name.contains("Stub");
    }

    /** [pkg] non-null: tell the Lean Engine which app was opened, only after startActivity succeeded. */
    void start(Intent i, String pkg) {
        if (i == null) { toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_cannot_open")); return; } // uninstalled or switched off since the list was read
        // System settings screens: many TVs map them to an empty stub (or nothing). Fall back to the main TV Settings.
        String act = i.getAction();
        if (i.getComponent() == null && i.getPackage() == null && act != null && act.startsWith("android.settings.")) {
            if (!opens(i)) {
                if (!android.provider.Settings.ACTION_SETTINGS.equals(act)) {
                    toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.settings_fallback"));
                    start(new Intent(android.provider.Settings.ACTION_SETTINGS), null);
                } else toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_cannot_open"));
                return;
            }
        }
        Keys.visit = pkg != null ? pkg : i.getComponent() != null ? i.getComponent().getPackageName() : i.getPackage() != null ? i.getPackage() : "";
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); overridePendingTransition(R.anim.page_in, R.anim.page_hold); Lean.opened(pkg); } catch (Exception e) { toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_cannot_open")); }
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ---------------------------------------------------------------- sheets

    void updateFocusBlocking() {
        if (root == null) return;
        boolean homeOwnsFocus = sheet == null && profiles == null && !(mc() && row < 1) && !firstOn();
        root.setDescendantFocusability(homeOwnsFocus ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS);
        // Home moves its own highlight over these; Android must never put its focus there (in Clean, Down in Settings used to land on a pill behind it)
        for (View v : new View[]{clean, dockLayer, topBar, hero, liveStrip, heroAction}) if (v instanceof ViewGroup) ((ViewGroup) v).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        // the Figma Home underneath must never take focus back (a sheet rebuilding a row used to hand it over)
        if (mediaHome != null) mediaHome.setDescendantFocusability(mc() && sheet == null && profiles == null && row < 1 ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if (first != null) {
            boolean on = firstOn();
            if (!on) first.park(); // covered: keep the focused item for the way back
            first.setDescendantFocusability(on ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            if (on && first.parked()) first.post(first::focusLast); // after Android's own pick of a focus target
        }
        if (homeOwnsFocus) root.clearFocus();
    }

    /** The screens under the open one, nearest first: Back returns to them one at a time, as they were left. */
    private final java.util.ArrayDeque<View> under = new java.util.ArrayDeque<>();
    private final java.util.Map<View, View> focusWas = new java.util.WeakHashMap<>();
    private View left; // closed by the action that is still running: if that action opens another screen, this one is under it
    private final Runnable settled = () -> { left = null; if (sheet == null) under.clear(); };

    void openSheet(View v) {
        if (sheet instanceof About.UpdateModal && ((About.UpdateModal) sheet).locked) return; // the update screen stays on top
        View from = sheetView != null ? sheetView : left;
        dropSheet(); left = null;
        if (from != null && from != v && ((Sheet) from).stays()) under.push(from);
        for (View x : under) if (x != from && x.getClass() == v.getClass()) { // a screen that is already on the way back: return to its place, never go round in circles
            while (under.pop() != x) { /* the ones above it */ }
            break;
        }
        while (under.size() > 6) under.removeLast();
        showSheet(v);
    }

    /** Back: one screen back; from the first one, Home. */
    void backSheet() {
        if (sheet instanceof About.UpdateModal && ((About.UpdateModal) sheet).locked) return;
        dropSheet(); left = null;
        View v = under.poll();
        if (v == null) return;
        v.animate().cancel(); root.removeView(v); // it may still be fading out
        if (v instanceof Sheets.Grid) { ((Sheets.Grid) v).scroll.animate().cancel(); ((Sheets.Grid) v).scroll.setTranslationX(0); }
        showSheet(v);
        ((Sheet) v).onBack();
        View f = focusWas.remove(v);
        if (f != null && f.isAttachedToWindow() && v.findFocus() == null) f.requestFocus();
    }

    /** Closes the open screen, and with it the ones under it, unless what runs now opens another. */
    void closeSheet() {
        View was = sheetView;
        dropSheet();
        if (was != null && sheetView == null) { left = was; ui.removeCallbacks(settled); ui.post(settled); }
    }

    private void showSheet(View v) {
        if (hero != null) hero.stopPreview();
        themeShow(false);
        pendingCenterKey = false;
        sheetView = v; sheet = (Sheet) v;
        updateFocusBlocking();
        if (v instanceof Sheets.Grid) Ui.mirror(v); // laid out from start to end; the other sheets place from the left like Home
        root.addView(v, new FrameLayout.LayoutParams(-1, -1));
        long d = Ui.dur(this, Ui.SLOW);
        if (d <= 0) {
            v.setAlpha(1f); v.setScaleX(1f); v.setScaleY(1f);
            return;
        }
        if (v instanceof Sheets.Grid && ((Sheets.Grid) v).fromEnd) { // Control Center: scrim fades, the panel slides in from the right
            View p = ((Sheets.Grid) v).scroll;
            float edge = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1f : 1f; // END is the left edge in Arabic
            v.setAlpha(0); p.setTranslationX(edge * W * 0.5f);
            v.animate().alpha(1).setDuration(Ui.dur(this, Ui.MED)).setInterpolator(Ui.out()).start();
            p.animate().translationX(0).setDuration(d).setInterpolator(Ui.drawer()).start();
            return;
        }
        v.setAlpha(0); v.setScaleX(1.03f); v.setScaleY(1.03f);
        v.animate().alpha(1).scaleX(1).scaleY(1).setDuration(d).setInterpolator(Ui.drawer()).start();
    }

    private void dropSheet() {
        // a version the admin switched off: nothing but updating (or a newer locked modal) may close this screen
        if (sheet instanceof About.UpdateModal && ((About.UpdateModal) sheet).locked) return;
        pendingCenterKey = false;
        if (sheetView == null) { updateFocusBlocking(); return; }
        View v = sheetView; Sheet s = sheet;
        View f = v.findFocus(); if (f != null) focusWas.put(v, f); else focusWas.remove(v);
        sheetView = null; sheet = null;
        KeyEvent.DispatcherState keys = root.getKeyDispatcherState();
        if (keys != null) keys.reset(); // the sheet took the release of the OK that was held to open it: without this the next OK does nothing
        updateFocusBlocking();
        s.onClose();
        themeShow(true); themeUpdate(); // widgets switched on in Settings appear as soon as it closes
        if (mc() && row < 1 && profiles == null) mediaHome.focusLast(); // back to the card or tab that opened it
        long d = Ui.dur(this, Ui.FAST);
        if (d <= 0) {
            root.removeView(v);
        } else {
            if (v instanceof Sheets.Grid && ((Sheets.Grid) v).fromEnd) ((Sheets.Grid) v).scroll.animate().translationX((v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1f : 1f) * W * 0.25f).setDuration(d).setInterpolator(Ui.out()).start();
            v.animate().alpha(0).setDuration(d).setInterpolator(Ui.out()).withEndAction(() -> root.removeView(v)).start();
        }
    }

    void openWeather() { if (weather != null) openSheet(new Weather.Panel(this, weather));
        else if (Prayer.coords(this) == null && !kids()) startActivity(new android.content.Intent(this, Onboarding.class)); // no city yet: choose one, there is nothing to wait for
        else { toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_loading_weather")); refreshData(true); } }
    void openPrayer() { openSheet(new Prayer.Panel(this)); }
    void openControl() { openSheet(new Sheets.Control(this)); }
    /** A new profile photo: every place that shows it draws again. */
    void avatarChanged() {
        buildChips();
        renderHero(); // FirstHome notices the new photo
    }

    void openCast() {
        if (kids()) { toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_kids_unavailable")); return; }
        openSheet(new CastStage(this, () -> companion, () -> openSheet(new CastSheet(this))));
    }
    void openPair() { if (kids()) toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_kids_unavailable")); else openSheet(new ConnectSheets.Pair(this)); }
    void openAssistant() { if (kids()) toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.home_kids_unavailable")); else openSheet(new Assistant(this, remote)); }
    void openAppMenu() { App a = focusedApp(); if (a != null) openSheet(new Sheets.AppMenu(this, a, clean != null ? null : focusedTile())); }

    // ---------------------------------------------------------------- keys (remote, gamepad, phone)

    private int held; // the direction a stick or a gamepad's D-pad is holding
    private final Runnable again = new Runnable() { // Android repeats a held key, but not a held stick. On a frame, not a timer: a frame reads the input first, so a late release still stops it
        @Override public void run() { if (!hasWindowFocus()) held = 0; if (held == 0) return; tap(held); getWindow().getDecorView().postOnAnimationDelayed(this, 120); }
    };

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_SCROLL && sheet == null && profiles == null && (row >= 1 || cleanOn() && clean.library != null)) { // the Apps screens lay themselves out: the wheel walks their rows
            float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            for (int i = Math.min(3, Math.round(Math.abs(v))); i > 0 && (v < 0 || row != 1); i--) tap(v < 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP); // not past the first row: that would close Apps
            return true;
        }
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK || e.getAction() != MotionEvent.ACTION_MOVE)
            return super.dispatchGenericMotionEvent(e);
        // Android hands over everything since the last frame at once: a quick press can already be over in the newest reading
        for (int i = 0; i <= e.getHistorySize(); i++) stick(axis(e, MotionEvent.AXIS_X, i), axis(e, MotionEvent.AXIS_Y, i), axis(e, MotionEvent.AXIS_HAT_X, i), axis(e, MotionEvent.AXIS_HAT_Y, i));
        return true;
    }

    private static float axis(MotionEvent e, int axis, int i) { return i < e.getHistorySize() ? e.getHistoricalAxisValue(axis, i) : e.getAxisValue(axis); }

    private void stick(float x, float y, float hx, float hy) {
        if (Math.abs(hx) > 0.5f) x = hx; if (Math.abs(hy) > 0.5f) y = hy;
        float t = held == 0 ? 0.55f : 0.4f; // a stick resting on the edge doesn't flicker
        int key = x < -t ? KeyEvent.KEYCODE_DPAD_LEFT : x > t ? KeyEvent.KEYCODE_DPAD_RIGHT
                : y < -t ? KeyEvent.KEYCODE_DPAD_UP : y > t ? KeyEvent.KEYCODE_DPAD_DOWN : 0;
        if (key == held) return;
        held = key;
        View v = getWindow().getDecorView();
        v.removeCallbacks(again);
        if (key == 0) return;
        v.postOnAnimationDelayed(again, 420);
        tap(key);
    }

    /** Synthesise a full press for keys coming from the stick or the phone. */
    void tap(int key) { tap(this, key); }

    static void tap(android.app.Activity a, int key) {
        long t = android.os.SystemClock.uptimeMillis();
        Foreground.press(a, new KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0));
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, key, 0));
    }

    static int gamepadToRemote(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                return KeyEvent.KEYCODE_DPAD_CENTER;
            case KeyEvent.KEYCODE_BUTTON_B:
                return KeyEvent.KEYCODE_BACK;
            default:
                return k;
        }
    }

    void openFindRemote() { closeSheet(); openSheet(new FindRemote(this, false)); }
    /** Shows the page [key] ({@link #openFor}), over another app too: opened once Home is in front, as coming back closes what is open. */
    void bring(String key) {
        if (isResumedNow()) openFor(key);
        else startActivity(new Intent(this, Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT).putExtra("open_for", key));
    }
    /** A page the phone asks for: the search for the real remote (its first key means it was found), the code that lets it in, or why its cursor needs Android's permission. */
    void openFor(String key) {
        if (key.equals("pair")) { Sheets.PairApprove p = companion == null ? null : companion.approval(this); if (p != null) { closeSheet(); openSheet(p); } return; }
        if (key.equals("cast")) { closeSheet(); openCast(); return; } // from the ONCE Cast app: this Home receives already
        if (key.equals("find_remote")) { closeSheet(); openSheet(new FindRemote(this, true)); }
        else if (key.equals("app_keys") && !guest() && !kids()) { closeSheet(); openSheet(new AppKeysSheet(this)); }
    }

    static boolean systemKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_VOLUME_UP: case KeyEvent.KEYCODE_VOLUME_DOWN: case KeyEvent.KEYCODE_VOLUME_MUTE: case KeyEvent.KEYCODE_MUTE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE: case KeyEvent.KEYCODE_MEDIA_STOP:
            case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_POWER: case KeyEvent.KEYCODE_SLEEP: case KeyEvent.KEYCODE_WAKEUP:
                return true;
            default: return false;
        }
    }

    /** Nothing pressed on Home for a while: the quiet clock, when that is the chosen screensaver. */
    private final Runnable quiet = () -> { if (resumed && sheet == null && profiles == null && !classicTv && TvViewer.done(this) && Calm.on(this)) openSheet(new Calm.Page(this)); else awake(); };
    private void awake() { ui.removeCallbacks(quiet); if (resumed) ui.postDelayed(quiet, Calm.AFTER_MS); }
    @Override public void onUserInteraction() { super.onUserInteraction(); awake(); }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        awake(); // the phone's keys come this way too
        boolean real = RemoteWatch.pressed(this, e);
        if (real && sheet instanceof FindRemote && ((FindRemote) sheet).found()) return true;
        if (sheet instanceof RemoteSheet) ((RemoteSheet) sheet).seen(e, real);
        int k = gamepadToRemote(e.getKeyCode());
        if (k != e.getKeyCode()) e = new KeyEvent(e.getDownTime(), e.getEventTime(), e.getAction(), k, e.getRepeatCount(), e.getMetaState(), e.getDeviceId(), e.getScanCode(), e.getFlags(), e.getSource());
        if (systemKey(k)) { // volume, mute, media and power belong to the system even while a sheet or the profile picker is open
            boolean r = super.dispatchKeyEvent(e);
            if (sheet instanceof Sheets.Grid && e.getAction() == KeyEvent.ACTION_UP && k != KeyEvent.KEYCODE_POWER) ui.postDelayed(((Sheets.Grid) sheet)::refresh, 150); // the volume slider follows
            return r;
        }
        if (sheet != null && k != KeyEvent.KEYCODE_HOME) { // first: the PIN pad opens over the profile picker
            if (sheetView instanceof ParentalSheets.PinPad && !sheetView.isEnabled()) return true; // pause after a wrong PIN
            if (sheet.key(e)) return true;
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) { if (k == KeyEvent.KEYCODE_BACK) backSheet(); else if (k == KeyEvent.KEYCODE_MENU) closeSheet(); } // held Back: still one step
            return true;
        }
        if (profiles != null && k != KeyEvent.KEYCODE_HOME) return profiles.key(e);
        if (classicTv && sheet == null) { // Classic full-screen TV owns the remote before any focused view sees it
            if (e.getAction() == KeyEvent.ACTION_DOWN) return onKeyDown(k, e);
            if (e.getAction() == KeyEvent.ACTION_UP) return onKeyUp(k, e);
        }
        if (root != null && root.findFocus() != null) updateFocusBlocking();
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            switch (k) {
                case KeyEvent.KEYCODE_BUTTON_X: openAppMenu(); return true;
                case KeyEvent.KEYCODE_BUTTON_Y: openControl(); return true;
                case KeyEvent.KEYCODE_BUTTON_START: if (row >= 1) toDock(); else openPad(); return true;
                case KeyEvent.KEYCODE_BUTTON_SELECT: openAssistant(); return true;
                case KeyEvent.KEYCODE_BUTTON_L1: if (row >= 1) { row = Math.max(1, row - 3); clampFocus(); render(true); } return true;
                case KeyEvent.KEYCODE_BUTTON_R1: if (row >= 1) { row = Math.min(rows(), row + 3); clampFocus(); render(true); } return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    private Boolean asApp;
    /** True when ONCE is not the TV's home screen (Google TV does not let a third-party launcher take over): it then behaves like
     *  an app: Back at the top returns to the system home instead of being swallowed. */
    boolean runsAsApp() {
        if (asApp == null) {
            try {
                android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
                asApp = r == null || r.activityInfo == null || !getPackageName().equals(r.activityInfo.packageName);
            } catch (Exception e) { asApp = false; }
        }
        return asApp;
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (Splash.active) return true;
        if (!TvGuard.isAndroidTv(this)) {
            if (k == KeyEvent.KEYCODE_BACK) { finishAndRemoveTask(); return true; }
            return super.onKeyDown(k, e);
        }
        if (firstOn()) { // content first: native focus drives FirstHome; only the hardware shortcuts are ours
            switch (k) {
                case KeyEvent.KEYCODE_MENU: openControl(); return true;
                case KeyEvent.KEYCODE_ALL_APPS: openPad(); return true;
                case KeyEvent.KEYCODE_BACK: if (runsAsApp()) finish(); else first.focusFirst(); return true;
                case KeyEvent.KEYCODE_GUIDE: case KeyEvent.KEYCODE_TV: start(new Intent(this, Live.class)); return true;
                case KeyEvent.KEYCODE_SEARCH: if (!kids()) openSheet(new Cari(this)); return true;
            }
            return super.onKeyDown(k, e);
        }
        if (mediaOn()) { // native focus drives the Figma Home; only the hardware shortcuts are ours
            if (k == KeyEvent.KEYCODE_MENU) { openControl(); return true; }
            if (k == KeyEvent.KEYCODE_ALL_APPS) { openPad(); return true; }
            if (k == KeyEvent.KEYCODE_BACK) { if (e.getRepeatCount() == 0 && !mediaHome.back()) closeMediaCenter(); return true; } // up to the first card, then back to the ONCE launcher
            return super.onKeyDown(k, e);
        }
        if (classicTv) switch (k) { // Classic full-screen TV: up/down change channel, Back brings the panel back
            case KeyEvent.KEYCODE_BACK: exitClassicTv(); return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_CHANNEL_UP: classicZap(1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_CHANNEL_DOWN: classicZap(-1); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: if (e.getRepeatCount() == 0) { pendingCenterKey = true; e.startTracking(); } return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: return true;
        }
        if (cleanOn() && clean.keyDown(k, e)) return true; // Clean drives its own focus
        if (idle && row == 0) switch (k) { // just after boot nothing is chosen: the first press picks the dock app, it doesn't move past it
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                idle = false; render(true); return true;
        }
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: move(-1, 0); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: move(1, 0); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: move(0, -1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: move(0, 1); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() == 0) { pendingCenterKey = true; e.startTracking(); } // act on release so a hold opens the menu
                return true;
            case KeyEvent.KEYCODE_ALL_APPS: if (row >= 1) toDock(); else openPad(); return true;
            case KeyEvent.KEYCODE_MENU: openControl(); return true;
            case KeyEvent.KEYCODE_BACK: if (row != 0) toDock(); else if (runsAsApp() && sheet == null) finish(); return true; // as an app (Google TV), Back at the top leaves
            // remote keys of Google TV / Android TV remotes that apps may receive
            case KeyEvent.KEYCODE_GUIDE: case KeyEvent.KEYCODE_TV: start(new Intent(this, Live.class)); return true;
            case KeyEvent.KEYCODE_SEARCH: if (!kids()) openSheet(new Cari(this)); return true;
        }
        return super.onKeyDown(k, e);
    }

    @Override public boolean onKeyLongPress(int k, KeyEvent e) {
        if (!TvGuard.isAndroidTv(this)) return super.onKeyLongPress(k, e);
        if (firstOn()) return super.onKeyLongPress(k, e);
        if (cleanOn() && clean.keyLong(k)) return true;
        if ((k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) && row >= 0) { pendingCenterKey = false; openAppMenu(); return true; }
        if ((k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) && row == -1) { pendingCenterKey = false; row = 0; col = lastDockCol; openAppMenu(); return true; }
        return super.onKeyLongPress(k, e);
    }

    @Override public boolean onKeyUp(int k, KeyEvent e) {
        if (Splash.active) return true;
        if (!TvGuard.isAndroidTv(this)) return super.onKeyUp(k, e);
        if (mediaOn() || firstOn()) return super.onKeyUp(k, e);
        if (cleanOn() && clean.keyUp(k, e)) return true;
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            boolean fire = !e.isCanceled() && (pendingCenterKey || e.isTracking()); // synthetic taps set pendingCenterKey on their DOWN too
            pendingCenterKey = false;
            if (fire) {
                if (classicTv && classicMsg != null && classicMsg.getVisibility() == View.VISIBLE) { // the Home player could not: the ONCE Live player can
                    java.util.List<tech.kousozo.tahoetv.core.M3u.Channel> s0 = classicSources(classicCh);
                    exitClassicTv(); hero.stopPreview(); classicSkipAuto = true;
                    start(new Intent(this, LiveTv.class).putExtra("url", s0.isEmpty() ? LiveTv.ONCE_URL : s0.get(0).getUrl()));
                    return true;
                }
                if (classicTv) { exitClassicTv(); return true; } // OK on the full-screen TV brings the panel back
                if (Cfg.plain(this) && (row == STRIP || (row == 0 && focusedApp() != null && LiveTv.PKG.equals(focusedApp().pkg)))) { enterClassicTv(); return true; }
                if (row >= 0) { App a = focusedApp(); if (a != null) launch(a); }
                else if (row == STRIP && compactLook() && !posters().isEmpty()) openPoster(col);
                else if (row == STRIP && col < stripLead().size()) { Bola.press(this, stripLead().get(col)); render(false); }
                else if (row == STRIP) { tech.kousozo.tahoetv.core.LocalTv.Entry on = liveStrip.shown(col - stripLead().size()); if (on != null) { hero.stopPreview(); start(new Intent(this, LiveTv.class).putExtra("url", on.getChannel().getUrl())); } }
                else if (row == -1) heroActivate();
                else if (col < chipActions.size()) chipActions.get(col).run();
            }
            return true;
        }
        return super.onKeyUp(k, e);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (!TvGuard.isAndroidTv(this)) return;
        updateFocusBlocking();
        closeSheet();
        closeMediaCenter();
        if (Cfg.plain(this)) { classicSkipAuto = true; if (classicTv) exitClassicTv(); } // Home button on the TV picture: the panel slides up over it
        String page = i.getStringExtra("open_for"); // asked for on the phone
        if (page != null) { openFor(page); return; }
        if (Intent.ACTION_ALL_APPS.equals(i.getAction())) openPad();
        else { toDock(); if (clean != null) clean.home(); if (first != null) first.focusFirst(); } // Home: always back to the dock
    }

    // ---------------------------------------------------------------- companion (phone) & sleep timer

    static final int[] SLEEP = RemoteController.SLEEP;

    int sleepLeft() { return remote.sleepLeft(); }
    void stepSleep(int dir) { remote.stepSleep(dir); }

    /** Sleeps the TV the way the sleep timer does; when ONCE may not, says how to allow it. */
    void powerOff() {
        if (!SystemRemote.standby(this)) toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), android.os.Build.VERSION.SDK_INT < 28 ? "tv.cc_power_off_unsupported" : "tv.cc_power_off_need"));
    }
    void pushState() { remote.pushState(); }
    void sendLog() { remote.sendLog(); }
    void phoneMediaCommand(String c) { remote.phoneMediaCommand(c); }
    String tvName() { return HomeSettingsBridge.tvName(this); }
}
