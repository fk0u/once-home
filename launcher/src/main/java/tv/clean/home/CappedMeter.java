package tv.clean.home;

import android.os.Handler;
import androidx.media3.datasource.TransferListener;
import androidx.media3.exoplayer.upstream.BandwidthMeter;
import java.util.function.IntSupplier;
import tech.kousozo.tahoetv.core.SmoothPlay;

/** The real speed meter, seen through the quality cap SmoothPlay set, or the better quality it tries (0 = none). */
final class CappedMeter implements BandwidthMeter {
    private final BandwidthMeter real; private final IntSupplier cap, reach;
    CappedMeter(BandwidthMeter real, IntSupplier cap, IntSupplier reach) { this.real = real; this.cap = cap; this.reach = reach; }
    @Override public long getBitrateEstimate() { return SmoothPlay.believed(real.getBitrateEstimate(), cap.getAsInt(), reach.getAsInt()); }
    @Override public long getTimeToFirstByteEstimateUs() { return real.getTimeToFirstByteEstimateUs(); }
    @Override public TransferListener getTransferListener() { return real.getTransferListener(); }
    @Override public void addEventListener(Handler h, EventListener l) { real.addEventListener(h, l); }
    @Override public void removeEventListener(EventListener l) { real.removeEventListener(l); }
}
