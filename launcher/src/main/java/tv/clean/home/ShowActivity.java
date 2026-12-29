package tv.clean.home;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.FilePull;
import tech.kousozo.tahoetv.core.I18n;

/** Photos and videos from a phone or laptop, full screen. They stay there: this reads them from the ONCE app's {@code ShareServer},
 *  or out of a web page through {@link SendSession}, while they are shown. Or one thing at an address another app sent ({@link CastIn}). Leaving the screen ends the show, and the phone stops offering the files. */
public class ShowActivity extends Activity {
    private static final long STILL_MS = 10 * 60_000L; // a photo or a paused film keeps the screen on this long
    private static final int MAX_PHOTO = 12 * 1024 * 1024;
    /** The show on screen; main thread only. */
    private static ShowActivity now;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Pools.single("show");
    private volatile String key = ""; private String base = "", error = "", lang;
    private boolean one, song; private String mime = "", title = "", artist = "", art = ""; // something another app sent
    private final Runnable over = this::finish;
    private boolean[] videos = {};
    private int index;
    private volatile int turn; // which photo load is still wanted
    private FrameLayout root;
    private SurfaceView surface;
    private ImageView photo;
    private ProgressBar busy;
    private TextView count, note, hint;
    private View bar, done;
    private ExoPlayer player;
    private boolean loading;
    private int cutAt = -1; private long cutPos; // the film that broke off, and where: it goes on from there
    private VideoSize size = VideoSize.UNKNOWN;
    private final Runnable hide = () -> { hint.setVisibility(View.GONE); count.setVisibility(View.GONE); bars(false); };
    private final Runnable sleepy = () -> getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    private final Runnable tick = new Runnable() { @Override public void run() { progress(); waiting(); ui.postDelayed(this, 500); } };

