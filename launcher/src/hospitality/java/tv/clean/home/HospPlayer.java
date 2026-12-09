package tv.clean.home;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Plays a list of items full screen: Channel 0 (the hotel's own channel, looped) or one VOD title.
 * Extras: "items" = JSON array of {title, url, kind: video|image|stream, seconds}, "loop" = boolean.
 * Images stay up for their seconds; a broken item is skipped so the channel never stops on an error.
 */
public class HospPlayer extends Activity {
    private ExoPlayer player;
    private android.view.SurfaceView view;
    private ImageView image;
    private TextView caption;
    private JSONArray items;
    private boolean loop;
    private int index = -1;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable next = this::advance;
    private final Runnable hideCaption = () -> caption.setVisibility(View.GONE);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { items = new JSONArray(getIntent().getStringExtra("items")); } catch (Exception e) { items = new JSONArray(); }
        loop = getIntent().getBooleanExtra("loop", false);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        view = new android.view.SurfaceView(this);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setVisibility(View.GONE);
        root.addView(image, new FrameLayout.LayoutParams(-1, -1));
        caption = new TextView(this);
        caption.setTextColor(Color.WHITE); caption.setTextSize(22);
        caption.setBackgroundColor(0x99000000);
        int p = Math.round(getResources().getDisplayMetrics().density * 20);
        caption.setPadding(p, p / 2, p, p / 2);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        cl.setMargins(p * 2, 0, 0, p * 2);
        root.addView(caption, cl);
        setContentView(root);
        if (items.length() == 0) { caption.setText("Belum ada konten. Atur dari dashboard hotel."); return; }
        player = new ExoPlayer.Builder(this).build();
        player.setVideoSurfaceView(view);
        player.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int state) { if (state == Player.STATE_ENDED) advance(); }
            @Override public void onPlayerError(PlaybackException e) { ui.postDelayed(next, 1500); }
        });
        advance();
    }

    private void advance() {
        ui.removeCallbacks(next);
        index++;
        if (index >= items.length()) {
            if (!loop) { finish(); return; }
            index = 0;
        }
        JSONObject it = items.optJSONObject(index);
        if (it == null) { ui.post(next); return; }
        caption.setText(it.optString("title"));
        caption.setVisibility(it.optString("title").isEmpty() ? View.GONE : View.VISIBLE);
        ui.removeCallbacks(hideCaption);
        ui.postDelayed(hideCaption, 6000);
        if ("image".equals(it.optString("kind"))) {
            player.stop();
            view.setVisibility(View.GONE);
            image.setVisibility(View.VISIBLE);
            image.setImageDrawable(null);
            Logos.fetchAsync(it.optString("url"), image::setImageBitmap);
            ui.postDelayed(next, Math.max(3, it.optInt("seconds", 10)) * 1000L);
        } else {
            image.setVisibility(View.GONE);
            view.setVisibility(View.VISIBLE);
            player.setMediaItem(MediaItem.fromUri(it.optString("url")));
            player.prepare();
            player.play();
            // a live stream never ends: in a looped channel move on after its seconds when there is more to show
            if ("stream".equals(it.optString("kind")) && loop && items.length() > 1) ui.postDelayed(next, Math.max(10, it.optInt("seconds", 600)) * 1000L);
        }
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (loop && (k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_CHANNEL_UP)) { advance(); return true; }
        if (player != null && !loop) {
            if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { player.setPlayWhenReady(!player.getPlayWhenReady()); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) { player.seekTo(player.getCurrentPosition() + 10_000); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_MEDIA_REWIND) { player.seekTo(Math.max(0, player.getCurrentPosition() - 10_000)); return true; }
        }
        return super.onKeyDown(k, e);
    }

    @Override protected void onStop() {
        super.onStop();
        ui.removeCallbacksAndMessages(null);
        if (player != null) { player.release(); player = null; }
        finish(); // cheap to reopen; keeps a 1 GB stick from holding a decoder in the background
    }
}
