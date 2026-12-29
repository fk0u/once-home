package tv.clean.home;

import android.app.Activity;
import android.app.Application;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import java.lang.ref.WeakReference;

/** Which ONCE screen is in front (Home, Live, the player, Karkade, set-up…), so the phone remote works on every one. */
final class Foreground implements Application.ActivityLifecycleCallbacks {
    private static WeakReference<Activity> front = new WeakReference<>(null);
    private static boolean on;
    private static int started;

    /** One of our screens can be seen. */
    static boolean visible() { return started > 0; }

    static void watch(Activity a) {
        if (on) return;
        on = true;
        a.getApplication().registerActivityLifecycleCallbacks(new Foreground());
        front = new WeakReference<>(a);
    }

    /** The ONCE screen that has the viewer's attention, or null: another app, or a system window over ours. */
    static Activity get() { Activity a = front.get(); return a != null && a.hasWindowFocus() ? a : null; }

    /** A key from the phone, as if a real remote had sent it. Android moves the focus itself only for hardware keys, so the
     *  arrows a screen leaves to it are finished here (before, they did nothing on Material Flow's Home). */
    static void press(Activity a, KeyEvent e) {
        if (a.dispatchKeyEvent(e) || e.getAction() != KeyEvent.ACTION_DOWN) return;
        int code = e.getKeyCode();
        if (code < KeyEvent.KEYCODE_DPAD_UP || code > KeyEvent.KEYCODE_DPAD_CENTER) return;
        View root = a.getWindow().getDecorView(), f = root.findFocus();
        if (f == null) { if (!untouch(root)) root.requestFocus(View.FOCUS_DOWN); return; }
        int dir;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: dir = View.FOCUS_UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dir = View.FOCUS_DOWN; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: dir = View.FOCUS_LEFT; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dir = View.FOCUS_RIGHT; break;
            default: return;
        }
        View n = f.focusSearch(dir);
        if (n == null || n == f || untouch(n)) return;
        Rect r = new Rect();
        f.getFocusedRect(r);
        if (root instanceof ViewGroup) { ((ViewGroup) root).offsetDescendantRectToMyCoords(f, r); ((ViewGroup) root).offsetRectIntoDescendantCoords(n, r); }
        n.requestFocus(dir, r);
    }

    /** After a touch (the phone's cursor, a mouse) Android shows no focus until a key of a real remote. The one way for an app to end that itself
     *  is what a screen reader does: move the focus. */
    private static boolean untouch(View v) { return v.isInTouchMode() && v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_FOCUS, null); }

    @Override public void onActivityResumed(Activity a) { front = new WeakReference<>(a); }
    @Override public void onActivityPaused(Activity a) { if (front.get() == a) front = new WeakReference<>(null); }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) { started++; }
    @Override public void onActivityStopped(Activity a) { started--; }
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
}
