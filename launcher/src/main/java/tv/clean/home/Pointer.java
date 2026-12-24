package tv.clean.home;

import android.accessibilityservice.AccessibilityService.GestureResultCallback;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.accessibilityservice.GestureDescription.StrokeDescription;
import android.animation.ValueAnimator;
import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import tech.kousozo.tahoetv.core.Protocol;

/** ONCE's own cursor, for a phone used as a touchpad on a TV without network debugging (with it, TvPad in core makes a real mouse).
 *  The accessibility service draws it over every app and touches the screen where it points. It lives on a thread of its own, so it stays
 *  smooth while ONCE's screens are busy; questions to the app in front can take long and are asked on [asks]. */
@TargetApi(24)
final class Pointer implements Choreographer.FrameCallback {
    private enum Kind { TAP, HOLD, SCROLL }

    private static final long HIDE_MS = 4000, QUIET_MS = 120_000, TAP_MS = 60, PIECE_MS = 12, STALE_MS = 1200;
    private static final float BOX = 64, NOTCH = 64, STEP = 80, SPEED = 2; // the window's size, how far one notch scrolls, how far is one arrow (see [step]), and how far a finger slides in a millisecond at most: in units
    private static final Rect PRESS = new Rect(), BARE = new Rect(); // not lists: see [ground] and [look]
    private static final ExecutorService asks = Pools.single("pointer");

    private final Keys keys;
    private final WindowManager wm;
    private final WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Dot dot;
    private final int slop;
    private final Runnable hide = this::hide, letGo = this::letGo, quiet = () -> listen(false);
    private Handler ui;              // the cursor's thread; it starts with the first message
    private float unit;              // a 960th of the screen's width: the phone counts in these
    private int w, h;
    private float x, y, toX, toY;    // drawn, and where it goes
    private boolean shown, moving, listening;
    private boolean arrows;          // two fingers just moved the selection, and under the cursor lies nothing: then a tap presses the selection
    private Finger finger;           // the one that the phone leads: a hold, a drag or a scroll
    private final ArrayDeque<Finger> line = new ArrayDeque<>(); // the first is on the screen, the others wait: a gesture that starts early cuts off the one before it
    private volatile Finger touched; // the last tap, until it is known what came of it
    volatile Cb<Integer> onText;     // told which text field got the focus, so that the phone opens its keyboard; 0 = none any more
    private int text;                // that field; on [asks]
    private float dx, dy, wheel, pan; // from the phone, not taken over yet
    private boolean due;

    Pointer(Keys k) {
        keys = k;
        wm = (WindowManager) k.getSystemService(Context.WINDOW_SERVICE);
        slop = ViewConfiguration.get(k).getScaledTouchSlop();
        dot = new Dot(k);
        lp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        lp.format = PixelFormat.TRANSLUCENT;
        lp.gravity = Gravity.TOP | Gravity.LEFT; // screen coordinates, in every language
        lp.setTitle("ONCE pointer");
    }

    /** A message from the phone, on its socket's thread. Movements add up, so a busy moment here never plays them late. */
    void on(Protocol.Pointer p) {
        synchronized (this) {
            dx += p.getX(); dy += p.getY(); wheel += p.getWheel(); pan += p.getPan();
            if (ui == null) { HandlerThread t = new HandlerThread("once-pointer", android.os.Process.THREAD_PRIORITY_DISPLAY); t.start(); ui = new Handler(t.getLooper()); }
            if (p.getAct().isEmpty()) { if (due) return; due = true; }
        }
        ui.post(() -> { take(); act(p.getAct()); });
    }

    /** The permission is being taken back. */
    synchronized void quit() { if (ui != null) { ui.post(this::gone); ui.getLooper().quitSafely(); } }

