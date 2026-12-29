package tv.clean.home;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.TvRemote;

/** The phone's keys in every app, through the remote service this TV brings along ({@link TvRemote}). It lets ONCE in once, by the code
 *  that it puts on the screen and that is typed on the phone; ONCE takes that same code as the phone's own way in. */
final class SystemRemote {
    private static final String PKG = "com.google.android.tv.remote.service";
    private static final long CODE_MS = 120_000, LATE_MS = 1500;
    private static final ExecutorService io = Pools.single("tv-remote");
    private static SystemRemote one;

    static synchronized SystemRemote get(Context c) { if (one == null) one = new SystemRemote(c.getApplicationContext()); return one; }

    private final Context ctx;
    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TvRemote.Identity me;           // guarded by this
    private volatile String pin;            // the service it was let into; null = none
    private TvRemote.Link line;             // on [io]
    private TvRemote.Pairing asked;         // its code is on the screen
    private String asker;                   // and belongs to this request
    private String typed = ""; private long typedAt; // what is in the field, as far as this end knows; main thread

    private SystemRemote(Context c) {
        ctx = c;
        prefs = c.getSharedPreferences("tv_remote", Context.MODE_PRIVATE);
        pin = prefs.getString("pin", null);
        if (canAsk()) io.execute(this::identity); // a slow TV needs a second or two for it: not while a phone waits
    }

    /** Keys work in every app. */
    boolean ready() { return pin != null; }
    /** They would after a code. */
    boolean canAsk() {
        if (pin != null) return false;
        try { return ctx.getPackageManager().getApplicationInfo(PKG, 0).enabled; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    private synchronized TvRemote.Identity identity() {
        if (me == null) me = TvRemote.Identity.load(prefs.getString("me", ""));
        if (me == null) { me = TvRemote.Identity.make("ONCE"); prefs.edit().putString("me", me.save()).apply(); }
        return me;
    }

    // ---- the code (a phone's request, on its own thread)

    /** Puts the TV's code on the screen for this request; false when it can't. Blocks. */
    synchronized boolean ask(String id) {
        if (!canAsk()) return false;
        if (asked != null) asked.close();
        asked = null;
        try {
            TvRemote.Pairing p = asked = TvRemote.Pairing.start(identity(), "ONCE");
            asker = id;
            ui.postDelayed(() -> io.execute(p::close), CODE_MS); // nobody typed it: off the screen
            return true;
        } catch (Exception e) { DiagLog.add("remote", "layanan remote TV tidak menjawab: " + e); return false; }
    }

    /** What was typed on the phone; null when this request has no code of the TV's. Blocks. */
    synchronized TvRemote.Typed type(String id, String code) {
        if (asked == null || !id.equals(asker)) return null;
        TvRemote.Typed r = asked.type(code);
        if (r == TvRemote.Typed.RIGHT) {
            pin = asked.getPin(); prefs.edit().putString("pin", pin).apply();
            DiagLog.add("remote", "layanan remote TV mengizinkan ONCE");
            warm();
        }
        if (r != TvRemote.Typed.WRONG) asked = null;
        return r;
    }

    // ---- the keys

    /** A phone is here: have the line open before its first key. */
    void warm() { if (pin != null) io.execute(() -> { try { line(); } catch (IOException ignored) {} }); }

    /** [how]: TvRemote.TAP, DOWN or UP. */
    void key(int code, int how) {
        long at = SystemClock.uptimeMillis();
        io.execute(() -> {
            if (how != TvRemote.UP && SystemClock.uptimeMillis() - at > LATE_MS) return; // a key that comes this late does harm
            for (int i = 0; i < 2 && pin != null; i++) {
                try { line().key(code, how); return; }
                catch (TvRemote.Unpaired e) { if (i == 1) lost(); else SystemClock.sleep(300); } // or the service was only just restarting
                catch (IOException e) { hangUp(); }
            }
        });
    }
    void tap(int code) { if (code != KeyEvent.KEYCODE_DEL) typed = ""; key(code, TvRemote.TAP); }

    /** The phone's keyboard: [now] is all of its field. The TV's field is taken to hold what was typed here before. Main thread. */
    void type(String now) {
        long t = SystemClock.uptimeMillis();
        if (t - typedAt > 60_000) typed = "";
        typedAt = t;
        for (int k : TvRemote.typing(typed, now)) key(k, TvRemote.TAP);
        typed = now;
    }

    private TvRemote.Link line() throws IOException {
        if (line == null || !line.getOpen()) line = new TvRemote.Link(identity(), String.valueOf(pin));
        return line;
    }
    private void hangUp() { if (line != null) line.close(); line = null; }
    private void lost() { hangUp(); pin = null; prefs.edit().remove("pin").apply(); DiagLog.add("remote", "layanan remote TV tidak mengenal ONCE lagi"); }

    // ---- standby

    /** Puts the TV to sleep, if it is not already; false when ONCE has no way to. */
    static boolean standby(Context c) {
        if (!((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isInteractive()) return true;
        SystemRemote r = get(c);
        if (r.ready()) { r.tap(KeyEvent.KEYCODE_POWER); return true; }
        return Keys.inst != null && Build.VERSION.SDK_INT >= 28 && Keys.inst.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
    }

    /** For the log. */
    String state() { return pin != null ? "siap" : canAsk() ? "butuh kode" : "tidak ada"; }
}
