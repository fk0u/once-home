package tv.clean.home;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.LocalTv;
import tech.kousozo.tahoetv.core.Protocol;

/** Handles Companion remote commands, media/session state, sleep timer, and Assistant tool calls for [Home]. */
final class RemoteController implements Companion.Listener, Tools {
    static final int[] SLEEP = {0, 15, 30, 60, 90, 120};

    private final Home home;
    /** Asked for each time: this is made together with its Home, before that has a context (Home crashed on every start). */
    SystemRemote sys() { return SystemRemote.get(home); }
    private long stateRev = 0L;
    private long sleepAt; // 0 = off

    // ponytail: in-process timer; a launcher restart cancels it (AlarmManager if that ever matters)
    private final Runnable sleepNow = () -> {
        sleepAt = 0;
        pushState();
        standby();
    };
    private final Runnable sleepWarn;
    private boolean standby() { return SystemRemote.standby(home); }

    RemoteController(Home home) {
        this.home = home;
        this.held = new HeldKey(home, this);
        this.sleepWarn = () -> {
            String lang = TvViewer.get(home).getLanguage();
            Notif.banner(home, null,
                    tech.kousozo.tahoetv.core.I18n.get(lang, "tv.sleep_warn_title"),
                    tech.kousozo.tahoetv.core.I18n.get(lang, "tv.sleep_warn_body"),
                    tech.kousozo.tahoetv.core.I18n.get(lang, "tv.sleep_warn_sub"));
        };
    }

    void cancelSleep() {
        if (home.root != null) {
            home.root.removeCallbacks(sleepNow);
            home.root.removeCallbacks(sleepWarn);
        }
    }

