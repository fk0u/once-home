package tv.clean.home;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Timeline;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.CueGroup;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager;
import androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider;
import androidx.media3.exoplayer.drm.FrameworkMediaDrm;
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback;
import androidx.media3.exoplayer.hls.HlsManifest;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import tech.kousozo.tahoetv.core.Drm;
import tech.kousozo.tahoetv.core.SourceHealth;
import tech.kousozo.tahoetv.core.Epg;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.LocalTv;
import tech.kousozo.tahoetv.core.M3u;
import tech.kousozo.tahoetv.core.OfficialPlayer;
import tech.kousozo.tahoetv.core.OnboardingText;

/** ONCE's built-in Live TV: full-screen player for the free channels (national priority first, then near you).
 *
 *  Remote: ▲/▼ (or CH+/CH−) zap · OK or ◀ opens the channel list · ▶ shows the info banner · Back closes the list, then exits.
 *  Each channel tries its streams in order (main, then backups); a source that errors, never starts, or freezes is
 *  skipped. When every source fails the banner says so and ▼ goes to the next channel. */
public class LiveTv extends Activity {
    /** The running player, so the phone remote's CH+/CH− can zap it. */
    static LiveTv live;
    /** The player that exists, on screen or behind Home. It is a task of its own (the ONCE Live app), so Home closes it on coming back. */
    static LiveTv made;
    final Handler ui = new Handler(Looper.getMainLooper());
    ExoPlayer player;
    androidx.media3.exoplayer.upstream.DefaultBandwidthMeter bwMeter;
    FrameLayout surfaceRoot;
    SurfaceView surface;
    int videoW = 0, videoH = 0;
    float videoPar = 1f;
    LinearLayout guide, rows;
    FrameLayout osd;                       // on-screen display: top + bottom scrims with all the info
    Loader loading;
    TextView subtitleOverlay;
    TextView bLive, bNum, bName, bMeta, bNow, bNowTime, bNext, bNextTime, bStatus, bCat, tTemp, tCond, tDay, tTime, logoText, numOverlay;
    android.widget.ImageView logo;
    View progress;
    FrameLayout progressTrack;
    List<LocalTv.Entry> list = new ArrayList<>();

    private static String lastKey; private static LocalTv.Entry lastEntry; private static List<LocalTv.Entry> lastList;

    /** The channel watched last, or null (never watched, or no longer in the list). Cheap to ask often. */
    static LocalTv.Entry lastWatched(Context c) {
        String rc = c.getSharedPreferences("live", MODE_PRIVATE).getString("recent", "");
        int nl = rc.indexOf('\n'); String url = nl < 0 ? rc : rc.substring(0, nl);
        List<LocalTv.Entry> all = Live.cached;
        if (ONCE_URL.equals(url)) return ONCE_CHANNEL; // channel 000 is not part of the list
        if (url.isEmpty() || all == null) return null;
        if (all == lastList && url.equals(lastKey)) return lastEntry;
        lastList = all; lastKey = url; lastEntry = null;
        for (LocalTv.Entry e : all) if (e.getChannel().getUrl().equals(url)) { lastEntry = e; break; }
        return lastEntry;
    }

    /** Channel 000: ONCE's own calm loop (made with Remotion in motion/), served from the ONCE website. Numbers = list index. */
    static final String ONCE_URL = "https://once.kousozo.tech/channel/once-000.mp4";
    static final LocalTv.Entry ONCE_CHANNEL = new LocalTv.Entry(
            new M3u.Channel("ONCE", ONCE_URL, null, "ONCE", java.util.Collections.emptyMap(), false, "once.000", null, null, null, "ID", null, null),
            "ONCE", LocalTv.Category.National, false, false, false, -1, java.util.Collections.emptyList());
    Epg epg;
    int index = -1, source = 0;
    boolean sawRecording = false, pendingCenterKey = false, techVisible = false;
    long sourceStarted;
    SharedPreferences prefs;
    FrameLayout techPanel;
    LinearLayout techRows;
    TextView techCopyBtn, techLogBtn;
    int techFocusBtn = 0;
    String statsVideoDecoder = "", statsAudioDecoder = "";
    int rebufferCount = 0, bandwidthKbps = 0, behindLiveCount = 0;
    /** This channel played at some point since it was tuned; then a drop is a hiccup, not a dead channel. */
    boolean playedThisTune; int silentRestarts; long readySince = -1L;
    long rebufferMs = 0L, bufferingSince = -1L, droppedFramesCount = 0L, lastBehindLiveAt = 0L;
    boolean forcedNativeLiveEdge = false;

    float dp(float v) { return Ui.dp(this, v); }

    DateTimeFormatter hm() {
        return DateTimeFormatter.ofPattern(Acct.hm(this)).withZone(TvViewer.get(this).getZone());
    }

    private void fitVideoSurface() {
        if (surface == null || surfaceRoot == null) return;
        int rw = surfaceRoot.getWidth(), rh = surfaceRoot.getHeight();
        if (rw <= 0 || rh <= 0 || videoW <= 0 || videoH <= 0) return;
        float dispW = videoW * (videoPar > 0f ? videoPar : 1f);
        float scale = Math.min(rw / dispW, rh / (float) videoH);
        int w = Math.max(1, Math.round(dispW * scale));
        int h = Math.max(1, Math.round(videoH * scale));
        ViewGroup.LayoutParams lp = surface.getLayoutParams();
        if (lp.width != w || lp.height != h) {
            lp.width = w;
            lp.height = h;
            surface.setLayoutParams(lp);
        }
    }

