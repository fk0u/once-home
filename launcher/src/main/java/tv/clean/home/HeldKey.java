package tv.clean.home;

import android.app.Activity;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.lang.ref.WeakReference;
import tech.kousozo.tahoetv.core.KeyHold;
import tech.kousozo.tahoetv.core.TvRemote;

/** A key held on the phone, played on the TV as a real one: down, repeats that speed up, up. The TV keeps the pace itself,
 *  so a slow moment on the Wi-Fi never piles up presses, and a phone that goes silent lets go. In another app the TV's own remote
 *  service holds the key down, as it does for a real remote. Main thread only. */
final class HeldKey {
    private final Home home;
    private final RemoteController remote;
    private int code;                                 // 0 = nothing held
    private String name = "";
    private long downAt, heardAt, nextAt;
    private int repeats;
    private boolean longDone, doubt, sys;             // sys: the TV's own service holds it
    private WeakReference<Activity> target = new WeakReference<>(null); // where the key went down; null = another app
    private String app = "";                         // that other app: a held key must not land in the next one
    private final Runnable tick = this::repeat;

    HeldKey(Home h, RemoteController r) { home = h; remote = r; }

    void on(String key, String action) {
        switch (action) {
            case "down": begin(key); break;
            case "hold": if (key.equals(name)) heardAt = SystemClock.uptimeMillis(); break;
            case "up": if (key.equals(name)) end(false); break;
            default: break;
        }
    }

    private void begin(String key) {
        end(true);
        int c = RemoteController.code(key);
        Activity a = Foreground.get();
        sys = a == null && remote.sys().ready();
        if (c == 0 || !sys && !KeyHold.repeats(key)) { remote.onKey(key); return; }
        if (a == null && !sys && Keys.inst == null) { remote.blocked(); return; }
        code = c; name = key; repeats = 0; longDone = doubt = false;
        downAt = heardAt = SystemClock.uptimeMillis();
        target = new WeakReference<>(a);
        app = a == null && !sys ? Keys.inst.front() : "";
        if (sys) remote.sys().key(c, TvRemote.DOWN);
        else if (a != null) send(a, KeyEvent.ACTION_DOWN, 0, 0);
        else if (c != KeyEvent.KEYCODE_DPAD_CENTER) Keys.inst.press(c); // OK elsewhere waits: a press and a hold are different actions there
        nextAt = downAt + KeyHold.FIRST_REPEAT_MS;
        home.ui.postAtTime(tick, nextAt);
    }

    private void repeat() {
        if (code == 0) return;
        long now = SystemClock.uptimeMillis();
        Activity a = target.get();
        if (a != Foreground.get()) { end(true); return; } // the key opened something else
        if (a == null && !sys && (Keys.inst == null || !Keys.inst.inFront(app))) { end(true); return; }
        if (now - heardAt > KeyHold.LOST_MS) {
            if (doubt) { end(true); return; } // phone gone
            doubt = true; home.ui.post(tick); return; // or this TV was busy drawing: first hear what arrived meanwhile
        }
        doubt = false;
        repeats++;
        if (sys) { nextAt = now + KeyHold.HEARTBEAT_MS; home.ui.postAtTime(tick, nextAt); return; }
        if (a != null) send(a, KeyEvent.ACTION_DOWN, repeats, repeats == 1 ? KeyEvent.FLAG_LONG_PRESS : 0);
        else if (Keys.inst == null) { end(true); return; }
        else if (code != KeyEvent.KEYCODE_DPAD_CENTER) Keys.inst.press(code);
        else if (!longDone) { longDone = true; Keys.inst.longPress(); }
        if (code == 0) return;
        long gap = KeyHold.gap(now - downAt);
        nextAt = Math.max(nextAt + (a == null ? Math.max(130, gap) : gap), SystemClock.uptimeMillis() + 30); // drawing time doesn't slow the pace, and a stall isn't made up for
        home.ui.postAtTime(tick, nextAt);
    }

    private void end(boolean cancelled) {
        if (code == 0) return;
        home.ui.removeCallbacks(tick);
        Activity a = target.get();
        int c = code; code = 0; name = "";
        if (sys) remote.sys().key(c, TvRemote.UP);
        else if (a != null) { if (!a.isDestroyed()) { long t = SystemClock.uptimeMillis(); a.dispatchKeyEvent(new KeyEvent(downAt, t, KeyEvent.ACTION_UP, c, 0, 0, -1, 0, cancelled ? KeyEvent.FLAG_CANCELED : 0)); } }
        else if (c == KeyEvent.KEYCODE_DPAD_CENTER && !longDone && !cancelled && Keys.inst != null && Keys.inst.inFront(app)) Keys.inst.press(c);
        target = new WeakReference<>(null);
    }

    private void send(Activity a, int action, int repeat, int flags) {
        Foreground.press(a, new KeyEvent(downAt, SystemClock.uptimeMillis(), action, code, repeat, 0, -1, 0, flags));
    }
}