    @Override public void onKey(String key) {
        if (key.equals("find_remote") || key.equals("app_keys")) { // "Lost your remote?", or the permission for other apps: bring Home forward with that page
            home.ui.post(() -> home.bring(key));
            return;
        }
        if (globalKey(key)) return;
        if (key.equals("enter")) { enter(); return; }
        if (key.equals("home")) {
            // Android may not let ONCE open itself over another app; its own Home key always does
            if (Foreground.get() == null && sys().ready() && DefaultHome.isDefault(home)) sys().tap(KeyEvent.KEYCODE_HOME);
            else home.start(new Intent(home, Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            return;
        }
        int code = code(key);
        if (code == 0) return;
        // A ONCE screen in front → press it there; any other app → the TV's own remote service, else the accessibility helper.
        android.app.Activity a = Foreground.get();
        if (a != null) Home.tap(a, code);
        else if (sys().ready()) sys().tap(code);
        else if (Keys.inst == null) blocked();
        else if (code == KeyEvent.KEYCODE_BACK) Keys.inst.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        else Keys.inst.press(code);
    }

    /** Enter on the phone's keyboard: search, next or done, whatever the field on the TV asks for. */
    private void enter() {
        android.app.Activity a = Foreground.get();
        View f = a == null ? null : a.getCurrentFocus();
        if (f instanceof EditText) ((EditText) f).onEditorAction(((EditText) f).getImeOptions() & android.view.inputmethod.EditorInfo.IME_MASK_ACTION);
        else if (a == null && Keys.inst != null) Keys.inst.enter();
        else if (a == null && sys().ready()) sys().tap(KeyEvent.KEYCODE_ENTER);
    }

    private final HeldKey held;

    @Override public void onKeyAction(String key, String action) { held.on(key, action); }

    /** The Android key behind a phone key's name; 0 = not a key to press. */
    static int code(String key) {
        switch (key) {
            case "up": return KeyEvent.KEYCODE_DPAD_UP;
            case "down": return KeyEvent.KEYCODE_DPAD_DOWN;
            case "left": return KeyEvent.KEYCODE_DPAD_LEFT;
            case "right": return KeyEvent.KEYCODE_DPAD_RIGHT;
            case "ok": return KeyEvent.KEYCODE_DPAD_CENTER;
            case "menu": return KeyEvent.KEYCODE_MENU;
            case "apps": return KeyEvent.KEYCODE_ALL_APPS;
            case "back": return KeyEvent.KEYCODE_BACK;
            // phone-as-gamepad buttons
            case "a": return KeyEvent.KEYCODE_BUTTON_A;
            case "b": return KeyEvent.KEYCODE_BUTTON_B;
            case "x": return KeyEvent.KEYCODE_BUTTON_X;
            case "y": return KeyEvent.KEYCODE_BUTTON_Y;
            case "start": return KeyEvent.KEYCODE_BUTTON_START;
            case "select": return KeyEvent.KEYCODE_BUTTON_SELECT;
            case "l1": return KeyEvent.KEYCODE_BUTTON_L1;
            case "r1": return KeyEvent.KEYCODE_BUTTON_R1;
            default: return 0;
        }
    }

    private long blockedAt;

    /** Another app is in front and ONCE may not press keys there: tell the phone why nothing happened, now and then. */
    void blocked() {
        long now = android.os.SystemClock.uptimeMillis();
        if (home.companion == null || (blockedAt != 0 && now - blockedAt < 20_000)) return;
        blockedAt = now;
        try { home.companion.broadcast(new JSONObject().put("t", "input_blocked").put("code", sys().canAsk())); } catch (Exception ignored) {}
    }

    @Override public void onLaunch(String pkg) {
        for (Home.App a : home.all) if (a.pkg.equals(pkg)) { home.launch(a.launch, a, null); return; } // like OK on its tile: a built-in app that is not installed yet has no intent (v4.0.8 crash)
    }

    @Override public void onUrl(String url) {
        Uri u = Uri.parse(url);
        Intent i = new Intent(Intent.ACTION_VIEW, u);
        String host = u.getHost() == null ? "" : u.getHost();
        if (host.contains("youtube.com") || host.contains("youtu.be")) i.setPackage(Trending.YT);
        home.start(i);
    }

    @Override public boolean onOpen(JSONObject o) {
        String q = o.optString("youtube").trim();
        return q.isEmpty() ? Tonton.openInApp(home, o.optInt("id"), o.optString("name"), o.optString("url")) : Tonton.youtube(home, q);
    }

    @Override public void onAsk(String text) {
        if (!(home.sheet instanceof Assistant)) home.openSheet(new Assistant(home, this, false));
        if (home.sheet instanceof Assistant) ((Assistant) home.sheet).ask(text);
    }

    /** Keys from the phone remote that work anywhere, not only while the launcher has focus. */
    private boolean globalKey(String key) {
        AudioManager am = (AudioManager) home.getSystemService(Context.AUDIO_SERVICE);
        int media = key.equals("play_pause") ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE : key.equals("rewind") ? KeyEvent.KEYCODE_MEDIA_REWIND
                : key.equals("ffwd") ? KeyEvent.KEYCODE_MEDIA_FAST_FORWARD : 0;
        if (media != 0) {
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, media));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, media));
            return true;
        }
        switch (key) {
            case "mute":
                am.adjustSuggestedStreamVolume(AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.STREAM_MUSIC, AudioManager.FLAG_SHOW_UI);
                home.root.postDelayed(this::pushState, 300);
                return true;
            case "prev": {
                LiveTv t = LiveTv.live;
                if (t != null) t.ui.post(t::back);
                return true;
            }
            case "0": case "1": case "2": case "3": case "4": case "5": case "6": case "7": case "8": case "9":
                LiveTv d = LiveTv.live; // channel number entry in Live TV
                if (d != null) d.ui.post(() -> d.digit(key.charAt(0) - '0'));
                else if (Foreground.get() == null && sys().ready()) sys().tap(KeyEvent.KEYCODE_0 + key.charAt(0) - '0');
                return true;
            case "settings":
                if (home.kids()) return true;
                home.start(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            case "livetv":
                home.start(new Intent(home, LiveTv.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            case "ch_up": case "ch_down":
                LiveTv tv = LiveTv.live;
                if (tv != null) tv.ui.post(() -> tv.tune(tv.index + (key.equals("ch_up") ? 1 : -1)));
                else home.start(new Intent(home, LiveTv.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
        }
        return false;
    }

    @Override public void onVolume(int dir) {
        ((AudioManager) home.getSystemService(Context.AUDIO_SERVICE)).adjustSuggestedStreamVolume(
                dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                AudioManager.STREAM_MUSIC, AudioManager.FLAG_SHOW_UI);
        home.root.postDelayed(this::pushState, 300); // the adjustment lands a moment later
    }

    @Override public void onVolumeSet(int percent) {
        AudioManager am = (AudioManager) home.getSystemService(Context.AUDIO_SERVICE);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(Math.max(0, Math.min(100, percent)) * max / 100f), AudioManager.FLAG_SHOW_UI);
        pushState();
    }

    @Override public void onText(String text) {
        View f = home.getCurrentFocus();
        if (home.hasWindowFocus() && f instanceof EditText) {
            ((EditText) f).setText(text);
            ((EditText) f).setSelection(text.length());
        } else if (Keys.inst != null) Keys.inst.type(text); // it can type every letter there is
        else if (sys().ready()) sys().type(text);
        else blocked();
    }

    /** Screen on → standby; asleep → wake it. */
    @Override public void onPower() {
        PowerManager pm = (PowerManager) home.getSystemService(Context.POWER_SERVICE);
        if (pm.isInteractive()) { if (!standby()) blocked(); }
        else {
            @SuppressWarnings("deprecation") PowerManager.WakeLock w = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "tahoe:remote");
            w.acquire(3000);
        }
    }

    @Override public void onSessionLoad(String channelId, String url) {
        LiveTv tv = LiveTv.live;
        if (tv != null) {
            tv.ui.post(() -> tv.tuneByChannel(channelId, url));
            return;
        }
        Intent i = new Intent(home, LiveTv.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (channelId != null && !channelId.isEmpty()) i.putExtra("channelId", channelId);
        if (url != null && !url.isEmpty()) i.putExtra("url", url);
        home.start(i);
    }

    @Override public void onSessionControl(String action) {
        LiveTv tv = LiveTv.live;
        if (tv == null || action == null) return;
        tv.ui.post(() -> {
            if ("stop".equals(action)) { tv.finish(); return; }
            if (tv.player == null) return;
            if ("play".equals(action)) { tv.player.play(); tv.player.seekToDefaultPosition(); tv.showBanner(); }
            else if ("pause".equals(action)) { tv.player.pause(); tv.showBanner(); }
            pushState();
        });
    }

    @Override public JSONObject state() {
        AudioManager am = (AudioManager) home.getSystemService(Context.AUDIO_SERVICE);
        int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int vol = Math.round(am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max);
        boolean muted = am.isStreamMute(AudioManager.STREAM_MUSIC);
        LiveTv tv = LiveTv.live;
        Protocol.SessionState session;
        if (tv != null && tv.index >= 0 && tv.index < tv.list.size()) {
            LocalTv.Entry e = tv.list.get(tv.index);
            boolean playing = tv.player != null && tv.player.getPlayWhenReady();
            session = new Protocol.SessionState(
                    ++stateRev, e.getChannel().getChannelId(), e.getName(), tv.index, playing, !playing);
        } else {
            session = new Protocol.SessionState(++stateRev, "", "", 0, false, false);
        }
        Protocol.DeviceState ds = new Protocol.DeviceState(vol, muted, sleepLeft(), session);
        return Protocol.toLegacyStateJson(ds, session);
    }

    /** Minutes left, 0 = off. */
    int sleepLeft() {
        return sleepAt == 0 ? 0 : (int) Math.max(1, Math.ceil((sleepAt - System.currentTimeMillis()) / 60000.0));
    }

    /** "Kirim log": the TV can't share files itself, so a paired phone does it. Marks the moment in the log, asks
     *  phones with the Remote open to send it, and says how otherwise. */
    void sendLog() {
        DiagLog.add("user", "--- pengguna menekan Kirim log ---");
        DiagLog.save();
        if (home.companion == null || home.companion.pairedCount() == 0) {
            Toast.makeText(home, "Sambungkan HP dulu (Pusat Kontrol → HP), lalu di HP: ONCE → Remote → Kirim log.", Toast.LENGTH_LONG).show();
            return;
        }
        // a phone with the Remote open offers to share right away; otherwise the user starts it there
        try { home.companion.broadcast(new JSONObject().put("t", "send_log")); } catch (Exception ignored) {}
        Toast.makeText(home, "Di HP: buka ONCE → Remote → Kirim log (jika Remote sudah terbuka, HP langsung menawarkannya). Log TV ikut terkirim.", Toast.LENGTH_LONG).show();
    }

    @Override public void onKidsPin() { home.toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(home).getLanguage(), "remote.pin_saved")); }

    @Override public void onSleep(int minutes) {
        cancelSleep();
        sleepAt = minutes <= 0 ? 0 : System.currentTimeMillis() + minutes * 60_000L;
        if (minutes > 0) {
            home.root.postDelayed(sleepNow, minutes * 60_000L);
            if (minutes > 1) home.root.postDelayed(sleepWarn, (minutes - 1) * 60_000L);
        }
        home.toast(minutes <= 0 ? "Timer tidur mati" : "TV standby dalam " + minutes + " menit");
        pushState();
    }

    /** Next / previous step of SLEEP from the current timer. */
    void stepSleep(int dir) {
        int left = sleepLeft(), next = 0;
        if (dir > 0) { for (int m : SLEEP) if (m > left) { next = m; break; } }
        else for (int m : SLEEP) if (m < left) next = m;
        onSleep(next);
    }

    /** Tell paired phones the current volume / channel. */
    void pushState() { if (home.companion != null) home.companion.broadcast(state()); }

    @Override public void onPhoneNotification(String app, String title, String text) {
        Notif.banner(home, null, app.isEmpty() ? "HP" : app, title, text);
    }

    @Override public void onPhoneMedia(JSONObject media) {
        boolean had = home.phoneMedia != null;
        home.phoneMedia = media; home.phoneMediaAt = android.os.SystemClock.elapsedRealtime();
        if (had != (media != null)) home.buildChips(); else home.updateChips();
        home.renderHero();
        if (home.sheetView instanceof Sheets.Grid && home.sheetView.isAttachedToWindow()) ((Sheets.Grid) home.sheetView).refresh(); // the phone answered: title, icon, play state
        if (home.sheetView instanceof Lirik) ((Lirik) home.sheetView).refresh();
    }

    @Override public void onTheme(String css) {
        if (css.isEmpty()) Skin.off(home); else Skin.use(home, css);
        Home now = Home.live != null ? Home.live : home; // an earlier request may have replaced this Home already
        if (now.isDestroyed() || now.isFinishing()) return; // the next Home starts in the new theme
        now.closeSheet();
        now.recreate();
    }

    @Override public void onUploaded(String kind) {
        if (kind.equals("wallpaper")) { // "Wallpaper TV" on the phone: the photo becomes Home's background right away
            home.hero.showNewest();
            home.toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(home).getLanguage(), "tv.wall_received"));
            home.renderHero(); // looks with their own chrome over the background follow it
        } else if (kind.equals("avatar")) {
            home.avatarChanged();
            home.toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(home).getLanguage(), "tv.photo_got_avatar"));
        } else if (kind.equals("photo")) { home.hero.loadWalls(); home.toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(home).getLanguage(), "tv.wall_received")); }
        else home.toast(tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(home).getLanguage(), "settings.prayer_adhan") + ": " + tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(home).getLanguage(), "wifi.saved"));
        if (home.sheetView instanceof PhotoSheet) ((PhotoSheet) home.sheetView).received(kind);
    }

    @Override public JSONArray apps() {
        JSONArray out = new JSONArray();
        try { for (Home.App a : home.all) out.put(new JSONObject().put("pkg", a.pkg).put("label", a.label).put("dock", home.dock.contains(a))); } catch (Exception ignored) {}
        return out;
    }

    @Override public JSONObject settings() { return HomeSettingsBridge.snapshot(home); }
    @Override public JSONObject applySettings(JSONObject patch) { return HomeSettingsBridge.apply(home, patch); }

    void phoneMediaCommand(String c) {
        try { home.companion.broadcast(new JSONObject().put("t", "media_cmd").put("c", c)); } catch (Exception ignored) {}
    }

    // ---------------------------------------------------------------- assistant tools

    @Override public String call(String name, JSONObject args) {
        try {
            switch (name) {
                case "open_app": {
                    String q = args.optString("name").toLowerCase(Locale.ROOT);
                    for (Home.App a : home.all) if (a.label.toLowerCase(Locale.ROOT).contains(q)) {
                        home.ui.postDelayed(() -> { home.closeSheet(); home.launch(a.launch, a, null); }, 1800);
                        return "Membuka " + a.label;
                    }
                    return "Aplikasi tidak ditemukan";
                }
                case "youtube_search": {
                    Intent i = new Intent(Intent.ACTION_SEARCH).setPackage(Trending.YT).putExtra("query", args.optString("query"));
                    home.ui.postDelayed(() -> { home.closeSheet(); home.start(i); }, 1800);
                    return "Mencari " + args.optString("query") + " di YouTube";
                }
                case "weather": {
                    JSONObject c = home.weather == null ? null : home.weather.optJSONObject("current");
                    JSONObject d = home.weather == null ? null : home.weather.optJSONObject("daily");
                    if (c == null) return "Data cuaca belum ada";
                    return Math.round(c.optDouble("temperature_2m")) + "°C, " + Weather.text(c.optInt("weather_code"))
                            + (d == null ? "" : ", maks " + Math.round(d.optJSONArray("temperature_2m_max").optDouble(0)) + "°, peluang hujan "
                            + d.optJSONArray("precipitation_probability_max").optInt(0) + "%");
                }
                case "prayer_times": {
                    StringBuilder sb = new StringBuilder();
                    for (Map.Entry<String, Long> en : Prayer.times(home).entrySet())
                        sb.append(en.getKey()).append(' ').append(new SimpleDateFormat("HH:mm", Locale.US).format(new Date(en.getValue()))).append(", ");
                    Object[] n = Prayer.next(home);
                    return sb + (n == null ? "" : "berikutnya " + n[0] + " dalam " + Prayer.countdown((Long) n[1]));
                }
                case "set_volume": {
                    AudioManager am = (AudioManager) home.getSystemService(Context.AUDIO_SERVICE);
                    String lv = args.optString("level");
                    if (lv.contains("naik")) onVolume(1); else if (lv.contains("turun")) onVolume(-1);
                    else am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(Integer.parseInt(lv.replaceAll("\\D", "")) / 100f * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), AudioManager.FLAG_SHOW_UI);
                    return "Volume diatur";
                }
                case "next_wallpaper": return home.hero.nextWall() ? "Wallpaper diganti" : "Variasi tema ini memakai gambarnya sendiri";
            }
        } catch (Exception e) { return "Gagal: " + e.getMessage(); }
        return "Tool tidak dikenal";
    }
}