    @Override protected void onCreate(Bundle b) {
        Channel000.refresh(this, null);
        Channel000.guide(this::onceGuide);
        super.onCreate(b);
        made = this;
        Diag.install(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("live", MODE_PRIVATE);
        FrameLayout root = new FrameLayout(this);
        surfaceRoot = root;
        root.setBackgroundColor(Color.BLACK);
        root.addOnLayoutChangeListener((v, l, t, r, bot, ol, ot, or, ob) -> {
            if ((r - l) != (or - ol) || (bot - t) != (ob - ot)) fitVideoSurface();
        });
        surface = new SurfaceView(this);
        surface.setClickable(true);
        surface.setFocusable(false); surface.setFocusableInTouchMode(false);
        surface.setOnClickListener(v -> {
            if (guide.getVisibility() == View.VISIBLE) closeGuide();
            else if (osd.getAlpha() > 0.5f) dismissBanner();
            else showBanner();
        });
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        subtitleOverlay = Ui.text(this, tech.kousozo.tahoetv.core.PlayPrefs.SubtitleSize.of(prefs.getString("sub_size", null)).getSpTv(), 600, Color.WHITE);
        subtitleOverlay.setSingleLine(false);
        subtitleOverlay.setGravity(Gravity.CENTER);
        subtitleOverlay.setBackgroundColor(0xA6000000);
        subtitleOverlay.setPadding((int) dp(14), (int) dp(6), (int) dp(14), (int) dp(6));
        subtitleOverlay.setVisibility(View.GONE);
        FrameLayout.LayoutParams subLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        subLp.bottomMargin = (int) dp(72);
        root.addView(subtitleOverlay, subLp);

        root.addView(third = buildThird());
        root.addView(bug = buildBug());

        techPanel = buildTechPanel();
        techPanel.setVisibility(View.GONE);
        root.addView(techPanel);

        loading = new Loader(this); // Apple TV / Netflix style: logo, name, spinner. No "loading source" text.
        root.addView(loading, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        slate = buildSlate(); // #76: shown instead of a channel that can't play
        slate.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        root.addView(slate, new FrameLayout.LayoutParams(-1, -1));

        osd = buildOsd();
        root.addView(osd, new FrameLayout.LayoutParams(-1, -1));
        simple = "simple".equals(Live.layout(this));
        if (simple) { // Classic TV: the big band replaces the usual banner and its control pills
            osd.setVisibility(View.GONE);
            band = buildBand(); root.addView(band, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        }

        numOverlay = Ui.text(this, 52, 700, Ui.TEXT);
        numOverlay.setPadding((int) dp(30), (int) dp(16), (int) dp(30), (int) dp(16));
        numOverlay.setBackground(new GlassDrawable(dp(Math.min(Ui.R_CARD, 20)), Ui.GLASS, dp(1)));
        numOverlay.setGravity(Gravity.CENTER);
        numOverlay.setVisibility(View.GONE);
        root.addView(numOverlay, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        // channel list (left)
        String initLang = TvViewer.get(this).getLanguage();
        guide = new LinearLayout(this); guide.setOrientation(LinearLayout.VERTICAL);
        guide.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{Ui.a(0xF2, Ui.DEEP), Ui.a(0xE6, Ui.DEEP), Ui.a(0, Ui.DEEP)}));
        guide.setPadding((int) dp(Ui.SAFE_SIDE), (int) dp(Ui.SAFE_TOP), (int) dp(20), (int) dp(Ui.SAFE_TOP));
        TextView gt = Ui.text(this, Ui.HEADLINE, 700, Ui.TEXT); gt.setText("ONCE Live");
        guide.addView(gt);
        TextView gh = Ui.text(this, Ui.CAPTION, 500, Ui.TEXT_3); gh.setText(I18n.get(initLang, "tv.live_guide_hint"));
        guide.addView(gh);
        rows = new LinearLayout(this); rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this); sv.setVerticalScrollBarEnabled(false); sv.addView(rows); guideScroll = sv;
        sv.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            if (rows.getHeight() - (sy + sv.getHeight()) <= (int) dp(400) && renderedEnd < list.size()) {
                ensureRowsThrough(renderedEnd + ROW_STEP);
            }
            if (sy < osy && sy <= (int) dp(300)) prependRows(); // a finger scrolling up
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 0, 1); sl.topMargin = (int) dp(12);
        guide.addView(sv, sl);
        guide.setVisibility(View.GONE);
        int guideW = (int) Math.min(dp(480), getResources().getDisplayMetrics().widthPixels * 0.85f);
        root.addView(guide, new FrameLayout.LayoutParams(guideW, -1, Gravity.START));
        Ui.direction(root);
        setContentView(root);

        builtLatency = tech.kousozo.tahoetv.core.PlayPrefs.Latency.of(prefs.getString("latency", null));
        tech.kousozo.tahoetv.core.PlayPrefs.PlaybackTuning initTuning = tech.kousozo.tahoetv.core.PlayPrefs.tuningFor(
                builtLatency,
                false,
                DeviceProfiler.current(this).getActiveTier() == tech.kousozo.tahoetv.core.DeviceProfile.Tier.LIGHT);
        // Always a byte cap, sized to the TV's memory, and it wins over the time targets: a 25 Mbps stream with an 85 s buffer
        // and time first held ~300 MB, and 1–2 GB sticks were killed in the foreground at 230 MB–1.1 GB (v4.0.6 reports).
        // At most 1 GB → 32 MB, 2 GB → 64 MB, 3 GB+ → 96 MB, and a sixth of the Java heap; 512 MB boxes keep 8 MB.
        // No back buffer: the cap counts already played video too. v4.0.7 kept 20 s of it, which filled the 32 MB of a 1 GB TV
        // within minutes: nothing loaded ahead, and the sound restarted ten times a second. A rewind jumps 30 s, past it anyway.
        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(initTuning.getMinBufferMs(), initTuning.getMaxBufferMs(),
                        initTuning.getBufferForPlaybackMs(), initTuning.getBufferForPlaybackAfterRebufferMs())
                .setPrioritizeTimeOverSizeThresholds(false)
                .setTargetBufferBytes(bufferCapBytes(builtLatency))
                .build();
        // Remember how fast this TV's connection was: the next channel starts at the right quality straight away (no ramp-up stalls),
        // and nothing is capped — adaptive quality still goes as high as the stream allows.
        bwMeter = new androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(this)
                .setInitialBitrateEstimate(tech.kousozo.tahoetv.core.SmoothPlay.startBitrate(prefs.getLong("bw_estimate", 0L))).build();
        smooth = new tech.kousozo.tahoetv.core.SmoothPlay(prefs.getString("smooth", null));
        player = new ExoPlayer.Builder(this, new DefaultRenderersFactory(this).setEnableDecoderFallback(true)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON))
                .setLoadControl(loadControl)
                .setBandwidthMeter(new CappedMeter(bwMeter, () -> smooth.getBitrateCap(), () -> smooth.getReach()))
                .setLivePlaybackSpeedControl(new androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl.Builder().setTargetLiveOffsetIncrementOnRebufferMs(5_000).build()) // a stall: stay that much further behind
                .build();
        player.addAnalyticsListener(new AnalyticsListener() {
            @Override public void onAudioDecoderInitialized(EventTime t, String name, long a, long b) {
                statsAudioDecoder = name != null ? name : "";
                tech.kousozo.tahoetv.core.DiagLog.add("live", "audio decoder " + name);
            }
            @Override public void onVideoDecoderInitialized(EventTime t, String name, long a, long b) {
                statsVideoDecoder = name != null ? name : "";
                tech.kousozo.tahoetv.core.DiagLog.add("live", "video decoder " + name);
            }
            @Override public void onLoadStarted(EventTime t, androidx.media3.exoplayer.source.LoadEventInfo i, androidx.media3.exoplayer.source.MediaLoadData d) {
                if (d.dataType == C.DATA_TYPE_MEDIA && d.trackFormat != null && (d.trackType == C.TRACK_TYPE_VIDEO || d.trackType == C.TRACK_TYPE_DEFAULT)) loadingBitrate = Math.max(0, d.trackFormat.bitrate);
            }
            @Override public void onDroppedVideoFrames(EventTime t, int count, long elapsedMs) {
                droppedFramesCount += Math.max(0, count);
            }
            @Override public void onBandwidthEstimate(EventTime t, int totalLoadTimeMs, long totalBytesLoaded, long bitrateEstimate) {
                if (bitrateEstimate > 0) bandwidthKbps = (int) (bitrateEstimate / 1000L);
            }
        });
        // Handle audio focus: pause for the adzan (and other transient sounds), resume after.
        player.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder()
                .setUsage(androidx.media3.common.C.USAGE_MEDIA).setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE).build(), true);
        player.setVideoSurfaceView(surface);
        player.addListener(new Player.Listener() {
            @Override public void onPlayWhenReadyChanged(boolean play, int why) {
                if (songs != null) songs.evaluateJavascript(officialUrl.isEmpty() ? "postMessage('once:" + (play ? "play" : "pause") + "','*')" : play ? OfficialPlayer.PLAY_JS : OfficialPlayer.PAUSE_JS, null);
            }
            @Override public void onVideoSizeChanged(VideoSize vs) {
                if (vs.width > 0 && vs.height > 0) {
                    videoW = vs.width;
                    videoH = vs.height;
                    videoPar = vs.pixelWidthHeightRatio > 0f ? vs.pixelWidthHeightRatio : 1f;
                    fitVideoSurface();
                }
            }
            @Override public void onTimelineChanged(Timeline timeline, int reason) { checkClockSkew(); }
            @Override public void onPlayerError(PlaybackException e) {
                tech.kousozo.tahoetv.core.DiagLog.error("live", e.getErrorCodeName() + (source < order.size() ? " @ " + order.get(source).getUrl() : ""), e.getCause());
                // Fell out of the stream's live window: switch to native live edge on first hit, fail over if it keeps looping.
                if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    long now = System.currentTimeMillis();
                    if (now - lastBehindLiveAt > 20_000L) behindLiveCount = 0;
                    lastBehindLiveAt = now;
                    behindLiveCount++;
                    if (behindLiveCount >= 3) {
                        tech.kousozo.tahoetv.core.DiagLog.add("live", "berulang kali tertinggal live window → sumber berikutnya");
                        nextSource();
                        return;
                    }
                    if (!forcedNativeLiveEdge) {
                        forcedNativeLiveEdge = true;
                        play(false);
                        return;
                    }
                    if (player != null) { player.seekToDefaultPosition(); player.prepare(); player.play(); } return;
                }
                if (e.errorCode >= PlaybackException.ERROR_CODE_DRM_UNSPECIFIED && e.errorCode < PlaybackException.ERROR_CODE_DRM_UNSPECIFIED + 1000 && hasInternet()) { refuse(); nextSource(); return; }
                if (!hasInternet()) {
                    tech.kousozo.tahoetv.core.DiagLog.add("live", "tidak ada koneksi internet → tampilkan slate cek jaringan");
                    showSlate(tech.kousozo.tahoetv.core.Slate.Reason.NoInternet);
                    return;
                }
                recover();
            }
            @Override public void onPlaybackStateChanged(int s) {
                if (s == Player.STATE_BUFFERING && everReady && bufferingSince < 0) {
                    bufferingSince = System.currentTimeMillis();
                    ui.removeCallbacks(stallWatch); ui.postDelayed(stallWatch, tech.kousozo.tahoetv.core.SmoothPlay.STALL_MS);
                } else if (s == Player.STATE_READY) {
                    if (bufferingSince > 0) {
                        rebufferCount++;
                        rebufferMs += Math.max(0L, System.currentTimeMillis() - bufferingSince);
                        bufferingSince = -1L;
                    }
                    if (!everReady && isRecording()) { tech.kousozo.tahoetv.core.DiagLog.add("live", "rekaman, bukan live → sumber berikutnya"); sawRecording = true; nextSource(); return; } // a finished/old playlist: not live TV, try the backup
                    if (!everReady) {
                        long readyMs = System.currentTimeMillis() - sourceStarted;
                        tech.kousozo.tahoetv.core.DiagLog.add("live", "siap dalam " + readyMs + " ms");
                        if (index >= 0 && index < list.size()) tech.kousozo.tahoetv.core.DeviceProfile.recordFirstFrameMs(list.get(index).getName(), readyMs);
                    }
                    if (source < order.size()) SourceHealth.report(order.get(source).getUrl(), true);
                    if (!everReady) thirdIn(7_000);
                    everReady = true; playedThisTune = true; if (readySince < 0) readySince = System.currentTimeMillis(); loading.setVisibility(View.GONE); bStatus.setVisibility(View.GONE);
                    hideSlate(); slateRetries = 0;
                    if (techVisible) refreshTechPanel();
                }
            }
            @Override public void onIsPlayingChanged(boolean isPlaying) {
                if (Home.live != null) Home.live.pushState();
            }
            @Override public void onCues(CueGroup cueGroup) {
                if (subtitleOverlay == null) return;
                StringBuilder sb = new StringBuilder();
                for (androidx.media3.common.text.Cue cue : cueGroup.cues) {
                    if (cue.text != null && cue.text.length() > 0) {
                        if (sb.length() > 0) sb.append('\n');
                        sb.append(cue.text);
                    }
                }
                if (sb.length() == 0) subtitleOverlay.setVisibility(View.GONE);
                else {
                    subtitleOverlay.setText(sb.toString());
                    subtitleOverlay.setVisibility(View.VISIBLE);
                }
            }
        });

        loadChannels();
        ui.post(watchdog);
        if (Kids.on(this)) ui.postDelayed(kidsQuotaTick, 30_000L);
    }

    void loadChannels() {
        Live.fetch(this, all -> {
            if (isFinishing() || isDestroyed() || player == null) return;
            List<LocalTv.Entry> l = Kids.channels(this, all); // kids profile: kids' and documentary channels only
            if (!Kids.on(this) || Kids.channelAllowed(this, ONCE_CHANNEL)) { l = new ArrayList<>(l); l.add(0, ONCE_CHANNEL); } // 000: ONCE's own channel; the rest keep their numbers
            LocalTv.Entry playing = index >= 0 && index < list.size() ? list.get(index) : null, before = previous >= 0 && previous < list.size() ? list.get(previous) : null;
            list = l;
            if (l.isEmpty()) { loading.setText(I18n.get(TvViewer.get(this).getLanguage(), Kids.on(this) ? "tv.live_empty_kids" : "tv.live_empty")); return; }
            String wantId = getIntent().getStringExtra("channelId");
            String wantUrl = getIntent().getStringExtra("url"), last = prefs.getString("last", null);
            if (wantedLater != null) { wantId = wantedLater[0]; last = wantedLater[1]; wantUrl = null; }
            int i = findChannelIndex(wantId, wantUrl != null ? wantUrl : last);
            // The list comes twice: the viewer's own country first, then all of it. What already plays carries on (a new start
            // threw away the video in hand ~18 s after opening); only a channel the first list did not have is tuned now.
            if (playing != null && started && !order.isEmpty() && source < order.size() && !(wantedLater != null && i >= 0)) {
                int at = findChannelIndex(null, playing.getChannel().getUrl());
                if (at < 0) at = findChannelIndex(null, order.get(source).getUrl());
                if (at >= 0) {
                    index = at; previous = before == null ? -1 : findChannelIndex(null, before.getChannel().getUrl());
                    if (list.get(at) != ONCE_CHANNEL) {
                        List<M3u.Channel> more = new ArrayList<>(order);
                        for (M3u.Channel a : list.get(at).getAlternates()) if (!more.contains(a)) more.add(a); // backups the first list lacked
                        order = more;
                    }
                    guideDirty = true; if (guide.getVisibility() == View.VISIBLE) buildRows();
                    return;
                }
            }
            String[] missing = i < 0 && (wantId != null || wantUrl != null || last != null) ? new String[]{wantId, wantUrl != null ? wantUrl : last} : null;
            if (i < 0) i = 0;
            guideDirty = true;
            if (guide.getVisibility() == View.VISIBLE) buildRows();
            if (!started) { pendingTune = i; wantedLater = missing; return; } // arrived while hidden: tune when the activity is visible again
            tune(i); wantedLater = missing;
            recordWhenReady(getIntent());
        }, e -> { if (isFinishing() || isDestroyed()) return; epg = e; if (guide.getVisibility() == View.VISIBLE) buildRows(); else guideDirty = true; if (index >= 0) showBanner(); }, () -> { if (isFinishing() || isDestroyed()) return; loading.setText(I18n.get(TvViewer.get(this).getLanguage(), "tv.live_load_failed")); checkInternet(true); });
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String cid = intent.getStringExtra("channelId"), u = intent.getStringExtra("url");
        if ((cid != null && !cid.isEmpty()) || (u != null && !u.isEmpty())) { pendingTune = -1; tuneByChannel(cid, u); }
        recordWhenReady(intent);
    }

    /** "Record" from the guide's channel details (#41): starts a local recording once the stream has settled. */
    void recordWhenReady(android.content.Intent intent) {
        if (intent == null || !intent.getBooleanExtra("record", false)) return;
        intent.removeExtra("record");
        ui.postDelayed(() -> { if (activeRecorder == null && index >= 0) toggleLocalRecord(); }, 4000L);
    }

    int findChannelIndex(String channelId, String url) {
        if (channelId != null && !channelId.isEmpty()) {
            for (int k = 0; k < list.size(); k++) {
                LocalTv.Entry e = list.get(k);
                if (channelId.equals(e.getChannel().getChannelId())) return k;
                for (M3u.Channel a : e.getAlternates()) if (channelId.equals(a.getChannelId())) return k;
            }
        }
        if (url != null && !url.isEmpty()) {
            for (int k = 0; k < list.size(); k++) {
                LocalTv.Entry e = list.get(k);
                if (url.equals(e.getChannel().getUrl())) return k;
                for (M3u.Channel a : e.getAlternates()) if (url.equals(a.getUrl())) return k;
            }
        }
        return -1;
    }

    void tuneByChannel(String channelId, String url) {
        int i = findChannelIndex(channelId, url);
        if (i >= 0) {
            if (guide.getVisibility() == View.VISIBLE) guide.setVisibility(View.GONE);
            tune(i);
        }
    }

    // ------------------------------------------------------------------ playback

    /** The channel asked for at opening that the first list did not have: {id, url}; any other choice drops it. */
    private String[] wantedLater;

    void tune(int i) {
        if (list.isEmpty()) return;
        if (noNet()) { pendingTune = i; return; } // no way in without internet: this one opens when it is back
        wantedLater = null;
        flushRecapSession();
        if (Kids.on(this)) {
            tech.kousozo.tahoetv.core.KidsPolicy.EvalResult ev = Kids.evaluate(this);
            if (!ev.getAllowed()) {
                Toast.makeText(this, I18n.get(TvViewer.get(this).getLanguage(), "kids.time_up_title"), Toast.LENGTH_LONG).show();
                finish();
                return;
            }
        }
        if (index >= 0) previous = index;
        index = ((i % list.size()) + list.size()) % list.size();
        { LocalTv.Entry now = list.get(index); if (now != ONCE_CHANNEL) Acct.publishNowPlaying(this, now.getChannel().getChannelId(), now.getChannel().getUrl(), now.getName()); }
        source = 0;
        sawRecording = false;
        videoW = 0; videoH = 0; videoPar = 1f;
        if (surface != null) {
            ViewGroup.LayoutParams lp = surface.getLayoutParams();
            if (lp != null && (lp.width != -1 || lp.height != -1)) {
                lp.width = -1; lp.height = -1;
                surface.setLayoutParams(lp);
            }
        }
        hideSlate(); slateRetries = 0; // another channel: a fresh start
        playedThisTune = false; silentRestarts = 0; readySince = -1L; zapped = true;
        LocalTv.Entry e = list.get(index);
        activeRecapStartMs = System.currentTimeMillis();
        activeRecapChannelId = e.getChannel().getChannelId();
        activeRecapChannelName = e.getName();
        activeRecapShow = "";
        {
            List<tech.kousozo.tahoetv.core.Epg.Programme> sch = Epg.of(epg).schedule(e.getName(), Instant.now(), e.getChannel().getTvgId());
            if (!sch.isEmpty() && !sch.get(0).getStart().isAfter(Instant.now())) activeRecapShow = sch.get(0).getTitle();
        }
        List<M3u.Channel> raw = new ArrayList<>(); raw.add(e.getChannel()); raw.addAll(e.getAlternates());
        M3u.Channel fallback = tech.kousozo.tahoetv.core.OttEngine.findFallbackStream(e.getChannel());
        if (fallback != null && !raw.contains(fallback)) raw.add(fallback);
        String url = list.get(index).getChannel().getUrl();
        List<String> rc = recent(); rc.remove(url); rc.add(0, url); while (rc.size() > 10) rc.remove(rc.size() - 1);
        prefs.edit().putString("last", url).putString("recent", android.text.TextUtils.join("\n", rc)).apply();
        if (Home.live != null) Home.live.pushState(); // phone remote shows the channel
        final int seq = ++tuneSeq;
        final long zapGen = tech.kousozo.tahoetv.core.StreamSelector.newZapGeneration();
        if (subtitleOverlay != null) subtitleOverlay.setVisibility(View.GONE);
        if (raw.size() <= 1) {
            order = withOfficial(e, SourceHealth.order(raw)); // fixed for this tune, so `source` keeps pointing at the same stream
            play();
        } else {
            new Thread(() -> {
                List<M3u.Channel> ranked = tech.kousozo.tahoetv.core.StreamSelector.rankOnOpen(raw, 2500, zapGen);
                runOnUiThread(() -> {
                    if (seq == tuneSeq && !isFinishing()) {
                        order = withOfficial(e, ranked);
                        source = 0;
                        play();
                    }
                });
            }, "tahoe-rank").start();
        }
        showBanner();
        if (osd != null) osd.announceForAccessibility(I18n.get(TvViewer.get(this).getLanguage(), "tv.live_channel_num_named", String.valueOf(index), e.getName()));
    }

    /** This channel's streams, known-live first (SourceHealth), as ordered when it was tuned. */
    private int tuneSeq = 0;
    private long activeRecapStartMs = 0L;
    private String activeRecapChannelId = "", activeRecapChannelName = "", activeRecapShow = "";
    List<M3u.Channel> order = new ArrayList<>();
    /** The loop because no schedule came (slow or no network), or because nothing is on yet: asked for again until something is. */
    boolean onLoop() { return !isFinishing() && started && songs == null && index >= 0 && index < list.size() && list.get(index) == ONCE_CHANNEL && source < order.size() && ONCE_URL.equals(order.get(source).getUrl()); }
    final Runnable c000Wait = new Runnable() { @Override public void run() {
        if (!onLoop()) return;
        ui.postDelayed(this, 30_000);
        Channel000.refresh(LiveTv.this, () -> { M3u.Channel on = Channel000.program(); if (onLoop() && on != null && !on.getUrl().equals(songSkip)) { source = 0; play(true); } }, true);
    } };
    final Runnable c000Next = () -> { if (!isFinishing() && index >= 0 && index < list.size() && list.get(index) == ONCE_CHANNEL) Channel000.refresh(this, () -> { source = 0; play(true); }, true); };
    List<M3u.Channel> streams() {
        if (index >= 0 && index < list.size() && list.get(index) == ONCE_CHANNEL) { // 000: the Studio schedule first, the intro loop behind it
            M3u.Channel prog = Channel000.program();
            if (prog != null && (order.isEmpty() || !order.get(0).getUrl().equals(prog.getUrl()))) {
                List<M3u.Channel> o = new ArrayList<>(); o.add(prog); o.add(ONCE_CHANNEL.getChannel()); order = o;
            }
        }
        return order;
    }

    void flushRecapSession() {
        if (activeRecapStartMs <= 0L || activeRecapChannelName.isEmpty()) return;
        long sec = (System.currentTimeMillis() - activeRecapStartMs) / 1000L;
        activeRecapStartMs = 0L;
        String prof = getSharedPreferences("home", MODE_PRIVATE).getString("profile", "main");
        final java.io.File dir = new java.io.File(getFilesDir(), "recap");
        final String id = activeRecapChannelId, name = activeRecapChannelName, show = activeRecapShow;
        Net.bg.execute(() -> tech.kousozo.tahoetv.core.WatchRecap.record(dir, id, name, show, (int) Math.min(sec, 43200L), prof)); // a file write: not while the screen closes
    }

    final Runnable kidsQuotaTick = new Runnable() {
        @Override public void run() {
            if (isFinishing() || !Kids.on(LiveTv.this)) return;
            if (player != null && (player.isPlaying() || songs != null) && index >= 0 && index < list.size()) {
                Kids.addChannelSeconds(LiveTv.this, list.get(index).getName(), 30);
            }
            tech.kousozo.tahoetv.core.KidsPolicy.EvalResult ev = Kids.evaluate(LiveTv.this);
            String lang = TvViewer.get(LiveTv.this).getLanguage();
            if (ev.getWarnFiveMinutes()) {
                Kids.markWarned(LiveTv.this);
                Toast.makeText(LiveTv.this, I18n.get(lang, "kids.warn_5m"), Toast.LENGTH_LONG).show();
            }
            if (!ev.getAllowed()) {
                if (player != null) player.stop();
                Toast.makeText(LiveTv.this, I18n.get(lang, "kids.time_up_title"), Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            ui.postDelayed(this, 30_000L);
        }
    };

    void play() { play(true); }

    void play(boolean resetLiveEdge) {
        if (parked && !started) { playOnStart = true; return; } // a retry, or a channel tuned while hidden: loaded when the viewer is back
        if (isFinishing() || isDestroyed() || player == null) return;
        if (!hasInternet()) { player.stop(); showSlate(tech.kousozo.tahoetv.core.Slate.Reason.NoInternet); return; } // said at once, not after every source has timed out
        if (resetLiveEdge) {
            forcedNativeLiveEdge = false;
            behindLiveCount = 0;
            skewRetuned = false;
        }
        List<M3u.Channel> s = streams();
        if (source >= s.size() && playedThisTune && silentRestarts < 3) {
            // it played a moment ago: most drops are a CDN or Wi-Fi hiccup that a fresh start fixes (what pressing retry did),
            // so start the channel over quietly, with a growing pause, before showing the no-signal card
            silentRestarts++;
            tech.kousozo.tahoetv.core.DiagLog.add("live", list.get(index).getName() + ": semua sumber putus → mulai ulang diam-diam #" + silentRestarts);
            loading.setText(""); loading.setVisibility(View.VISIBLE);
            final int seq = tuneSeq;
            ui.postDelayed(() -> { if (seq == tuneSeq && !isFinishing() && player != null) retryChannel(); }, 1500L * silentRestarts);
            return;
        }
        if (source >= s.size()) {
            tech.kousozo.tahoetv.core.DiagLog.add("live", list.get(index).getName() + ": semua sumber gagal");
            player.stop();
            LocalTv.Entry e = list.get(index);
            boolean marked = SourceHealth.isBanned(e.getChannel().getUrl());
            for (M3u.Channel a : e.getAlternates()) marked |= SourceHealth.isBanned(a.getUrl());
            bStatus.setText(I18n.get(TvViewer.get(this).getLanguage(), marked ? "tv.live_source_err_marked" : "tv.live_source_err"));
            bStatus.setVisibility(View.GONE); loading.setVisibility(View.GONE); dismissBanner();
            showSlate(sawRecording ? tech.kousozo.tahoetv.core.Slate.Reason.Recording : tech.kousozo.tahoetv.core.Slate.Reason.Offline);
            return;
        }
        M3u.Channel c = s.get(source);
        if (Channel000.isSong(c.getUrl())) { if (!officialUrl.isEmpty()) closeSongs(); songs(); return; }
        if (OfficialPlayer.isPage(c.getUrl())) { official(c.getUrl()); return; }
        closeSongs();
        LocalTv.Entry curEntry = list.get(index);
        String chKey = tech.kousozo.tahoetv.core.PlayPrefs.channelTrackKey(curEntry.getChannel().getChannelId(), curEntry.getName());
        if (subtitleOverlay != null) {
            subtitleOverlay.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    tech.kousozo.tahoetv.core.PlayPrefs.SubtitleSize.of(prefs.getString("sub_size", null)).getSpTv());
        }
        // viewer choices from Control Center (read on every start, so a change applies from the next channel/source)
        tech.kousozo.tahoetv.core.PlayPrefs.Quality q = tech.kousozo.tahoetv.core.PlayPrefs.Quality.of(prefs.getString("quality", null));
        tech.kousozo.tahoetv.core.PlayPrefs.Latency lat = tech.kousozo.tahoetv.core.PlayPrefs.Latency.of(prefs.getString("latency", null));
        boolean lightDevice = DeviceProfiler.current(this).getActiveTier() == tech.kousozo.tahoetv.core.DeviceProfile.Tier.LIGHT;
        boolean tightWindow = forcedNativeLiveEdge || SourceHealth.isTightWindow(c.getUrl())
                || tech.kousozo.tahoetv.core.PlayPrefs.isShortWindowStream(c.getUrl(), curEntry.getName());
        tech.kousozo.tahoetv.core.PlayPrefs.PlaybackTuning tuning = tech.kousozo.tahoetv.core.PlayPrefs.tuningFor(lat, tightWindow, lightDevice);

        smooth.begin(c.getUrl(), System.currentTimeMillis(), zapped); zapped = false; tightNow = tightWindow; bufferedSeen = 0L; setSpeed(1f);
        final long extraMs = smooth.extraMs(tuning.getTargetOffsetMs()); // this server stalled here before: more video in hand
        if (extraMs > 0) tech.kousozo.tahoetv.core.DiagLog.add("live", "sering tersendat → mulai " + (extraMs / 1000) + " dtk lebih jauh dari siaran");
        androidx.media3.common.TrackSelectionParameters.Builder tsp = player.getTrackSelectionParameters().buildUpon();
        tsp.clearOverridesOfType(C.TRACK_TYPE_AUDIO).clearOverridesOfType(C.TRACK_TYPE_TEXT);
        if (q.getMaxHeight() > 0) tsp.setMaxVideoSize(Integer.MAX_VALUE, q.getMaxHeight()); else tsp.clearVideoSizeConstraints();
        String remAudio = prefs.getString("tr_a_" + chKey, null);
        if (remAudio != null && !remAudio.isEmpty()) tsp.setPreferredAudioLanguage(remAudio);
        else tsp.setPreferredAudioLanguages();
        String remSub = prefs.getString("tr_s_" + chKey, null);
        if ("off".equals(remSub)) {
            tsp.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true);
        } else if (remSub != null && !remSub.isEmpty()) {
            tsp.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(remSub);
        } else {
            tsp.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguages();
        }
        player.setTrackSelectionParameters(tsp.build());
        tech.kousozo.tahoetv.core.DiagLog.add("live", curEntry.getName() + " sumber " + (source + 1) + "/" + s.size() + " " + c.getUrl() + " · " + Lean.mem());
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(8000).setReadTimeoutMs(15000)
                .setUserAgent(c.getHeaders().containsKey("User-Agent") ? c.getHeaders().get("User-Agent") : tech.kousozo.tahoetv.core.Web.STREAM_UA);
        java.util.HashMap<String, String> h = new java.util.HashMap<>(c.getHeaders()); h.remove("User-Agent");
        http.setDefaultRequestProperties(h);
        MediaItem.LiveConfiguration.Builder liveCfg = new MediaItem.LiveConfiguration.Builder()
                .setMinPlaybackSpeed(tuning.getMinPlaybackSpeed())
                .setMaxPlaybackSpeed(tuning.getMaxPlaybackSpeed());
        appliedSkewMs = skewOf(c.getUrl());
        batchedMs = batchOf(c.getUrl());
        if (batchedMs > 0L) { // a relay that publishes minutes at once: stay one batch behind its newest segment, or it runs dry
            appliedSkewMs = batchedMs + 30_000L;
            tech.kousozo.tahoetv.core.DiagLog.add("live", "server mengirim per " + (batchedMs / 1000) + " dtk → main " + (appliedSkewMs / 1000) + " dtk di belakang");
        }
        if (tuning.getTargetOffsetMs() > 0L || batchedMs > 0L) { // offsets count from the broadcast clock: shift them by how late this server's clock runs
            liveCfg.setTargetOffsetMs(Math.max(0L, tuning.getTargetOffsetMs()) + extraMs + appliedSkewMs)
                    .setMinOffsetMs(Math.max(0L, tuning.getMinOffsetMs()) + appliedSkewMs)
                    .setMaxOffsetMs(Math.max(tuning.getMaxOffsetMs(), tuning.getTargetOffsetMs()) + extraMs + appliedSkewMs + 60_000L);
        }
        MediaItem.Builder item = new MediaItem.Builder().setUri(Uri.parse(c.getUrl()))
                .setLiveConfiguration(liveCfg.build());
        if (Drm.isDash(c.getUrl(), c.getDrmType(), c.getManifestType())) {
            item.setMimeType(MimeTypes.APPLICATION_MPD);
        } else if (c.getUrl().toLowerCase(Locale.ROOT).contains(".m3u8")) {
            item.setMimeType(MimeTypes.APPLICATION_M3U8);
        }
        DefaultMediaSourceFactory factory = new DefaultMediaSourceFactory(http);
        androidx.media3.exoplayer.drm.DrmSessionManagerProvider drmFor = null;
        // live segments and playlists get more tries (default 3) before the player gives up: a missed segment or a slow
        // CDN answer is retried inside the buffer instead of surfacing as an error that stops the picture
        QuickRetry quick = new QuickRetry();
        factory.setLoadErrorHandlingPolicy(quick);
        Drm.Scheme scheme = Drm.scheme(c.getDrmType(), c.getDrmKey());
        boolean dash = Drm.isDash(c.getUrl(), c.getDrmType(), c.getManifestType()); // HLS: ignore a stray ClearKey line (it would force the failing secure decoder)
        String jwk = dash ? Drm.toClearKeyJwk(c.getDrmKey()) : null;
        String licUrl = dash || scheme == Drm.Scheme.WIDEVINE || scheme == Drm.Scheme.PLAYREADY ? Drm.licenseUrl(c.getDrmKey()) : null;
        if (jwk != null) {
            DefaultDrmSessionManager mgr = new DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .setMultiSession(true)
                    .build(new LocalMediaDrmCallback(jwk.getBytes(StandardCharsets.UTF_8)));
            drmFor = mediaItem -> mgr;
            factory.setDrmSessionManagerProvider(drmFor);
        } else if (licUrl != null && scheme != Drm.Scheme.NONE) {
            UUID uuid = scheme == Drm.Scheme.WIDEVINE ? C.WIDEVINE_UUID
                    : scheme == Drm.Scheme.PLAYREADY ? C.PLAYREADY_UUID : C.CLEARKEY_UUID;
            MediaItem.DrmConfiguration.Builder drmCfg = new MediaItem.DrmConfiguration.Builder(uuid)
                    .setLicenseUri(licUrl)
                    .setMultiSession(true);
            if (!c.getHeaders().isEmpty()) drmCfg.setLicenseRequestHeaders(c.getHeaders());
            item.setDrmConfiguration(drmCfg.build());
            DefaultDrmSessionManagerProvider drmProv = new DefaultDrmSessionManagerProvider();
            drmProv.setDrmHttpDataSourceFactory(http);
            drmProv.setDrmLoadErrorHandlingPolicy(quick);
            drmFor = drmProv;
            factory.setDrmSessionManagerProvider(drmFor);
        }
        MediaItem built = item.build();
        if (built.localConfiguration != null && MimeTypes.APPLICATION_M3U8.equals(built.localConfiguration.mimeType)) {
            // HLS: wait longer for a playlist that hasn't changed before calling it stuck (ExoPlayer: 3.5 segments, ~14 s).
            // Relays like astatv (RCTI, MNCTV, GTV) pause their playlist for 15–30 s now and then; the error restarted the
            // stream at the same spot every ~20 s, so the same seconds replayed in a loop. A playlist that really froze is
            // still caught by checkStalePlaylist, which moves on to the next source.
            androidx.media3.exoplayer.hls.HlsMediaSource.Factory hls = new androidx.media3.exoplayer.hls.HlsMediaSource.Factory(http)
                    .setLoadErrorHandlingPolicy(quick)
                    .setPlaylistTrackerFactory((dsf, policy, parsers) -> new androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistTracker(dsf, policy, parsers, batchedMs > 0L ? 200.0 : 10.0));
            if (drmFor != null) hls.setDrmSessionManagerProvider(drmFor);
            player.setMediaSource(hls.createMediaSource(built));
        } else player.setMediaSource(factory.createMediaSource(built));
        targetOffsetMs = tuning.getTargetOffsetMs() + extraMs;
        rebufferCount = 0; rebufferMs = 0L; bufferingSince = -1L; loadingBitrate = 0; droppedFramesCount = 0L;
        statsVideoDecoder = ""; statsAudioDecoder = "";
        player.setRepeatMode(ONCE_URL.equals(order.get(source).getUrl()) ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF); // 000 loops
        long at = Channel000.offsetMs(c.getUrl()); // channel 000: join the programme at the second it is at
        if (at > 0) player.seekTo(at);
        ui.removeCallbacks(c000Next); ui.removeCallbacks(showThird); hideThird();
        if (Channel000.isOnce(c.getUrl()) && Channel000.remainingMs() > 0) ui.postDelayed(c000Next, Channel000.remainingMs() + 1500); // then the next programme
        ui.removeCallbacks(c000Wait);
        if (list.get(index) == ONCE_CHANNEL && Channel000.remainingMs() <= 0) ui.postDelayed(c000Wait, 15_000);
        player.prepare(); player.play(); tech.kousozo.tahoetv.core.SourceHealth.yieldToPlayback = true;
        lastWindowEndMs = 0L; lastGrowAt = 0L;
        parked = false; sourceStarted = System.currentTimeMillis(); everReady = false; readySince = -1L; timeshifted = false; staleEndUs = -1; retries = 0; lastPos = -1; stuckSince = System.currentTimeMillis();
        loading.channel(list.get(index).getChannel().getLogo(), list.get(index).getName());
        loading.setText(""); loading.setVisibility(View.VISIBLE);
    }

    /** Number keys (TV remote or phone): type 1–3 digits, it tunes 1.5 s after the last one. */
    int typed = 0; boolean typedAny; // typedAny: "000" is a real channel
    final Runnable tuneTyped = () -> {
        if (numOverlay != null) numOverlay.setVisibility(View.GONE);
        if (this.ctrlFocus >= 0) setCtrlFocus(-1);
        if (typedAny) tune(typed);
        typed = 0; typedAny = false;
    };
    void digit(int n) {
        typed = typed >= 100 ? n : typed * 10 + n; typedAny = true;
        String txt = String.format(java.util.Locale.ROOT, "%03d", typed);
        bNum.setText(txt); osd.animate().alpha(1).setDuration(Ui.fade(this, Ui.FAST)).start();
        if (numOverlay != null) {
            numOverlay.setText(txt);
            numOverlay.setContentDescription(I18n.get(TvViewer.get(this).getLanguage(), "tv.live_channel_num", String.valueOf(typed)));
            numOverlay.setVisibility(View.VISIBLE);
        }
        ui.removeCallbacks(tuneTyped); ui.postDelayed(tuneTyped, 1500);
    }

    /** Previous channel (LAST key on the TV remote, ⟲ on the phone). */
    void back() { if (previous >= 0 && previous < list.size()) tune(previous); }

    /** True when the source that just became ready is a recording, not a live channel: a finished HLS playlist
     *  (ENDLIST / VOD) or a "live" window whose position is more than 15 min in the past (yesterday's show replayed).
     *  Movies/VOD files are meant to be like that, and non-HLS streams carry no such information. */
    boolean isRecording() {
        if (index < 0 || source >= order.size() || LocalTv.INSTANCE.isVod(order.get(source))) return false;
        if (index < list.size() && list.get(index) == ONCE_CHANNEL) return false; // 000 plays scheduled films on purpose
        if (!(player.getCurrentManifest() instanceof HlsManifest)) return false;
        Timeline t = player.getCurrentTimeline();
        if (t.isEmpty()) return false;
        Timeline.Window w = t.getWindow(player.getCurrentMediaItemIndex(), new Timeline.Window());
        if (!w.isLive()) return true;
        long off = player.getCurrentLiveOffset();
        return off != C.TIME_UNSET && off > 15 * 60_000L;
    }

    /** Rewind / fast-forward within what the server keeps (the live window); past the live edge it jumps back to live. */
    void seekRel(long ms) {
        if (player == null || index < 0) return;
        long pos = player.getCurrentPosition(), off = liveEdgeOffsetMs();
        boolean live = player.isCurrentMediaItemLive();
        // forward: decided by the live offset (live streams often report no duration); back within the cushion = live again
        if (ms > 0 && live && (off == C.TIME_UNSET || off - ms <= targetOffsetMs + 8_000)) { player.seekToDefaultPosition(); timeshifted = false; }
        else { player.seekTo(Math.max(0, pos + ms)); if (ms < 0) timeshifted = true; }
        player.play(); showBanner();
    }

    /** How far behind live the current source aims to play (the chosen latency). */
    private long targetOffsetMs = 20_000;
    /** The viewer paused or rewound on purpose: stay behind live, don't snap back. */
    boolean timeshifted; long lastDriftFix, staleEndUs = -1, staleAt, lastGrowAt; int staleRebuf;

    /** How far behind the live edge we play, measured from the live window (newest segment minus position). The
     *  player's own live offset compares the broadcast clock (EXT-X-PROGRAM-DATE-TIME) with the TV's clock: streams without
     *  that clock (TVRI, CNN Indonesia) report nothing, and a server whose clock is off made RCTI show "4 min ago" while it
     *  played at the edge. Falls back to the player's value only when the window length is unknown. */
    long liveEdgeOffsetMs() {
        if (player == null || !player.isCurrentMediaItemLive()) return C.TIME_UNSET;
        long dur = player.getDuration(), pos = player.getCurrentPosition();
        if (dur != C.TIME_UNSET && dur > 0) return Math.max(0, dur - pos);
        return player.getCurrentLiveOffset();
    }

    /** Some relay servers can't keep up (seen: astatv for RCTI / MNCTV): their playlist freezes or their segments come
     *  too slowly, the player stalls again and again and ends up minutes behind live even after jumping back. Every 12 s
     *  of a live source: playback stalled or the window did not grow (a live playlist gains a segment every few seconds),
     *  while the picture is far behind, either more than a minute past the chosen distance from the newest segment or a
     *  newest segment more than 90 s behind the broadcast clock → the channel's next source, if there is one. A fresh
     *  server whose clock is merely wrong grows and plays smoothly, so it is kept. Not while paused or rewound. */
    void checkStalePlaylist(long now) {
        if (timeshifted || !everReady || readySince < 0 || now - readySince < 5_000) return;
        if (source + 1 >= order.size() || !player.isCurrentMediaItemLive()) return;
        Timeline t = player.getCurrentTimeline();
        if (t.isEmpty()) return;
        Timeline.Window w = t.getWindow(player.getCurrentMediaItemIndex(), new Timeline.Window());
        if (w.durationUs == C.TIME_UNSET) return;
        long endUs = w.positionInFirstPeriodUs + w.durationUs;
        if (staleEndUs < 0) { staleEndUs = endUs; staleAt = now; staleRebuf = rebufferCount; lastGrowAt = now; return; }
        if (now - staleAt < 12_000) return;
        boolean frozen = endUs <= staleEndUs, stalled = rebufferCount > staleRebuf;
        staleEndUs = endUs; staleAt = now; staleRebuf = rebufferCount;
        long clock = player.getCurrentLiveOffset(), window = liveEdgeOffsetMs();
        if (!frozen) lastGrowAt = now;
        // a batching relay's playlist stands still for one batch by design; longer than that (plus 90 s) it is dead
        if (batchedMs > 0L) frozen = lastGrowAt > 0 && now - lastGrowAt > batchedMs + 90_000L;
        if (window == C.TIME_UNSET || !(frozen || stalled)) return;
        if (batchedMs > 0L && frozen) { tech.kousozo.tahoetv.core.DiagLog.add("live", "server per batch tidak mengirim lagi (" + ((now - lastGrowAt) / 1000) + " dtk) → sumber berikutnya"); nextSource(); return; }
        boolean farBehind = window > Math.max(targetOffsetMs, 20_000) + (batchedMs > 0L ? appliedSkewMs : 0L) + 60_000;
        boolean oldPlaylist = clock != C.TIME_UNSET && clock - window - appliedSkewMs > 90_000; // later than at the start: falling behind
        if (!farBehind && !oldPlaylist) return;
        tech.kousozo.tahoetv.core.DiagLog.add("live", "sumber tak mengejar siaran (" + (window / 1000) + " dtk di belakang"
                + (oldPlaylist ? ", segmen terbaru " + ((clock - window) / 1000) + " dtk lalu" : "") + (frozen ? ", playlist tidak bertambah" : ", macet") + ") → sumber berikutnya");
        nextSource();
    }

    /** How late each server's broadcast clock (EXT-X-PROGRAM-DATE-TIME) runs behind real time, by host. Relays such as
     *  astatv (RCTI, MNCTV, GTV) stamp segments minutes late. ExoPlayer measures the latency target against that clock, so
     *  a 20 s target on a playlist 5 min "old" was clamped to the very newest segment: no buffer, a stall, the latency
     *  keeper jumping back to the edge every 30 s, a stall again, the picture looping (4.0.7 test builds). The phone app
     *  sets no target and played fine. Measured on the first timeline; the target is then shifted by it. */
    static final java.util.Map<String, Long> clockSkew = new java.util.concurrent.ConcurrentHashMap<>();
    long appliedSkewMs; boolean skewRetuned;

    static long skewOf(String url) { Long v = clockSkew.get(hostOf(url)); return v == null ? 0L : v; }
    static String hostOf(String url) { try { String h = Uri.parse(url).getHost(); return h == null ? "" : h; } catch (RuntimeException e) { return ""; } }

    void checkClockSkew() {
        if (player == null || source >= order.size()) return;
        Timeline t = player.getCurrentTimeline();
        if (t.isEmpty()) return;
        Timeline.Window w = t.getWindow(player.getCurrentMediaItemIndex(), new Timeline.Window());
        if (!w.isLive() || w.windowStartTimeMs == C.TIME_UNSET || w.durationUs == C.TIME_UNSET) return; // no broadcast clock: nothing to correct
        String url = order.get(source).getUrl();
        long endMs = w.windowStartTimeMs + w.durationUs / 1000;
        // the newest segment moved minutes at once (astatv: 75 segments every ~5 min): a batching relay, remembered
        if (lastWindowEndMs > 0 && endMs - lastWindowEndMs > 60_000L && endMs - lastWindowEndMs > batchedMs + 15_000L) {
            long period = endMs - lastWindowEndMs;
            setBatch(url, period);
            tech.kousozo.tahoetv.core.DiagLog.add("live", "playlist melompat " + (period / 1000) + " dtk sekaligus → server per batch");
            if (!timeshifted) { final int seq = tuneSeq; ui.post(() -> { if (seq == tuneSeq && player != null) play(false); }); }
        }
        lastWindowEndMs = endMs;
        if (everReady || skewRetuned || batchedMs > 0L || targetOffsetMs <= 0) return;
        long lag = Math.max(0L, w.getCurrentUnixTimeMs() - endMs);
        if (lag >= 60_000L && w.durationUs / 1000 >= lag + 330_000L) {
            // minutes late with a long window: a batching relay. Play a full batch behind until the real period is seen.
            setBatch(url, Math.max(300_000L, lag));
            skewRetuned = true;
            tech.kousozo.tahoetv.core.DiagLog.add("live", "segmen terbaru " + (lag / 1000) + " dtk lalu → server per batch");
            final int seq = tuneSeq;
            ui.post(() -> { if (seq == tuneSeq && player != null && !everReady) play(false); });
            return;
        }
        if (Math.abs(lag - appliedSkewMs) < 30_000L) return;
        clockSkew.put(hostOf(url), lag < 30_000L ? 0L : lag);
        skewRetuned = true;
        tech.kousozo.tahoetv.core.DiagLog.add("live", "jam server " + (lag / 1000) + " dtk terlambat → target latensi digeser");
        final int seq = tuneSeq;
        ui.post(() -> { if (seq == tuneSeq && player != null && !everReady) play(false); });
    }

    /** Relays that publish their playlist in batches (period in ms, by host), kept across restarts. */
    long batchedMs, lastWindowEndMs;
    long batchOf(String url) { return prefs.getLong("batch_" + hostOf(url), 0L); }
    void setBatch(String url, long periodMs) { batchedMs = periodMs; prefs.edit().putLong("batch_" + hostOf(url), Math.min(periodMs, 900_000L)).apply(); }

    /** Keeps the chosen latency true over time. ExoPlayer only steers the speed on streams with a broadcast clock, and a
     *  stall always pushes playback further behind; past the mode's slack (Realtime ~18 s, Standard ~30 s, Stable ~52 s
     *  behind) it jumps ahead again, through video already loaded (SmoothPlay.jumpMs). Never after the viewer paused or rewound. */
    void keepLatency(long now) {
        if (timeshifted || !everReady || targetOffsetMs <= 0 || batchedMs > 0L || player.getPlaybackState() != Player.STATE_READY || !player.isPlaying()) return;
        long off = liveEdgeOffsetMs();
        if (off == C.TIME_UNSET || now - lastDriftFix < 30_000) return;
        long slack = Math.max(10_000, targetOffsetMs / 2);
        long jump = off > targetOffsetMs + slack ? smooth.jumpMs(now, off, targetOffsetMs, player.getTotalBufferedDuration()) : 0L;
        if (jump > 0L) {
            lastDriftFix = now;
            tech.kousozo.tahoetv.core.DiagLog.add("live", "tertinggal " + (off / 1000) + " dtk dari siaran (target " + (targetOffsetMs / 1000) + ") → maju " + (jump / 1000) + " dtk");
            if (jump < player.getTotalBufferedDuration()) player.seekTo(player.getCurrentPosition() + jump); else player.seekToDefaultPosition();
        }
    }

    /** "● LIVE", or how far behind the live point we are (after a rewind or a pause). */
    String liveLabel() {
        String lang = TvViewer.get(this).getLanguage();
        if (player == null || !player.getPlayWhenReady()) return I18n.get(lang, "tv.live_paused"); // the pause icon is drawn next to it by the caller
        long off = liveEdgeOffsetMs();
        if (off == C.TIME_UNSET || off < targetOffsetMs + 20_000) return "● LIVE";
        long sec = Math.max(0, off - targetOffsetMs) / 1000; // the chosen latency is the normal cushion
        return sec >= 60 ? I18n.get(lang, "tv.live_min_sec_ago", String.valueOf(sec / 60), String.valueOf(sec % 60))
                : I18n.get(lang, "tv.live_sec_ago", String.valueOf(sec));
    }

    /** Long-press OK: this source plays a recording / old show. Skip it now and never start it first again.
     *  On a channel with nothing left to play, long-press OK is the undo: every source marked this way comes back. */
    void flagRecording() {
        if (index < 0) return;
        String lang = TvViewer.get(this).getLanguage();
        if (source >= order.size()) {
            LocalTv.Entry e = list.get(index);
            List<M3u.Channel> all = new ArrayList<>(); all.add(e.getChannel()); all.addAll(e.getAlternates());
            int n = SourceHealth.unbanAll(all);
            Toast.makeText(this, n > 0 ? I18n.get(lang, "tv.live_restored_fmt", String.valueOf(n)) : I18n.get(lang, "tv.live_no_marked"), Toast.LENGTH_SHORT).show();
            if (n > 0) tune(index);
            return;
        }
        if (OfficialPlayer.isPage(order.get(source).getUrl())) return; // the broadcaster's own player is always the live channel
        sawRecording = true;
        SourceHealth.ban(order.get(source).getUrl());
        tech.kousozo.tahoetv.core.DiagLog.add("live", "ditandai bukan live: " + order.get(source).getUrl());
        Toast.makeText(this, I18n.get(lang, "tv.live_skipped_not_live"), Toast.LENGTH_SHORT).show();
        nextSource();
    }

    void nextSource() { if (source < order.size()) SourceHealth.report(order.get(source).getUrl(), false); source++; play(); }

    /** The latency the player's buffer sizes were built for: they are fixed when the player is made. */
    tech.kousozo.tahoetv.core.PlayPrefs.Latency builtLatency;

    /** RAM-sized cap, scaled by the chosen latency so each mode keeps its promise: Stable holds 1.5x (its 40 s+ buffer
     *  fits a high-bitrate stream), Realtime 0.75x (it only ever buffers up to ~8 s behind live). */
    int bufferCapBytes(tech.kousozo.tahoetv.core.PlayPrefs.Latency lat) {
        float k = lat == tech.kousozo.tahoetv.core.PlayPrefs.Latency.Stable ? 1.5f : lat == tech.kousozo.tahoetv.core.PlayPrefs.Latency.Low ? 0.75f : 1f;
        if (Cfg.tiny(this)) return (int) (8 * 1024 * 1024 * k);
        android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        long total = 0;
        if (am != null) { android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo(); am.getMemoryInfo(mi); total = mi.totalMem; }
        long cap = (long) ((total > 0 ? total / 32 : 32L * 1024 * 1024) * k);
        // The buffer lives on the Java heap, whose limit is far below the RAM (256 MB on a 1.4 GB Toshiba): keep it to a
        // sixth of that limit, so Home, the guide and the logos still fit beside it (that TV ran out at 254/256 MB, v4.0.7).
        cap = Math.min(cap, Runtime.getRuntime().maxMemory() / 6);
        long floor = Math.min(16L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 6); // the floor never breaks the heap share
        return (int) Math.max(floor, Math.min(144L * 1024 * 1024, cap));
    }

    volatile boolean everReady; int retries;

    /** Learns what this connection carries and steers the player by it (shared with the phone). */
    tech.kousozo.tahoetv.core.SmoothPlay smooth;
    private boolean tightNow, zapped = true; private long bufferedSeen;

    /** The video now being fetched: after a stall that can be a heavier one than the picture on screen. */
    private int loadingBitrate;
    /** While the picture stands still, not after it: waiting for a heavy piece to arrive is what makes a stall long. */
    private final Runnable stallWatch = new Runnable() { @Override public void run() {
        if (player == null || bufferingSince < 0 || !everReady) return;
        ui.postDelayed(this, tech.kousozo.tahoetv.core.SmoothPlay.AGAIN_MS);
        if (player.getPlayWhenReady()) onRebuffered();
    }};

    void onRebuffered() {
        long now = System.currentTimeMillis();
        if (player == null || timeshifted || now - lastDriftFix < 10_000) return; // our own jump, not a slow connection
        Format f = player.getVideoFormat();
        int playing = Math.max(loadingBitrate, f == null ? 0 : f.bitrate);
        tech.kousozo.tahoetv.core.SmoothPlay.Step step = smooth.stalled(now, playing, bwMeter.getBitrateEstimate(), videoBitrate(false) < playing,
                list.get(index) != ONCE_CHANNEL && source + 1 < order.size());
        prefs.edit().putString("smooth", smooth.save()).putLong("bw_estimate", bwMeter.getBitrateEstimate()).apply();
        if (step == tech.kousozo.tahoetv.core.SmoothPlay.Step.Lighter) {
            if (player.getPlaybackState() == Player.STATE_BUFFERING) { player.stop(); player.prepare(); } // drop the heavy piece, go on from here in the lighter quality
            tech.kousozo.tahoetv.core.DiagLog.add("live", "buffering berulang → kualitas diturunkan ke ≤ " + (smooth.getBitrateCap() / 1000) + " kbps");
        } else if (step == tech.kousozo.tahoetv.core.SmoothPlay.Step.NextSource) {
            tech.kousozo.tahoetv.core.DiagLog.add("live", "buffering berulang, hanya satu kualitas → sumber berikutnya");
            source++; play(); // it works, just too heavy for this connection: not reported as broken
        }
    }

    /** The stream's best (or lightest) video bitrate; unknown = 0 (or no lighter one). */
    private int videoBitrate(boolean best) {
        int top = 0, low = Integer.MAX_VALUE;
        for (androidx.media3.common.Tracks.Group g : player.getCurrentTracks().getGroups()) if (g.getType() == C.TRACK_TYPE_VIDEO)
            for (int i = 0; i < g.length; i++) { int b = g.getTrackFormat(i).bitrate; if (b > 0 && g.isTrackSupported(i)) { top = Math.max(top, b); low = Math.min(low, b); } }
        return best ? top : low;
    }

    /** Every 2 s from the watchdog: a little slower while the buffer is nearly empty, the quality back up after a calm stretch. */
    private void smoothTick(long now) {
        if (timeshifted || !everReady || !player.isPlaying() || Channel000.offsetMs(order.get(source).getUrl()) > 0) { setSpeed(1f); return; }
        Timeline tl = player.getCurrentTimeline();
        if (!tl.isEmpty() && player.isCurrentMediaItemLive()) smooth.window(tl.getWindow(player.getCurrentMediaItemIndex(), new Timeline.Window()).getDurationMs());
        if (smooth.tick(now, player.getTotalBufferedDuration(), bwMeter.getBitrateEstimate(), videoBitrate(true), tightNow || !(player.isCurrentMediaItemLive() || player.getDuration() == C.TIME_UNSET))) {
            tech.kousozo.tahoetv.core.DiagLog.add("live", "jaringan lancar lagi → kualitas " + (smooth.getBitrateCap() > 0 ? "≤ " + (smooth.getBitrateCap() / 1000) + " kbps" : "penuh"));
        }
        setSpeed(smooth.getSpeed());
    }
    private void setSpeed(float v) { if (player.getPlaybackParameters().speed != v) player.setPlaybackSpeed(v); }

    /** A source that already played and then errors or freezes reconnects and carries on from the same spot
     *  (seeking to the "default position" here used to jump ~15 s back); only a source that never played, or keeps
     *  failing, moves to the backup. */
    void recover() {
        if (!everReady || retries >= 4) { nextSource(); return; }
        retries++; stuckSince = System.currentTimeMillis(); lastPos = -1; readySince = -1L;
        loading.setText(""); loading.setVisibility(View.VISIBLE);
        final int seq = tuneSeq, src = source;
        ui.postDelayed(() -> { if (player == null || isFinishing() || seq != tuneSeq || src != source) return; // another channel or source since
            if (parked) return; // hidden and stopped on purpose: onStart reconnects
            // frozen while "buffering"/"ready" (e.g. after Wi-Fi came back): prepare() alone is a no-op there, so every retry
            // did nothing until the source was given up; stop() first makes it a real reconnect, like pressing Try again
            boolean live = player.isCurrentMediaItemLive();
            if (player.getPlaybackState() != Player.STATE_IDLE) player.stop();
            if (live && !timeshifted) player.seekToDefaultPosition(); // back to live, not the old spot: the same seconds again looked like a loop
            player.prepare(); player.play(); tech.kousozo.tahoetv.core.SourceHealth.yieldToPlayback = true; }, 1000L * retries); // 1, 2, 3, 4 s; closed in the meantime: the player is gone (NPE in v4.0.6)
    }

    long lastPos = -1, stuckSince;

    private List<Epg.Programme> onceSeen;
    private Epg.Programme onceOn;
    /** Follows channel 000's schedule while the player is open: its guide row, and the banner when that is up. */
    void onceGuide() {
        if (!started) return;
        Channel000.guide(null);
        List<Epg.Programme> now = tech.kousozo.tahoetv.core.OnceGuide.INSTANCE.getRows();
        Instant t = Instant.now();
        Epg.Programme p = null;
        for (Epg.Programme q : now) if (!q.getStart().isAfter(t) && q.getStop().isAfter(t)) { p = q; break; }
        if ((now == onceSeen && java.util.Objects.equals(p, onceOn)) || list.isEmpty() || isFinishing() || isDestroyed()) return;
        onceSeen = now; onceOn = p;
        if (list.get(0) == ONCE_CHANNEL) refreshRow(0, null);
        if (onceTuned() && osd.getAlpha() > 0) showBanner();
    }

    /** Never started in 20 s, or picture frozen for 12 s → next source. */
    final Runnable watchdog = new Runnable() { @Override public void run() {
        onceGuide();
        if (player != null && songs == null && index >= 0 && source < streams().size() && !parked) { // parked: stopped on purpose, nothing to watch
            long now = System.currentTimeMillis(), pos = player.getCurrentPosition();
            boolean moving = player.isPlaying() && pos != lastPos;
            int state = player.getPlaybackState();
            // paused on purpose, or paused for the adzan (audio focus), isn't stuck
            if (moving || !player.getPlayWhenReady() || player.getPlaybackSuppressionReason() != Player.PLAYBACK_SUPPRESSION_REASON_NONE) { lastPos = pos; stuckSince = now; }
            if (moving && readySince > 0 && now - readySince > 60_000) { retries = 0; silentRestarts = 0; } // a minute of picture: the next hiccup gets the full budget again
            checkStalePlaylist(now);
            if (player != null && source < order.size()) { keepLatency(now); smoothTick(now); }
            if (player == null) return;
            long got = player.getBufferedPosition(); // still loading, only slowly: a reconnect would throw that away
            if (state == Player.STATE_BUFFERING && got > bufferedSeen && bufferingSince > 0 && now - bufferingSince < 60_000) stuckSince = now;
            bufferedSeen = got;
            if (!everReady && now - sourceStarted > (index >= 0 && index < list.size() && list.get(index) == ONCE_CHANNEL ? 60_000 : 20_000)) { tech.kousozo.tahoetv.core.DiagLog.add("live", "tidak mulai dalam 20 dtk → sumber berikutnya"); nextSource(); }
            // Buffering is ExoPlayer's job: give it 20 s. "Ready" but the picture not moving for 12 s = frozen.
            else if (lastPos >= 0 && now - stuckSince > (state == Player.STATE_BUFFERING ? 20_000 : 12_000)) { tech.kousozo.tahoetv.core.DiagLog.add("live", "gambar macet → sambung ulang"); recover(); }
        }
        ui.postDelayed(this, assDocument != null ? 250 : 2000);
        if (assDocument != null) refreshAssCue();
    }};

    // ------------------------------------------------------------------ banner + list

    final Runnable hideBanner = () -> { if (bStatus.getVisibility() != View.VISIBLE) { osd.animate().alpha(0).setDuration(Ui.fade(this, Ui.MED)).start(); if (this.ctrlFocus >= 0) setCtrlFocus(-1); } };

    // ------------------------------------------------------------------ Channel 000's songs

    android.webkit.WebView songs;
    static String songSkip = ""; // the song on air that YouTube won't play here
    static boolean songsUp; static int songsBad; // two failures and never a song: this TV's WebView is too old for YouTube

    /** Songs play in YouTube's own player, in our page (website/public/channel/music.html), which follows the schedule by
     *  itself and names the song under the picture. It stays up from song to song; if it can't open, the ONCE loop. */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    void songs() {
        ui.removeCallbacks(c000Next); ui.removeCallbacks(c000Wait); ui.removeCallbacks(showThird); hideThird();
        long left = Channel000.remainingMs();
        if (left > 0) ui.postDelayed(c000Next, left + 1500);
        if (songs != null) return;
        M3u.Channel on = Channel000.program();
        if ((!songsUp && songsBad > 1) || (on != null && on.getUrl().equals(songSkip))) { source = 1; play(false); return; }
        player.stop(); player.clearMediaItems(); player.setPlayWhenReady(true);
        everReady = true; readySince = -1L; timeshifted = false; playedThisTune = true;
        loading.setVisibility(View.GONE); bStatus.setVisibility(View.GONE); hideSlate();
        try {
            android.webkit.WebView w = new android.webkit.WebView(this);
            w.setBackgroundColor(Color.BLACK); w.setFocusable(false); w.setFocusableInTouchMode(false);
            w.getSettings().setJavaScriptEnabled(true); w.getSettings().setDomStorageEnabled(true);
            w.getSettings().setMediaPlaybackRequiresUserGesture(false);
            w.setWebViewClient(new android.webkit.WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v, android.webkit.WebResourceRequest r) { return r.isForMainFrame(); } // a TV has no use for links out
                @Override public void onReceivedError(android.webkit.WebView v, android.webkit.WebResourceRequest r, android.webkit.WebResourceError e) { if (r.isForMainFrame()) songsFailed(v); }
                @Override public void onReceivedHttpError(android.webkit.WebView v, android.webkit.WebResourceRequest r, android.webkit.WebResourceResponse e) { if (r.isForMainFrame()) songsFailed(v); }
                @Override public boolean onRenderProcessGone(android.webkit.WebView v, android.webkit.RenderProcessGoneDetail d) { songsFailed(v); return true; }
            });
            w.setWebChromeClient(new android.webkit.WebChromeClient() {
                @Override public void onReceivedTitle(android.webkit.WebView v, String t) { if ("once:up".equals(t)) songsUp = true; else if ("once:skip".equals(t)) songsFailed(v); else if ("once:fail".equals(t)) { songsBad++; songsFailed(v); } }
                @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); } // not the grey play sign
            });
            songs = w;
            surfaceRoot.addView(w, 1, new FrameLayout.LayoutParams(-1, -1)); // over the video, under everything else
            w.loadUrl(tech.kousozo.tahoetv.core.ControlPlane.INSTANCE.getBaseUrl().replaceAll("/+$", "") + "/channel/music.html?lang=" + TvViewer.get(this).getLanguage());
        } catch (RuntimeException e) { songsBad++; songsFailed(songs); } // no WebView on this TV
    }
    void songsFailed(android.webkit.WebView w) {
        ui.post(() -> {
            if (w != songs || isFinishing()) return;
            tech.kousozo.tahoetv.core.DiagLog.add("live", "pemutar lagu 000 gagal → putaran ONCE");
            M3u.Channel on = Channel000.program(); songSkip = on == null ? "" : on.getUrl();
            closeSongs(); source = 1; play(false);
        });
    }
    void closeSongs() {
        android.webkit.WebView w = songs; songs = null;
        officialUrl = ""; ui.removeCallbacks(officialWatch);
        if (w == null) return;
        surfaceRoot.removeView(w); w.destroy();
    }

    // ------------------------------------------------------------------ the broadcaster's own web player

    /** The page [songs] shows when it is a channel's official player; "" for channel 000's songs. */
    String officialUrl = "";
    private String officialTime = ""; private long officialMovedAt; private boolean officialPlayed;

    /** Sources first tried here whose licence server said no: they wait behind the official player for a week. */
    private java.util.Set<String> refused() {
        if (System.currentTimeMillis() - prefs.getLong("refused_at", 0L) > 7 * 86_400_000L) return new java.util.HashSet<>();
        return new java.util.HashSet<>(prefs.getStringSet("refused", new java.util.HashSet<>()));
    }
    private void refuse() {
        if (source >= order.size() || !order.get(source).getLicensed()) return;
        java.util.Set<String> s = refused();
        android.content.SharedPreferences.Editor ed = prefs.edit();
        if (s.isEmpty()) ed.putLong("refused_at", System.currentTimeMillis());
        s.add(order.get(source).getUrl());
        ed.putStringSet("refused", s).apply();
    }
    private List<M3u.Channel> withOfficial(LocalTv.Entry e, List<M3u.Channel> ranked) { return OfficialPlayer.place(e.getName(), ranked, refused()); }

    /** Plays the channel in its broadcaster's own web player, adverts and all. The page is asked every 2 s whether the
     *  picture moves: 40 s without one is a failed source like any other. */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    void official(String url) {
        if (songs != null && url.equals(officialUrl)) return;
        closeSongs();
        player.stop(); player.clearMediaItems(); player.setPlayWhenReady(true); // keeps the sound's turn: pauses for the adzan like a stream
        everReady = false; readySince = -1L; timeshifted = false; retries = 0;
        loading.channel(list.get(index).getChannel().getLogo(), list.get(index).getName());
        loading.setText(""); loading.setVisibility(View.VISIBLE);
        tech.kousozo.tahoetv.core.DiagLog.add("live", list.get(index).getName() + " pemutar resmi " + url + " · " + Lean.mem());
        try {
            android.webkit.WebView w = new android.webkit.WebView(this);
            w.setBackgroundColor(Color.BLACK); w.setFocusable(false); w.setFocusableInTouchMode(false);
            android.webkit.WebSettings ws = w.getSettings();
            ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true); ws.setMediaPlaybackRequiresUserGesture(false);
            ws.setUseWideViewPort(true); ws.setLoadWithOverviewMode(true); ws.setAllowFileAccess(false); ws.setAllowContentAccess(false);
            w.setWebViewClient(new android.webkit.WebViewClient() {
                private boolean best;
                @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v, android.webkit.WebResourceRequest r) { return r.isForMainFrame(); } // the player, never another page
                @Override public void onPageStarted(android.webkit.WebView v, String u, Bitmap icon) { v.evaluateJavascript(OfficialPlayer.BEST_JS, null); }
                @Override public void onLoadResource(android.webkit.WebView v, String u) { if (!best && u.contains("detikVideo")) { best = true; v.evaluateJavascript(OfficialPlayer.BEST_JS, null); } } // the page is there, its player not yet
                @Override public void onPageFinished(android.webkit.WebView v, String u) { v.evaluateJavascript(OfficialPlayer.FIT_JS, null); }
                @Override public void onReceivedError(android.webkit.WebView v, android.webkit.WebResourceRequest r, android.webkit.WebResourceError e) { if (r.isForMainFrame()) officialFailed(v, "galat " + e.getErrorCode()); }
                @Override public void onReceivedHttpError(android.webkit.WebView v, android.webkit.WebResourceRequest r, android.webkit.WebResourceResponse e) { if (r.isForMainFrame()) officialFailed(v, "HTTP " + e.getStatusCode()); }
                @Override public boolean onRenderProcessGone(android.webkit.WebView v, android.webkit.RenderProcessGoneDetail d) { officialFailed(v, "proses web berhenti"); return true; }
            });
            w.setWebChromeClient(new android.webkit.WebChromeClient() {
                @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); }
            });
            songs = w; officialUrl = url; officialTime = ""; officialPlayed = false; officialMovedAt = System.currentTimeMillis();
            surfaceRoot.addView(w, 1, new FrameLayout.LayoutParams(-1, -1)); // over the video, under everything else
            w.loadUrl(url);
            ui.postDelayed(officialWatch, 2_000);
        } catch (RuntimeException e) { closeSongs(); nextSource(); } // no WebView on this TV
    }
    final Runnable officialWatch = new Runnable() { @Override public void run() {
        final android.webkit.WebView w = songs;
        if (w == null || officialUrl.isEmpty() || isFinishing()) return;
        ui.postDelayed(this, 2_000);
        w.evaluateJavascript(OfficialPlayer.WATCH_JS, raw -> {
            if (w != songs || isFinishing()) return;
            String t = raw == null ? "" : raw.replace("\"", "");
            long now = System.currentTimeMillis();
            boolean moving = !t.isEmpty() && !t.equals("null") && !t.equals(officialTime);
            if (moving || !player.getPlayWhenReady()) officialMovedAt = now;
            officialTime = t;
            if (moving && !officialPlayed) {
                officialPlayed = true; everReady = true; playedThisTune = true; readySince = now;
                loading.setVisibility(View.GONE); bStatus.setVisibility(View.GONE); hideSlate(); slateRetries = 0;
                SourceHealth.report(officialUrl, true);
                tech.kousozo.tahoetv.core.DiagLog.add("live", "pemutar resmi jalan · " + Lean.mem());
            }
            if (now - officialMovedAt > 40_000L) officialFailed(w, "gambar tidak jalan");
        });
    } };
    void officialFailed(android.webkit.WebView w, String why) {
        ui.post(() -> {
            if (w != songs || officialUrl.isEmpty() || isFinishing()) return;
            tech.kousozo.tahoetv.core.DiagLog.add("live", "pemutar resmi gagal (" + why + ") → sumber berikutnya");
            closeSongs(); nextSource();
        });
    }

    /** The phone's rule for a failed segment or playlist: 0.5 s, 1 s, 1.5 s … eight times once the channel plays. An
     *  answer that says no (403, 404) is not asked again, and a source that never started gets two more tries: the next
     *  one is up in seconds instead of half a minute. */
    private class QuickRetry extends androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy {
        QuickRetry() { super(8); }
        @Override public long getRetryDelayMsFor(LoadErrorInfo info) {
            java.io.IOException e = info.exception;
            if (e instanceof androidx.media3.common.ParserException || (!everReady && info.errorCount > 2)) return C.TIME_UNSET;
            for (Throwable t = e; t != null; t = t.getCause()) if (t instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                int code = ((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) t).responseCode;
                if (code >= 400 && code < 500 && code != 408 && code != 429) return C.TIME_UNSET;
            }
            return Math.min(500L * info.errorCount, 2_500L);
        }
    }

    // ------------------------------------------------------------------ Channel 000's lower third

    /** What is on 000 and who it is courtesy of, once the banner is gone and then every 10 minutes. */
    LinearLayout third; TextView tNow, tTitle, tSource;
    final Runnable hideThird = () -> { hideThird(); thirdIn(600_000); };
    final Runnable showThird = this::showThird;
    /** The ONCE loop and the channel's own stream have their branding in the picture. */
    static boolean branded(String url) { return ONCE_URL.equals(url) || String.valueOf(url).endsWith("/channel000/live.m3u8"); }
    void showThird() {
        if (isFinishing() || !started || index < 0 || index >= list.size() || list.get(index) != ONCE_CHANNEL) return;
        String title = Channel000.programTitle(), from = Channel000.programSource();
        if (songs != null || title.isEmpty() || source >= order.size() || branded(order.get(source).getUrl())) return; // the ONCE loop
        if (!everReady || guide.getVisibility() == View.VISIBLE || slate.getVisibility() == View.VISIBLE || osdShown() || (band != null && band.getAlpha() > 0.05f)) { thirdIn(3_000); return; }
        String lang = TvViewer.get(this).getLanguage();
        tNow.setText((Channel000.programLive() ? "LIVE  ·  " : "") + I18n.get(lang, "tv.third_now"));
        tTitle.setText(title);
        tSource.setText(I18n.get(lang, "tv.third_source", from)); tSource.setVisibility(from.isEmpty() ? View.GONE : View.VISIBLE);
        third.setTranslationX(dp(-24)); third.animate().alpha(1).translationX(0).setDuration(Ui.fade(this, Ui.MED)).start();
        ui.postDelayed(hideThird, 12_000);
    }
    void thirdIn(long ms) { ui.removeCallbacks(showThird); ui.postDelayed(showThird, ms); }
    void hideThird() { ui.removeCallbacks(hideThird); third.animate().alpha(0).setDuration(Ui.fade(this, Ui.MED)).start(); }

    /** ONCE's logo and the clock in the corner of channel 000's films, whenever nothing else is up. Never over YouTube's
     *  player, whose page has its own bar. */
    LinearLayout bug; android.widget.ImageView bugLogo; TextView bugClock; String bugShown = "";
    final Runnable bugTick = this::bugTick;
    void bugTick() {
        if (isFinishing() || !started) return;
        boolean on = index >= 0 && index < list.size() && list.get(index) == ONCE_CHANNEL && songs == null && everReady && !Channel000.programTitle().isEmpty()
                && source < order.size() && !branded(order.get(source).getUrl())
                && guide.getVisibility() != View.VISIBLE && slate.getVisibility() != View.VISIBLE && !osdShown() && (band == null || band.getAlpha() <= 0.05f);
        if (on) {
            bugClock.setText(hm().format(java.time.Instant.now()));
            String url = Channel000.logo();
            if (!url.equals(bugShown)) {
                bugShown = url; bugLogo.setImageResource(R.mipmap.ic_launcher);
                Logos.fetchAsync(url, b -> { if (url.equals(bugShown)) bugLogo.setImageBitmap(b); });
            }
        }
        else bugShown = ""; // a logo that failed to load is asked for again next time
        bug.setVisibility(on ? View.VISIBLE : View.GONE);
        ui.postDelayed(bugTick, 1_000);
    }
    LinearLayout buildBug() {
        LinearLayout box = new LinearLayout(this); box.setGravity(Gravity.CENTER_VERTICAL); box.setAlpha(0.85f); box.setVisibility(View.GONE);
        bugLogo = new android.widget.ImageView(this); bugLogo.setImageResource(R.mipmap.ic_launcher); bugLogo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams((int) dp(44), (int) dp(30)); il.setMarginEnd((int) dp(10)); box.addView(bugLogo, il);
        bugClock = Ui.text(this, Ui.HEADLINE, 700, Color.WHITE); bugClock.setShadowLayer(dp(4), 0, dp(1), 0xFF000000); box.addView(bugClock);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        lp.setMarginEnd((int) dp(Ui.SAFE_SIDE)); lp.topMargin = (int) dp(28); box.setLayoutParams(lp);
        return box;
    }

    LinearLayout buildThird() {
        LinearLayout box = new LinearLayout(this);
        box.setBackground(Ui.solidRound(0xD90D1514, dp(12)));
        box.setPadding((int) dp(14), (int) dp(12), (int) dp(24), (int) dp(12));
        View bar = new View(this); bar.setBackground(Ui.solidRound(Ui.ACCENT, dp(2)));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams((int) dp(4), -1); bl.setMarginEnd((int) dp(14));
        box.addView(bar, bl);
        LinearLayout text = new LinearLayout(this); text.setOrientation(LinearLayout.VERTICAL);
        tNow = Ui.text(this, Ui.CAPTION, 700, Ui.ACCENT); tTitle = Ui.text(this, Ui.HEADLINE, 700, Ui.TEXT); tSource = Ui.text(this, Ui.CAPTION, 500, Ui.TEXT_2);
        for (TextView t : new TextView[]{tNow, tTitle, tSource}) { t.setMaxWidth((int) dp(560)); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setSingleLine(true); text.addView(t); }
        box.addView(text);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        lp.setMarginStart((int) dp(Ui.SAFE_SIDE)); lp.bottomMargin = (int) dp(48);
        box.setLayoutParams(lp); box.setAlpha(0);
        return box;
    }

    void dismissBanner() {
        ui.removeCallbacks(hideBanner);
        if (osd != null) osd.animate().alpha(0).setDuration(Ui.fade(this, Ui.MED)).start();
        if (ctrlFocus >= 0) setCtrlFocus(-1);
    }

    // ------------------------------------------------------------------ Classic TV (simple) band

    /** Classic TV layout: one big band at the bottom, number + name + what's on, and the CH+/CH− keys spelled out. */
    boolean simple;
    LinearLayout band;
    TextView sNum, sName, sNow;
    FrameLayout sTrack; View sFill;
    final Runnable hideBand = () -> { if (band != null) band.animate().alpha(0).setDuration(Ui.fade(this, Ui.MED)).start(); };

    LinearLayout buildBand() {
        S = getResources().getDisplayMetrics().widthPixels / 1920f;
        String lang = TvViewer.get(this).getLanguage();
        LinearLayout b = new LinearLayout(this); b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(px(80), px(40), px(80), px(56));
        b.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xF2000000, 0xCC000000, 0x00000000}));
        sNum = otv("", 72, 700, Ui.ON_PRIMARY); sNum.setGravity(Gravity.CENTER);
        sNum.setPadding(px(28), px(10), px(28), px(10)); sNum.setBackground(obox(Ui.PRIMARY, Ui.R_CARD));
        b.addView(sNum);
        LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
        sName = otv("", 72, 700, 0xFFFFFFFF);
        sNow = otv("", 38, 500, 0xE6FFFFFF);
        mid.addView(sName); LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2); nl.topMargin = px(8); mid.addView(sNow, nl);
        // a thin "how far into the programme" line, inside the band: one layer, nothing stacked over it
        sTrack = new FrameLayout(this); sTrack.setBackground(obox(0x33FFFFFF, 3));
        sFill = new View(this); sFill.setBackground(obox(Ui.ACCENT, 3));
        sTrack.addView(sFill, new FrameLayout.LayoutParams(0, -1));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(px(720), px(6)); tl.topMargin = px(16); mid.addView(sTrack, tl);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(0, -2, 1); ml.setMarginStart(px(40)); b.addView(mid, ml);
        LinearLayout keys = new LinearLayout(this); keys.setOrientation(LinearLayout.VERTICAL); keys.setGravity(Gravity.START);
        keys.addView(otv("▲  " + I18n.get(lang, "tv.simple_ch_up"), 36, 600, 0xFFFFFFFF));
        TextView dn = otv("▼  " + I18n.get(lang, "tv.simple_ch_down"), 36, 600, 0xFFFFFFFF);
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2); kl.topMargin = px(10); keys.addView(dn, kl);
        TextView ok = otv("OK  " + I18n.get(lang, "tv.simple_list"), 28, 500, 0xB3FFFFFF);
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-2, -2); ol.topMargin = px(10); keys.addView(ok, ol);
        b.addView(keys);
        b.setAlpha(0);
        return b;
    }

    void showBand() {
        if (index < 0 || band == null) return;
        LocalTv.Entry e = list.get(index);
        sNum.setText(String.valueOf(index == 0 ? 0 : index));
        sName.setText(e.getName());
        Instant now = Instant.now();
        List<Epg.Programme> s = Epg.of(epg).schedule(e.getName(), now, e.getChannel().getTvgId());
        Epg.Programme p = !s.isEmpty() && !s.get(0).getStart().isAfter(now) ? s.get(0) : null;
        DateTimeFormatter fmt = hm();
        sNow.setText(p != null ? fmt.format(p.getStart()) + "–" + fmt.format(p.getStop()) + "   " + p.getTitle()
                : OnboardingText.INSTANCE.category(TvViewer.get(this).getLanguage(), e.getCategory()));
        float f = p == null ? 0 : Math.max(0, Math.min(1, (now.getEpochSecond() - p.getStart().getEpochSecond()) / (float) Math.max(1, p.getStop().getEpochSecond() - p.getStart().getEpochSecond())));
        sTrack.setVisibility(p == null ? View.GONE : View.VISIBLE);
        sFill.getLayoutParams().width = (int) (px(720) * f); sFill.requestLayout();
        band.animate().cancel(); band.setAlpha(1);
        ui.removeCallbacks(hideBand); ui.postDelayed(hideBand, 8000);
    }

    boolean onceTuned() { return index >= 0 && index < list.size() && list.get(index) == ONCE_CHANNEL; }

    void showBanner() {
        if (third.getAlpha() > 0) { hideThird(); thirdIn(600_000); } // the banner takes its place
        if (simple) { showBand(); return; }
        if (index < 0) return;
        String lang = TvViewer.get(this).getLanguage();
        LocalTv.Entry e = list.get(index);
        bNum.setText(String.format(java.util.Locale.ROOT, index == 0 ? "%03d" : "%02d", index));
        bName.setText(e.getName());
        // the box was staying as narrow as the previous, shorter name ("The In…"): give it the width this name needs
        bName.setMinWidth(Math.min(px(1100), (int) Math.ceil(bName.getPaint().measureText(e.getName())) + px(8)));
        bName.requestLayout(); if (bName.getParent() instanceof View) ((View) bName.getParent()).requestLayout();
        int sources = 1 + e.getAlternates().size();
        String catLbl = OnboardingText.INSTANCE.category(lang, e.getCategory());
        bMeta.setText(catLbl
                + (sources > 1 ? "  ·  " + I18n.get(lang, "tv.live_sources_fmt", String.valueOf(sources)) : "")
                + (e.getNear() ? "  ·  " + I18n.get(lang, "ch.near_badge") : ""));
        bCat.setText(catLbl);
        boolean paused = player == null || !player.getPlayWhenReady();
        bOffset.setText(paused ? Ui.iconText(bOffset, R.drawable.ic_pause, 0xCCFFFFFF, liveLabel()) : liveLabel());
        if (pauseBtn != null) pauseBtn.setText(I18n.get(lang, player != null && !player.getPlayWhenReady() ? "tv.po_play" : "tv.po_pause"));
        buildUpNext();
        Ui.bindLogo(e.getChannel().getLogo(), logo, logoText, e.getName());
        Instant now = Instant.now();
        List<Epg.Programme> s = Epg.of(epg).schedule(e.getName(), now, e.getChannel().getTvgId());
        Epg.Programme p = !s.isEmpty() && !s.get(0).getStart().isAfter(now) ? s.get(0) : null;
        Epg.Programme n = s.size() > (p != null ? 1 : 0) ? s.get(p != null ? 1 : 0) : null;
        DateTimeFormatter fmt = hm();
        bMeta.setText(p != null ? p.getTitle() + "  ·  " + fmt.format(p.getStart()) + "–" + fmt.format(p.getStop()) : catLbl);
        bNowTime.setText(p != null ? fmt.format(p.getStart()) + " – " + fmt.format(p.getStop()) : I18n.get(lang, "tv.live_now_lbl"));
        bNow.setText(p != null ? p.getTitle() : epg == null ? I18n.get(lang, "tv.guide_loading_sched") : I18n.get(lang, "tv.guide_no_sched"));
        ((View) bNext.getParent()).setVisibility(n != null ? View.VISIBLE : View.GONE);
        if (n != null) { bNextTime.setText(fmt.format(n.getStart()) + " – " + fmt.format(n.getStop())); bNext.setText(n.getTitle()); }
        float f = p == null ? 0 : Math.max(0, Math.min(1, (now.getEpochSecond() - p.getStart().getEpochSecond()) / (float) Math.max(1, p.getStop().getEpochSecond() - p.getStart().getEpochSecond())));
        progressTrack.post(() -> { progress.getLayoutParams().width = (int) (progressTrack.getWidth() * f); progress.requestLayout(); });
        tick();
        osd.animate().cancel(); osd.setAlpha(1);
        ui.removeCallbacks(hideBanner); ui.postDelayed(hideBanner, 6000);
    }

    /** Clock + date (top right). */
    void tick() {
        tech.kousozo.tahoetv.core.Viewer tv = TvViewer.get(this);
        Locale loc = Locale.forLanguageTag(tv.getLanguage());
        java.util.TimeZone tz = java.util.TimeZone.getTimeZone(tv.getZone().getId());
        java.util.Date d = new java.util.Date();
        java.text.SimpleDateFormat dfDay = new java.text.SimpleDateFormat("EEEE", loc);
        dfDay.setTimeZone(tz);
        java.text.SimpleDateFormat dfTime = new java.text.SimpleDateFormat(Acct.clockPattern(this, false), loc);
        dfTime.setTimeZone(tz);
        tDay.setText(dfDay.format(d));
        tTime.setText(dfTime.format(d));
        if (bClock != null) bClock.setText(dfTime.format(d));
    }

    TextView pill(String text, int bg, int fg) {
        TextView t = Ui.text(this, Ui.CAPTION, 700, fg);
        t.setText(text); t.setShadowLayer(0, 0, 0, 0); t.setLetterSpacing(0.06f);
        t.setPadding((int) dp(10), (int) dp(4), (int) dp(10), (int) dp(4));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(bg); g.setCornerRadius(dp(8)); t.setBackground(g);
        return t;
    }

    /** One schedule line: time in a glass pill, then the title. */
    LinearLayout scheduleRow(TextView time, TextView title) {
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
        time.setPadding((int) dp(12), (int) dp(6), (int) dp(12), (int) dp(6));
        time.setBackground(new GlassDrawable(dp(10), 0x33FFFFFF, dp(1)));
        r.addView(time, new LinearLayout.LayoutParams((int) dp(150), -2));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1); tl.leftMargin = (int) dp(16);
        r.addView(title, tl);
        return r;
    }

    float S = 1f; // the Figma frame is 1920 wide; px() scales from it
    static final float B = 1.15f; // TV viewing distance: text is drawn a little larger than the design
    TextView bOffset, bClock, pauseBtn;
    LinearLayout upNext;

    int px(float v) { return Math.round(v * S); }

    TextView otv(String text, float sizePx, int wght, int color) {
        TextView t = new TextView(this);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sizePx * S * Ui.pageScale(this) * (sizePx >= 40 ? 1.08f : B));
        t.setTypeface(Ui.font(this, wght)); t.setTextColor(color); t.setText(text);
        t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setIncludeFontPadding(false);
        return t;
    }

    android.graphics.drawable.GradientDrawable obox(int fill, float radiusPx) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(fill); g.setCornerRadius(px(radiusPx)); return g;
    }

    /** Control pill under the progress bar: white when [primary], otherwise glass. Touch works; the remote keeps its own keys. */
    TextView controlPill(String label, boolean primary, Runnable action) {
        TextView t = otv(label, 21, 500, primary ? Ui.ON_PRIMARY : 0xFFFFFFFF);
        t.setPadding(px(24), px(14), px(24), px(14));
        t.setBackground(obox(primary ? Ui.PRIMARY : 0x1FFFFFFF, Ui.R_BTN));
        t.setClickable(true); t.setFocusable(false); t.setFocusableInTouchMode(false);
        t.setOnClickListener(v -> action.run());
        ctrlPills.add(t); ctrlActs.add(action);
        return t;
    }

    // Remote focus on the OSD pills (pause, subtitles, audio, record, favourite, info): ▶ enters, ◀ ▶ move, OK presses.
    final List<TextView> ctrlPills = new ArrayList<>();
    final List<Runnable> ctrlActs = new ArrayList<>();
    int ctrlFocus = -1;

    boolean osdShown() { return osd != null && osd.getVisibility() == View.VISIBLE && osd.getAlpha() > 0.05f; }

    void setCtrlFocus(int i) {
        ctrlFocus = i;
        for (int k = 0; k < ctrlPills.size(); k++) {
            TextView t = ctrlPills.get(k);
            boolean on = k == i, primary = k == 0;
            t.setBackground(obox(on ? Ui.ACCENT : primary ? Ui.PRIMARY : 0x1FFFFFFF, Ui.R_BTN));
            t.setTextColor(on ? Ui.ON_ACCENT : primary ? Ui.ON_PRIMARY : 0xFFFFFFFF);
            t.animate().scaleX(on ? 1.08f : 1f).scaleY(on ? 1.08f : 1f).setDuration(Ui.fade(this, Ui.FAST)).start();
        }
    }

    /** Figma "TV / Player (layar penuh)": channel chip + name + programme + LIVE top left, clock top right, and an OSD
     *  with time / key hint / live offset, progress, control pills and the next four channels. */
    FrameLayout buildOsd() {
        S = getResources().getDisplayMetrics().widthPixels / 1920f;
        String lang = TvViewer.get(this).getLanguage();
        FrameLayout o = new FrameLayout(this);
        o.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        int H = getResources().getDisplayMetrics().heightPixels;
        View top = new View(this);
        top.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x99000000, 0x00000000}));
        o.addView(top, new FrameLayout.LayoutParams(-1, (int) (H * 0.25f), Gravity.TOP));
        View bottom = new View(this);
        bottom.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xE6000000, 0x99000000, 0x00000000}));
        o.addView(bottom, new FrameLayout.LayoutParams(-1, (int) (H * 0.45f), Gravity.BOTTOM));

        // top left: [02] RCTI / programme · times   [LIVE]
        LinearLayout info = new LinearLayout(this); info.setGravity(Gravity.CENTER_VERTICAL);
        bNum = otv("", 30, 600, 0xFFFFFFFF); bNum.setPadding(px(16), px(8), px(16), px(8)); bNum.setBackground(obox(0x26FFFFFF, Math.max(6, Ui.R_SMALL + 2)));
        info.addView(bNum);
        LinearLayout names = new LinearLayout(this); names.setOrientation(LinearLayout.VERTICAL);
        bName = otv("", 46, 600, 0xFFFFFFFF); bName.setLetterSpacing(-0.02f); bName.setMaxWidth(px(1100)); // wide enough for the longest channel names
        bMeta = otv("", 21, 500, 0xB3FFFFFF);
        bStatus = otv("", 21, 600, 0xFFFF8A80); bStatus.setVisibility(View.GONE);
        // The name sits in a box of fixed width (the wrap-to-content box cut "The Indonesia Channel" to "The In…"); LIVE and the
        // category share the line under it, so a short name no longer leaves a gap in front of the badge
        names.addView(bName, new LinearLayout.LayoutParams(-1, -2));
        bLive = otv("LIVE", 21, 600, 0xFFFFFFFF); bLive.setLetterSpacing(0.12f);
        bLive.setPadding(px(16), px(7), px(16), px(7)); bLive.setBackground(obox(Ui.LIVE_BADGE, Ui.R_BTN));
        LinearLayout second = new LinearLayout(this); second.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ll0 = new LinearLayout.LayoutParams(-2, -2); ll0.setMarginEnd(px(16)); second.addView(bLive, ll0);
        second.addView(bMeta);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.topMargin = px(8); names.addView(second, sl);
        names.addView(bStatus);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(px(1000), -2); nl.setMarginStart(px(20)); info.addView(names, nl);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); il.leftMargin = px(112); il.topMargin = px(64);
        o.addView(info, il);

        // top right: clock
        tTime = otv("", 46, 700, 0xFFFFFFFF); tTime.setIncludeFontPadding(false); tTime.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, tTime.getTextSize() * Acct.clockScale(this)); // the clock matters: bigger than the rest of the player text
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END); tl.rightMargin = px(112); tl.topMargin = px(62);
        o.addView(tTime, tl);

        // OSD (x112, bottom)
        LinearLayout band = new LinearLayout(this); band.setOrientation(LinearLayout.VERTICAL);
        LinearLayout line = new LinearLayout(this); line.setGravity(Gravity.CENTER_VERTICAL);
        bClock = otv("", 21, 500, 0xFFFFFFFF);
        line.addView(bClock);
        TextView hintTv = otv("", 21, 500, 0x8CFFFFFF); hintTv.setGravity(Gravity.CENTER);
        android.text.SpannableStringBuilder hint = new android.text.SpannableStringBuilder("▲▼ " + I18n.get(lang, "tv.live_key_switch") + "   ·   OK " + I18n.get(lang, "tv.live_key_guide") + "   ·   ");
        hint.append(Ui.iconText(hintTv, R.drawable.ic_rewind, 0x8CFFFFFF, "")).append(Ui.iconText(hintTv, R.drawable.ic_forward, 0x8CFFFFFF, "")).append(" " + I18n.get(lang, "tv.live_key_seek"));
        hintTv.setText(hint);
        line.addView(hintTv, new LinearLayout.LayoutParams(0, -2, 1));
        bOffset = otv("", 21, 500, 0xCCFFFFFF);
        line.addView(bOffset);
        band.addView(line);
        progressTrack = new FrameLayout(this);
        progressTrack.setBackground(obox(0x33FFFFFF, 2));
        progress = new View(this);
        progress.setBackground(obox(Ui.ACCENT, 2));
        progressTrack.addView(progress, new FrameLayout.LayoutParams(0, -1));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, Math.max(3, px(4))); pl.topMargin = px(22);
        band.addView(progressTrack, pl);
        LinearLayout controls = new LinearLayout(this); controls.setGravity(Gravity.CENTER_VERTICAL);
        pauseBtn = controlPill(I18n.get(lang, "tv.po_pause"), true, () -> {
            if (player != null) { if (player.getPlayWhenReady()) timeshifted = true; player.setPlayWhenReady(!player.getPlayWhenReady()); showBanner(); } });
        controls.addView(pauseBtn);
        String[] labels = {I18n.get(lang, "tv.live_sub_lbl"), I18n.get(lang, "tv.live_audio_lbl"), I18n.get(lang, "tv.live_record_btn"), I18n.get(lang, "tv.fav_short"), I18n.get(lang, "stats.btn_info")};
        Runnable[] acts = {() -> cycleTrack(C.TRACK_TYPE_TEXT), () -> cycleTrack(C.TRACK_TYPE_AUDIO), this::toggleLocalRecord, () -> toggleFav(index), this::toggleTechPanel};
        for (int k = 0; k < labels.length; k++) {
            TextView cp = controlPill(labels[k], false, acts[k]);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2); cl.setMarginStart(px(16)); controls.addView(cp, cl);
        }
        LinearLayout.LayoutParams ctl = new LinearLayout.LayoutParams(-2, -2); ctl.topMargin = px(24);
        band.addView(controls, ctl);
        upNext = new LinearLayout(this);
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2); ul.topMargin = px(24);
        band.addView(upNext, ul);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        bl.leftMargin = px(112); bl.rightMargin = px(112); bl.bottomMargin = px(36);
        o.addView(band, bl);

        // views other code still writes to (schedule rows, category, weather, logo): kept, but not shown in this design
        LinearLayout hidden = new LinearLayout(this); hidden.setOrientation(LinearLayout.VERTICAL); hidden.setVisibility(View.GONE);
        bNowTime = otv("", 21, 600, 0xFFFFFFFF); bNow = otv("", 21, 700, 0xFFFFFFFF);
        bNextTime = otv("", 21, 500, 0xFFFFFFFF); bNext = otv("", 21, 500, 0xFFFFFFFF);
        hidden.addView(scheduleRow(bNowTime, bNow)); hidden.addView(scheduleRow(bNextTime, bNext));
        bCat = otv("", 21, 500, 0xFFFFFFFF); tTemp = otv("", 21, 500, 0xFFFFFFFF); tCond = otv("", 21, 500, 0xFFFFFFFF); tDay = otv("", 21, 500, 0xFFFFFFFF);
        hidden.addView(bCat); hidden.addView(tTemp); hidden.addView(tCond); hidden.addView(tDay);
        logo = new android.widget.ImageView(this); logoText = otv("", 21, 700, Ui.INK);
        hidden.addView(logo, new LinearLayout.LayoutParams(px(10), px(10))); hidden.addView(logoText);
        o.addView(hidden, new FrameLayout.LayoutParams(-2, -2));
        tick();
        return o;
    }

    private int upNextIndex = -1; private List<LocalTv.Entry> upNextList;
    /** The next four channels under the controls, each with a small logo tile. */
    void buildUpNext() {
        if (upNext == null) return;
        if (upNextIndex == index && upNextList == list && upNext.getChildCount() > 0) return; // every arrow press on the controls comes here: same channel, same cards
        upNextIndex = index; upNextList = list;
        upNext.removeAllViews();
        String lang = TvViewer.get(this).getLanguage();
        int n = list.size();
        for (int k = 1; k <= 4 && n > 1; k++) {
            int i = ((index + k) % n + n) % n;
            LocalTv.Entry e = list.get(i);
            LinearLayout item = new LinearLayout(this); item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(px(8), px(8), px(18), px(8)); item.setBackground(obox(0x14FFFFFF, Math.max(4, Ui.R_SMALL + 4)));
            FrameLayout th = new FrameLayout(this);
            int c1 = 0xFF000000 | (e.getName().hashCode() & 0x00FFFFFF);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    new int[]{Tile.blend(c1, 0xFF17110E, 0.55f), Tile.blend(c1, 0xFFFFFFFF, 0.15f)});
            g.setCornerRadius(px(10)); th.setBackground(g); Ui.clip(th, px(10));
            android.widget.ImageView lg = new android.widget.ImageView(this); lg.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            TextView fb = otv("", 21, 700, 0xCCFFFFFF); fb.setGravity(Gravity.CENTER);
            th.addView(fb, new FrameLayout.LayoutParams(-1, -1));
            FrameLayout.LayoutParams lgl = new FrameLayout.LayoutParams(-1, -1); lgl.setMargins(px(8), px(5), px(8), px(5)); th.addView(lg, lgl);
            Ui.bindLogo(e.getChannel().getLogo(), lg, fb, e.getName());
            item.addView(th, new LinearLayout.LayoutParams(px(96), px(54)));
            LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
            col.addView(otv(String.format(java.util.Locale.ROOT, i == 0 ? "%03d  %s" : "%02d  %s", i, e.getName()), 21, 500, 0xFFFFFFFF));
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2); hl.topMargin = px(2);
            col.addView(otv(I18n.get(lang, "tv.po_switch"), 19, 500, 0x80FFFFFF), hl);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2); cl.setMarginStart(px(12)); item.addView(col, cl);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2); if (k > 1) il.setMarginStart(px(16));
            final int target = i;
            item.setOnClickListener(v -> tune(target)); // touch screens: tap a card to switch
            upNext.addView(item, il);
        }
    }

    /** Favourite channels (stream URLs), newest-first recent channels, and the channel before this one. */
    java.util.Set<String> favs() { return new java.util.HashSet<>(prefs.getStringSet("fav", new java.util.HashSet<>())); }
    List<String> recent() { String v = prefs.getString("recent", ""); return v.isEmpty() ? new ArrayList<>() : new ArrayList<>(java.util.Arrays.asList(v.split("\n"))); }
    int previous = -1;
    View[] allRows = new View[0]; // the "Semua saluran" row of each channel, for focusing
    static final int ROW_ABOVE = 12, ROW_FIRST = 8, ROW_AHEAD = 24, ROW_STEP = 16;
    boolean guideDirty = true;
    ScrollView guideScroll;
    int renderedStart = 0, renderedEnd = 0, rowsAt = 0; // the channels that have a row, and where those rows begin in [rows]

    /** Guide: favourites, Terakhir ditonton, then a slice of every channel around the one playing, grown both ways on scroll/focus.
     *  It used to build every channel up to the playing one in one go: thousands of views on one key press (ANRs on v4.0.7). */
    void buildRows() {
        rows.removeAllViews();
        guideDirty = false;
        Instant now = Instant.now();
        java.util.Set<String> fav = favs();
        java.util.Map<String, Integer> at = new java.util.HashMap<>();
        for (int k = 0; k < list.size(); k++) at.put(list.get(k).getChannel().getUrl(), k);
        List<Integer> favRows = new ArrayList<>(), recentRows = new ArrayList<>();
        for (int k = 0; k < list.size(); k++) if (fav.contains(list.get(k).getChannel().getUrl())) favRows.add(k);
        for (String u : recent()) { Integer k = at.get(u); if (k != null && !fav.contains(u) && recentRows.size() < 5) recentRows.add(k); }
        String lang = TvViewer.get(this).getLanguage();
        if (!favRows.isEmpty()) { section(I18n.get(lang, "tv.live_fav_section")); for (int k : favRows) rows.addView(row(k, now, fav)); }
        if (!recentRows.isEmpty()) { section(I18n.get(lang, "tv.live_recent_section")); for (int k : recentRows) rows.addView(row(k, now, fav)); }
        if (!favRows.isEmpty() || !recentRows.isEmpty()) section(I18n.get(lang, "home.all_channels"));
        allRows = new View[list.size()];
        rowsAt = rows.getChildCount();
        renderedStart = renderedEnd = Math.max(0, Math.min(index, list.size()) - ROW_ABOVE);
        ensureRowsThrough(Math.max(0, index) + ROW_FIRST, now, fav); // a screenful now, the rest between frames
        guideScroll.setSmoothScrollingEnabled(renderedStart == 0);
        ui.removeCallbacks(fillRows); ui.post(fillRows);
    }

    final Runnable fillRows = new Runnable() { @Override public void run() {
        int want = Math.min(list.size(), Math.max(0, index) + ROW_AHEAD);
        if (isFinishing() || isDestroyed() || guide.getVisibility() != View.VISIBLE || renderedEnd >= want) return;
        ensureRowsThrough(Math.min(want, renderedEnd + 4));
        ui.postDelayed(this, 24);
    } };

    /** More channels above the slice. The rows on screen keep their place: the scroll moves by exactly what was added. */
    void prependRows() {
        if (renderedStart == 0 || renderedStart >= allRows.length) return;
        Instant now = Instant.now(); java.util.Set<String> fav = favs();
        final View anchor = allRows[renderedStart]; final int before = anchor == null || !anchor.isLaidOut() ? -1 : anchor.getTop();
        for (int n = 0; n < ROW_STEP && renderedStart > 0; n++) { int k = --renderedStart; allRows[k] = row(k, now, fav); rows.addView(allRows[k], rowsAt); }
        if (before >= 0) rows.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                v.removeOnLayoutChangeListener(this);
                if (anchor.getParent() == v) guideScroll.scrollBy(0, anchor.getTop() - before);
                guideScroll.setSmoothScrollingEnabled(renderedStart == 0); // an animated scroll would undo the correction
            }
        });
    }

    void ensureRowsThrough(int target) { ensureRowsThrough(target, Instant.now(), favs()); }

    void ensureRowsThrough(int target, Instant now, java.util.Set<String> fav) {
        int end = Math.min(list.size(), target);
        while (renderedEnd < end) {
            int k = renderedEnd++;
            allRows[k] = row(k, now, fav);
            rows.addView(allRows[k]);
        }
    }

    void refreshRow(int k, Epg.Programme next) {
        // only a row that can't be updated in place makes the next guide open rebuild every row (that rebuild was the ANR)
        if (guide.getVisibility() != View.VISIBLE || k < 0 || k >= allRows.length) { guideDirty = true; return; }
        View rowView = allRows[k];
        if (rowView == null) return; // not built yet: it is built with fresh data when the guide scrolls to it
        updateRow(rowView, k, next);
    }

    /** One guide row's ★ and subtitle; the ★ / recent sections hold copies of a row, each updated on its own. */
    void updateRow(View rowView, int k, Epg.Programme next) {
        LocalTv.Entry e = list.get(k);
        TextView star = rowView.findViewWithTag("star");
        if (star != null) star.setVisibility(favs().contains(e.getChannel().getUrl()) ? View.VISIBLE : View.GONE);
        TextView sub = rowView.findViewWithTag("sub");
        if (sub != null) {
            Instant now = Instant.now();
            List<Epg.Programme> s = Epg.of(epg).schedule(e.getName(), now, e.getChannel().getTvgId());
            Epg.Programme p = s != null && !s.isEmpty() && !s.get(0).getStart().isAfter(now) ? s.get(0) : null;
            boolean reminded = next != null && Reminder.isSet(this, e.getChannel().getUrl(), next.getStart().toEpochMilli());
            sub.setTextColor(reminded ? Ui.ACCENT : Ui.TEXT_3);
            sub.setText(reminded ? Ui.iconText(sub, R.drawable.ic_bell, Ui.ACCENT, hm().format(next.getStart()) + "  " + next.getTitle())
                    : p != null ? p.getTitle() : OnboardingText.INSTANCE.category(TvViewer.get(this).getLanguage(), e.getCategory()));
            rowView.setContentDescription(k + ". " + e.getName() + ", " + sub.getText()); // screen readers hear the new state
        }
    }

    void section(String title) {
        TextView t = Ui.eyebrow(this, Ui.TEXT_3); t.setText(title);
        t.setPadding((int) dp(10), (int) dp(14), 0, (int) dp(4));
        rows.addView(t);
    }

    View row(int k, Instant now, java.util.Set<String> fav) {
        String lang = TvViewer.get(this).getLanguage();
        LocalTv.Entry e = list.get(k);
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding((int) dp(10), (int) dp(8), (int) dp(12), (int) dp(8));
        r.setFocusable(true); r.setFocusableInTouchMode(true);
        // live / dead / not checked yet, from the start-up server check
        List<M3u.Channel> st = new ArrayList<>(); st.add(e.getChannel()); st.addAll(e.getAlternates());
        Boolean live = SourceHealth.live(st);
        View dot = new View(this);
        android.graphics.drawable.GradientDrawable dg = new android.graphics.drawable.GradientDrawable(); dg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dg.setColor(live == null ? 0x55FFFFFF : live ? Ui.GOOD : Ui.LIVE); dot.setBackground(dg);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams((int) dp(7), (int) dp(7)); dl.rightMargin = (int) dp(8);
        r.addView(dot, dl);
        TextView num = Ui.text(this, TvViewer.simpleMode(this) ? 16 : Ui.CAPTION, 600, Ui.TEXT_3); num.setText(String.format(java.util.Locale.ROOT, "%03d", k));
        r.addView(num, new LinearLayout.LayoutParams((int) dp(34), -2));
        FrameLayout tile = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable tg = new android.graphics.drawable.GradientDrawable(); tg.setColor(0xF5FFFFFF); tg.setCornerRadius(dp(8));
        tile.setBackground(tg); tile.setTag(Ui.TILE);
        android.widget.ImageView iv = new android.widget.ImageView(this); iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        iv.setPadding((int) dp(4), (int) dp(4), (int) dp(4), (int) dp(4));
        TextView it = Ui.text(this, Ui.CAPTION, 800, Ui.INK); it.setShadowLayer(0, 0, 0, 0); it.setGravity(Gravity.CENTER);
        tile.addView(it, new FrameLayout.LayoutParams(-1, -1)); tile.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        Ui.bindLogo(e.getChannel().getLogo(), iv, it, e.getName());
        r.addView(tile, new LinearLayout.LayoutParams((int) dp(54), (int) dp(36)));
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, TvViewer.simpleMode(this) ? 20 : Ui.BODY, 600, Ui.TEXT); name.setText(e.getName()); name.setShadowLayer(0, 0, 0, 0);
        List<Epg.Programme> s = Epg.of(epg).schedule(e.getName(), now, e.getChannel().getTvgId());
        Epg.Programme p = s != null && !s.isEmpty() && !s.get(0).getStart().isAfter(now) ? s.get(0) : null;
        Epg.Programme nx = null;
        if (s != null) for (Epg.Programme q : s) if (q.getStart().isAfter(now)) { nx = q; break; }
        boolean reminded = nx != null && Reminder.isSet(this, e.getChannel().getUrl(), nx.getStart().toEpochMilli());
        TextView sub = Ui.text(this, TvViewer.simpleMode(this) ? 16 : Ui.CAPTION, 500, reminded ? Ui.ACCENT : Ui.TEXT_3); sub.setShadowLayer(0, 0, 0, 0);
        sub.setTag("sub");
        sub.setText(reminded ? Ui.iconText(sub, R.drawable.ic_bell, Ui.ACCENT, hm().format(nx.getStart()) + "  " + nx.getTitle())
                : p != null ? p.getTitle() : OnboardingText.INSTANCE.category(lang, e.getCategory()));
        col.addView(name); col.addView(sub);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1); cp.leftMargin = (int) dp(12);
        r.addView(col, cp);
        TextView star = Ui.text(this, Ui.BODY, 700, Ui.SUN);
        star.setText(Ui.iconText(star, R.drawable.ic_star_filled, Ui.SUN, ""));
        star.setTag("star");
        star.setVisibility(fav.contains(e.getChannel().getUrl()) ? View.VISIBLE : View.GONE);
        r.addView(star);
        r.setContentDescription(k + ". " + e.getName() + ", " + sub.getText());
        r.setOnFocusChangeListener((v, f) -> {
            if (f && v == (k < allRows.length ? allRows[k] : null)) { // a ★ / recent copy says nothing about the slice
                if (k + 10 >= renderedEnd && renderedEnd < list.size()) ensureRowsThrough(renderedEnd + ROW_STEP);
                if (k - 8 <= renderedStart) prependRows();
            }
            v.setBackground(f ? new GlassDrawable(dp(Ui.R_SMALL), Ui.GLASS_FOCUS, dp(1)) : null);
            v.animate().scaleX(f ? 1.03f : 1f).scaleY(f ? 1.03f : 1f).setDuration(Ui.fade(this, Ui.FAST)).start();
        });
        r.setOnClickListener(v -> { closeGuide(); tune(k); });
        Epg.Programme next = nx;
        r.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                toggleFav(k);
                refreshRow(k, next); if (k < allRows.length && v != allRows[k]) updateRow(v, k, next); // the focused copy too
                guideDirty = true; // ★ / recent sections are rebuilt on the next open
                return true;
            }
            if (code == KeyEvent.KEYCODE_MENU) {
                remind(k, next);
                refreshRow(k, next); if (k < allRows.length && v != allRows[k]) updateRow(v, k, next); // the focused copy too
                guideDirty = true; // ★ / recent sections are rebuilt on the next open
                return true;
            }
            return false;
        });
        return r;
    }

    void remind(int k, Epg.Programme next) {
        String lang = TvViewer.get(this).getLanguage();
        LocalTv.Entry e = list.get(k);
        if (next == null) { Toast.makeText(this, I18n.get(lang, "tv.live_no_next", e.getName()), Toast.LENGTH_SHORT).show(); return; }
        boolean on = Reminder.toggle(this, e.getChannel().getUrl(), e.getName(), next.getTitle(), next.getStart().toEpochMilli());
        Toast.makeText(this, I18n.get(lang, on ? "tv.live_reminded" : "tv.live_remind_removed", next.getTitle()), Toast.LENGTH_SHORT).show();
    }

    void toggleFav(int k) {
        if (k < 0 || k >= list.size()) return; // no channel yet
        String lang = TvViewer.get(this).getLanguage();
        String u = list.get(k).getChannel().getUrl();
        java.util.Set<String> f = favs();
        boolean add = f.add(u); if (!add) f.remove(u);
        prefs.edit().putStringSet("fav", f).apply();
        TvViewer.favoritesChanged(this, f);
        Toast.makeText(this, I18n.get(lang, add ? "tv.live_fav_added" : "tv.live_fav_removed", list.get(k).getName()), Toast.LENGTH_SHORT).show();
    }

    void openGuide() {
        pendingCenterKey = false;
        guide.setVisibility(View.VISIBLE);
        if (guideDirty || allRows.length != list.size() || index < renderedStart || index >= renderedEnd + ROW_AHEAD) buildRows();
        else ensureRowsThrough(index + ROW_FIRST);
        if (index >= 0 && index < allRows.length && allRows[index] != null) allRows[index].requestFocus();
    }

    void closeGuide() {
        pendingCenterKey = false;
        guide.setVisibility(View.GONE);
        if (surfaceRoot != null) surfaceRoot.clearFocus();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = Home.gamepadToRemote(e.getKeyCode());
        if (k != e.getKeyCode()) e = new KeyEvent(e.getDownTime(), e.getEventTime(), e.getAction(), k, e.getRepeatCount(), e.getMetaState(), e.getDeviceId(), e.getScanCode(), e.getFlags(), e.getSource());
        return super.dispatchKeyEvent(e);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        boolean open = guide.getVisibility() == View.VISIBLE;
        if (techVisible) {
            if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_INFO || code == KeyEvent.KEYCODE_I) { toggleTechPanel(); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                techFocusBtn = techFocusBtn == 0 ? 1 : 0;
                updateTechButtons();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                if (e.getRepeatCount() == 0) { if (techFocusBtn == 0) copyTechStats(); else logTechStats(); }
                return true;
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK) {
            if (typedAny) {
                ui.removeCallbacks(tuneTyped);
                typed = 0; typedAny = false;
                if (numOverlay != null) numOverlay.setVisibility(View.GONE);
                return true;
            }
            if (open) closeGuide(); else finish(); return true;
        }
        if (open) return super.onKeyDown(code, e);
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) { digit(code - KeyEvent.KEYCODE_0); return true; }
        if (code == KeyEvent.KEYCODE_DEL) {
            if (typedAny) {
                ui.removeCallbacks(tuneTyped);
                typed /= 10;
                if (typed == 0) { // all digits gone (also "0", "00"): nothing pending any more
                    typedAny = false;
                    if (numOverlay != null) numOverlay.setVisibility(View.GONE);
                } else {
                    String txt = String.format(java.util.Locale.ROOT, "%03d", typed);
                    bNum.setText(txt);
                    if (numOverlay != null) { numOverlay.setText(txt); numOverlay.setContentDescription(I18n.get(TvViewer.get(this).getLanguage(), "tv.live_channel_num", String.valueOf(typed))); }
                    ui.postDelayed(tuneTyped, 1500);
                }
            } else {
                back();
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_LAST_CHANNEL) { back(); return true; }
        if (ctrlFocus >= 0 && !osdShown()) setCtrlFocus(-1);
        if (ctrlFocus >= 0) switch (code) { // a pill on the OSD has the focus
            case KeyEvent.KEYCODE_DPAD_RIGHT: setCtrlFocus(Math.min(ctrlPills.size() - 1, ctrlFocus + 1)); showBanner(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: setCtrlFocus(ctrlFocus - 1); showBanner(); return true; // left of the first pill: back to zapping
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (typedAny) { setCtrlFocus(-1); break; } // typed digits: OK tunes that channel
                if (e.getRepeatCount() == 0) { int f = ctrlFocus; ctrlActs.get(f).run(); if (!techVisible) { showBanner(); setCtrlFocus(f); } }
                return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_CHANNEL_DOWN:
                setCtrlFocus(-1); break; // zap as usual
        }
        if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_CHANNEL_UP || code == KeyEvent.KEYCODE_CHANNEL_DOWN) { // every zap drops a half-typed number
            ui.removeCallbacks(tuneTyped); typed = 0; typedAny = false; if (numOverlay != null) numOverlay.setVisibility(View.GONE);
        }
        if (simple) switch (code) { // Classic TV: ▲ is CH+, like the number going up on an old set
            case KeyEvent.KEYCODE_DPAD_UP: tune(index + 1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: tune(index - 1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: showBand(); return true;
        }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: tune(index - 1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: tune(index + 1); return true;
            case KeyEvent.KEYCODE_CHANNEL_UP: tune(index + 1); return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: tune(index - 1); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (typedAny) { ui.removeCallbacks(tuneTyped); tuneTyped.run(); return true; }
                if (e.getRepeatCount() == 0) { pendingCenterKey = true; e.startTracking(); }
                return true; // tap = list, hold = "not live"
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (slate.getVisibility() == View.VISIBLE) { if (e.getRepeatCount() == 0) checkOrOpenNetwork(); return true; } // the slate's "◀ Check network", once per press
                openGuide(); return true;
            case KeyEvent.KEYCODE_MENU: openGuide(); return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (player != null) { boolean pause = code == KeyEvent.KEYCODE_MEDIA_PAUSE || (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && player.getPlayWhenReady());
                    if (pause) { player.pause(); timeshifted = true; } else { player.play(); if (code == KeyEvent.KEYCODE_MEDIA_PLAY) { player.seekToDefaultPosition(); timeshifted = false; } } showBanner(); }
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND: seekRel(-30_000); return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: seekRel(30_000); return true;
            case KeyEvent.KEYCODE_PROG_RED: flagRecording(); return true;
            case KeyEvent.KEYCODE_CAPTIONS: case KeyEvent.KEYCODE_C: cycleTrack(C.TRACK_TYPE_TEXT); return true;
            case KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK: case KeyEvent.KEYCODE_A: cycleTrack(C.TRACK_TYPE_AUDIO); return true;
            case KeyEvent.KEYCODE_INFO: case KeyEvent.KEYCODE_I: toggleTechPanel(); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: showBanner(); if (!ctrlPills.isEmpty()) setCtrlFocus(0); return true;
        }
        return super.onKeyDown(code, e);
    }

    /** Cycles through available subtitle (CC) or audio tracks on the active ExoPlayer stream. */
    void cycleTrack(int trackType) {
        if (player == null) return;
        Tracks tracks = player.getCurrentTracks();
        List<TrackGroup> groups = new ArrayList<>();
        List<Integer> trackIndices = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        int selectedIdx = -1;
        for (Tracks.Group g : tracks.getGroups()) {
            if (g.getType() != trackType) continue;
            TrackGroup tg = g.getMediaTrackGroup();
            for (int i = 0; i < g.length; i++) {
                if (!g.isTrackSupported(i)) continue;
                Format fmt = g.getTrackFormat(i);
                String lang = fmt.language != null ? fmt.language : "track";
                String name = fmt.label != null ? fmt.label : lang.toUpperCase(Locale.ROOT) + (groups.size() + 1);
                if (g.isTrackSelected(i)) selectedIdx = groups.size();
                groups.add(tg);
                trackIndices.add(i);
                labels.add(name);
            }
        }
        String langTag = TvViewer.get(this).getLanguage();
        String kindName = I18n.get(langTag, trackType == C.TRACK_TYPE_TEXT ? "tv.live_sub_lbl" : "tv.live_audio_lbl");
        if (groups.isEmpty()) {
            Toast.makeText(this, I18n.get(langTag, "tv.live_track_unavail", kindName), Toast.LENGTH_SHORT).show();
            return;
        }
        androidx.media3.common.TrackSelectionParameters.Builder b = player.getTrackSelectionParameters().buildUpon();
        b.clearOverridesOfType(trackType);
        String chKey = (index >= 0 && index < list.size())
                ? tech.kousozo.tahoetv.core.PlayPrefs.channelTrackKey(list.get(index).getChannel().getChannelId(), list.get(index).getName())
                : null;
        if (trackType == C.TRACK_TYPE_TEXT && selectedIdx == groups.size() - 1) {
            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true);
            player.setTrackSelectionParameters(b.build());
            if (chKey != null) prefs.edit().putString("tr_s_" + chKey, "off").apply();
            Toast.makeText(this, I18n.get(langTag, "tv.live_sub_off"), Toast.LENGTH_SHORT).show();
            return;
        }
        int nextIdx = (selectedIdx + 1) % groups.size();
        b.setTrackTypeDisabled(trackType, false);
        b.addOverride(new TrackSelectionOverride(groups.get(nextIdx), trackIndices.get(nextIdx)));
        player.setTrackSelectionParameters(b.build());
        Format chosenFmt = groups.get(nextIdx).getFormat(trackIndices.get(nextIdx));
        if (chKey != null && chosenFmt.language != null && !chosenFmt.language.isEmpty()) {
            prefs.edit().putString((trackType == C.TRACK_TYPE_TEXT ? "tr_s_" : "tr_a_") + chKey, chosenFmt.language).apply();
        }
        String msg = kindName + ": " + labels.get(nextIdx);
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        if (osd != null) osd.announceForAccessibility(msg);
    }

    // ------------------------------------------------------------------ technical info overlay (#61)

    final Runnable techRefreshTick = new Runnable() {
        @Override public void run() {
            if (!techVisible) return;
            refreshTechPanel();
            ui.postDelayed(this, 1000);
        }
    };

    FrameLayout buildTechPanel() {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackgroundColor(0x66000000);
        wrap.setClickable(true);
        wrap.setOnClickListener(v -> toggleTechPanel());

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding((int) dp(20), (int) dp(18), (int) dp(20), (int) dp(18));
        card.setBackground(new GlassDrawable(dp(22), Ui.GLASS_STRONG, dp(1)));
        card.setClickable(true);

        String lang = TvViewer.get(this).getLanguage();
        TextView title = Ui.text(this, Ui.HEADLINE, 700, Ui.TEXT);
        title.setText(I18n.get(lang, "stats.title"));
        card.addView(title);

        techRows = new LinearLayout(this);
        techRows.setOrientation(LinearLayout.VERTICAL);
        techRows.setPadding(0, (int) dp(10), 0, (int) dp(12));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(techRows);
        card.addView(sv, new LinearLayout.LayoutParams(-1, (int) dp(260)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        techCopyBtn = Ui.text(this, Ui.CAPTION, 700, Ui.INK);
        techCopyBtn.setText(I18n.get(lang, "stats.copy"));
        techCopyBtn.setGravity(Gravity.CENTER);
        techCopyBtn.setPadding((int) dp(14), (int) dp(9), (int) dp(14), (int) dp(9));
        techCopyBtn.setClickable(true);
        techCopyBtn.setOnClickListener(v -> copyTechStats());

        techLogBtn = Ui.text(this, Ui.CAPTION, 700, Ui.TEXT);
        techLogBtn.setText(I18n.get(lang, "stats.send_log"));
        techLogBtn.setGravity(Gravity.CENTER);
        techLogBtn.setPadding((int) dp(14), (int) dp(9), (int) dp(14), (int) dp(9));
        techLogBtn.setClickable(true);
        techLogBtn.setOnClickListener(v -> logTechStats());

        LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, -2, 1);
        bp1.rightMargin = (int) dp(8);
        LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, -2, 1);
        actions.addView(techCopyBtn, bp1);
        actions.addView(techLogBtn, bp2);
        card.addView(actions);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) Math.min(dp(440), getResources().getDisplayMetrics().widthPixels * 0.9f), -2, Gravity.TOP | Gravity.END);
        lp.setMargins((int) dp(20), (int) dp(24), (int) dp(24), (int) dp(24));
        wrap.addView(card, lp);
        updateTechButtons();
        return wrap;
    }

    void updateTechButtons() {
        if (techCopyBtn == null || techLogBtn == null) return;
        techCopyBtn.setBackground(new GlassDrawable(dp(12), techFocusBtn == 0 ? Ui.PRIMARY : 0x26FFFFFF, dp(1)));
        techCopyBtn.setTextColor(techFocusBtn == 0 ? Ui.ON_PRIMARY : Ui.TEXT);
        techLogBtn.setBackground(new GlassDrawable(dp(12), techFocusBtn == 1 ? Ui.PRIMARY : 0x26FFFFFF, dp(1)));
        techLogBtn.setTextColor(techFocusBtn == 1 ? Ui.ON_PRIMARY : Ui.TEXT);
    }

    void toggleTechPanel() {
        techVisible = !techVisible;
        techPanel.setVisibility(techVisible ? View.VISIBLE : View.GONE);
        ui.removeCallbacks(techRefreshTick);
        if (techVisible) {
            techFocusBtn = 0;
            updateTechButtons();
            refreshTechPanel();
            ui.postDelayed(techRefreshTick, 1000);
        }
    }

    tech.kousozo.tahoetv.core.PlayerStats.Snapshot buildStatsSnapshot() {
        LocalTv.Entry e = (index >= 0 && index < list.size()) ? list.get(index) : null;
        M3u.Channel cur = (source >= 0 && source < order.size()) ? order.get(source) : (e != null ? e.getChannel() : null);
        Format vf = player != null ? player.getVideoFormat() : null;
        Format af = player != null ? player.getAudioFormat() : null;
        double bufSec = player != null ? Math.max(0.0, player.getBufferedPosition() - player.getCurrentPosition()) / 1000.0 : 0.0;
        long offMs = liveEdgeOffsetMs();
        double offSec = offMs == C.TIME_UNSET ? Double.NaN : Math.max(0.0, offMs) / 1000.0;
        long liveRebuf = bufferingSince > 0 ? rebufferMs + (System.currentTimeMillis() - bufferingSince) : rebufferMs;
        int br = vf != null && vf.bitrate > 0 ? vf.bitrate / 1000 : 0;
        float fps = vf != null && vf.frameRate > 0 ? vf.frameRate : 0f;
        String dec = !statsVideoDecoder.isEmpty() ? statsVideoDecoder : statsAudioDecoder;
        return new tech.kousozo.tahoetv.core.PlayerStats.Snapshot(
                e != null ? e.getName() : "ONCE Live",
                source + 1,
                Math.max(1, order.size()),
                cur != null ? cur.getUrl() : "",
                liveLabel(),
                videoW > 0 ? videoW : (vf != null ? Math.max(0, vf.width) : 0),
                videoH > 0 ? videoH : (vf != null ? Math.max(0, vf.height) : 0),
                fps,
                vf != null && vf.sampleMimeType != null ? vf.sampleMimeType : "",
                af != null && af.sampleMimeType != null ? af.sampleMimeType : "",
                dec,
                br,
                bufSec,
                offSec,
                rebufferCount,
                liveRebuf,
                droppedFramesCount,
                bandwidthKbps
        );
    }

    void refreshTechPanel() {
        if (techRows == null) return;
        String lang = TvViewer.get(this).getLanguage();
        techRows.removeAllViews();
        for (kotlin.Pair<String, String> row : tech.kousozo.tahoetv.core.PlayerStats.rows(buildStatsSnapshot(), lang)) {
            LinearLayout r = new LinearLayout(this);
            r.setPadding(0, (int) dp(3), 0, (int) dp(3));
            TextView k = Ui.text(this, Ui.CAPTION, 500, Ui.TEXT_3);
            k.setText(row.getFirst());
            TextView v = Ui.text(this, Ui.CAPTION, 600, Ui.TEXT);
            v.setText(row.getSecond());
            v.setGravity(Gravity.END);
            v.setSingleLine(false);
            r.addView(k, new LinearLayout.LayoutParams(0, -2, 0.42f));
            r.addView(v, new LinearLayout.LayoutParams(0, -2, 0.58f));
            techRows.addView(r);
        }
    }

    void copyTechStats() {
        String lang = TvViewer.get(this).getLanguage();
        String text = tech.kousozo.tahoetv.core.PlayerStats.formatText(buildStatsSnapshot(), lang);
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("ONCE Stats", text));
        Toast.makeText(this, I18n.get(lang, "stats.copied"), Toast.LENGTH_SHORT).show();
    }

    void logTechStats() {
        String lang = TvViewer.get(this).getLanguage();
        String text = tech.kousozo.tahoetv.core.PlayerStats.formatText(buildStatsSnapshot(), lang);
        tech.kousozo.tahoetv.core.DiagLog.add("stats", text.replace("\n", " | "));
        Toast.makeText(this, I18n.get(lang, "stats.log_saved"), Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ slate (#76)

    FrameLayout slate; TextView slName, slStatus; LinearLayout slMessages, slPills;
    TextView slNote; android.widget.ImageView slArt; View slCol; // the designed ONCE Live card (with the support QR) for a channel that can't play
    int slateRetries, slateGen, slateLeft;
    tech.kousozo.tahoetv.core.Slate.Reason lastSlateReason = tech.kousozo.tahoetv.core.Slate.Reason.Offline;

    /** The ONCE slate: the apology in Indonesian, English and Chinese (the viewer's language first), the reason, and
     *  what to press. Big and calm, readable from the sofa. */
    FrameLayout buildSlate() {
        boolean compact = getResources().getConfiguration().screenWidthDp < 600;
        FrameLayout f = new FrameLayout(this);
        f.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{tech.kousozo.tahoetv.core.Brand.LAKE_DEEP, tech.kousozo.tahoetv.core.Brand.NIGHT, tech.kousozo.tahoetv.core.Brand.CANVAS}));
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL);
        int slateSide = (int) dp(compact ? 24 : Ui.SAFE_SIDE * 3);
        col.setPadding(slateSide, (int) dp(24), slateSide, (int) dp(24));
        android.widget.ImageView logo = new android.widget.ImageView(this); logo.setImageResource(R.mipmap.ic_launcher);
        logo.setContentDescription("ONCE");
        col.addView(logo, new LinearLayout.LayoutParams((int) dp(compact ? 72 : 110), (int) dp(compact ? 72 : 110)));
        slName = Ui.text(this, compact ? Ui.HEADLINE : Ui.TITLE, 700, Ui.TEXT); slName.setSingleLine(false); slName.setGravity(Gravity.CENTER); slName.setPadding(0, (int) dp(8), 0, (int) dp(14)); col.addView(slName);
        slMessages = new LinearLayout(this); slMessages.setOrientation(LinearLayout.VERTICAL); slMessages.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(slMessages);
        slStatus = Ui.text(this, Ui.BODY, 400, Ui.TEXT_3); slStatus.setGravity(Gravity.CENTER); slStatus.setSingleLine(false);
        slStatus.setPadding(0, (int) dp(16), 0, (int) dp(20)); col.addView(slStatus);

        slPills = new LinearLayout(this);
        slPills.setOrientation(compact ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        slPills.setGravity(Gravity.CENTER);
        col.addView(slPills);

        f.addView(col, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        slCol = col;
        if (!compact) {
            slArt = new android.widget.ImageView(this);
            slArt.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            slArt.setContentDescription("ONCE Live");
            slArt.setVisibility(View.GONE);
            f.addView(slArt, new FrameLayout.LayoutParams(-1, -1));
            slNote = Ui.text(this, Ui.BODY, 600, Ui.TEXT); // over the card's empty corner: which channel, and the reminder
            slNote.setSingleLine(false); slNote.setMaxLines(3); slNote.setVisibility(View.GONE);
            FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams((int) dp(640), -2, Gravity.BOTTOM | Gravity.LEFT); // left like the card itself, whatever the language
            nl.leftMargin = (int) dp(81); nl.bottomMargin = (int) dp(36);
            f.addView(slNote, nl);
        }
        f.setVisibility(View.GONE);
        return f;
    }

    View pill(String glyph, String label, Runnable onTap) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.HORIZONTAL);
        p.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(Ui.R_MED));
        bg.setColor(0x22FFFFFF);
        p.setBackground(bg);
        p.setPadding((int) dp(14), (int) dp(8), (int) dp(16), (int) dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins((int) dp(6), (int) dp(4), (int) dp(6), (int) dp(4));
        p.setLayoutParams(lp);
        if (onTap != null) {
            p.setClickable(true);
            p.setFocusable(false); p.setFocusableInTouchMode(false);
            p.setOnClickListener(v -> onTap.run());
        }

        TextView g = Ui.text(this, Ui.BODY, 700, Ui.ACCENT);
        g.setText(glyph);
        g.setPadding(0, 0, (int) dp(8), 0);
        p.addView(g);

        TextView t = Ui.text(this, Ui.BODY, 600, Ui.TEXT);
        t.setText(label);
        p.addView(t);
        return p;
    }

    void showSlate() {
        showSlate(lastSlateReason);
    }

    boolean hasInternet() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            android.net.Network net = cm.getActiveNetwork();
            if (net == null) return false;
            android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception ignored) { return true; }
    }

    /** The page without internet is up: nothing plays, and nothing can be opened, until it is back. */
    boolean noNet() { return slate != null && slate.getVisibility() == View.VISIBLE && lastSlateReason == tech.kousozo.tahoetv.core.Slate.Reason.NoInternet; }

    private int netGen;
    /** Is the internet really there? Connected Wi-Fi says little when the line behind it is dead, so ONCE asks.
     *  [ask] false: only when Android itself has doubts (opening ONCE Live must not cost a request each time). */
    void checkInternet(boolean ask) {
        final int my = ++netGen;
        if (!hasInternet()) { if (player != null) player.stop(); showSlate(tech.kousozo.tahoetv.core.Slate.Reason.NoInternet); return; }
        if (!ask && netValidated()) return;
        new Thread(() -> {
            boolean ok = tech.kousozo.tahoetv.core.Online.probe();
            ui.post(() -> {
                if (ok || my != netGen || !started || isFinishing() || player == null || player.isPlaying()) return; // a source inside the house plays without internet
                player.stop(); showSlate(tech.kousozo.tahoetv.core.Slate.Reason.NoInternet);
            });
        }, "once-net").start();
    }

    boolean netValidated() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) { return true; }
    }

    static final long NET_EVERY_MS = 5_000L;
    private boolean netAsking;
    /** Without internet: asks again every few seconds and goes in by itself. */
    final Runnable netWait = new Runnable() { @Override public void run() {
        ui.removeCallbacks(this);
        if (!started || isFinishing() || !noNet() || netAsking) return;
        if (!hasInternet()) { ui.postDelayed(this, NET_EVERY_MS); return; }
        netAsking = true;
        new Thread(() -> {
            boolean ok = tech.kousozo.tahoetv.core.Online.probe();
            ui.post(() -> {
                netAsking = false;
                if (!started || isFinishing() || !noNet()) return;
                if (ok) netBack(); else ui.postDelayed(this, NET_EVERY_MS);
            });
        }, "once-net").start();
    } };

    void netBack() {
        Toast.makeText(this, I18n.get(TvViewer.get(this).getLanguage(), "tv.net_back"), Toast.LENGTH_SHORT).show();
        hideSlate(); slateRetries = 0; lastSlateReason = tech.kousozo.tahoetv.core.Slate.Reason.Offline;
        if (list.isEmpty()) { loading.setText(""); loading.setVisibility(View.VISIBLE); loadChannels(); }
        else if (pendingTune >= 0) { int i = pendingTune; pendingTune = -1; tune(i); }
        else retryChannel();
    }

    void checkOrOpenNetwork() {
        if (hasInternet() && !noNet()) {
            Toast.makeText(this, tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.net_back"), Toast.LENGTH_SHORT).show();
            retryChannel();
            return;
        }
        Toast.makeText(this, tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(this).getLanguage(), "tv.net_open"), Toast.LENGTH_SHORT).show();
        android.content.Intent[] tries = {
            new android.content.Intent(android.provider.Settings.ACTION_WIFI_SETTINGS),
            new android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS),
            new android.content.Intent(android.provider.Settings.ACTION_SETTINGS)
        };
        for (android.content.Intent i : tries) {
            try { startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Exception ignored) {}
        }
    }

    void showSlate(tech.kousozo.tahoetv.core.Slate.Reason reason) {
        if (!hasInternet()) reason = tech.kousozo.tahoetv.core.Slate.Reason.NoInternet;
        lastSlateReason = reason;
        dismissBanner();
        bStatus.setVisibility(View.GONE);
        loading.setVisibility(View.GONE);

        String lang = TvViewer.get(this).getLanguage();
        boolean off = reason == tech.kousozo.tahoetv.core.Slate.Reason.NoInternet;
        String name = index >= 0 && index < list.size() ? list.get(index).getName() : "ONCE Live";
        slName.setText(off ? tech.kousozo.tahoetv.core.Slate.label(lang, "off") : tech.kousozo.tahoetv.core.Slate.down(lang, name));
        if (slNote != null) slNote.setText(tech.kousozo.tahoetv.core.Slate.down(lang, name) + "\n" + tech.kousozo.tahoetv.core.Slate.label(lang, "tip") + "  ◀ " + tech.kousozo.tahoetv.core.Slate.label(lang, "check_net"));
        slMessages.removeAllViews();

        // the announcement in the viewer's own language, worded differently on each retry
        TextView primary = Ui.text(this, Ui.HEADLINE, 600, Ui.TEXT);
        primary.setSingleLine(false); primary.setGravity(Gravity.CENTER);
        primary.setText(reason == tech.kousozo.tahoetv.core.Slate.Reason.NoInternet
                ? tech.kousozo.tahoetv.core.Slate.label(lang, "off_note")
                : tech.kousozo.tahoetv.core.Slate.headline(lang, slateRetries));
        slMessages.addView(primary);
        TextView sub = Ui.text(this, Ui.BODY, 400, Ui.TEXT_3);
        sub.setSingleLine(false); sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, (int) dp(14), 0, 0);
        sub.setVisibility(off ? View.GONE : View.VISIBLE);
        sub.setText(off ? "" : (tech.kousozo.tahoetv.core.Slate.label(lang, "tip") + "\n" + tech.kousozo.tahoetv.core.Slate.follow(lang) + "\n" + tech.kousozo.tahoetv.core.Brand.WHATSAPP_CHANNEL.replace("https://", "")));
        slMessages.addView(sub);

        if (slPills != null) {
            slPills.removeAllViews();
            slPills.addView(pill("OK", tech.kousozo.tahoetv.core.Slate.label(lang, "retry"), this::retryChannel));
            slPills.addView(pill("◀", tech.kousozo.tahoetv.core.Slate.label(lang, "check_net"), this::checkOrOpenNetwork));
            if (!off) slPills.addView(pill("▼", tech.kousozo.tahoetv.core.Slate.label(lang, "next"), () -> tune(index + 1)));
        }

        showSlateArt(reason != tech.kousozo.tahoetv.core.Slate.Reason.NoInternet);
        boolean fresh = slate.getVisibility() != View.VISIBLE;
        slate.setVisibility(View.VISIBLE);
        if (fresh) Chime.noSignal(index >= 0 && index < list.size() ? list.get(index).getName() : ""); // once when the slate appears, not on every background retry
        int my = ++slateGen;
        if (off) { slStatus.setText(tech.kousozo.tahoetv.core.Slate.label(lang, "trying")); ui.removeCallbacks(netWait); ui.postDelayed(netWait, NET_EVERY_MS); return; }
        checkInternet(true); // the channel, or this TV's own line?
        if (slateRetries >= tech.kousozo.tahoetv.core.Slate.MAX_RETRIES) { slateLeft = 0; slateStatus(lang, reason); return; }
        slateLeft = tech.kousozo.tahoetv.core.Slate.RETRY_SECONDS;
        slateStatus(lang, reason);
        ui.postDelayed(new Runnable() { @Override public void run() {
            if (my != slateGen || slate.getVisibility() != View.VISIBLE) return;
            if (--slateLeft <= 0) { slateRetries++; retryChannel(); } else { ui.postDelayed(this, 1000); }
        }}, 1000);
    }

    void slateStatus(String lang, tech.kousozo.tahoetv.core.Slate.Reason reason) {
        String when = slateRetries < tech.kousozo.tahoetv.core.Slate.MAX_RETRIES
                ? tech.kousozo.tahoetv.core.Slate.label(lang, "trying")
                : tech.kousozo.tahoetv.core.Slate.label(lang, "waiting");
        slStatus.setText(tech.kousozo.tahoetv.core.Slate.reason(lang, reason)
                + "  ·  " + when);
    }

    void hideSlate() { Chime.stop(); hideSlateKeepSound(); }
    /** A background retry: the picture isn't back yet, so the tone keeps going. */
    void hideSlateKeepSound() { slateGen++; if (slate != null) slate.setVisibility(View.GONE); bStatus.setVisibility(View.GONE); showSlateArt(false); }

    /** The designed card replaces the text slate on a TV; decoded only while shown (RGB_565, ~1.8 MB) so the 1 GB stick keeps its RAM. */
    void showSlateArt(boolean on) {
        if (slArt == null) return;
        if (on) {
            if (slArt.getDrawable() == null) {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;
                try { slArt.setImageBitmap(android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.once_live_unavailable, o)); }
                catch (OutOfMemoryError | RuntimeException t) { on = false; } // low RAM or a bad resource: fall back to the text slate
            }
        } else slArt.setImageDrawable(null);
        if (slArt.getDrawable() == null) on = false;
        slArt.setVisibility(on ? View.VISIBLE : View.GONE); slNote.setVisibility(on ? View.VISIBLE : View.GONE);
        slateFilm(on);
        slCol.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
    }

    /** Capable devices loop the slate film (motion/OnceSlate) over the jpg, which stays as its poster and fallback. */
    private BrandFilm slFilm;
    private void slateFilm(boolean on) {
        if (on && slFilm == null && BrandFilm.capable(this) && Ui.dur(this, 1000) > 0 && slArt.getParent() instanceof ViewGroup) {
            ViewGroup f = (ViewGroup) slArt.getParent();
            slFilm = new BrandFilm(this, R.raw.once_slate, true, new BrandFilm.Listener() {
                public void onFirstFrame() { }
                public void onEnd() { }
                public void onFail() { slateFilm(false); }
            });
            f.addView(slFilm, f.indexOfChild(slArt) + 1, new FrameLayout.LayoutParams(-1, -1));
        } else if (!on && slFilm != null) {
            BrandFilm v = slFilm; slFilm = null;
            v.release();
            if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
        }
    }

    /** Every source of this channel again, best first (OK on the slate, or the background retry). */
    void retryChannel() {
        if (noNet()) { netWait.run(); return; }
        if (index < 0 || list.isEmpty()) return;
        sawRecording = false;
        hideSlateKeepSound();
        LocalTv.Entry e = list.get(index);
        List<M3u.Channel> raw = new ArrayList<>(); raw.add(e.getChannel()); raw.addAll(e.getAlternates());
        M3u.Channel fallback = tech.kousozo.tahoetv.core.OttEngine.findFallbackStream(e.getChannel());
        if (fallback != null && !raw.contains(fallback)) raw.add(fallback);
        bStatus.setVisibility(View.GONE);
        final int seq = ++tuneSeq;
        final long zapGen = tech.kousozo.tahoetv.core.StreamSelector.newZapGeneration();
        if (raw.size() <= 1) {
            order = withOfficial(e, SourceHealth.order(raw));
            source = 0;
            play();
        } else {
            new Thread(() -> {
                List<M3u.Channel> ranked = tech.kousozo.tahoetv.core.StreamSelector.rankOnOpen(raw, 2500, zapGen);
                runOnUiThread(() -> {
                    if (seq == tuneSeq && !isFinishing()) {
                        order = withOfficial(e, ranked);
                        source = 0;
                        play();
                    }
                });
            }, "tahoe-rank").start();
        }
    }

    @Override public boolean onKeyLongPress(int code, KeyEvent e) {
        if (guide.getVisibility() != View.VISIBLE && ctrlFocus < 0 && !techVisible && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)) { pendingCenterKey = false; flagRecording(); return true; } // not while a control is focused
        return super.onKeyLongPress(code, e);
    }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        if ((code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) && guide.getVisibility() != View.VISIBLE) {
            boolean fire = !e.isCanceled() && (pendingCenterKey || e.isTracking());
            pendingCenterKey = false;
            if (fire) {
                if (slate.getVisibility() == View.VISIBLE) retryChannel(); else openGuide(); // on the slate, OK = try again
            }
            return true;
        }
        return super.onKeyUp(code, e);
    }

    // ------------------------------------------------------------------ ASS/SSA + local TV recording (#51, #52, #53)

    private volatile tech.kousozo.tahoetv.core.HlsRecorder activeRecorder;
    private volatile tech.kousozo.tahoetv.core.AssSubtitleParser.Document assDocument;

    void setAssOverlayDocument(String rawAss) {
        assDocument = rawAss == null ? null : tech.kousozo.tahoetv.core.AssSubtitleParser.parseDocument(rawAss);
        refreshAssCue();
    }

    private void refreshAssCue() {
        if (subtitleOverlay == null || assDocument == null || player == null) return;
        long pos = Math.max(0L, player.getCurrentPosition());
        List<tech.kousozo.tahoetv.core.AssSubtitleParser.Cue> cues = assDocument.activeAt(pos);
        if (cues.isEmpty()) {
            subtitleOverlay.setVisibility(View.GONE);
            return;
        }
        tech.kousozo.tahoetv.core.AssSubtitleParser.Cue first = cues.get(0);
        StringBuilder sb = new StringBuilder();
        for (tech.kousozo.tahoetv.core.AssSubtitleParser.Cue cue : cues) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(cue.getText());
        }
        subtitleOverlay.setText(sb.toString());
        subtitleOverlay.setTextColor(first.getColorArgb());
        int style = (first.getBold() ? Typeface.BOLD : 0) | (first.getItalic() ? Typeface.ITALIC : 0);
        subtitleOverlay.setTypeface(subtitleOverlay.getTypeface(), style);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) subtitleOverlay.getLayoutParams();
        int al = first.getAlignment();
        lp.gravity = (al >= 7 ? Gravity.TOP : Gravity.BOTTOM) | Gravity.CENTER_HORIZONTAL;
        subtitleOverlay.setLayoutParams(lp);
        subtitleOverlay.setVisibility(View.VISIBLE);
    }

    void toggleLocalRecord() {
        String lang = TvViewer.get(this).getLanguage();
        if (activeRecorder != null) {
            activeRecorder.cancel();
            activeRecorder = null;
            Toast.makeText(this, I18n.get(lang, "rec.stop"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (index < 0 || source >= order.size()) return;
        LocalTv.Entry e = list.get(index);
        M3u.Channel ch = order.get(source);
        if (ch.getDrm() || ch.isDash()) {
            Toast.makeText(this, I18n.get(lang, "rec.drm_unsupported"), Toast.LENGTH_SHORT).show();
            return;
        }
        java.io.File recDir = getExternalFilesDir("recordings");
        if (recDir == null) recDir = new java.io.File(getFilesDir(), "recordings");
        String safe = e.getName().replaceAll("[^a-zA-Z0-9._-]+", "_");
        java.io.File out = new java.io.File(recDir, safe + "-" + System.currentTimeMillis() + ".ts");
        long stopAt = System.currentTimeMillis() + 60 * 60_000L;
        tech.kousozo.tahoetv.core.HlsRecorder rec = new tech.kousozo.tahoetv.core.HlsRecorder(
                ch.getUrl(), ch.getHeaders(), out, stopAt
        );
        activeRecorder = rec;
        Toast.makeText(this, I18n.get(lang, "live.recording_now"), Toast.LENGTH_SHORT).show();
        Net.bg.execute(() -> {
            boolean ok = rec.run();
            if (activeRecorder == rec) activeRecorder = null;
            ui.post(() -> {
                String msg = I18n.get(lang, ok ? "rec.done_notif" : "rec.done_partial", e.getName());
                Toast.makeText(LiveTv.this, msg, Toast.LENGTH_LONG).show();
                Notif.banner(LiveTv.this, null, "ONCE", msg, out.getName());
            });
        });
    }

    private android.net.ConnectivityManager.NetworkCallback netCallback;

    boolean started, songsLeft, officialLeft;
    int pendingTune = -1;

    @Override protected void onStop() {
        super.onStop();
        started = false; ui.removeCallbacks(bugTick); ui.removeCallbacks(c000Wait); ui.removeCallbacks(showThird); hideThird();
        if (songs != null) { officialLeft = !officialUrl.isEmpty(); songsLeft = !officialLeft; closeSongs(); } // a web player never runs unseen
        if (netCallback != null) {
            try { ((android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE)).unregisterNetworkCallback(netCallback); } catch (Exception ignored) {}
            netCallback = null;
        }
        if (live == this) live = null; if (player != null) { player.pause(); timeshifted = true; } if (Home.live != null) Home.live.pushState(); // leaving counts as a pause: resuming continues where it stopped
        ui.removeCallbacks(parkPlayer); ui.postDelayed(parkPlayer, PARK_AFTER_MS);
    }

    /** Behind another app for a while: a paused player still holds its whole buffer (up to 1/32 of the TV's RAM, on the Java
     *  heap) and its decoders. On a TV whose own launcher is Home, ONCE stays alive behind it, and one 1.4 GB Toshiba ran out
     *  of memory there (v4.0.7). Dropping the buffer costs a short reload when the viewer comes back, then plays live. */
    static final long PARK_AFTER_MS = 30_000L;
    boolean parked, playOnStart; // playOnStart: the source changed while parked, so the old one must not come back
    final Runnable parkPlayer = () -> {
        if (started || player == null || parked) return;
        player.stop(); parked = true;
        tech.kousozo.tahoetv.core.DiagLog.add("live", "di belakang aplikasi lain → buffer dilepas · " + Lean.mem());
    };
    void unpark() {
        ui.removeCallbacks(parkPlayer);
        if (!parked || player == null) return;
        parked = false; timeshifted = false; lastPos = -1; stuckSince = System.currentTimeMillis();
        if (playOnStart) { playOnStart = false; songsLeft = officialLeft = false; play(); return; }
        if (player.getMediaItemCount() == 0) return; // a web player was on: it comes back by itself, and an empty player would only report its end
        player.prepare(); if (player.isCurrentMediaItemLive()) player.seekToDefaultPosition();
    }
    @Override protected void onRestart() {
        super.onRestart();
        // the latency was changed in Settings while the player waited behind it: buffer sizes are fixed per player,
        // so rebuild it (the channel is restored from "last") instead of mixing the new offset with the old buffer
        if (builtLatency != null && builtLatency != tech.kousozo.tahoetv.core.PlayPrefs.Latency.of(prefs.getString("latency", null))) {
            tech.kousozo.tahoetv.core.DiagLog.add("live", "latensi diganti → pemutar dibuat ulang");
            getIntent().removeExtra("url"); getIntent().removeExtra("channelId"); // come back on the channel that was playing
            recreate();
        }
    }
    @Override protected void onStart() {
        super.onStart();
        started = true; thirdIn(9_000); ui.removeCallbacks(bugTick); ui.post(bugTick); ui.removeCallbacks(c000Wait); ui.postDelayed(c000Wait, 15_000);
        unpark();
        if (songsLeft) { songsLeft = false; ui.post(c000Next); }
        if (officialLeft) { officialLeft = false; if (player != null && pendingTune < 0) play(); }
        live = this;
        if (pendingTune >= 0 && player != null) { int i = pendingTune; String[] later = wantedLater; pendingTune = -1; tune(i); wantedLater = later; recordWhenReady(getIntent()); }
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null && netCallback == null) {
                netCallback = new android.net.ConnectivityManager.NetworkCallback() {
                    @Override public void onAvailable(android.net.Network network) {
                        ui.post(() -> {
                            if (noNet()) { netWait.run(); return; }
                            if (!isFinishing() && slate != null && slate.getVisibility() == View.VISIBLE) {
                                Toast.makeText(LiveTv.this, tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(LiveTv.this).getLanguage(), "tv.net_back"), Toast.LENGTH_SHORT).show();
                                retryChannel();
                            }
                        });
                    }
                };
                if (android.os.Build.VERSION.SDK_INT >= 24) cm.registerDefaultNetworkCallback(netCallback); // Android 6: no auto-retry on reconnect
            }
        } catch (Exception ignored) {}
        if (noNet()) netWait.run(); else checkInternet(false);
        if (player != null && index >= 0) player.play(); if (Home.live != null) Home.live.pushState();
    }
    /** Memory pressure while the player is on screen (a 1 GB stick was killed here at 230–600 MB): drop what can be rebuilt,
     *  never the picture. Logos first; a hidden guide's rows (rebuilt on the next open). */
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (!started && level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) parkPlayer.run(); // the system is short now: don't wait
        if (level < android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) return;
        Logos.trim(level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL);
        if (guide != null && guide.getVisibility() != View.VISIBLE && rows != null && allRows != null) {
            rows.removeAllViews(); allRows = new View[allRows.length]; renderedStart = renderedEnd = 0; guideDirty = true;
        }
        tech.kousozo.tahoetv.core.DiagLog.add("live", "memori menipis (level " + level + ") → cache dilepas · " + Lean.mem());
    }

    @Override protected void onDestroy() {
        closeSongs(); if (made == this) made = null;
        Live.leaveGuide(this); Chime.stop(); tech.kousozo.tahoetv.core.SourceHealth.yieldToPlayback = false; if (activeRecorder != null) { activeRecorder.cancel(); activeRecorder = null; } flushRecapSession(); ui.removeCallbacksAndMessages(null); if (loading != null) loading.stop(); if (bwMeter != null && bwMeter.getBitrateEstimate() > 0) prefs.edit().putLong("bw_estimate", bwMeter.getBitrateEstimate()).putString("smooth", smooth.save()).apply(); if (player != null) player.release(); player = null; super.onDestroy(); }

    // ------------------------------------------------------------------ app tile

    static final String PKG = "tv.clean.home.livetv"; // pseudo package: the dock/grid identify apps by package

    /** The ONCE Live banner (artwork in res/drawable-nodpi), decoded once at tile size. */
    static Drawable banner(Context c) {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inSampleSize = 1; // 960 px wide already: no more than a 1080p tile ever needs
        Bitmap bm = android.graphics.BitmapFactory.decodeResource(c.getResources(), R.drawable.tahoe_live_banner, o);
        return new BitmapDrawable(c.getResources(), bm);
    }
}