    private void take() {
        float mx, my, mw, mp;
        synchronized (this) { mx = dx; my = dy; mw = wheel; mp = pan; dx = dy = wheel = pan = 0; due = false; }
        if (mx != 0 || my != 0) {
            wake(); arrows = false;
            toX = within(toX + mx * unit, 0, w - 1);
            toY = within(toY + my * unit, 0, h - 1);
            if (finger != null && finger.kind == Kind.HOLD) finger.to(toX, toY);
            if (!moving) { moving = true; Choreographer.getInstance().postFrameCallback(this); }
        }
        if (mw != 0 || mp != 0) { wake(); scroll(mp * NOTCH * unit, mw * NOTCH * unit); }
    }

    private void act(String a) {
        switch (a) {
            case "tap": wake(); letGo(); dot.ripple(); if (arrows) key(KeyEvent.KEYCODE_DPAD_CENTER); else if (!board(Math.round(toX), Math.round(toY))) new Finger(Kind.TAP, toX, toY).play(); break;
            case "down": wake(); if (finger != null) finger.lift(); finger = new Finger(Kind.HOLD, toX, toY); finger.play(); dot.press(true); break;
            case "up": if (finger != null && finger.kind == Kind.HOLD) finger.lift(); dot.press(false); break;
            case "lift": letGo(); break;
            case "bye": gone(); break;
            default:
        }
    }

    /** Takes the cursor away: the phone's page is closed. */
    private void gone() {
        if (finger != null) finger.lift();
        dot.press(false); arrows = false;
        ui.removeCallbacks(hide); ui.removeCallbacks(quiet);
        listen(false); remove(); asks.execute(() -> types(null));
    }

