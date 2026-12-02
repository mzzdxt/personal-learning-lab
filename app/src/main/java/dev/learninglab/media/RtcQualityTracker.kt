package dev.learninglab.media

import org.webrtc.RTCStats
import org.webrtc.RTCStatsReport
import java.util.Locale

internal class RtcQualityTracker {
    private var previous: RTCStats? = null

    fun sample(report: RTCStatsReport, selected: SelectedIcePath?): RtcQuality {
        val video = report.statsMap.values.firstOrNull {
            it.type == "inbound-rtp" && (it.members["kind"] ?: it.members["mediaType"]) == "video"
        }
        val before = previous?.takeIf { it.id == video?.id }
        previous = video
        val intervalMs = if (before != null && video != null) {
            ((video.timestampUs - before.timestampUs) / 1_000.0).takeIf { it > 0 }
        } else {
            null
        }

        fun delta(key: String): Long? {
            if (intervalMs == null) return null
            val start = (before?.members?.get(key) as? Number)?.toLong() ?: return null
            val end = (video?.members?.get(key) as? Number)?.toLong() ?: return null
            return (end - start).takeIf { key == "packetsLost" || it >= 0 }
        }

        fun framesPerSecond(key: String): Double? {
            val elapsed = intervalMs ?: return null
            return delta(key)?.let { it * 1_000.0 / elapsed }
        }

        return RtcQuality(
            intervalMs = intervalMs,
            rttMs = selected?.pair.milliseconds("currentRoundTripTime"),
            jitterMs = video.milliseconds("jitter"),
            receivedPackets = delta("packetsReceived"),
            lostPackets = delta("packetsLost"),
            receivedFps = framesPerSecond("framesReceived"),
            decodedFps = framesPerSecond("framesDecoded"),
        )
    }

    private fun RTCStats?.milliseconds(key: String) =
        (this?.members?.get(key) as? Number)?.toDouble()?.times(1_000)
}

internal data class RtcQuality(
    val intervalMs: Double?,
    val rttMs: Double?,
    val jitterMs: Double?,
    val receivedPackets: Long?,
    val lostPackets: Long?,
    val receivedFps: Double?,
    val decodedFps: Double?,
) {
    private val lossPercent: Double?
        get() {
            val received = receivedPackets ?: return null
            val lost = lostPackets?.coerceAtLeast(0) ?: return null
            val total = (received + lost).takeIf { it > 0 } ?: return null
            return 100.0 * lost / total
        }

    fun label() =
        "往返 ${rttMs.format("—")} ms · 抖动 ${jitterMs.format("—")} ms\n" +
            "视频丢包 ${lossPercent.format("—")}% · 接收 ${receivedFps.format("—")} fps · 解码 ${decodedFps.format("—")} fps"

    fun logLine() =
        "quality interval_ms=${intervalMs.format()} rtt_ms=${rttMs.format()} jitter_ms=${jitterMs.format()}" +
            " recv_delta=${receivedPackets ?: "na"} lost_delta=${lostPackets ?: "na"} loss_pct=${lossPercent.format()}" +
            " recv_fps=${receivedFps.format()} decode_fps=${decodedFps.format()}"

    private fun Double?.format(missing: String = "na") =
        this?.let { String.format(Locale.US, "%.1f", it) } ?: missing
}
