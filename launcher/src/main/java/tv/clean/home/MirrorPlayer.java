package tv.clean.home;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.H264;

/** Draws a phone's pictures the moment they are ready and plays its sound. When it falls behind only the newest picture is drawn.
 *  Fed from the phone's connection; draws on a thread of its own. */
final class MirrorPlayer {
    private static final String AVC = "video/avc";
    /** Sound waiting to be heard: enough for a busy Wi-Fi, little enough to stay with the picture. */
    private static final int SOUND_MS = 80, SOUND_MAX_MS = 140;

    private final MirrorSession session;
    private Surface surface;
    private int w, h, rate;
    private byte[] config;
    private volatile MediaCodec codec;
    private Thread drawing;
    private boolean whole; // the decoder has what the next picture builds on
    private int failed;
    private AudioTrack track;
    private int written;
    private boolean tight;
    private long heard;

    MirrorPlayer(MirrorSession s) { session = s; }

    private static int fps;
    /** Pictures a second this TV's decoder can keep up with: 60 where it says so, else 30. */
    static synchronized int fps() {
        if (fps == 0) try {
            MediaCodec k = MediaCodec.createDecoderByType(AVC);
            try { fps = k.getCodecInfo().getCapabilitiesForType(AVC).getVideoCapabilities().areSizeAndRateSupported(1280, 720, 60) ? 60 : 30; } finally { k.release(); }
        } catch (IOException | RuntimeException e) { fps = 30; }
        return fps;
    }

    synchronized boolean ready() { return surface != null; }

    /** What to draw on; null when it goes away, and then nothing touches it any more once this returns. */
    synchronized void surface(Surface s) { if (surface == s) return; surface = s; build(); }

    /** [rate]: samples a second of the phone's sound, 0 for none. */
    synchronized void shape(int w, int h, byte[] config, int rate) { this.w = w; this.h = h; this.config = config; if (rate != this.rate) quiet(); this.rate = rate; build(); }

    synchronized void release() { surface = null; config = null; tear(); quiet(); }

    private void build() {
        tear();
        if (surface == null || config == null) return;
        try { codec = start(true); }
        catch (IOException | RuntimeException e) {
            try { codec = start(false); } catch (IOException | RuntimeException again) { DiagLog.add("mirror", "dekoder: " + again); session.end("tv_codec"); return; }
        }
        MediaCodec k = codec;
        drawing = new Thread(() -> draw(k), "once-mirror-draw");
        drawing.setPriority(Thread.MAX_PRIORITY);
        drawing.start();
        session.wantKey();
    }