    private static float within(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    // ---------------------------------------------------------------- the dot

    private void wake() {
        ui.removeCallbacks(hide); ui.postDelayed(hide, HIDE_MS);
        ui.removeCallbacks(quiet); ui.postDelayed(quiet, QUIET_MS); // longer than the dot: a tap may come first after a while of watching
        listen(true);
        dot.animate().cancel(); dot.setAlpha(1);
        if (shown) return;
        Point p = new Point();
        wm.getDefaultDisplay().getRealSize(p);
        if (p.x != w || p.y != h) { w = p.x; h = p.y; unit = w / 960f; x = toX = w / 2f; y = toY = h / 2f; dot.unit = unit; lp.width = lp.height = Math.round(BOX * unit); }
        spot();
        try { wm.addView(dot, lp); shown = true; } catch (RuntimeException e) { android.util.Log.w("Pointer", "no window: " + e.getMessage()); } // the service is just going
    }

    private void hide() {
        if (finger != null) { ui.postDelayed(hide, HIDE_MS); return; }
        dot.animate().alpha(0).setDuration(220).withEndAction(this::remove);
    }

    /** Gone, not just unseen: a TV shows video more cheaply with nothing over it. */
    private void remove() {
        if (!shown) return;
        shown = false;
        try { wm.removeView(dot); } catch (RuntimeException ignored) {}
    }

    private void spot() { lp.x = Math.round(x - lp.width / 2f); lp.y = Math.round(y - lp.height / 2f); }

    /** Most of the way each frame: messages come in bursts, and the eye should not see that. */
    @Override public void doFrame(long t) {
        moving = false;
        x += (toX - x) * .6f; y += (toY - y) * .6f;
        if (Math.abs(toX - x) < .5f && Math.abs(toY - y) < .5f) { x = toX; y = toY; }
        else { moving = true; Choreographer.getInstance().postFrameCallback(this); }
        spot();
        if (shown) try { wm.updateViewLayout(dot, lp); } catch (RuntimeException e) { shown = false; }
    }

    // ---------------------------------------------------------------- the app in front

    /** Only while a phone points does ONCE ask Android to tell what is pressed, what gets the focus and when a page opens, also of views that an app
     *  does not call important: a list is often one. */
    private void listen(boolean on) {
        if (listening == on) return;
        listening = on;
        AccessibilityServiceInfo i = keys.getServiceInfo();
        if (i == null) return;
        int news = AccessibilityEvent.TYPE_VIEW_CLICKED | AccessibilityEvent.TYPE_VIEW_FOCUSED | AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, all = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
        i.eventTypes = on ? i.eventTypes | news : i.eventTypes & ~news;
        i.flags = on ? i.flags | all : i.flags & ~all;
        keys.setServiceInfo(i);
    }

    /** What Android tells while a phone points. TV apps often spend the first touch only on moving the focus to what was touched, and open it at the
     *  second. One tap should do, so press what got the focus, unless the touch pressed it as well. Main thread. */
    void event(AccessibilityEvent e) {
        int type = e.getEventType();
        boolean click = type == AccessibilityEvent.TYPE_VIEW_CLICKED, focus = type == AccessibilityEvent.TYPE_VIEW_FOCUSED;
        if (!click && !focus && type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        Finger t = touched;
        // Pressed, or another page (the cursor's own window doesn't count), or too long ago: whatever gets the focus now is not the tap's doing.
        if (click || !focus && !keys.getPackageName().contentEquals(String.valueOf(e.getPackageName())) || t != null && SystemClock.uptimeMillis() - t.down > 1000) t = touched = null;
        Finger tap = t;
        AccessibilityEvent copy = AccessibilityEvent.obtain(e);
        asks.execute(() -> { // at once: a page often starts moving with its focus
            try {
                AccessibilityWindowInfo b = text == 0 ? null : keys.board();
                if (b != null && b.getId() == copy.getWindowId()) return; // the TV's own keyboard, on its way from key to key
                AccessibilityNodeInfo n = click || focus ? copy.getSource() : null;
                if (field(n) != 0) types(n); else if (text != 0) still(keys.getRootInActiveWindow());
                if (focus && tap != null && pressable(n, tap)) main.postDelayed(() -> { if (touched == tap) { touched = null; asks.execute(() -> n.performAction(AccessibilityNodeInfo.ACTION_CLICK)); } }, 100);
            } catch (RuntimeException ignored) {} // the page changed under us
        });
    }

    /** The remote was used, or something else on the phone. */
    void forget() { touched = null; }

    /** What just got the focus is what the finger touched, and may still wait for a press. */
    private static boolean pressable(AccessibilityNodeInfo n, Finger t) {
        if (n == null || !n.isFocused() || !n.isClickable() || n.isEditable()) return false;
        // A web page or a Compose screen takes the focus and presses at the same touch, but only tells of the focus.
        if (n.getExtras().containsKey("AccessibilityNodeInfo.chromeRole") || Build.VERSION.SDK_INT >= 26 && n.getAvailableExtraData().toString().contains("compose")) return false;
        if (t.sure) return t.under.contains(n);
        Rect r = new Rect(); n.getBoundsInScreen(r);
        return r.contains((int) t.tx, (int) t.ty);
    }

    // ---------------------------------------------------------------- typing

    /** [n] has the focus now. When it takes text, the phone opens its keyboard. */
    private void types(AccessibilityNodeInfo n) {
        int now = field(n);
        Cb<Integer> c = onText;
        if (c != null && (now != 0 || text != 0)) c.accept(now); // again at every tap on the field: the phone's keyboard may have been closed
        text = now;
    }

    /** A number for a text field, which says nothing about it; 0 for anything else. Also for a password, hidden or shown: what the phone types goes
     *  through the Wi-Fi as it is. */
    private static int field(AccessibilityNodeInfo n) {
        if (n == null || !n.isEditable() || n.isPassword()) return 0;
        int shown = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
        return (n.getInputType() & (InputType.TYPE_MASK_CLASS | InputType.TYPE_MASK_VARIATION)) == shown ? 0 : n.hashCode() | 1;
    }

    /** The field may be gone with its page. */
    private void still(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo n = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (root != null && field(n) != text) types(n);
    }

    /** A tap on the TV's own keyboard: presses its key. False when it is not there. */
    private boolean board(int px, int py) {
        AccessibilityWindowInfo b = keys.board();
        if (b == null || !covers(b, px, py)) return false;
        asks.execute(() -> {
            try {
                List<AccessibilityNodeInfo> l = new ArrayList<>();
                AccessibilityNodeInfo n = b.getRoot();
                if (n != null) at(n, px, py, new int[] {200}, l);
                for (AccessibilityNodeInfo k : l) if (k.isClickable()) { if (keys.hit(k)) return; break; }
            } catch (RuntimeException ignored) {} // it is just closing
            ui.post(() -> new Finger(Kind.TAP, px, py).play()); // a keyboard for fingers, or one that tells of no keys
        });
        return true;
    }
    private static boolean covers(AccessibilityWindowInfo i, int px, int py) { Rect r = new Rect(); i.getBoundsInScreen(r); return r.contains(px, py); }

    /** A moment after a tap. A text field made for a remote ignores the touch, but a tap on it still means: type here. */
    private void after(Finger t) {
        try {
            AccessibilityNodeInfo f = null;
            if (touched == t) for (AccessibilityNodeInfo n : t.under) { if (n.isEditable()) f = n; if (f != null || n.isClickable()) break; } // what lies on top took the touch
            if (f != null && f.refresh()) {
                touched = null;
                if (!f.isFocused() && f.performAction(AccessibilityNodeInfo.ACTION_FOCUS)) f.performAction(AccessibilityNodeInfo.ACTION_CLICK); // brings the TV's own keyboard
                types(f);
            } else if (text != 0) still(keys.getRootInActiveWindow());
        } catch (RuntimeException ignored) {} // the page changed under us
    }

    // ---------------------------------------------------------------- what lies there

    /** All that lies at this spot, what is on top first. [left] = how many more views to look at. */
    private static void at(AccessibilityNodeInfo n, int px, int py, int[] left, List<AccessibilityNodeInfo> found) {
        Rect r = new Rect();
        for (int i = n.getChildCount() - 1; i >= 0 && left[0]-- > 0; i--) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c == null || !c.isVisibleToUser()) continue;
            c.getBoundsInScreen(r);
            if (r.contains(px, py)) at(c, px, py, left, found);
        }
        found.add(n);
    }

