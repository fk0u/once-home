package tv.clean.home;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Plays one local recording (.ts), a film/series playlist (extra "urls") or files of this TV ([queue]), full screen:
 *  OK pauses, ◀ ▶ seek 10 s, ▲ ▼ previous and next, Back leaves. */
public class RecordingPlayer extends Activity {
    /** The videos or songs of [MyMedia] to play, from the extra "at" on; handed over here because a long list does not fit an intent. */
    static List<MyMedia.Entry> queue;

    private ExoPlayer player;
    private List<MyMedia.Entry> files;
    private FrameLayout root, info; private SurfaceView surface; private TextView title, by, time; private View bar, done;
    private boolean music; private float s; private int failed;
    private final Runnable hide = () -> { if (!music && player != null && player.isPlaying()) info.animate().alpha(0).setDuration(200).start(); };
    private final Runnable tick = new Runnable() { @Override public void run() { progress(); info.postDelayed(this, 500); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (TvGuard.blockIfNotTv(this)) return;
        String path = getIntent().getStringExtra("path");
        String[] urls = getIntent().getStringArrayExtra("urls"); // film/series: http(s) sources, played in order
        if (urls == null && path == null) { files = queue; queue = null; }
        if (urls == null && files == null && (path == null || !new File(path).exists())) { finish(); return; }
        music = getIntent().getBooleanExtra("music", false); s = getResources().getDisplayMetrics().widthPixels / 1920f;
        root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
        surface = new SurfaceView(this); surface.setVisibility(music ? View.GONE : View.VISIBLE); root.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        root.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> { if (r - l != or - ol || bt - t != ob - ot) v.post(this::shape); });
        overlay(); setContentView(root);
        player = new ExoPlayer.Builder(this).setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true).build();
        if (!music) player.setVideoSurfaceView(surface);
        player.addListener(new Player.Listener() {
            @Override public void onMediaItemTransition(MediaItem m, int why) { name(); show(); }
            @Override public void onIsPlayingChanged(boolean on) { root.setKeepScreenOn(on && !music); if (on) failed = 0; show(); }
            @Override public void onPlaybackStateChanged(int st) { if (st == Player.STATE_ENDED && files != null) finish(); } // the last one: back to the list
            @Override public void onVideoSizeChanged(VideoSize v) { shape(); }
            @Override public void onPlayerError(PlaybackException e) { broken(e); }
        });
        List<MediaItem> items = new ArrayList<>(); int from = 0;
        if (urls != null) { for (String u : urls) if (u.startsWith("https://") || u.startsWith("http://")) items.add(MediaItem.fromUri(u)); }
        else if (files != null) { for (MyMedia.Entry f : files) items.add(MediaItem.fromUri(f.uri)); from = Math.max(0, Math.min(items.size() - 1, getIntent().getIntExtra("at", 0))); }
        else items.add(MediaItem.fromUri(Uri.fromFile(new File(path))));
        if (items.isEmpty()) { finish(); return; }
        player.setMediaItems(items, from, 0);
        player.prepare();
        player.play();
        name(); tick.run();
    }

    /** The title, and under it how far it is. For music that is the whole screen; over a film it goes away while it plays. */
    private void overlay() {
        info = new FrameLayout(this); root.addView(info, new FrameLayout.LayoutParams(-1, -1));
        if (!music) info.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xB3000000, 0x00000000, 0x00000000, 0xCC000000}));
        title = text(music ? 58 : 38, 600, 0xFFFFFFFF); by = text(26, 500, 0xB3FFFFFF); time = text(24, 500, 0xCCFFFFFF);
        if (music) { ImageView i = new ImageView(this); i.setImageResource(R.drawable.ic_music); i.setImageTintList(Ui.tint(Ui.ACCENT)); at(i, 112, 392, 88, 88); }
        at(title, 112, music ? 520 : 64, 1696, -2); at(by, 112, music ? 604 : 120, 1696, -2);
        bar = new View(this); bar.setBackgroundColor(0x40FFFFFF); at(bar, 112, 940, 1696, 8); done = new View(this); done.setBackgroundColor(Ui.ACCENT); at(done, 112, 940, 1, 8); at(time, 112, 968, 1696, -2);
    }

    private TextView text(float size, int wght, int color) {
        TextView t = new TextView(this); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s * Ui.textScale(this)); t.setTypeface(Ui.face(this, size, wght)); t.setTextColor(color); t.setIncludeFontPadding(false); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private void at(View v, float x, float y, float w, float h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (w * s), h < 0 ? -2 : (int) (h * s), Gravity.TOP | Gravity.LEFT); lp.leftMargin = (int) (x * s); lp.topMargin = (int) (y * s); info.addView(v, lp);
    }

    private void name() {
        MyMedia.Entry f = files == null || player == null ? null : files.get(Math.min(files.size() - 1, player.getCurrentMediaItemIndex()));
        title.setText(f != null ? f.name : getIntent().getStringExtra("title")); by.setText(f == null ? "" : f.by);
    }

    private void show() { info.animate().cancel(); info.setAlpha(1); progress(); info.removeCallbacks(hide); info.postDelayed(hide, 3500); }

    private void progress() {
        if (player == null) return;
        long pos = player.getCurrentPosition(), all = Math.max(0, player.getDuration()); boolean known = all > 0;
        bar.setVisibility(known ? View.VISIBLE : View.GONE); done.setVisibility(bar.getVisibility());
        if (known) { done.getLayoutParams().width = Math.max(1, (int) (1696 * s * Math.min(1f, pos / (float) all))); done.requestLayout(); }
        time.setText((player.getPlayWhenReady() ? "" : "❚❚   ") + clock(pos) + (known ? " / " + clock(all) : ""));
    }

    private static String clock(long ms) { long n = ms / 1000; return n >= 3600 ? String.format(java.util.Locale.US, "%d:%02d:%02d", n / 3600, n / 60 % 60, n % 60) : String.format(java.util.Locale.US, "%d:%02d", n / 60, n % 60); }

    /** The picture keeps its own shape. */
    private void shape() {
        if (player == null || music) return;
        VideoSize v = player.getVideoSize(); int w = root.getWidth(), h = root.getHeight(); if (v.width == 0 || v.height == 0 || w == 0) return;
        float a = v.width * v.pixelWidthHeightRatio / v.height; FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) surface.getLayoutParams();
        int nw = a * h > w ? w : Math.round(a * h), nh = a * h > w ? Math.round(w / a) : h; if (lp.width == nw && lp.height == nh) return;
        lp.width = nw; lp.height = nh; surface.setLayoutParams(lp);
    }

    /** A file this TV cannot read: say so, and go on with the next one. */
    private void broken(PlaybackException e) {
        tech.kousozo.tahoetv.core.DiagLog.error("media", "berkas tidak bisa diputar", e);
        android.widget.Toast.makeText(this, tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "media.bad"), android.widget.Toast.LENGTH_LONG).show();
        if (files == null || !player.hasNextMediaItem() || ++failed >= 3) { finish(); return; }
        player.seekToNextMediaItem(); player.prepare(); player.play();
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (player == null) return super.onKeyDown(code, e);
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (e.getRepeatCount() == 0) { boolean over = player.getPlaybackState() == Player.STATE_ENDED; if (over) player.seekTo(0); player.setPlayWhenReady(over || !player.getPlayWhenReady()); show(); } return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_MEDIA_NEXT: if (player.hasNextMediaItem()) player.seekToNextMediaItem(); show(); return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_MEDIA_PREVIOUS: if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem(); show(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_MEDIA_REWIND: player.seekTo(Math.max(0, player.getCurrentPosition() - 10_000)); show(); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: { long end = player.getDuration(), to = player.getCurrentPosition() + 10_000; player.seekTo(end > 0 ? Math.min(end - 500, to) : to); show(); return true; }
        }
        return super.onKeyDown(code, e);
    }

    @Override protected void onStop() { super.onStop(); if (player != null) player.pause(); }
    @Override protected void onDestroy() { if (info != null) { info.removeCallbacks(tick); info.removeCallbacks(hide); } if (player != null) { player.release(); player = null; } super.onDestroy(); }
}
