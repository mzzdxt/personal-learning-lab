package dev.learninglab.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Codec
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer

internal enum class TrimMode(val label: String) {
    SYNC("关键帧裁剪"),
    EXACT("精确裁剪"),
}

internal data class TrimPlan(val requestedStartUs: Long, val startUs: Long, val endUs: Long)

internal fun findTrimPlan(context: Context, uri: Uri, startUs: Long, endUs: Long, mode: TrimMode): TrimPlan {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        val videoTrack = (0 until extractor.trackCount).firstOrNull { index ->
            extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
        } ?: error("素材中没有视频轨。")
        val format = extractor.getTrackFormat(videoTrack)
        if (format.containsKey(MediaFormat.KEY_DURATION)) {
            val durationUs = format.getLong(MediaFormat.KEY_DURATION)
            require(durationUs <= 0 || endUs <= durationUs) { "结束时间超过视频轨的时长。" }
        }
        val clipStartUs = if (mode == TrimMode.SYNC) {
            extractor.selectTrack(videoTrack)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            extractor.sampleTime.also { time ->
                check(time in 0..startUs && extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    "在请求时间之前找不到可用关键帧，请使用精确裁剪。"
                }
            }
        } else {
            startUs
        }
        return TrimPlan(startUs, clipStartUs, endUs)
    } finally {
        extractor.release()
    }
}

@OptIn(UnstableApi::class)
internal fun clippedEditorItem(uri: Uri, plan: TrimPlan, mode: TrimMode): MediaItem {
    val clip = MediaItem.ClippingConfiguration.Builder()
        .setStartPositionUs(plan.startUs)
        .setEndPositionUs(plan.endUs)
        .setStartsAtKeyFrame(mode == TrimMode.SYNC)
        .build()
    return MediaItem.Builder().setUri(uri).setClippingConfiguration(clip).build()
}

@OptIn(UnstableApi::class)
internal fun trimItem(uri: Uri, plan: TrimPlan, mode: TrimMode, splitGrayscale: Boolean): EditedMediaItem =
    EditedMediaItem.Builder(clippedEditorItem(uri, plan, mode))
        .setEffects(Effects(emptyList(), editorEffects(splitGrayscale)))
        .build()

@OptIn(UnstableApi::class)
internal fun trimTransformer(context: Context, mode: TrimMode, listener: Transformer.Listener): Transformer {
    val builder = Transformer.Builder(context).addListener(listener)
    if (mode == TrimMode.EXACT) {
        val encoderFactory = DefaultEncoderFactory.Builder(context).build()
        builder
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(object : Codec.EncoderFactory by encoderFactory {
                override fun videoNeedsEncoding() = true
                override fun audioNeedsEncoding() = true
            })
    }
    return builder.build()
}

@OptIn(UnstableApi::class)
internal fun conversionLabel(conversion: Int): String = when (conversion) {
    ExportResult.CONVERSION_PROCESS_TRANSMUXED -> "复制压缩样本"
    ExportResult.CONVERSION_PROCESS_TRANSCODED -> "重新编码"
    ExportResult.CONVERSION_PROCESS_TRANSMUXED_AND_TRANSCODED -> "复制及重新编码"
    else -> "无记录"
}
