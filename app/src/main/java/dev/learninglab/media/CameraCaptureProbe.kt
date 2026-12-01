package dev.learninglab.media

import android.graphics.ImageFormat
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import kotlin.math.ceil

internal enum class CameraProbeMode(
    val label: String,
    val strategy: Int,
    val workMillis: Long,
) {
    BASELINE("基线", ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST, 0),
    KEEP_LATEST("慢分析 · 只保留最新帧", ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST, 120),
    BLOCK_PRODUCER("慢分析 · 阻塞生产", ImageAnalysis.STRATEGY_BLOCK_PRODUCER, 120),
}

internal class CameraCaptureProbe(private val mode: CameraProbeMode) {
    private var warmUpFrames = 4
    private val sensorTimes = mutableListOf<Long>()
    private val callbackTimes = mutableListOf<Long>()

    fun analyze(image: ImageProxy): String? {
        if (sensorTimes.size == SAMPLE_COUNT) return null
        if (warmUpFrames > 0) {
            warmUpFrames--
            simulateWork()
            return null
        }
        sensorTimes += image.imageInfo.timestamp
        callbackTimes += SystemClock.elapsedRealtimeNanos()
        simulateWork()

        if (sensorTimes.size < SAMPLE_COUNT) return null
        val format = if (image.format == ImageFormat.YUV_420_888) "YUV_420_888" else image.format.toString()
        val layout = image.planes.mapIndexed { index, plane ->
            "平面 ${listOf("Y", "U", "V").getOrElse(index) { index.toString() }}：" +
                "行步长 ${plane.rowStride}，像素步长 ${plane.pixelStride}"
        }.joinToString("\n")
        return formatResult(
            "${mode.label} · ${image.width} × ${image.height} · $format",
            layout,
        )
    }

    private fun formatResult(header: String, layout: String): String = buildString {
        appendLine(header)
        appendLine(layout)
        appendLine("分析帧数：${sensorTimes.size}，每帧模拟处理 ${mode.workMillis} ms")
        appendLine(summarize("帧时间戳", sensorTimes))
        append(summarize("回调到达", callbackTimes))
    }

    private fun simulateWork() {
        if (mode.workMillis > 0) Thread.sleep(mode.workMillis)
    }

    private fun summarize(label: String, times: List<Long>): String {
        val deltas = times.zipWithNext { previous, next -> next - previous }.sorted()
        val middle = deltas[deltas.size / 2] / 1_000_000
        val percentile95 = deltas[ceil(deltas.size * 0.95).toInt() - 1] / 1_000_000
        return "${label}间隔：中位 ${middle} ms，P95 ${percentile95} ms"
    }

    private companion object {
        const val SAMPLE_COUNT = 24
    }
}
