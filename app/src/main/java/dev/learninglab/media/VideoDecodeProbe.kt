package dev.learninglab.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import java.util.concurrent.atomic.AtomicInteger

internal fun traceVideoDecode(
    context: Context,
    uri: Uri,
    surface: Surface,
    render: Boolean,
): String {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        val videoTrack = (0 until extractor.trackCount).firstOrNull { index ->
            extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
        } ?: error("文件中没有可识别的视频轨。")
        val format = extractor.getTrackFormat(videoTrack)
        val mime = checkNotNull(format.getString(MediaFormat.KEY_MIME))
        extractor.selectTrack(videoTrack)

        val codec = MediaCodec.createDecoderByType(mime)
        try {
            codec.configure(format, surface, null, 0)
            val report = DecodeTrace(mime, codec.name)
            codec.setOnFrameRenderedListener(
                { _, _, _ -> report.rendered.incrementAndGet() },
                Handler(Looper.getMainLooper()),
            )
            codec.start()
            drainVideo(extractor, codec, report, render)
            return report.asText()
        } finally {
            codec.release()
        }
    } finally {
        extractor.release()
    }
}

private fun drainVideo(extractor: MediaExtractor, codec: MediaCodec, report: DecodeTrace, render: Boolean) {
    val info = MediaCodec.BufferInfo()
    var inputEnded = false
    var outputEnded = false
    var lastProgress = System.nanoTime()
    var renderAnchorNs = 0L
    var lastRenderNs = 0L

    while (!outputEnded) {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        if (!inputEnded) {
            val inputIndex = codec.dequeueInputBuffer(5_000L)
            if (inputIndex >= 0) {
                val buffer = checkNotNull(codec.getInputBuffer(inputIndex))
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) {
                    codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputEnded = true
                } else {
                    val flags = extractor.sampleFlags
                    check(flags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED == 0) { "此实验需要未加密的视频。" }
                    check(flags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME == 0) { "此实验需要完整视频样本。" }
                    val ptsUs = extractor.sampleTime
                    codec.queueInputBuffer(inputIndex, 0, size, ptsUs, 0)
                    report.recordInput(ptsUs, size, flags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                    extractor.advance()
                }
                lastProgress = System.nanoTime()
            }
        }

        val outputIndex = codec.dequeueOutputBuffer(info, 10_000L)
        when {
            outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                report.outputFormat = codec.outputFormat
                lastProgress = System.nanoTime()
            }
            outputIndex >= 0 -> {
                val isFrame = info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                if (isFrame) report.recordOutput(info.presentationTimeUs)
                if (render && isFrame) {
                    if (renderAnchorNs == 0L) renderAnchorNs = System.nanoTime() + 35_000_000L
                    val targetNs = renderAnchorNs + (info.presentationTimeUs - report.firstOutputUs) * 1000L
                    // Keep only a short lead to avoid queuing a long stretch of frames on the Surface.
                    sleepUntil(targetNs - 10_000_000L)
                    codec.releaseOutputBuffer(outputIndex, targetNs)
                    report.submitted++
                    lastRenderNs = maxOf(lastRenderNs, targetNs)
                } else {
                    codec.releaseOutputBuffer(outputIndex, false)
                }
                outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                lastProgress = System.nanoTime()
            }
        }
        check(System.nanoTime() - lastProgress < 8_000_000_000L) { "解码器 8 秒没有输入或输出进展。" }
    }
    if (lastRenderNs != 0L) sleepUntil(lastRenderNs + 300_000_000L)
}

private fun sleepUntil(targetNs: Long) {
    val remaining = targetNs - System.nanoTime()
    if (remaining > 0) {
        Thread.sleep(remaining / 1_000_000L, (remaining % 1_000_000L).toInt())
    }
}

private class DecodeTrace(private val mime: String, private val codecName: String) {
    val rendered = AtomicInteger()
    var submitted = 0
    var outputFormat: MediaFormat? = null
    var firstOutputUs = 0L
        private set

    private var inputCount = 0
    private var outputCount = 0
    private var lastOutputUs = 0L
    private val inputExamples = mutableListOf<String>()
    private val outputExamples = mutableListOf<Long>()

    fun recordInput(ptsUs: Long, bytes: Int, keyFrame: Boolean) {
        inputCount++
        if (inputExamples.size < 8) {
            val key = if (keyFrame) " · 同步样本" else ""
            inputExamples += "$ptsUs µs · $bytes B$key"
        }
    }

    fun recordOutput(ptsUs: Long) {
        if (outputCount == 0) firstOutputUs = ptsUs
        outputCount++
        lastOutputUs = ptsUs
        if (outputExamples.size < 8) outputExamples += ptsUs
    }

    fun asText(): String = buildString {
        appendLine("输入格式 $mime")
        appendLine("解码器 $codecName")
        outputFormat?.let { format ->
            if (format.containsKey(MediaFormat.KEY_WIDTH) && format.containsKey(MediaFormat.KEY_HEIGHT)) {
                appendLine("输出尺寸 ${format.getInteger(MediaFormat.KEY_WIDTH)} × ${format.getInteger(MediaFormat.KEY_HEIGHT)}")
            }
        }
        appendLine("输入 $inputCount 个压缩样本 · 输出 $outputCount 帧")
        appendLine("提交 Surface $submitted 帧 · 渲染回调 ${rendered.get()} 次")
        if (outputCount > 0) appendLine("输出 PTS 范围 $firstOutputUs–$lastOutputUs µs")
        appendLine("收到输出 EOS")
        appendLine()
        appendLine("最先送入的样本（PTS 和字节数）")
        inputExamples.forEach { appendLine(it) }
        appendLine()
        appendLine("最先取出的帧 PTS（µs）")
        append(outputExamples.joinToString("、"))
    }
}
