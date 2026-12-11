package tv.clean.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.widget.FrameLayout;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import tech.kousozo.tahoetv.core.Brand;
import tech.kousozo.tahoetv.core.DeviceProfile;
import tech.kousozo.tahoetv.core.Drm;
import tech.kousozo.tahoetv.core.M3u;
import tech.kousozo.tahoetv.core.SourceHealth;

/**
 * Live preview (#181): the focused channel plays quietly in a small video area, so moving through the guide feels alive.
 * Kept light for 1 GB TV sticks: one player, created on first use, capped at 480p with a short buffer, started after a short
 * dwell, 360p on LIGHT-tier devices, never for DRM/DASH channels, or when the viewer turned it off ("live_preview").
 *
 * It is given several sources (the channel's own and its backups, then the next channels') and walks through them when one fails or
 * is silent for 7 s, so a preview almost always appears. The picture keeps its real aspect ratio (letterboxed, never cropped or
 * stretched), and background stream probing waits while it runs.
 */
final class LivePreview {
    static final long DWELL_MS = 900; // only once focus rests, so moving across the strip stays light
    private static final long SOURCE_TIMEOUT_MS = 7_000;
    private static final float VOLUME = 0.25f;

    private final Context c;
    private final View view;
    private final View badge;
    private final View cover;
    private final boolean isSurface;
    private final boolean covered; // the art sits above the video and fades away (SurfaceView or TextureView)
    private final Handler ui = new Handler(Looper.getMainLooper());
    private ExoPlayer player;
    private List<M3u.Channel> cands = Collections.emptyList();
    private int idx;
    private int gen;
    private int activeGen;
    private String currentKey;
    private boolean shown;
    private Runnable pending, timeout, snapJob, hideSurfaceJob;

    /** A picture of [channelUrl] was just saved (UI thread): Home refreshes that card. */
    static volatile Cb<String> snapListener;

