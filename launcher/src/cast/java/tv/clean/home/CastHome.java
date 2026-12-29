package tv.clean.home;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.Protocol;
import tech.kousozo.tahoetv.core.Updates;

/** The ONCE Cast app: receives while it is open, and shows what arrives. On a TV that has ONCE already it opens the same page there, since
 *  both would want the same place on the network. */
public final class CastHome extends Activity implements Companion.Host, Companion.Listener {
    private static final String[] ONCE = {"tech.kousozo.once.home", "tech.kousozo.once.live"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private Companion companion;
    private CastStage stage;
    private LinearLayout ask;
    private String asked; // the request [ask] is about
    private boolean allows; // an older phone types no code: OK lets it in
    private final Runnable away = () -> { if (!Foreground.visible()) stop(); };

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        super.onCreate(b);
        Foreground.watch(this);
        for (String p : ONCE) {
            Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(p);
            if (i == null) continue;
            startActivity(i.putExtra("open_for", "cast")); finish(); return;
        }
        root = new FrameLayout(this); root.setBackgroundColor(0xFF000000); Ui.direction(root);
        setContentView(root);
    }

    @Override protected void onStart() {
        super.onStart();
        ui.removeCallbacks(away);
        if (root == null || companion != null) return;
        companion = new Companion(this, this);
        companion.startAll();
        if (companion.isAlive()) { stage = new CastStage(this, () -> companion, null); root.addView(stage); checkUpdate(); return; }
        TextView t = Ui.text(this, Ui.TITLE, 500, Ui.TEXT); t.setSingleLine(false); t.setGravity(Gravity.CENTER); t.setText(tr("tv.oc_busy"));
        root.addView(t, new FrameLayout.LayoutParams((int) Ui.dp(this, 620), -2, Gravity.CENTER));
    }

    /** Behind another app Android does not let it show anything: it stops then, and starts again when it is opened. */
    @Override protected void onStop() { super.onStop(); ui.postDelayed(away, 2000); }
    @Override protected void onDestroy() { ui.removeCallbacksAndMessages(null); stop(); super.onDestroy(); }

    private void stop() {
        if (companion == null) return;
        answered();
        if (stage != null) stage.onClose();
        stage = null; offer = null; companion.stopAll(); companion = null; root.removeAllViews();
    }

    // ---- a newer ONCE Cast: offered once a day, over the waiting screen only

    private LinearLayout offer; private TextView offerText; private Updates.Release newer; private boolean loading;

    private void checkUpdate() {
        android.content.SharedPreferences p = getSharedPreferences("updates", 0);
        if (offer != null || System.currentTimeMillis() - p.getLong("checked", 0) < 24 * 3600_000L) return;
        Net.bg.execute(() -> {
            try {
                Updates.Release r = Updates.latest();
                p.edit().putLong("checked", System.currentTimeMillis()).apply();
                if (Updates.newer(r.getVersion(), About.version(this)) && r.hasAnyAsset(Updates.CAST_ASSETS)) ui.post(() -> offer(r));
            } catch (Exception offline) { /* next start */ }
        });
    }

    private void offer(Updates.Release r) {
        if (stage == null || ask != null || offer != null || !hasWindowFocus()) return; // something is on: next day
        newer = r;
        offer = new LinearLayout(this); offer.setOrientation(LinearLayout.VERTICAL); offer.setGravity(Gravity.CENTER); offer.setBackgroundColor(0xF2080A10);
        TextView a = Ui.text(this, Ui.TITLE, 600, Ui.TEXT); a.setText("ONCE Cast");
        offerText = Ui.text(this, Ui.BODY, 500, Ui.TEXT_2); offerText.setSingleLine(false); offerText.setGravity(Gravity.CENTER); offerText.setText(tr("tv.about_status_new", r.getVersion()));
        offer.addView(a); offer.addView(offerText, new LinearLayout.LayoutParams((int) Ui.dp(this, 560), -2));
        root.addView(offer, new FrameLayout.LayoutParams(-1, -1));
    }

    private void closeOffer() { if (offer != null) root.removeView(offer); offer = null; }

    private void update() {
        if (loading || newer == null || !About.ensureInstallPermission(this, offerText)) return;
        loading = true;
        Updates.Release r = newer; TextView t = offerText;
        t.setText(tr("update.preparing"));
        Net.bg.execute(() -> {
            try {
                kotlin.Triple<String, String, String> f = r.resolveDownload(Updates.CAST_ASSETS);
                java.io.File apk = new java.io.File(getCacheDir(), "update-cast.apk");
                Updates.download(f.getSecond(), apk, f.getThird(), n -> { ui.post(() -> t.setText(tr("update.downloading_pct", String.valueOf(n)))); return kotlin.Unit.INSTANCE; });
                ui.post(() -> t.setText(tr("update.install_confirm")));
                About.install(this, apk);
                ui.post(() -> loading = false);
            } catch (Exception e) { ui.post(() -> { loading = false; t.setText(tr("tv.about_dl_fail", String.valueOf(e.getMessage()))); }); }
        });
    }

