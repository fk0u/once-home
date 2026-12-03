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
                ok = !am.isLowRamDevice() && mi.totalMem >= 1536L * 1024 * 1024;
            } catch (RuntimeException ignored) { }
            capable = ok;
        }
        return capable;
    }

    private final int res; private final boolean loop; private final Listener l;
    private MediaPlayer mp; private Surface surface; private boolean done, shown;

    BrandFilm(Context c, int res, boolean loop, Listener l) {
        super(c); this.res = res; this.loop = loop; this.l = l;
        setOpaque(false);
        setAlpha(0f); // invisible until the first frame, so the poster or native view underneath shows meanwhile
        setSurfaceTextureListener(this);
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        try {
            surface = new Surface(st);
            mp = new MediaPlayer();
            mp.setDataSource(getContext(), Uri.parse("android.resource://" + getContext().getPackageName() + "/" + res));
            mp.setSurface(surface);
            mp.setVolume(0f, 0f);
            mp.setLooping(loop);
            mp.setOnErrorListener((p, what, extra) -> { android.util.Log.w("BrandFilm", "decoder error " + what + "/" + extra); fail(); return true; });
            mp.setOnInfoListener((p, what, extra) -> {
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && !shown) { shown = true; setAlpha(1f); if (!done) l.onFirstFrame(); }
                return false;
            });
            mp.setOnCompletionListener(p -> { if (!loop && !done) { done = true; l.onEnd(); } });
            mp.setOnPreparedListener(MediaPlayer::start);
            mp.prepareAsync();
        } catch (Exception e) { android.util.Log.w("BrandFilm", "film failed, native fallback", e); fail(); }
    }

    private void fail() { if (done) return; done = true; release(); setAlpha(0f); l.onFail(); }

    void release() {
        if (mp != null) { try { mp.release(); } catch (RuntimeException ignored) { } mp = null; }
        if (surface != null) { surface.release(); surface = null; }
    }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { release(); return true; }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }
    @Override protected void onDetachedFromWindow() { done = true; release(); super.onDetachedFromWindow(); }
}
