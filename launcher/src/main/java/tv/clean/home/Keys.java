package tv.clean.home;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

/** The system sends the Apps button to the *system* home (here tv.settings, which ignores it),
 *  so catch the key itself and open our Launchpad. The Home button too, when the person asked for it. All other keys are passed through.
 *  Also lets the phone remote press D-pad/OK inside other apps (Android can't inject keys into another app). */
public class Keys extends AccessibilityService {
    static volatile Keys inst; // lets the phone remote send Back/Home while another app is in front
    Pointer pointer;           // the phone as a touchpad; null before Android 7, which can't touch the screen for us

    @Override protected void onServiceConnected() { if (Build.VERSION.SDK_INT >= 24 && pointer == null) pointer = new Pointer(this); inst = this; watchHome(); }
    @Override public boolean onUnbind(Intent i) { inst = null; if (pointer != null) pointer.quit(); return super.onUnbind(i); }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        RemoteWatch.pressed(this, e); // also while another app is in front
        used();
        if (e.getKeyCode() == KeyEvent.KEYCODE_HOME) return homeKey(e);
        if (e.getKeyCode() != KeyEvent.KEYCODE_ALL_APPS) return false;
        if (e.getAction() == KeyEvent.ACTION_UP)
            startActivity(new Intent(Intent.ACTION_ALL_APPS).setClass(this, Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }

    // ---------------------------------------------------------------- the Home button on a TV whose own Home always wins

    private boolean homeDown;              // this press is ours, down and up
    private android.content.pm.ActivityInfo boss; // the TV's own Home while it is watched; null = nothing to do
    private java.util.Set<String> bossPages = java.util.Collections.emptySet();
    static volatile String visit = "";     // the app opened from ONCE last: when that is the TV's own Home, it may stay
    private final long[] opened = new long[3]; private int turn;

    private boolean homeKey(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) homeDown = DefaultHome.wanted(this) && !DefaultHome.isDefault(this) && !Rescue.tripped(this);
        if (!homeDown) return false; // the system's own Home, as ever
        if (e.getAction() == KeyEvent.ACTION_UP) { homeDown = false; if (!e.isCanceled()) openHome(); }
        return true;
    }
    private void openHome() {
        visit = "";
        try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClass(this, Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (RuntimeException e) { tech.kousozo.tahoetv.core.DiagLog.error("home", "tombol Home", e); }
    }

    /** After a start or standby the TV opens its own Home by itself: ask Android to tell when that page, and only that app's pages, come up. */
    void watchHome() {
        boss = DefaultHome.wanted(this) && !DefaultHome.isDefault(this) ? DefaultHome.rival(this) : null;
        bossPages = boss == null ? java.util.Collections.emptySet() : DefaultHome.pages(this, boss);
        if (pointer == null || !pointer.listening()) listen(false);
        if (boss != null && !Rescue.tripped(this) && android.os.SystemClock.elapsedRealtime() < 300_000L && front().equals(boss.packageName)) openHome(); // it was faster than this service
    }

    /** [all]: while a phone points, what is pressed, what gets the focus and new pages of every app, also of views an app does not call important
     *  (a list is often one). Otherwise only the TV's own Home coming up, if it is watched at all. */
    void listen(boolean all) {
        android.accessibilityservice.AccessibilityServiceInfo i = getServiceInfo();
        if (i == null) return;
        int pages = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, news = AccessibilityEvent.TYPE_VIEW_CLICKED | AccessibilityEvent.TYPE_VIEW_FOCUSED | pages;
        int every = android.accessibilityservice.AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
        i.eventTypes = i.eventTypes & ~news | (all ? news : boss != null ? pages : 0);
        i.flags = all ? i.flags | every : i.flags & ~every;
        i.packageNames = all || boss == null ? null : new String[]{boss.packageName};
        setServiceInfo(i);
    }

    /** The TV's own Home came up without being asked for from ONCE. Three times in 20 s at most: should ONCE not stay up on this TV, its own Home must. */
    private void bossUp(AccessibilityEvent e) {
        if (boss == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null || e.getClassName() == null) return;
        String page = e.getClassName().toString();
        if (!boss.packageName.contentEquals(e.getPackageName()) || !bossPages.contains(page) || visit.equals(boss.packageName)) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (opened[turn] != 0 && now - opened[turn] < 20_000L) return;
        opened[turn] = now; turn = (turn + 1) % opened.length;
        if (!DefaultHome.isDefault(this) && !Rescue.tripped(this)) openHome();
    }

    /** Someone pressed a key, on the remote or on the phone: a page that moves its focus now is not answering the cursor's last tap. */
    static void used() { Keys k = inst; if (k != null && k.pointer != null) k.pointer.forget(); }

    /** D-pad/OK for whatever app is in front. Android 13+ has real D-pad actions; older TVs move focus / click the focused view. */
    void press(int code) {
        if (Build.VERSION.SDK_INT >= 33) {
            int a = code == KeyEvent.KEYCODE_DPAD_UP ? GLOBAL_ACTION_DPAD_UP : code == KeyEvent.KEYCODE_DPAD_DOWN ? GLOBAL_ACTION_DPAD_DOWN
                    : code == KeyEvent.KEYCODE_DPAD_LEFT ? GLOBAL_ACTION_DPAD_LEFT : code == KeyEvent.KEYCODE_DPAD_RIGHT ? GLOBAL_ACTION_DPAD_RIGHT
                    : code == KeyEvent.KEYCODE_DPAD_CENTER ? GLOBAL_ACTION_DPAD_CENTER : 0;
            if (a != 0 && performGlobalAction(a)) return;
        }
        // Service-level findFocus() returns null on Android 9 (Mi TV); the active window's root works.
        AccessibilityNodeInfo root = getRootInActiveWindow();
        AccessibilityNodeInfo f = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (f == null) { reveal(root, 0); return; }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER) { f.performAction(AccessibilityNodeInfo.ACTION_CLICK); return; }
        int dir = code == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : code == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : code == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : code == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        AccessibilityNodeInfo n = dir == 0 ? null : f.focusSearch(dir);
        if (n != null) n.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
    }

