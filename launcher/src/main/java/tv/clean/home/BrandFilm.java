package tv.clean.home;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Surface;
import android.view.TextureView;

/** A muted brand film (res/raw, rendered from motion/) in a TextureView, so it layers like any view, even over the live
 *  player's surface. Only for capable devices: 1 GB sticks keep the native animations (Splash, the slate jpg).
 *  Any error calls onFail once and the caller falls back. */
final class BrandFilm extends TextureView implements TextureView.SurfaceTextureListener {
    interface Listener { void onFirstFrame(); void onEnd(); void onFail(); }

    private static Boolean capable;
    /** Not a low-RAM device and at least ~1.5 GB: films decode alongside the live player without squeezing it. */
    static boolean capable(Context c) {
        if (capable == null) {
            boolean ok = false;
            try {
                ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo(); am.getMemoryInfo(mi);
                ok = !am.isLowRamDevice() && mi.totalMem >= 1536L * 1024 * 1024 && Cfg.p(c).getInt(TRY, 0) != BuildConfig.VERSION_CODE;
            } catch (RuntimeException ignored) { }
            capable = ok;
        }
        return capable;
    }

    /** The film could not start in time, or this start of ONCE never got past it: native animations until the next update. */
    static void distrust() { capable = false; }
    private static final String TRY = "film_try";
    /** Noted before the film starts and taken back at its first picture, so a TV that hangs on it does so only once. */
    static void trying(Context c, boolean on) {
        if (on) Cfg.p(c).edit().putInt(TRY, BuildConfig.VERSION_CODE).apply(); else Cfg.p(c).edit().remove(TRY).apply();
    }

    private final int res; private final boolean loop; private final Listener l;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    /** Every call to the player waits for the TV's media service, which on some boxes never answers (ONCE froze there, and the
     *  remote with it). So they all run here; the player's own events still arrive on the main thread. */
    private final java.util.concurrent.ExecutorService media = Pools.single("film");
    private MediaPlayer mp; private Surface surface; // media thread only
    private volatile boolean done; private boolean closed, shown;

    BrandFilm(Context c, int res, boolean loop, Listener l) {
        super(c); this.res = res; this.loop = loop; this.l = l;
        setOpaque(false);
        setAlpha(0f); // invisible until the first frame, so the poster or native view underneath shows meanwhile
        setSurfaceTextureListener(this);
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) { if (!closed) media.execute(() -> open(st)); }

    private void open(SurfaceTexture st) {
        if (done) return;
        try {
            surface = new Surface(st);
            mp = new MediaPlayer(); // this thread has no looper: events go to the main one
            mp.setOnErrorListener((p, what, extra) -> { android.util.Log.w("BrandFilm", "decoder error " + what + "/" + extra); fail(); return true; });
            mp.setOnInfoListener((p, what, extra) -> {
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && !shown && !closed) { shown = true; setAlpha(1f); if (!done) l.onFirstFrame(); }
                return false;
            });
            mp.setOnCompletionListener(p -> { if (!loop && !done) { done = true; l.onEnd(); } });
            mp.setOnPreparedListener(p -> { if (!closed) media.execute(() -> { try { if (mp != null) mp.start(); } catch (IllegalStateException e) { ui.post(this::fail); } }); });
            mp.setDataSource(getContext(), Uri.parse("android.resource://" + getContext().getPackageName() + "/" + res));
            mp.setSurface(surface);
            mp.setVolume(0f, 0f);
            mp.setLooping(loop);
            mp.prepareAsync();
        } catch (Exception e) { android.util.Log.w("BrandFilm", "film failed, native fallback", e); ui.post(this::fail); }
    }

    private void fail() { if (done) return; done = true; release(); setAlpha(0f); l.onFail(); }

    /** Returns at once; the player is let go in the background. */
    void release() {
        if (closed) return;
        closed = true; done = true;
        media.execute(() -> {
            if (mp != null) { try { mp.release(); } catch (RuntimeException ignored) { } mp = null; }
            if (surface != null) { surface.release(); surface = null; }
        });
    }

    /** False: the player may still draw on it, so it is released after the player. */
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { release(); media.execute(st::release); return false; }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }
    @Override protected void onDetachedFromWindow() { release(); super.onDetachedFromWindow(); }
}
