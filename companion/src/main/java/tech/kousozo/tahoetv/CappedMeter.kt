package tech.kousozo.tahoetv

import android.os.Handler
import androidx.media3.exoplayer.upstream.BandwidthMeter
import tech.kousozo.tahoetv.core.SmoothPlay

/** The real speed meter, seen through the quality cap SmoothPlay set, or the better quality it tries (0 = none). */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class CappedMeter(private val real: BandwidthMeter, private val cap: () -> Int, private val reach: () -> Int) : BandwidthMeter {
    override fun getBitrateEstimate() = SmoothPlay.believed(real.bitrateEstimate, cap(), reach())
    override fun getTimeToFirstByteEstimateUs() = real.timeToFirstByteEstimateUs
    override fun getTransferListener() = real.transferListener
    override fun addEventListener(h: Handler, l: BandwidthMeter.EventListener) = real.addEventListener(h, l)
    override fun removeEventListener(l: BandwidthMeter.EventListener) = real.removeEventListener(l)
}