    /** After a touch (the phone's cursor, too) Android shows no focus until the next key, and that key only brings it back. So does the phone's. */
    private static boolean reveal(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return false;
        if (n.isFocusable() && n.isVisibleToUser() && n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (reveal(n.getChild(i), depth + 1)) return true;
        return false;
    }

    /** Package of the app in front; "" when Android does not say (a window is just changing). */
    String front() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        return root == null || root.getPackageName() == null ? "" : root.getPackageName().toString();
    }
    boolean inFront(String app) { String f = front(); return f.isEmpty() || app.isEmpty() || f.equals(app); }

    /** OK held on the phone: the focused item's own "hold" action (menus in most TV apps). */
    void longPress() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        AccessibilityNodeInfo f = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (f != null) f.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK);
    }

    /** Phone keyboard → the focused text field of the app in front (e.g. YouTube search). */
    void type(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        AccessibilityNodeInfo f = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (f == null || !f.isEditable()) return;
        android.os.Bundle b = new android.os.Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
    }

    /** The keyboard's search, next or done key. A field can be asked for it since Android 11; else Google's keyboard has it under this name. */
    void enter() {
        AccessibilityNodeInfo root = getRootInActiveWindow(), f = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (Build.VERSION.SDK_INT >= 30 && f != null && f.isEditable() && f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId())) return;
        AccessibilityWindowInfo w = board();
        AccessibilityNodeInfo keys = w == null ? null : w.getRoot();
        if (keys != null) for (AccessibilityNodeInfo k : keys.findAccessibilityNodeInfosByViewId("com.google.android.inputmethod.latin:id/key_pos_ime_action")) if (hit(k)) return;
    }

    /** The TV's own keyboard; null while it is closed. */
    AccessibilityWindowInfo board() {
        for (AccessibilityWindowInfo w : getWindows()) if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return w;
        return null;
    }

    /** Presses a key of that keyboard. It is made for a remote: it ignores a touch, and whichever key is pressed, it types the one that has its focus. */
    boolean hit(AccessibilityNodeInfo k) {
        if (!k.isFocused() && !k.performAction(AccessibilityNodeInfo.ACTION_FOCUS)) return false;
        return Build.VERSION.SDK_INT >= 33 ? performGlobalAction(GLOBAL_ACTION_DPAD_CENTER) : k.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    /** Phone analog/swipe → touch gesture on screen (for touch-first games like Subway Surfers on Smartboard/TV). */
    void swipe(String dir) {
        if (Build.VERSION.SDK_INT < 24 || dir == null) return;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float cx = dm.widthPixels * 0.5f;
        float cy = dm.heightPixels * 0.55f;
        float dx = dm.widthPixels * 0.22f;
        float dy = dm.heightPixels * 0.24f;
        Path p = new Path();
        if ("tap".equals(dir)) {
            p.moveTo(cx, cy);
            p.lineTo(cx + 2f, cy + 2f);
        } else if ("left".equals(dir)) {
            p.moveTo(cx + dx * 0.5f, cy);
            p.lineTo(cx - dx * 0.5f, cy);
        } else if ("right".equals(dir)) {
            p.moveTo(cx - dx * 0.5f, cy);
            p.lineTo(cx + dx * 0.5f, cy);
        } else if ("up".equals(dir)) {
            p.moveTo(cx, cy + dy * 0.5f);
            p.lineTo(cx, cy - dy * 0.5f);
        } else if ("down".equals(dir)) {
            p.moveTo(cx, cy - dy * 0.5f);
            p.lineTo(cx, cy + dy * 0.5f);
        } else {
            return;
        }
        GestureDescription.Builder gb = new GestureDescription.Builder();
        gb.addStroke(new GestureDescription.StrokeDescription(p, 0, "tap".equals(dir) ? 40 : 110));
        dispatchGesture(gb.build(), null, null);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { if (pointer != null) pointer.event(e); bossUp(e); }
    @Override public void onInterrupt() {}
}
