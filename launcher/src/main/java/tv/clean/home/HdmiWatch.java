package tv.clean.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.tv.TvInputManager;
import android.os.SystemClock;
import java.util.HashMap;
import java.util.Map;

/**
 * A console or player that is switched on while Home is in front: the TV goes to its HDMI input (#323). The TV's own
 * launcher does this; a third-party Home has to do it itself.
 *
 * Only a port that was seen without a signal and then gets one counts, and never right after the TV wakes or Home
 * starts: every port reports in then, and a set-top box that is always on would take the screen at each power-on.
 */
final class HdmiWatch extends TvInputManager.TvInputCallback {
    private static final long SETTLE_MS = 20_000, STEADY_MS = 1_500;

    private final Home h;
    private final TvInputManager tim;
    private final Map<String, Integer> states = new HashMap<>();
    private long awakeAt = SystemClock.elapsedRealtime();
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { awakeAt = SystemClock.elapsedRealtime(); }
    };

    private HdmiWatch(Home h, TvInputManager tim) { this.h = h; this.tim = tim; }

    /** null on a box or stick: no HDMI inputs of its own. */
    static HdmiWatch start(Home h) {
        TvInputManager tim = (TvInputManager) h.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return null;
        HdmiWatch w = new HdmiWatch(h, tim);
        for (CleanHome.Inputs.Input in : CleanHome.Inputs.list(h)) if (in.hdmi) w.states.put(in.id, in.state);
        if (w.states.isEmpty()) return null;
        try { tim.registerCallback(w, h.ui); } catch (RuntimeException e) { return null; }
        h.registerReceiver(w.screen, new IntentFilter(Intent.ACTION_SCREEN_ON));
        return w;
    }

    static boolean hasHdmi(Context c) {
        for (CleanHome.Inputs.Input in : CleanHome.Inputs.list(c)) if (in.hdmi) return true;
        return false;
    }

    static boolean on(Context c) { return Cfg.p(c).getBoolean("hdmi_auto", true); }

    void stop() {
        try { tim.unregisterCallback(this); } catch (RuntimeException ignored) {}
        try { h.unregisterReceiver(screen); } catch (IllegalArgumentException ignored) {}
    }

    @Override public void onInputStateChanged(String id, int state) {
        Integer before = states.put(id, state);
        if (before == null || before == TvInputManager.INPUT_STATE_CONNECTED || state != TvInputManager.INPUT_STATE_CONNECTED) return;
        if (SystemClock.elapsedRealtime() - awakeAt < SETTLE_MS) return;
        h.ui.postDelayed(() -> { // a port can flicker while the device starts
            Integer now = states.get(id);
            if (now == null || now != TvInputManager.INPUT_STATE_CONNECTED || !on(h) || !h.isResumedNow() || h.kids() || h.profiles != null || h.sheet != null) return;
            for (CleanHome.Inputs.Input in : CleanHome.Inputs.list(h)) if (in.hdmi && in.id.equals(id)) { CleanHome.Inputs.open(h, id); return; }
        }, STEADY_MS);
    }
}
