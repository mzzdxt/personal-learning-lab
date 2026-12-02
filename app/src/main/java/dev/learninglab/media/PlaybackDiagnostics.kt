package dev.learninglab.media

import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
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
    private var firstFrameMs: Long? = null
    private var hasPlayed = false
    private var seeking = false
    private var rebufferStartMs: Long? = null
    private var rebufferCount = 0
    private var rebufferTotalMs = 0L
    private var videoCounters: DecoderCounters? = null
    private var retiredDroppedCount = 0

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

    override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
        if (firstFrameMs != null) return
        val delayMs = renderTimeMs - openedAtMs
        firstFrameMs = delayMs
        log(eventTime, "first_frame open_to_frame_ms=$delayMs")
        publish()
    }

    override fun onPositionDiscontinuity(
        eventTime: AnalyticsListener.EventTime,
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
            seeking = true
            finishRebuffer(eventTime, "seek")
        }
    }

    override fun onEvents(player: Player, events: AnalyticsListener.Events) {
        val stateEvent = when {
            events.contains(AnalyticsListener.EVENT_PLAYBACK_STATE_CHANGED) -> AnalyticsListener.EVENT_PLAYBACK_STATE_CHANGED
            events.contains(AnalyticsListener.EVENT_PLAY_WHEN_READY_CHANGED) -> AnalyticsListener.EVENT_PLAY_WHEN_READY_CHANGED
            events.contains(AnalyticsListener.EVENT_IS_PLAYING_CHANGED) -> AnalyticsListener.EVENT_IS_PLAYING_CHANGED
            events.contains(AnalyticsListener.EVENT_PLAYBACK_SUPPRESSION_REASON_CHANGED) ->
                AnalyticsListener.EVENT_PLAYBACK_SUPPRESSION_REASON_CHANGED
            events.contains(AnalyticsListener.EVENT_POSITION_DISCONTINUITY) -> AnalyticsListener.EVENT_POSITION_DISCONTINUITY
            else -> return
        }
        val event = events.getEventTime(stateEvent)
        val state = player.playbackState
        val ready = state == Player.STATE_READY
        if (player.isPlaying) hasPlayed = true
        if (ready) seeking = false

        val buffering = state == Player.STATE_BUFFERING
        val rebuffering = hasPlayed && player.playWhenReady && buffering && !seeking &&
            player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
        if (rebuffering && rebufferStartMs == null) {
            rebufferStartMs = event.realtimeMs
            log(event, "rebuffer_start buffered_ms=${player.totalBufferedDuration}")
        } else if (!rebuffering) {
            val reason = when {
                ready -> "ready"
                !player.playWhenReady -> "pause"
                else -> "interrupted"
            }
            finishRebuffer(event, reason)
        }
        val stateName = when (state) {
            Player.STATE_BUFFERING -> "buffering"
            Player.STATE_READY -> "ready"
            Player.STATE_ENDED -> "ended"
            else -> "idle"
        }
        log(
            event,
            "state=$stateName playing=${player.isPlaying} buffered_ms=${player.totalBufferedDuration} " +
                "rebuffers=$rebufferCount rebuffer_ms=$rebufferTotalMs dropped_total=${droppedCount()}",
        )
        publish()
    }

    override fun onPlayerReleased(eventTime: AnalyticsListener.EventTime) {
        finishRebuffer(eventTime, "release")
    }

    override fun onVideoEnabled(eventTime: AnalyticsListener.EventTime, decoderCounters: DecoderCounters) {
        videoCounters = decoderCounters
        publish()
    }

    override fun onVideoDisabled(eventTime: AnalyticsListener.EventTime, decoderCounters: DecoderCounters) {
        decoderCounters.ensureUpdated()
        retiredDroppedCount += decoderCounters.droppedBufferCount
        videoCounters = null
        log(eventTime, "video_disabled dropped_total=$retiredDroppedCount")
        publish()
    }

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime,
        droppedFrames: Int,
        elapsedMs: Long,
    ) {
        log(eventTime, "render_drops frames=$droppedFrames sample_ms=$elapsedMs")
        publish()
    }

    fun publish() {
        val bandwidth = estimateKbps?.let { "$it kb/s" } ?: "等待网络样本"
        val startup = firstFrameMs?.let { "$it ms" } ?: "等待帧"
        val buffering = if (rebufferStartMs != null) " · 正在等待" else ""
        display(buildString {
            appendLine("视频输入 $video")
            if (isHls) appendLine("带宽估算 $bandwidth")
            appendLine("打开到首帧 $startup · 渲染器丢帧 ${droppedCount()}")
            append("再缓冲 $rebufferCount 次 · $rebufferTotalMs ms$buffering")
        })
    }

    private fun finishRebuffer(event: AnalyticsListener.EventTime, reason: String) {
        val started = rebufferStartMs ?: return
        val elapsed = (event.realtimeMs - started).coerceAtLeast(0)
        rebufferStartMs = null
        rebufferCount++
        rebufferTotalMs += elapsed
        log(event, "rebuffer_end reason=$reason duration_ms=$elapsed total_ms=$rebufferTotalMs")
    }

    private fun droppedCount(): Int {
        val live = videoCounters
        live?.ensureUpdated()
        return retiredDroppedCount + (live?.droppedBufferCount ?: 0)
    }

    private fun log(event: AnalyticsListener.EventTime, detail: String) {
        Log.i(
            "MediaLabPlayback",
            "source=$source elapsed_ms=${event.realtimeMs - openedAtMs} position_ms=${event.currentPlaybackPositionMs} $detail",
        )
    }
}