    /** What would a finger sliding here do? The bounds of the list it would move; PRESS when it could only press something (pages made for a
     *  remote often don't slide, and a tile held for long opens its menu); null when nothing there wants a touch. Looks the way a touch goes: what
     *  lies on top first, and past it when it wants none. [left] = how many more views to look at. */
    private static Rect ground(AccessibilityNodeInfo n, int px, int py, boolean sideways, int[] left) {
        Rect r = new Rect(), found = null;
        for (int i = n.getChildCount() - 1; i >= 0 && found == null && left[0]-- > 0; i--) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c == null || !c.isVisibleToUser()) continue;
            c.getBoundsInScreen(r);
            if (r.contains(px, py)) found = ground(c, px, py, sideways, left);
        }
        if ((found == null || found == PRESS) && n.isScrollable() && slides(n, sideways)) n.getBoundsInScreen(found = new Rect());
        return found != null ? found : n.isClickable() || n.isLongClickable() ? PRESS : null;
    }

    /** The closest list that moves this way: beside it is as good as on it. */
    private static Rect near(AccessibilityNodeInfo n, int px, int py, boolean sideways, int[] left) {
        Rect best = null;
        if (n.isScrollable() && slides(n, sideways)) { n.getBoundsInScreen(best = new Rect()); return best; }
        for (int i = 0; i < n.getChildCount() && left[0]-- > 0; i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            Rect r = c == null || !c.isVisibleToUser() ? null : near(c, px, py, sideways, left);
            if (r != null && (best == null || away(r, px, py) < away(best, px, py))) best = r;
        }
        return best;
    }
    private static double away(Rect r, int px, int py) { return Math.hypot(Math.max(0, Math.max(r.left - px, px - r.right)), Math.max(0, Math.max(r.top - py, py - r.bottom))); }

    private void look(Finger f, int px, int py, boolean sideways) {
        asks.execute(() -> {
            Rect g = null;
            try {
                AccessibilityNodeInfo n = keys.getRootInActiveWindow();
                if (n != null) {
                    g = ground(n, px, py, sideways, new int[] {200});
                    if (g == null) g = near(n, px, py, sideways, new int[] {200});
                    if (g == null) g = BARE; // some TV apps draw everything themselves and tell nothing: they know the remote's arrows
                }
            } catch (RuntimeException ignored) {} // the page changed under us
            Rect found = g;
            ui.post(() -> f.lands(found));
        });
        ui.postDelayed(() -> f.lands(Foreground.get() == null ? null : PRESS), 900); // the TV is busy, and an app that cannot answer cannot scroll yet, either
    }

    /** Android says that a view scrolls, not which way; the shape of a list and some names tell. */
    private static boolean slides(AccessibilityNodeInfo n, boolean sideways) {
        AccessibilityNodeInfo.CollectionInfo c = n.getCollectionInfo();
        if (c != null && c.getRowCount() == 1 && c.getColumnCount() > 1) return sideways;
        if (c != null && c.getColumnCount() == 1 && c.getRowCount() > 1) return !sideways;
        String k = String.valueOf(n.getClassName());
        if (k.contains("Horizontal") || k.endsWith("ViewPager")) return sideways;
        return !sideways || !k.endsWith("ScrollView");
    }

    // ---------------------------------------------------------------- touching

    /** Two fingers on the phone are one on the TV: it takes hold where the cursor is and pulls, in pixels. */
    private void scroll(float mx, float my) {
        Finger f = finger;
        if (f != null && f.kind == Kind.HOLD) return; // dragging something
        if (f != null && f.reaches(f.tx + mx, f.ty + my)) f.to(f.tx + mx, f.ty + my);
        else {
            if (f != null) f.lift(); // at the edge of the screen: take hold again
            boolean sideways = Math.abs(mx) > Math.abs(my);
            Finger n = finger = new Finger(Kind.SCROLL, toX, toY);
            n.tx += mx + (sideways ? Math.signum(mx) * (slop + 1) : 0); // and what a list swallows before it moves
            n.ty += my + (sideways ? 0 : Math.signum(my) * (slop + 1));
            if (f != null) n.lands(f.ground);
            else look(n, Math.round(toX), Math.round(toY), sideways);
        }
        ui.removeCallbacks(letGo); ui.postDelayed(letGo, 400); // the phone's own "lift" can get lost
    }

    private void letGo() { if (finger != null && finger.kind == Kind.SCROLL) finger.lift(); }

    /** One of the remote's keys, for ONCE or the app in front. */
    private void key(int code) {
        android.app.Activity a = Foreground.get();
        if (a != null) main.post(() -> Home.tap(a, code)); else asks.execute(() -> keys.press(code));
    }

    /** One finger on the screen. Android plays a gesture as a whole, so a finger that follows the phone goes in short pieces, each joined to the one
     *  before; before Android 8, as one straight stroke at the end. */
    private final class Finger extends GestureResultCallback {
        final Kind kind;
        final long since = SystemClock.uptimeMillis();
        float tx, ty;                    // where it should be
        Rect ground; private boolean known;
        private int sx, sy, fx, fy;      // where it came down, and where the last piece leaves it: whole pixels, or the next may not fit
        private boolean moved, up, last;
        private int ahead;               // pieces on their way: two, so nothing jerks between them, and a flick keeps its swing
        private long stepped;
        private StrokeDescription piece;
        private final Runnable stuck = this::over;
        private long down;               // a tap: when it touched the screen
        private final List<AccessibilityNodeInfo> under = new ArrayList<>(); // and what; on [asks], like the next one
        private boolean sure;            // known before the finger left, so nothing of a page that the tap opened is among them

        Finger(Kind k, float px, float py) { kind = k; tx = px; ty = py; sx = fx = Math.round(px); sy = fy = Math.round(py); known = k != Kind.SCROLL; up = k == Kind.TAP; line.add(this); }

        void to(float px, float py) { if (px != tx || py != ty) { tx = px; ty = py; moved = true; play(); } }

        /** Nothing slides here. */
        private boolean fixed() { return ground == PRESS || ground == BARE; }
        boolean reaches(float px, float py) { return !known || fixed() || px >= 2 && px <= w - 2 && py >= 2 && py <= h - 2; }

        /** Held without moving is a long press, so it lasts as long as one. */
        void lift() {
            if (finger == this) finger = null;
            long left = kind != Kind.HOLD || moved ? 0 : since + ViewConfiguration.getLongPressTimeout() + 150 - SystemClock.uptimeMillis();
            if (left > 0) ui.postDelayed(this::end, left); else end();
        }
        private void end() { up = true; play(); }

        /** For a scroll: what lies there is known now. In a list it comes down where there is room to slide, not at the very edge of the screen. */
        void lands(Rect g) {
            if (known) return;
            known = true; ground = g;
            if (g != null && !fixed()) {
                float ax = room(sx, tx - sx, g.left, g.right, w) - sx, ay = room(sy, ty - sy, g.top, g.bottom, h) - sy;
                sx = fx = Math.round(sx + ax); sy = fy = Math.round(sy + ay); tx += ax; ty += ay;
            }
            tx = within(tx, 2, w - 2); ty = within(ty, 2, h - 2);
            play();
        }
        private float room(float at, float by, float from, float to, float all) {
            float want = all * .35f, rim = 8 * unit;
            return within(by < 0 ? Math.max(at, want) : by > 0 ? Math.min(at, all - want) : at, from + rim, to - rim);
        }

        void play() {
            if (last || !known || line.peek() != this) return;
            boolean joins = Build.VERSION.SDK_INT >= 26, scrolls = kind == Kind.SCROLL;
            if (scrolls && fixed()) { step(); if (up) over(); return; }
            if (ahead > 1 || ahead > 0 && !joins) return;
            double left = Math.hypot(tx - fx, ty - fy), most = SPEED * unit * PIECE_MS;
            float part = scrolls && joins && left > most ? (float) (most / left) : 1; // a list follows at a walk, also when the TV was busy and much has piled up
            int nx = Math.round(fx + (tx - fx) * part), ny = Math.round(fy + (ty - fy) * part);
            boolean still = nx == fx && ny == fy, there = up && part == 1;
            boolean slid = Math.abs(nx - sx) > slop || Math.abs(ny - sy) > slop, far = Math.abs(tx - sx) > slop || Math.abs(ty - sy) > slop;
            if (scrolls && !far && piece == null || kind == Kind.TAP && SystemClock.uptimeMillis() - since > STALE_MS) { if (up) over(); return; }
            if (!up && (!joins || still && piece != null)) return; // nothing new yet
            boolean takeBack = scrolls && joins && there && still && (ground == null || !slid); // or it could still count as a tap. A list gets a real end: that lets it roll on
            if (takeBack && ahead > 0) return;
            last = there && (!scrolls || !joins || takeBack || ground != null && slid);
            Path p = new Path();
            p.moveTo(takeBack ? fx + (fx > 0 ? -1 : 1) : fx, fy); // a piece that does not fit makes Android cancel the touch
            if (!still) p.lineTo(nx, ny);
            long ms = kind == Kind.TAP ? TAP_MS : still ? joins ? 1 : ViewConfiguration.getLongPressTimeout() + 150
                    : joins ? PIECE_MS : Math.max(200, (long) (left / (SPEED * unit)));
            piece = !joins ? new StrokeDescription(p, 0, ms) : piece == null ? new StrokeDescription(p, 0, ms, !last) : piece.continueStroke(p, 0, ms, !last);
            fx = nx; fy = ny;
            if (kind == Kind.TAP) { down = SystemClock.uptimeMillis(); touched = this; asks.execute(this::feel); }
            ui.removeCallbacks(stuck);
            if (keys.dispatchGesture(new GestureDescription.Builder().addStroke(piece).build(), this, ui)) { ahead++; ui.postDelayed(stuck, ms + 3000); play(); } else over();
        }

        /** Looks what the tap touches, while the finger is down. */
        private void feel() {
            int px = Math.round(tx), py = Math.round(ty);
            int[] left = {200};
            try {
                AccessibilityWindowInfo b = keys.board();
                if (b != null && covers(b, px, py)) { sure = true; return; } // the page lies below it
                AccessibilityNodeInfo n = keys.getRootInActiveWindow();
                if (n != null) { at(n, px, py, left, under); sure = left[0] > 0 && SystemClock.uptimeMillis() - down < TAP_MS; }
            } catch (RuntimeException ignored) {} // the page changed under us
        }

        /** On ONCE's Home and other pages made for a remote: moves the selection, like the remote's arrows. */
        private void step() {
            boolean sideways = Math.abs(tx - fx) > Math.abs(ty - fy);
            float by = sideways ? tx - fx : ty - fy;
            long now = SystemClock.uptimeMillis();
            if (Math.abs(by) < STEP * unit || now - stepped < 110) return;
            stepped = now; fx = Math.round(tx); fy = Math.round(ty);
            arrows = ground == BARE;
            key(sideways ? by < 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT : by < 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP);
        }

        @Override public void onCompleted(GestureDescription g) {
            ahead--;
            if (!last || ahead > 0) { play(); return; }
            over();
            if (kind == Kind.TAP) ui.postDelayed(() -> asks.execute(() -> after(this)), 250);
        }
        @Override public void onCancelled(GestureDescription g) { over(); } // taken back; or someone touched the TV, or a real mouse moved

        private void over() {
            ui.removeCallbacks(stuck); line.remove(this); if (finger == this) finger = null;
            Finger next = line.peek(); if (next != null) next.play();
        }
    }

    // ---------------------------------------------------------------- drawing

    private static final class Dot extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float unit, small, wave = 1; // pressed 0..1; the ring that a tap sends out 0..1
        private ValueAnimator press, ripple;

        Dot(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }

        void press(boolean on) {
            if (press != null) press.cancel();
            press = ValueAnimator.ofFloat(small, on ? 1 : 0).setDuration(110);
            press.addUpdateListener(a -> { small = (float) a.getAnimatedValue(); invalidate(); });
            press.start();
        }

        void ripple() {
            if (ripple != null) ripple.cancel();
            ripple = ValueAnimator.ofFloat(0, 1).setDuration(320);
            ripple.addUpdateListener(a -> { wave = (float) a.getAnimatedValue(); invalidate(); });
            ripple.start();
        }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = 9 * unit * (1 - .28f * small), dip = (1 - wave) * wave * 4; // shrinks a little under a tap
            if (wave < 1) ring(c, cx, cy, (9 + 20 * wave) * unit, Math.round(200 * (1 - wave)));
            if (small > 0) ring(c, cx, cy, 15 * unit, Math.round(150 * small));
            r *= 1 - .2f * dip;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x73000000); c.drawCircle(cx, cy, r + 1.6f * unit, paint); // so it also shows on white
            paint.setColor(0xF2FFFFFF); c.drawCircle(cx, cy, r, paint);
        }

        private void ring(Canvas c, float cx, float cy, float r, int alpha) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3.4f * unit); paint.setColor(alpha * 2 / 5 << 24); c.drawCircle(cx, cy, r, paint);
            paint.setStrokeWidth(1.8f * unit); paint.setColor(alpha << 24 | 0xFFFFFF); c.drawCircle(cx, cy, r, paint);
        }
    }
}