    private String tr(String key, Object... a) { return I18n.get(TvViewer.get(this).getLanguage(), key, a); }

    // ---- a phone that wants in

    @Override public void asked(String device, String code, String id) {
        if (root == null || companion == null) return;
        answered(); closeOffer();
        asked = id; allows = code == null;
        ask = new LinearLayout(this); ask.setOrientation(LinearLayout.VERTICAL); ask.setGravity(Gravity.CENTER); ask.setBackgroundColor(0xF2080A10);
        TextView a = Ui.text(this, Ui.BODY, 500, Ui.TEXT_2); a.setGravity(Gravity.CENTER); a.setText(allows ? tr("tv.pair_request_title", device) : tr("tv.pair_type_on", device));
        TextView b = Ui.text(this, allows ? Ui.TITLE : 64, allows ? 600 : 300, Ui.TEXT); b.setText(allows ? "OK: " + tr("tv.pair_allow") : code.substring(0, 3) + " " + code.substring(3));
        ask.addView(a); ask.addView(b);
        root.addView(ask, new FrameLayout.LayoutParams(-1, -1));
        ui.postDelayed(over, 120_000);
        if (!hasWindowFocus()) startActivity(new Intent(this, CastHome.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    private final Runnable over = this::answered;

    @Override public void answered() {
        ui.removeCallbacks(over);
        if (ask != null) root.removeView(ask);
        ask = null; asked = null;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER, back = k == KeyEvent.KEYCODE_BACK;
        if (ask != null && companion != null && (ok || back)) {
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
                if (back) companion.requests.deny(asked); else if (!allows) return true; else companion.approvePair(asked);
                answered();
            }
            return true;
        }
        if (offer != null && (ok || back)) {
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) { if (ok) update(); else closeOffer(); }
            return true;
        }
        if (stage == null || Home.systemKey(k)) return super.dispatchKeyEvent(e);
        return stage.key(e) || super.dispatchKeyEvent(e);
    }

    // ---- the phone's remote, as far as this app needs it

    private AudioManager sound() { return (AudioManager) getSystemService(Context.AUDIO_SERVICE); }

    @Override public void onKey(String key) {
        if (key.equals("mute")) { sound().adjustSuggestedStreamVolume(AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.STREAM_MUSIC, AudioManager.FLAG_SHOW_UI); push(); return; }
        int code = key.equals("play_pause") ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE : key.equals("home") ? KeyEvent.KEYCODE_HOME : RemoteController.code(key);
        if (code == 0) return;
        Activity a = Foreground.get(); SystemRemote sys = SystemRemote.get(this);
        if (a != null && code != KeyEvent.KEYCODE_HOME) Home.tap(a, code); else if (sys.ready()) sys.tap(code);
    }
    @Override public void onKeyAction(String key, String action) { if (!action.equals("up")) onKey(key); }
    @Override public void onVolume(int dir) { sound().adjustSuggestedStreamVolume(dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.STREAM_MUSIC, AudioManager.FLAG_SHOW_UI); push(); }
    @Override public void onVolumeSet(int percent) {
        sound().setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(Math.max(0, Math.min(100, percent)) * sound().getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 100f), AudioManager.FLAG_SHOW_UI);
        push();
    }
    private void push() { ui.postDelayed(() -> { if (companion != null) companion.broadcast(state()); }, 300); }
    @Override public void onUrl(String url) {
        Uri u = Uri.parse(url); String h = String.valueOf(u.getHost());
        Intent i = new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (h.contains("youtube.com") || h.contains("youtu.be")) i.setPackage(Trending.YT);
        try { startActivity(i); } catch (ActivityNotFoundException e) { Toast.makeText(this, tr("send.link_bad"), Toast.LENGTH_LONG).show(); }
    }
    @Override public void onPower() { SystemRemote.standby(this); }
    private long rev;
    @Override public JSONObject state() {
        int max = Math.max(1, sound().getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        Protocol.SessionState none = new Protocol.SessionState(++rev, "", "", 0, false, false);
        return Protocol.toLegacyStateJson(new Protocol.DeviceState(Math.round(sound().getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max), sound().isStreamMute(AudioManager.STREAM_MUSIC), 0, none), none);
    }
    @Override public JSONArray apps() { return new JSONArray(); }
    @Override public JSONObject settings() { return new JSONObject(); }
    @Override public JSONObject applySettings(JSONObject patch) { return new JSONObject(); }
    @Override public boolean onOpen(JSONObject what) { return false; }
    @Override public void onLaunch(String pkg) {}
    @Override public void onAsk(String text) {}
    @Override public void onPhoneNotification(String app, String title, String text) {}
    @Override public void onPhoneMedia(JSONObject media) {}
    @Override public void onUploaded(String kind) {}
    @Override public void onTheme(String css) {}
    @Override public void onText(String text) {}
    @Override public void onSleep(int minutes) {}
    @Override public void onKidsPin() {}
    @Override public void onSessionLoad(String channelId, String url) {}
    @Override public void onSessionControl(String action) {}
}