    /** [quick]: also ask for what makes the decoder give pictures back at once; not every one takes it. */
    private MediaCodec start(boolean quick) throws IOException {
        MediaFormat f = MediaFormat.createVideoFormat(AVC, w, h);
        for (byte[] u : H264.units(config)) {
            if (H264.type(u) == 7) f.setByteBuffer("csd-0", ByteBuffer.wrap(quick ? H264.inOrder(u) : u));
            else if (H264.type(u) == 8) f.setByteBuffer("csd-1", ByteBuffer.wrap(u));
        }
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, Math.max(512 * 1024, w * h));
        MediaCodec k = MediaCodec.createDecoderByType(AVC);
        try {
            if (quick) {
                f.setInteger(MediaFormat.KEY_PRIORITY, 0);
                if (Build.VERSION.SDK_INT >= 30 && k.getCodecInfo().getCapabilitiesForType(AVC).isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_LowLatency)) f.setInteger(MediaFormat.KEY_LOW_LATENCY, 1);
                String chip = k.getName().toLowerCase(java.util.Locale.ROOT); // before Android 11 each chip maker had its own switch
                if (chip.contains("amlogic")) f.setInteger("vendor.low-latency.enable", 1);
                else if (chip.contains("mtk") || chip.contains("mediatek")) f.setInteger("vdec-lowlatency", 1);
            }
            k.configure(f, surface, null, 0);
            k.start();
            k.setOnFrameRenderedListener((x, time, nano) -> {
                long late = (System.nanoTime() - nano) / 1000; // some decoders leave the moment out
                timed = true; session.shown(time, late < 0 || late > 1_000_000 ? 0 : late);
            }, new Handler(Looper.getMainLooper()));
            whole = false; timed = false;
            return k;
        } catch (RuntimeException e) { k.release(); throw e; }
    }
    private volatile boolean timed; // this decoder says when a picture reached the screen

    private void tear() {
        MediaCodec k = codec; codec = null; whole = false;
        if (k == null) return;
        try { drawing.join(500); } catch (InterruptedException ignored) {}
        try { k.release(); } catch (RuntimeException ignored) {}
    }

    /** A picture from the phone; [from] is where it starts in [b]. Waits while the decoder is full: the phone notices, and sends less. */
    synchronized void picture(boolean key, long time, byte[] b, int from) {
        MediaCodec k = codec; int size = b.length - from;
        if (k == null || !key && !whole) { if (k != null) session.wantKey(); return; }
        try {
            int i = k.dequeueInputBuffer(250_000);
            ByteBuffer in = i < 0 ? null : k.getInputBuffer(i);
            if (in == null || in.capacity() < size) { if (i >= 0) k.queueInputBuffer(i, 0, 0, time, 0); whole = false; session.wantKey(); return; }
            in.clear(); in.put(b, from, size);
            k.queueInputBuffer(i, 0, size, time, 0);
            if (key) { whole = true; failed = 0; }
        } catch (IllegalStateException e) { // the decoder gave up
            DiagLog.add("mirror", "dekoder berhenti: " + e);
            if (++failed > 4) session.end("tv_codec"); else build();
        }
    }

    private void draw(MediaCodec k) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int have = -1; long time = 0;
        try {
            while (codec == k) {
                int o = k.dequeueOutputBuffer(info, have < 0 ? 30_000 : 0);
                if (o >= 0) { if (have >= 0) k.releaseOutputBuffer(have, false); have = o; time = info.presentationTimeUs; } // a newer one is there already
                else if (o == MediaCodec.INFO_TRY_AGAIN_LATER && have >= 0) { k.releaseOutputBuffer(have, true); have = -1; if (!timed) session.shown(time, 0); }
            }
        } catch (IllegalStateException e) { /* picture() meets the same and starts a new one */ }
    }

    synchronized void sound(byte[] b, int from) {
        if (rate < 8000 || rate > 48_000 || surface == null) return;
        if (track == null) track = speaker();
        if (track == null) return;
        long now = SystemClock.elapsedRealtime();
        if (now - heard > 300 && written - track.getPlaybackHeadPosition() <= 0) begin(track); // nothing is sent while the phone is silent
        heard = now;
        int played = track.getPlaybackHeadPosition(), waiting = written - played;
        if (tight && played > 0) { tight = false; if (Build.VERSION.SDK_INT >= 24) track.setBufferSizeInFrames(rate * SOUND_MAX_MS / 1000); }
        if (waiting > rate * SOUND_MAX_MS / 1000) return; // a short gap rather than sound that trails behind
        int n = track.write(b, from, (b.length - from) & ~3, AudioTrack.WRITE_NON_BLOCKING);
        if (n > 0) written += n / 4;
    }

    private AudioTrack speaker() {
        int bytes = Math.max(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT), rate * 4 * SOUND_MAX_MS / 1000);
        AudioTrack t = new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build(),
                new AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(), bytes, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE);
        if (t.getState() != AudioTrack.STATE_INITIALIZED) { t.release(); return null; }
        begin(t);
        return t;
    }

    /** Is heard once [SOUND_MS] of sound is there; after that there is room for more. */
    private void begin(AudioTrack t) {
        t.pause(); t.flush();
        if (Build.VERSION.SDK_INT >= 24) t.setBufferSizeInFrames(rate * SOUND_MS / 1000);
        tight = true; written = 0; t.play();
    }

    private void quiet() { if (track != null) { try { track.release(); } catch (RuntimeException ignored) {} track = null; } }
}
