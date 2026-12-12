package tv.clean.home;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.media.AudioManager;

/** The ONCE Lean Engine (agents/plans.md §1b, phase B): keep a 1 GB stick light.
 *  ONCE is a launcher, not the OS: it fully controls its own memory but can only ask the system about other apps.
 *  - [trim]: answers onTrimMemory by dropping what ONCE can rebuild (hero art, logos, the live preview player).
 *  - [reap]: back on Home, and only when the system is short of memory, closes the background processes of the app
 *    the viewer just left, suspending apps you are not using. It waits a few seconds (the app must
 *    finish going to the background), skips any app still playing audio, and can be turned off ("lean_close_apps").
 *    killBackgroundProcesses never touches what is on screen or a foreground service (playback, a download with its
 *    notification); it can end a plain background service, which is why it only runs under real memory pressure. */
final class Lean {
    private Lean() {}

    private static volatile String left; // package of the last app really opened from Home
    private static final long SETTLE_MS = 3000;
    private static int gen; // UI thread only: a newer return to Home cancels an older pending reap

    /** Called when Home has decided to open an app (after the kids check). */
    static void opened(String pkg) { if (pkg != null) left = pkg; }

    /** Back on Home: if memory is tight, close what the viewer left behind. */
    static void reap(Home h) {
        final String pkg = left; left = null;
        if (pkg == null || pkg.equals(h.getPackageName()) || !Cfg.p(h).getBoolean("lean_close_apps", true)) return;
        final Context app = h.getApplicationContext();
        final int mine = ++gen;
        h.ui.postDelayed(() -> {
            if (mine != gen || !h.isResumedNow()) return; // the viewer went straight back into an app
            Net.bg.execute(() -> {
                ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
                AudioManager au = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
                if (am == null || (au != null && au.isMusicActive())) return; // still playing: leave it alone
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo(); am.getMemoryInfo(mi);
                boolean tight = mi.lowMemory || mi.availMem < 2 * mi.threshold;
                if (!tight) return; // plenty of room: let Android keep it warm for a fast return
                try { am.killBackgroundProcesses(pkg); } catch (SecurityException ignored) {}
            });
        }, SETTLE_MS);
    }

    /** This process's memory in MB, for the diagnostics log: a low-memory kill report then shows where it grew. */
    static String mem() {
        Runtime rt = Runtime.getRuntime();
        long java = (rt.totalMemory() - rt.freeMemory()) >> 20, nat = android.os.Debug.getNativeHeapAllocatedSize() >> 20;
        return "mem java=" + java + "/" + (rt.maxMemory() >> 20) + "MB native=" + nat + "MB";
    }

    /** Memory pressure: free what can be rebuilt, never what the viewer is looking at.
     *  RUNNING_LOW / CRITICAL (Home on screen): halve the caches, keep the preview playing.
     *  UI_HIDDEN and above (Home behind an app): release the preview player and the hero art; BACKGROUND+: the logos too. */
    static void trim(Home h, int level) {
        Hero hero = h.hero;
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            if (hero != null) { hero.releasePreview(); hero.artCache.evictAll(); }
            Logos.trim(level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND);
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            if (hero != null) hero.artCache.trimToSize(hero.artCache.maxSize() / 2);
            Logos.trim(false);
        }
    }
}
