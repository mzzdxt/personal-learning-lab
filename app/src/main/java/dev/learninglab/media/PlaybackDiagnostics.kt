package dev.learninglab.media

import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener

@OptIn(UnstableApi::class)
internal class PlaybackDiagnostics(
    private val isHls: Boolean,
    private val display: (String) -> Unit,
) : AnalyticsListener {
    private val openedAtMs = SystemClock.elapsedRealtime()
    private val source = if (isHls) "hls" else "file"
    private var estimateKbps: Long? = null
    private var video = "等待视频输入"

    override fun onBandwidthEstimate(
        eventTime: AnalyticsListener.EventTime,
        totalLoadTimeMs: Int,
        totalBytesLoaded: Long,
        bitrateEstimate: Long,
    ) {
        if (!isHls || totalBytesLoaded <= 0) return
        estimateKbps = bitrateEstimate / 1000
        log(
            eventTime,
            "bandwidth estimate_kbps=$estimateKbps sample_bytes=$totalBytesLoaded sample_ms=$totalLoadTimeMs",
        )
        publish()
    }

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?,
    ) {
        val bitrate = format.averageBitrate.takeIf { it > 0 } ?: format.peakBitrate
        video = if (format.width > 0 && format.height > 0) {
            "${format.width} × ${format.height}"
        } else {
            format.sampleMimeType ?: "尺寸未知"
        }
        if (bitrate > 0) video += " · ${bitrate / 1000} kb/s"
        log(
            eventTime,
            "video width=${format.width} height=${format.height} bitrate_kbps=${bitrate / 1000} estimate_kbps=$estimateKbps",
        )
        publish()
    }

    private fun publish() {
        val bandwidth = estimateKbps?.let { "$it kb/s" } ?: "等待网络样本"
        display(if (isHls) "视频输入 $video\n带宽估算 $bandwidth" else "视频输入 $video")
    }

    private fun log(event: AnalyticsListener.EventTime, detail: String) {
        Log.i(
            "MediaLabPlayback",
            "source=$source elapsed_ms=${event.realtimeMs - openedAtMs} position_ms=${event.currentPlaybackPositionMs} $detail",
        )
    }
}
