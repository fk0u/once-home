package tv.clean.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.tv.TvInputManager;
import android.os.SystemClock;
import tech.kousozo.tahoetv.core.HdmiPorts;

/**
 * A console or player that is switched on while Home is in front: the TV goes to its HDMI input (#323). The TV's own
 * launcher does this; a third-party Home has to do it itself. {@link HdmiPorts} decides which changes count.
 */
final class HdmiWatch extends TvInputManager.TvInputCallback {
    private static final long STEADY_MS = 1_500;

    private final Home h;
    private final TvInputManager tim;
    private final HdmiPorts ports = new HdmiPorts(SystemClock.elapsedRealtime());
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { ports.woke(SystemClock.elapsedRealtime()); }
    };

    private HdmiWatch(Home h, TvInputManager tim) { this.h = h; this.tim = tim; }

    /** Also when no port is listed yet: after a cold start the TV's own input service comes up later than Home. */
    static HdmiWatch start(Home h) {
        TvInputManager tim = (TvInputManager) h.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return null;
        HdmiWatch w = new HdmiWatch(h, tim);
        for (CleanHome.Inputs.Input in : CleanHome.Inputs.list(h)) if (in.hdmi) w.ports.listed(in.id, in.state, SystemClock.elapsedRealtime());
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

    @Override public void onInputAdded(String id) {
        CleanHome.Inputs.stale();
        for (CleanHome.Inputs.Input in : CleanHome.Inputs.list(h)) if (in.id.equals(id)) { // a device behind a port is not in the list: it gives its port a name
            if (in.hdmi) ports.listed(id, in.state, SystemClock.elapsedRealtime());
            break;
        }
        tiles();
    }

    @Override public void onInputRemoved(String id) { ports.gone(id); tiles(); }
    @Override public void onInputUpdated(String id) { tiles(); }

    /** The ports are tiles in the App library and on the Dock, and what is on is named on Home. */
    private void tiles() { CleanHome.Inputs.stale(); h.ui.removeCallbacks(h.reload); h.ui.postDelayed(h.reload, 2000); h.sourcesChanged(); }

    @Override public void onInputStateChanged(String id, int state) {
        CleanHome.Inputs.stale(); h.sourcesChanged();
        if (!ports.changed(id, state, SystemClock.elapsedRealtime())) return;
        h.ui.postDelayed(() -> { // a port can flicker while the device starts
            if (!ports.connected(id) || !on(h) || !h.isResumedNow() || h.kids() || h.profiles != null || h.sheet != null) return;
            CleanHome.Inputs.open(h, id);
        }, STEADY_MS);
    }
}
