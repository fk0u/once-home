package tv.clean.home;

import android.content.Context;
import android.media.AudioManager;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.Dlna;

/** Video, music and photos that other apps send to this TV over the same Wi-Fi ({@link Dlna}): from Android, iPhone, Mac or Windows,
 *  with nothing installed and no code. {@link ShowActivity} plays them. Off in the kids profile and with one switch in the settings. */
final class CastIn implements Dlna.Player {
    private static CastIn inst;
    private static int turn;

    private final Context ctx;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Dlna dlna;
    private final Get<String> called;
    private WifiManager.MulticastLock lock;
    private volatile String key = ""; // the show this started

    private CastIn(Companion c) {
        ctx = c.ctx;
        called = () -> called(c);
        dlna = new Dlna(c.deviceId(), called::get, this, Dlna.PORT, Dlna.SSDP);
    }

    /** How this TV is called in the other apps' lists. */
    static synchronized String name() { return inst == null ? "ONCE" : inst.called.get(); }

    static String called(Companion c) {
        String n = c.tvName();
        return "ONCE".equals(n) ? "ONCE (" + c.deviceId().substring(0, 4).toUpperCase(java.util.Locale.ROOT) + ")" : n;
    }

    static boolean on(Context c) { return Cfg.p(c).getBoolean("cast_in", true); }

    /** Its own line: in Net.bg it waited behind every channel list and guide ONCE loads as it starts. One at a time, so off and on keep their order. */
    private static final java.util.concurrent.ExecutorService line = Pools.single("cast");

    /** With the settings as they are now. */
    static synchronized void start(Companion c) {
        stop();
        if (!on(c.ctx)) return;
        CastIn i = inst = new CastIn(c);
        line.execute(() -> { synchronized (CastIn.class) { if (inst == i) i.up(); } }); // opens sockets
    }

    static synchronized void stop() {
        CastIn i = inst; inst = null;
        if (i != null) line.execute(i::down);
    }

    static synchronized boolean running() { return inst != null && inst.dlna.getAt() > 0; }

    private void up() {
        try { // without it most Wi-Fi chips keep the phones' questions to themselves
            lock = ((WifiManager) ctx.getSystemService(Context.WIFI_SERVICE)).createMulticastLock("once:cast");
            lock.setReferenceCounted(false); lock.acquire();
        } catch (RuntimeException e) { lock = null; }
        if (!dlna.start()) DiagLog.add("cast", "penerima tidak bisa dibuka");
    }

    private void down() {
        dlna.stop();
        try { if (lock != null) lock.release(); } catch (RuntimeException ignored) {}
    }

    /** Something changed on the screen. */
    static void changed() { CastIn i; synchronized (CastIn.class) { i = inst; } if (i != null) i.dlna.changed(); }

    // ---- what the other app asks for; on its own threads

    @Override public boolean open(Dlna.Item it) {
        if (Kids.PROFILE.equals(ctx.getSharedPreferences("home", Context.MODE_PRIVATE).getString("profile", "main"))) return false;
        String k = "cast_" + (++turn); key = k;
        DiagLog.add("cast", it.kind + " " + it.mime + " dari " + java.net.URI.create(it.url).getHost());
        ui.post(() -> {
            wake(ctx);
            ctx.startActivity(ShowActivity.cast(ctx, k, it));
        });
        return true;
    }

    /** A link someone sent: a YouTube link opens in its app, a video, song or picture plays here, other pages open in the app for them.
     *  "" is refused; [k] names the show that plays it. Main thread. */
    static String link(Companion c, String url, String k) {
        Dlna.Item it = Dlna.shared(url);
        if (it == null) return "";
        DiagLog.add("cast", "tautan " + java.net.URI.create(it.url).getHost());
        wake(c.ctx);
        if (it.mime.isEmpty()) { c.l.onUrl(it.url); return "app"; }
        c.ctx.startActivity(ShowActivity.cast(c.ctx, k, it));
        return "show";
    }

    @SuppressWarnings("deprecation") private static void wake(Context ctx) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "once:cast").acquire(5000);
        } catch (RuntimeException ignored) {}
    }

    private void control(String a, long pos) { String k = key; ui.post(() -> { if (ShowActivity.showing(k)) ShowActivity.control(a, pos); }); }
    @Override public void play() { control("play", 0); }
    @Override public void pause() { control("pause", 0); }
    @Override public void end() { control("stop", 0); }
    @Override public void seek(long ms) { control("seek", ms); }

    @Override public Dlna.State state() {
        JSONObject[] o = new JSONObject[1]; CountDownLatch done = new CountDownLatch(1); String k = key;
        ui.post(() -> { if (ShowActivity.showing(k)) o[0] = ShowActivity.state(); done.countDown(); });
        try { done.await(2, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        JSONObject s = o[0];
        if (s == null || !s.optString("error").isEmpty() || s.optBoolean("ended")) return new Dlna.State(Dlna.Now.NOTHING, 0, 0);
        return new Dlna.State(s.optBoolean("loading") ? Dlna.Now.LOADING : s.optBoolean("playing") || s.optBoolean("photo") ? Dlna.Now.PLAYING : Dlna.Now.PAUSED, s.optLong("pos"), s.optLong("dur"));
    }

    private AudioManager sound() { return (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE); }
    @Override public int volume() { AudioManager a = sound(); return Math.round(100f * a.getStreamVolume(AudioManager.STREAM_MUSIC) / Math.max(1, a.getStreamMaxVolume(AudioManager.STREAM_MUSIC))); }
    @Override public void volume(int v) {
        AudioManager a = sound();
        try { a.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * a.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 100f), AudioManager.FLAG_SHOW_UI); } catch (SecurityException ignored) {} // do not disturb
    }
    @Override public boolean muted() { return sound().isStreamMute(AudioManager.STREAM_MUSIC); }
    @Override public void mute(boolean on) { try { sound().adjustStreamVolume(AudioManager.STREAM_MUSIC, on ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0); } catch (SecurityException ignored) {} }
}