    private static String sha1(String s) {
        try {
            StringBuilder sb = new StringBuilder();
            for (byte b : java.security.MessageDigest.getInstance("SHA-1").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8))) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { return Integer.toHexString(s.hashCode()); }
    }

    /** The saved frame of a channel (one real picture per channel, up to a day old), or null. */
    static java.io.File snapshot(Context c, String channelUrl) {
        java.io.File f = new java.io.File(new java.io.File(c.getCacheDir(), "snaps"), sha1(channelUrl) + ".jpg");
        return f.exists() && System.currentTimeMillis() - f.lastModified() < 24L * 3600_000L ? f : null;
    }

    /** Once the picture has been up for a moment, keep one frame as the channel's thumbnail (skips black frames). */
    private void scheduleSnapshot(final String key) {
        if (snapJob != null) ui.removeCallbacks(snapJob);
        snapJob = () -> {
            try {
                if (!shown || !key.equals(currentKey)) return;
                if (isSurface) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
                    SurfaceView sv = (SurfaceView) view;
                    if (sv.getVisibility() != View.VISIBLE) return;
                    SurfaceHolder holder = sv.getHolder();
                    if (holder == null || holder.getSurface() == null || !holder.getSurface().isValid()) return;
                    int vw = sv.getWidth(), vh = sv.getHeight();
                    if (vw < 2 || vh < 2) return;
                    int w = 480, h = Math.max(2, Math.round(480f * vh / vw));
                    Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    try {
                        PixelCopy.request(sv, bm, result -> {
                            if (result != PixelCopy.SUCCESS || !shown || !key.equals(currentKey)) {
                                bm.recycle();
                                return;
                            }
                            try { saveSnapshot(key, bm); } catch (Throwable ignored) { if (!bm.isRecycled()) bm.recycle(); }
                        }, ui);
                    } catch (Throwable ignored) {
                        bm.recycle();
                    }
                } else if (view instanceof TextureView) {
                    TextureView tv = (TextureView) view;
                    if (!tv.isAvailable()) return;
                    Bitmap full = tv.getBitmap();
                    if (full == null || full.getWidth() < 2) return;
                    int w = 480, h = Math.max(2, Math.round(480f * full.getHeight() / full.getWidth()));
                    Bitmap bm = Bitmap.createScaledBitmap(full, w, h, true);
                    full.recycle();
                    saveSnapshot(key, bm);
                }
            } catch (Throwable ignored) { }
        };
        ui.postDelayed(snapJob, 1500);
    }

    private void saveSnapshot(String key, Bitmap bm) throws java.io.IOException {
        try {
            int w = bm.getWidth(), h = bm.getHeight();
            long sum = 0; int n = 0;
            for (int y = 0; y < h; y += 12) for (int x = 0; x < w; x += 12) { int p = bm.getPixel(x, y); sum += ((p >> 16) & 255) + ((p >> 8) & 255) + (p & 255); n++; }
            if (n == 0 || sum / (3.0 * n) < 18) return; // near black: a fade or a slate
            java.io.File dir = new java.io.File(c.getCacheDir(), "snaps"); dir.mkdirs();
            java.io.File out = new java.io.File(dir, sha1(key) + ".jpg");
            try (java.io.FileOutputStream os = new java.io.FileOutputStream(out)) { bm.compress(Bitmap.CompressFormat.JPEG, 72, os); }
            Cb<String> l = snapListener;
            if (l != null) l.accept(key);
        } finally {
            if (!bm.isRecycled()) bm.recycle();
        }
    }

    LivePreview(Context c, View view, View badge) {
        this(c, view, badge, null);
    }

    LivePreview(Context c, View view, View badge, View cover) {
        this.c = c; this.view = view; this.badge = badge; this.cover = cover;
        this.isSurface = view instanceof SurfaceView;
        this.covered = isSurface || cover != null;
        if (covered) {
            if (isSurface) ((SurfaceView) view).setZOrderMediaOverlay(false);
            view.setVisibility(View.GONE);
            if (cover != null) { cover.setAlpha(1f); cover.setVisibility(View.VISIBLE); }
        } else {
            view.setAlpha(0f);
        }
        if (badge != null) badge.setAlpha(0f);
    }

    /** On by default, except on LIGHT-tier devices and in Mode ringan (which keeps Home video off anyway). Classic is the TV itself: always on. */
    static boolean enabled(Context c) {
        return Cfg.p(c).getBoolean("live_preview", defaultOn(c));
    }

    static boolean defaultOn(Context c) {
        if (Cfg.plain(c)) return true;
        return !Cfg.lite(c) && DeviceProfiler.current(c).getActiveTier() != DeviceProfile.Tier.LIGHT;
    }

    private boolean light() { return DeviceProfiler.current(c).getActiveTier() == DeviceProfile.Tier.LIGHT; }

    private long motionMs() { return (long) (Brand.MOTION_MED * Math.min(1f, Ui.motion(c))); }

    private void cancelHideSurface() {
        if (hideSurfaceJob != null) { ui.removeCallbacks(hideSurfaceJob); hideSurfaceJob = null; }
    }

    /** Focus moved to [ch]: stop what plays now and start [ch] after the dwell, if allowed. */
    void focus(M3u.Channel ch) { focus(ch == null ? Collections.<M3u.Channel>emptyList() : Collections.singletonList(ch)); }

    /** Preview the first of [sources] that plays (best first); DRM and DASH sources are skipped. */
    void focus(List<M3u.Channel> sources) {
        if (pending != null) ui.removeCallbacks(pending);
        List<M3u.Channel> ok = new ArrayList<>();
        if ((enabled(c) || Cfg.plain(c)) && sources != null) for (M3u.Channel ch : sources) { // Classic is the TV itself, not an optional preview
            boolean drm = Drm.isDash(ch == null ? "" : ch.getUrl(), ch == null ? null : ch.getDrmType(), ch == null ? null : ch.getManifestType())
                    || (ch != null && Drm.scheme(ch.getDrmType(), ch.getDrmKey()) != Drm.Scheme.NONE);
            if (ch != null && !ch.getUrl().isEmpty() && (Cfg.plain(c) || !drm)) ok.add(ch); // Classic: DRM / DASH too
        }
        if (ok.isEmpty()) { release(); return; } // off, or nothing playable: free the decoder too, not just pause it
        String key = ok.get(0).getUrl();
        if (key.equals(currentKey) && player != null && shown) return;
        final int my = ++gen;
        cands = ok; idx = 0; currentKey = key; shown = false;
        if (player != null) player.stop();
        hide(false);
        SourceHealth.yieldToPlayback = true; // probes wait: the picture comes first
        pending = () -> start(my);
        ui.postDelayed(pending, DWELL_MS);
    }

    private void start(int my) {
        if (my != gen) return;
        if (Cfg.lite(c) && !Cfg.plain(c)) { release(); return; } // lite mode: the cover art stays, no video decoder on Home
        if (idx >= cands.size()) { stop(); return; }
        cancelHideSurface();
        activeGen = my;
        shown = false;
        if (covered && cover != null) { cover.animate().cancel(); cover.setAlpha(1f); cover.setVisibility(View.VISIBLE); } // a fallback source buffers behind the art, not on a stale frame
        if (covered && view.getVisibility() != View.VISIBLE) view.setVisibility(View.VISIBLE);
        M3u.Channel ch = cands.get(idx);
        if (player == null) {
            boolean light = light();
            DefaultLoadControl lc = new DefaultLoadControl.Builder().setBufferDurationsMs(light ? 1200 : 1500, light ? 3000 : 4000, 750, 1200).build();
            player = new ExoPlayer.Builder(c).setLoadControl(lc).build();
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                    .setMaxVideoSize(Cfg.plain(c) ? 1280 : light ? 640 : 854, Cfg.plain(c) ? 720 : light ? 360 : 480).setMaxVideoBitrate(Cfg.plain(c) ? 4_000_000 : light ? 1_200_000 : 2_500_000).build()); // Classic: full-screen TV, up to 720p
            if (isSurface) player.setVideoSurfaceView((SurfaceView) view);
            else if (view instanceof TextureView) player.setVideoTextureView((TextureView) view);
            player.setVolume(loud || Cfg.plain(c) ? 1f : VOLUME); if (badge != null && Cfg.plain(c)) badge.setVisibility(View.GONE);
            player.addListener(new Player.Listener() {
                @Override public void onPlaybackStateChanged(int state) {
                    if (!isSurface && state == Player.STATE_READY && activeGen == gen && !shown) show();
                }
                @Override public void onRenderedFirstFrame() {
                    if (activeGen == gen && !shown) show();
                }
                @Override public void onPlayerError(PlaybackException error) { next(gen); }
                @Override public void onVideoSizeChanged(VideoSize vs) { fit(vs); }
            });
        }
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(6000).setReadTimeoutMs(10000)
                .setUserAgent(ch.getHeaders().containsKey("User-Agent") ? ch.getHeaders().get("User-Agent") : tech.kousozo.tahoetv.core.Web.STREAM_UA);
        HashMap<String, String> h = new HashMap<>(ch.getHeaders()); h.remove("User-Agent");
        http.setDefaultRequestProperties(h);
        MediaItem.Builder item = new MediaItem.Builder().setUri(Uri.parse(ch.getUrl()));
        if (tech.kousozo.tahoetv.core.Drm.isDash(ch.getUrl(), ch.getDrmType(), ch.getManifestType())) item.setMimeType(MimeTypes.APPLICATION_MPD);
        else if (ch.getUrl().toLowerCase(Locale.ROOT).contains(".m3u8")) item.setMimeType(MimeTypes.APPLICATION_M3U8);
        DefaultMediaSourceFactory factory = new DefaultMediaSourceFactory(http);
        // DRM channels (ClearKey / Widevine), the same way the ONCE Live player opens them
        tech.kousozo.tahoetv.core.Drm.Scheme scheme = tech.kousozo.tahoetv.core.Drm.scheme(ch.getDrmType(), ch.getDrmKey());
        // A licence only means something for DASH: plain HLS from the broadcaster (Trans TV, Trans7) carries a ClearKey line it
        // does not use, and honouring it forces the secure decoder, which fails on most boxes (a black picture)
        boolean dash = tech.kousozo.tahoetv.core.Drm.isDash(ch.getUrl(), ch.getDrmType(), ch.getManifestType());
        String jwk = dash ? tech.kousozo.tahoetv.core.Drm.toClearKeyJwk(ch.getDrmKey()) : null;
        String licUrl = dash || scheme == tech.kousozo.tahoetv.core.Drm.Scheme.WIDEVINE || scheme == tech.kousozo.tahoetv.core.Drm.Scheme.PLAYREADY ? tech.kousozo.tahoetv.core.Drm.licenseUrl(ch.getDrmKey()) : null;
        if (jwk != null) {
            androidx.media3.exoplayer.drm.DefaultDrmSessionManager mgr = new androidx.media3.exoplayer.drm.DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(androidx.media3.common.C.CLEARKEY_UUID, androidx.media3.exoplayer.drm.FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .setMultiSession(true)
                    .build(new androidx.media3.exoplayer.drm.LocalMediaDrmCallback(jwk.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            factory.setDrmSessionManagerProvider(mi -> mgr);
        } else if (licUrl != null && scheme != tech.kousozo.tahoetv.core.Drm.Scheme.NONE) {
            java.util.UUID uuid = scheme == tech.kousozo.tahoetv.core.Drm.Scheme.WIDEVINE ? androidx.media3.common.C.WIDEVINE_UUID
                    : scheme == tech.kousozo.tahoetv.core.Drm.Scheme.PLAYREADY ? androidx.media3.common.C.PLAYREADY_UUID : androidx.media3.common.C.CLEARKEY_UUID;
            MediaItem.DrmConfiguration.Builder drmCfg = new MediaItem.DrmConfiguration.Builder(uuid).setLicenseUri(licUrl).setMultiSession(true);
            if (!ch.getHeaders().isEmpty()) drmCfg.setLicenseRequestHeaders(ch.getHeaders());
            item.setDrmConfiguration(drmCfg.build());
            androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider prov = new androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider();
            prov.setDrmHttpDataSourceFactory(http);
            factory.setDrmSessionManagerProvider(prov);
        }
        player.setMediaSource(factory.createMediaSource(item.build()));
        player.setRepeatMode(LiveTv.ONCE_URL.equals(ch.getUrl()) ? androidx.media3.common.Player.REPEAT_MODE_ONE : androidx.media3.common.Player.REPEAT_MODE_OFF); // 000 loops
        long at = Channel000.offsetMs(ch.getUrl()); // channel 000: join the programme at the second it is at
        if (at > 0) player.seekTo(at);
        player.prepare(); player.play();
        if (timeout != null) ui.removeCallbacks(timeout);
        timeout = () -> { if (my == gen && !shown) next(my); };
        ui.postDelayed(timeout, SOURCE_TIMEOUT_MS);
    }

    /** This source failed or stayed silent: try the next one. */
    private void next(int my) {
        if (my != gen) return;
        idx++;
        start(my);
    }

    /** Keep the picture's own aspect ratio: fit it inside the area (centred), never crop or stretch. */
    private void fit(VideoSize vs) {
        if (vs == null || vs.width <= 0 || vs.height <= 0) return;
        View parent = (View) view.getParent();
        if (parent == null) return;
        float ar = vs.width * vs.pixelWidthHeightRatio / vs.height;
        Runnable apply = () -> {
            int pw = parent.getWidth(), ph = parent.getHeight();
            if (pw <= 0 || ph <= 0) return;
            int w, h;
            if ((float) pw / ph > ar) { h = ph; w = Math.round(ph * ar); } else { w = pw; h = Math.round(pw / ar); }
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            boolean gravityOk = !(lp instanceof FrameLayout.LayoutParams) || ((FrameLayout.LayoutParams) lp).gravity == Gravity.CENTER;
            if (lp.width == w && lp.height == h && gravityOk) return;
            if (lp instanceof FrameLayout.LayoutParams) { ((FrameLayout.LayoutParams) lp).gravity = Gravity.CENTER; }
            lp.width = w; lp.height = h;
            view.setLayoutParams(lp);
        };
        if (parent.getWidth() > 0) apply.run(); else parent.post(apply);
    }

    private void show() {
        shown = true;
        final int myGen = gen;
        cancelHideSurface();
        if (currentKey != null) scheduleSnapshot(currentKey);
        if (timeout != null) { ui.removeCallbacks(timeout); timeout = null; }
        long d = motionMs();
        if (covered) {
            if (cover != null) {
                cover.animate().cancel();
                cover.setVisibility(View.VISIBLE);
                if (d > 0) {
                    cover.animate().alpha(0f).setDuration(d).withEndAction(() -> {
                        if (myGen == gen && shown) cover.setVisibility(View.INVISIBLE);
                    }).start();
                } else {
                    cover.setAlpha(0f);
                    cover.setVisibility(View.INVISIBLE);
                }
            }
        } else {
            view.animate().alpha(1f).setDuration(d).start();
        }
        if (badge != null && !Cfg.plain(c)) badge.animate().alpha(1f).setDuration(d).start();
    }

    private void hide(boolean hideSurfaceAfter) {
        cancelHideSurface();
        if (badge != null) { badge.animate().cancel(); badge.setAlpha(0f); }
        if (covered) {
            final int stopGen = gen;
            long d = motionMs();
            if (cover != null) {
                cover.animate().cancel();
                cover.setVisibility(View.VISIBLE);
                if (d > 0 && cover.getAlpha() < 1f && view.isAttachedToWindow() && view.getWindowVisibility() == View.VISIBLE) {
                    Runnable finish = hideSurfaceAfter ? () -> {
                        cancelHideSurface();
                        if (stopGen == gen && !shown) view.setVisibility(View.GONE);
                    } : null;
                    if (finish != null) {
                        hideSurfaceJob = () -> {
                            hideSurfaceJob = null;
                            if (stopGen == gen && !shown) {
                                cover.animate().cancel();
                                cover.setAlpha(1f);
                                view.setVisibility(View.GONE);
                            }
                        };
                        ui.postDelayed(hideSurfaceJob, d + 50);
                    }
                    ViewPropertyAnimator anim = cover.animate().alpha(1f).setDuration(d);
                    if (finish != null) anim.withEndAction(finish);
                    anim.start();
                    return;
                }
                cover.setAlpha(1f);
            }
            if (hideSurfaceAfter) view.setVisibility(View.GONE);
        } else {
            view.animate().cancel();
            view.setAlpha(0f);
        }
    }

    /** Stop playback (screen left, or a full-screen player is about to open). */
    boolean showing() { return shown; }

    private boolean loud;
    /** Classic full-screen TV: full volume and no "preview" badge; false = back to the quiet background preview. */
    void loud(boolean on) {
        loud = on;
        if (player != null) player.setVolume(on || Cfg.plain(c) ? 1f : VOLUME);
        if (badge != null) badge.setVisibility(on || Cfg.plain(c) ? View.GONE : View.VISIBLE);
    }

    void stop() {
        gen++;
        if (pending != null) ui.removeCallbacks(pending);
        if (timeout != null) ui.removeCallbacks(timeout);
        if (snapJob != null) { ui.removeCallbacks(snapJob); snapJob = null; }
        pending = null; timeout = null; currentKey = null; shown = false;
        if (player != null) player.stop();
        hide(true);
        SourceHealth.yieldToPlayback = false;
    }

    void release() {
        stop();
        cancelHideSurface();
        if (covered) {
            if (cover != null) { cover.animate().cancel(); cover.setAlpha(1f); cover.setVisibility(View.VISIBLE); }
            view.setVisibility(View.GONE);
        }
        if (player != null) {
            if (isSurface) player.clearVideoSurfaceView((SurfaceView) view);
            else if (view instanceof TextureView) player.clearVideoTextureView((TextureView) view);
            player.release(); player = null;
        }
    }
}
