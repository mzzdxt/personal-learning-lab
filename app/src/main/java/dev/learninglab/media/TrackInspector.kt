package dev.learninglab.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri

internal fun inspectTracks(context: Context, uri: Uri): String {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        val count = extractor.trackCount
        if (count == 0) return "文件中没有检测到媒体轨道。"

        return buildString {
            appendLine("媒体轨道：$count")
            for (index in 0 until count) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: "未知"
                appendLine()
                appendLine("轨道 $index · $mime")
                when {
                    mime.startsWith("video/") -> {
                        if (format.containsKey(MediaFormat.KEY_WIDTH) &&
                            format.containsKey(MediaFormat.KEY_HEIGHT)
                        ) {
                            val width = format.getInteger(MediaFormat.KEY_WIDTH)
                            val height = format.getInteger(MediaFormat.KEY_HEIGHT)
                            appendLine("画面：$width × $height")
                        }
                    }
                    mime.startsWith("audio/") -> {
                        if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            appendLine("采样率：${format.getInteger(MediaFormat.KEY_SAMPLE_RATE)} Hz")
                        }
                        if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            appendLine("声道数：${format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)}")
                        }
                    }
                }
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    val durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000
                    appendLine("轨道时长：$durationMs ms")
                }
            }
        }.trimEnd()
    } finally {
        extractor.release()
    }
}