    static Intent intent(android.content.Context c, String base, String key, boolean[] videos, int index) {
        return new Intent(c, ShowActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("base", base).putExtra("key", key).putExtra("videos", videos).putExtra("index", index);
    }

    /** One video, song or picture at its own address. */
    static Intent cast(android.content.Context c, String key, tech.kousozo.tahoetv.core.Dlna.Item i) {
        return intent(c, i.url, key, new boolean[]{!"image".equals(i.kind)}, 0).putExtra("one", true).putExtra("mime", i.mime).putExtra("song", "audio".equals(i.kind))
                .putExtra("title", i.title).putExtra("artist", i.artist).putExtra("art", i.art);
    }

    /** What the phone sees; an ended show is {"active":false}. */
    static JSONObject state() {
        JSONObject o = new JSONObject();
        ShowActivity a = now;
        try {
            o.put("active", a != null);
            if (a != null) {
                boolean v = a.video() && a.player != null;
                o.put("key", a.key).put("index", a.index).put("loading", a.loading).put("error", a.error)
                        .put("playing", v && a.error.isEmpty() && a.player.getPlayWhenReady() && a.player.getPlaybackState() != Player.STATE_ENDED)
                        .put("ended", v && a.player.getPlaybackState() == Player.STATE_ENDED).put("photo", !a.video())
                        .put("pos", v ? a.player.getCurrentPosition() : 0).put("dur", v ? Math.max(0, a.player.getDuration()) : 0);
            }
        } catch (org.json.JSONException ignored) {}
        return o;
    }

    static boolean showing(String key) { return now != null && now.key.equals(key); }

    /** The page behind this show is back: what failed without it is tried again. */
    static void retry() { ShowActivity a = now; if (a != null && a.error.equals("reach")) a.show(a.index); }

    static void control(String action, long pos) {
        ShowActivity a = now;
        if (a == null) return;
        switch (action) {
            case "toggle": a.toggle(); break;
            case "play": if (!a.error.isEmpty() || a.player != null && a.player.getPlaybackState() == Player.STATE_ENDED) a.toggle(); else if (a.player != null) a.player.play(); break;
            case "pause": if (a.player != null) a.player.pause(); break;
            case "next": a.go(1); break;
            case "prev": a.go(-1); break;
            case "seek": a.seek(pos); break;
            case "stop": a.finish(); break;
        }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (TvGuard.blockIfNotTv(this)) return;
        lang = TvViewer.get(this).getLanguage();
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        surface = new SurfaceView(this);
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        photo = new ImageView(this); photo.setScaleType(ImageView.ScaleType.FIT_CENTER); photo.setBackgroundColor(Color.BLACK);
        root.addView(photo, new FrameLayout.LayoutParams(-1, -1));
        busy = new ProgressBar(this); busy.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.TEXT));
        root.addView(busy, new FrameLayout.LayoutParams(px(48), px(48), Gravity.CENTER));
        note = Ui.text(this, Ui.BODY, 600, Ui.TEXT); note.setSingleLine(false); note.setGravity(Gravity.CENTER);
        root.addView(note, new FrameLayout.LayoutParams(px(560), -2, Gravity.CENTER));
        count = pill(); FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END); cl.setMarginEnd(px(Ui.SAFE_SIDE)); cl.topMargin = px(Ui.SAFE_TOP); root.addView(count, cl);
        hint = pill(); FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); hl.bottomMargin = px(44); root.addView(hint, hl);
        bar = new View(this); bar.setBackgroundColor(0x55FFFFFF);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, px(4), Gravity.BOTTOM); bl.leftMargin = bl.rightMargin = px(Ui.SAFE_SIDE); bl.bottomMargin = px(30); root.addView(bar, bl);
        done = new View(this); done.setBackgroundColor(Ui.ACCENT);
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(0, px(4), Gravity.BOTTOM | Gravity.LEFT); dl.leftMargin = px(Ui.SAFE_SIDE); dl.bottomMargin = px(30); root.addView(done, dl);
        root.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> { if (r - l != or - ol || bt - t != ob - ot) ui.post(this::shape); });
        setContentView(root);
        take(getIntent());
    }

    private int px(float dp) { return Math.round(Ui.dp(this, dp)); }
    private TextView pill() {
        TextView t = Ui.text(this, Ui.CAPTION, 500, Ui.TEXT);
        t.setBackground(new GlassDrawable(Ui.dp(this, 16), 0xB3000000, Ui.dp(this, 1)));
        t.setPadding(px(14), px(7), px(14), px(7));
        return t;
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); take(i); }

    private void take(Intent i) {
        base = String.valueOf(i.getStringExtra("base")); key = String.valueOf(i.getStringExtra("key"));
        boolean[] v = i.getBooleanArrayExtra("videos");
        videos = v == null ? new boolean[0] : v;
        one = i.getBooleanExtra("one", false); song = i.getBooleanExtra("song", false); mime = String.valueOf(i.getStringExtra("mime"));
        title = one ? String.valueOf(i.getStringExtra("title")) : ""; artist = one ? String.valueOf(i.getStringExtra("artist")) : ""; art = one ? String.valueOf(i.getStringExtra("art")) : "";
        if (videos.length == 0 || !base.startsWith("http://") && !web() && !(one && base.startsWith("https://"))) { finish(); return; }
        ui.removeCallbacks(over); cutAt = -1;
        now = this;
        io.execute(this::sweep);
        show(Math.max(0, Math.min(videos.length - 1, i.getIntExtra("index", 0))));
    }

    private boolean web() { return base.startsWith(SendSession.SCHEME + "://"); }
    private boolean video() { return index < videos.length && videos[index]; }
    private String address(int i) { return one ? base : base + i; }

    private void show(int i) {
        index = i; turn++; error = ""; loading = true;
        tell("", 0); busy.setVisibility(View.VISIBLE);
        count.setText(I18n.get(lang, "show.count", i + 1, videos.length));
        hint.setText(I18n.get(lang, video() ? "tv.show_keys_video" : "tv.show_keys_photo"));
        if (video()) { photo.setVisibility(View.GONE); photo.setImageDrawable(null); film(); } else { free(); photo(); }
        if (song) cover();
        awake(true); peek(); CastIn.changed();
    }

    /** A song has no picture of its own: its cover, name and singer. */
    private void cover() {
        surface.setVisibility(View.GONE);
        int mine = turn; String a = art;
        if (a.startsWith("http://") || a.startsWith("https://")) io.execute(() -> {
            if (mine != turn) return;
            File f = file(0); Bitmap b = null;
            try { fetch(a, f); b = Pictures.forView(f.getPath(), 720, 720); } catch (IOException ignored) {} finally { f.delete(); }
            Bitmap got = b;
            ui.post(() -> { if (got == null || mine != turn || isFinishing()) return; int in = px(120); photo.setPadding(in, px(56), in, px(150)); photo.setImageBitmap(got); photo.setVisibility(View.VISIBLE); named(); });
        });
        named();
    }

    /** Under the cover, or in the middle when there is none. */
    private void named() { if (song && error.isEmpty()) tell(artist.isEmpty() ? title : title.isEmpty() ? artist : title + "\n" + artist, photo.getVisibility() == View.VISIBLE ? 150 : 0); }

    // ---- video

    private void film() {
        size = VideoSize.UNKNOWN; photo.setPadding(0, 0, 0, 0);
        surface.setVisibility(View.VISIBLE);
        if (player == null) {
            // a phone's 4K film fills the default buffer (over 100 MB) in seconds: too much for a 1 GB stick
            DefaultLoadControl load = new DefaultLoadControl.Builder().setBufferDurationsMs(15_000, 30_000, 1_500, 3_000)
                    .setTargetBufferBytes(24 * 1024 * 1024).setPrioritizeTimeOverSizeThresholds(false).build();
            player = new ExoPlayer.Builder(this).setLoadControl(load).build();
            player.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true);
            player.setVideoSurfaceView(surface);
            player.addListener(new Player.Listener() {
                @Override public void onVideoSizeChanged(VideoSize s) { size = s; shape(); }
                @Override public void onPlaybackStateChanged(int st) {
                    if (!video()) return;
                    loading = st == Player.STATE_BUFFERING; busy.setVisibility(loading ? View.VISIBLE : View.GONE);
                    if (st == Player.STATE_ENDED) { if (index + 1 < videos.length) go(1); else { awake(false); bars(true); if (one) ui.postDelayed(over, 12_000); } } // the other app may have a next one
                    CastIn.changed();
                }
                @Override public void onPlayWhenReadyChanged(boolean on, int why) { if (video()) { awake(on); peek(); CastIn.changed(); } }
                @Override public void onPlayerError(PlaybackException e) {
                    String why = "format"; // a film cut short is an IOException too: only the connection's own errors mean "can't reach"
                    for (Throwable t = e; t != null; t = t.getCause())
                        if (t instanceof androidx.media3.datasource.HttpDataSource.HttpDataSourceException || t instanceof FilePull.Gone) why = "reach";
                        else if (t instanceof FilePull.Unreadable) why = "open";
                    cutAt = index; cutPos = player.getCurrentPosition();
                    fail(why, e.getErrorCodeName());
                }
            });
            ui.post(tick);
        }
        long from = cutAt == index ? cutPos : 0; cutAt = -1;
        MediaItem film = one && mime.contains("/") ? new MediaItem.Builder().setUri(base).setMimeType(streamed(mime)).build() : MediaItem.fromUri(address(index));
        if (web()) player.setMediaSource(new androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(SendSession.Source::new).createMediaSource(film), from);
        else player.setMediaItem(film, from);
        player.prepare();
        player.play();
    }

    /** Only what says how it is cut up helps the player; for a plain file it looks for itself, and senders often name the wrong kind. */
    private static String streamed(String m) {
        return m.contains("mpegurl") ? androidx.media3.common.MimeTypes.APPLICATION_M3U8 : m.contains("dash") ? androidx.media3.common.MimeTypes.APPLICATION_MPD : null;
    }

    /** The picture keeps its own shape: an upright phone film gets black sides, not a stretched face. */
    private void shape() {
        if (root == null) return;
        int w = root.getWidth(), h = root.getHeight();
        if (w == 0 || h == 0) return;
        float r = size.height == 0 ? w / (float) h : size.width * size.pixelWidthHeightRatio / size.height;
        int sw = Math.min(w, Math.round(h * r)), sh = Math.min(h, Math.round(w / r));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) surface.getLayoutParams();
        if (lp.width != sw || lp.height != sh) { lp.width = sw; lp.height = sh; surface.setLayoutParams(lp); }
    }

    private void free() {
        ui.removeCallbacks(tick);
        if (player != null) { player.release(); player = null; }
        surface.setVisibility(View.GONE); bars(false);
    }

    private void toggle() {
        if (player == null || !video()) return;
        if (!error.isEmpty()) { show(index); return; }
        if (player.getPlaybackState() == Player.STATE_ENDED) { player.seekTo(0); player.play(); } else player.setPlayWhenReady(!player.getPlayWhenReady());
    }

    private void seek(long pos) {
        if (player == null || !video() || !error.isEmpty()) return;
        long d = player.getDuration();
        player.seekTo(Math.max(0, d == C.TIME_UNSET ? pos : Math.min(d, pos)));
        peek(); progress();
    }

    // ---- photos

    private void photo() {
        photo.setPadding(0, 0, 0, 0); photo.setVisibility(View.VISIBLE);
        int mine = turn, i = index; String url = address(i), ahead = i + 1 < videos.length && !videos[i + 1] ? base + (i + 1) : null;
        io.execute(() -> {
            if (mine != turn) return; // already past it
            Bitmap b = null; String why = "";
            File f = file(i);
            try { if (!f.exists()) fetch(url, f); b = Pictures.forView(f.getPath(), 1920, 1080); if (b == null) why = "format"; }
            catch (IOException e) { why = e instanceof FilePull.Unreadable ? "open" : "reach"; DiagLog.add("show", "foto: " + e.getClass().getSimpleName()); }
            finally { f.delete(); }
            Bitmap got = b; String err = why;
            ui.post(() -> {
                if (mine != turn || isFinishing()) return;
                if (!err.isEmpty()) { fail(err, "foto"); return; }
                loading = false; busy.setVisibility(View.GONE);
                photo.setImageBitmap(got);
            });
            if (ahead == null || mine != turn || file(i + 1).exists()) return; // the next one, so that it appears at once
            try { fetch(ahead, file(i + 1)); } catch (IOException ignored) {}
        });
    }

    private File file(int i) { return new File(getCacheDir(), "show_" + key + "_" + i + ".jpg"); }

    private void sweep() {
        File[] old = getCacheDir().listFiles((d, n) -> n.startsWith("show_"));
        if (old != null) for (File f : old) f.delete();
    }

    private static void fetch(String url, File to) throws IOException {
        if (url.startsWith(SendSession.SCHEME)) {
            byte[] b = SendSession.picture(url, MAX_PHOTO);
            try (OutputStream o = new FileOutputStream(to)) { o.write(b); }
            return;
        }
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000); c.setReadTimeout(20_000); c.setInstanceFollowRedirects(false);
        try {
            if (c.getResponseCode() != 200) throw new IOException("http " + c.getResponseCode());
            File part = new File(to.getPath() + ".part"); // cut short, it must not pass for the photo
            try {
                try (InputStream i = c.getInputStream(); OutputStream o = new FileOutputStream(part)) {
                    byte[] b = new byte[16384]; int n, all = 0;
                    while ((n = i.read(b)) > 0) { if ((all += n) > MAX_PHOTO) throw new IOException("too big"); o.write(b, 0, n); }
                }
                if (!part.renameTo(to)) throw new IOException("rename");
            } finally { part.delete(); }
        } finally { c.disconnect(); }
    }

    // ---- both

    private void go(int d) { int i = index + d; if (i >= 0 && i < videos.length) show(i); else peek(); }

    private void fail(String code, String detail) {
        DiagLog.add("show", code + " " + detail);
        error = code; loading = false; busy.setVisibility(View.GONE); photo.setImageDrawable(null); surface.setVisibility(View.GONE); bars(false);
        tell(I18n.get(lang, code.equals("reach") && web() ? "send.closed" : "show.err_" + code), 0);
        awake(false); CastIn.changed();
        if (one) ui.postDelayed(over, 20_000); // nobody has to find the remote for a film that never came
    }

    /** The counter, the keys and the progress line, for a few seconds (for as long as a film is paused). */
    private void peek() {
        ui.removeCallbacks(hide);
        if (one && !song) count.setText(title);
        count.setVisibility(videos.length > 1 || one && !song && !title.isEmpty() ? View.VISIBLE : View.GONE);
        hint.setVisibility(View.VISIBLE);
        bars(video() && error.isEmpty());
        if (!video() || player == null || player.getPlayWhenReady()) ui.postDelayed(hide, 4000);
    }

    private void bars(boolean on) { int v = on ? View.VISIBLE : View.GONE; bar.setVisibility(v); done.setVisibility(v); }

    private void progress() {
        if (player == null || done.getVisibility() != View.VISIBLE) return;
        long d = player.getDuration();
        done.getLayoutParams().width = d <= 0 ? 0 : (int) (bar.getWidth() * Math.min(d, player.getCurrentPosition()) / d);
        done.requestLayout();
    }

    /** A film from a web page that was closed or put to sleep: say what is missing while the player still waits for it. */
    private void waiting() {
        if (!web() || !error.isEmpty()) return;
        String s = loading && SendSession.away(base) ? I18n.get(lang, "send.closed") : "";
        if (!s.contentEquals(note.getText())) tell(s, 80); // below the spinner
    }

    /** Laid out anew each time: over a film only what the last layout knew of is drawn. */
    private void tell(String s, int below) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) note.getLayoutParams();
        lp.topMargin = px(below); note.setText(s); note.setLayoutParams(lp);
    }

    private void awake(boolean moving) {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ui.removeCallbacks(sleepy);
        if (!moving || !video()) ui.postDelayed(sleepy, STILL_MS);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: if (e.getRepeatCount() == 0) toggle(); if (!video()) peek(); return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY: if (video() && player != null) player.play(); return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE: if (video() && player != null) player.pause(); return true;
            case KeyEvent.KEYCODE_MEDIA_STOP: finish(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_MEDIA_REWIND: side(-1, e); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: side(1, e); return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_CHANNEL_DOWN: if (e.getRepeatCount() == 0) go(-1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_CHANNEL_UP: if (e.getRepeatCount() == 0) go(1); return true;
        }
        return super.onKeyDown(code, e);
    }

    private void side(int d, KeyEvent e) {
        if (video() && error.isEmpty()) { if (player != null) seek(player.getCurrentPosition() + d * 10_000L); }
        else if (e.getRepeatCount() == 0) go(d);
    }

    /** Another app, Home or standby: the show is over, and the phone is told by its next question. */
    @Override protected void onStop() { super.onStop(); if (!isChangingConfigurations()) finish(); }

    @Override public void finish() { if (now == this) { now = null; CastIn.changed(); } super.finish(); }

    @Override protected void onDestroy() {
        if (now == this) now = null;
        turn++;
        ui.removeCallbacksAndMessages(null);
        if (player != null) { player.release(); player = null; }
        io.execute(this::sweep); io.shutdown();
        super.onDestroy();
    }
}
