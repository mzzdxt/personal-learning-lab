package dev.learninglab.media

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.SystemClock
import kotlin.math.abs

internal const val PCM_RATE = 48_000
internal const val PCM_SECONDS = 3

internal data class PcmCapture(
    val samples: ShortArray,
    val nativeBufferBytes: Int,
    val wallMillis: Long,
) {
    val peak: Int = samples.maxOf { abs(it.toInt()) }
}

// The caller requests RECORD_AUDIO before entering this function.
@SuppressLint("MissingPermission")
internal fun recordPcm(): PcmCapture {
    val minBuffer = AudioRecord.getMinBufferSize(
        PCM_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
    )
    check(minBuffer > 0) { "设备无法初始化 48 kHz 单声道 PCM（错误码 $minBuffer）" }
    val recorder = AudioRecord.Builder()
        .setAudioSource(MediaRecorder.AudioSource.MIC)
        .setAudioFormat(pcmFormat(AudioFormat.CHANNEL_IN_MONO))
        .setBufferSizeInBytes(minBuffer * 2)
        .build()

    try {
        check(recorder.state == AudioRecord.STATE_INITIALIZED)
        val samples = ShortArray(PCM_RATE * PCM_SECONDS)
        val started = SystemClock.elapsedRealtime()
        recorder.startRecording()
        check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)

        var offset = 0
        while (offset < samples.size) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            check(SystemClock.elapsedRealtime() - started < 8000) { "录音数据读取超时" }
            val requested = minOf(PCM_RATE / 50, samples.size - offset)
            val read = recorder.read(samples, offset, requested, AudioRecord.READ_NON_BLOCKING)
            check(read >= 0) { "读取录音失败（错误码 $read）" }
            offset += read
            if (read == 0) Thread.sleep(5)
        }
        return PcmCapture(
            samples,
            recorder.bufferSizeInFrames * Short.SIZE_BYTES,
            SystemClock.elapsedRealtime() - started,
        )
    } finally {
        try {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
        } finally {
            recorder.release()
        }
    }
}

// MODE_STATIC lets this short lab clip be uploaded as a single block of samples.
internal fun preparePcmPlayback(pcm: PcmCapture): AudioTrack {
    val track = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setAudioFormat(pcmFormat(AudioFormat.CHANNEL_OUT_MONO))
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(pcm.samples.size * Short.SIZE_BYTES)
        .build()

    try {
        val written = track.write(pcm.samples, 0, pcm.samples.size, AudioTrack.WRITE_BLOCKING)
        check(written == pcm.samples.size) { "回放缓冲写入了 $written 个采样" }
        return track
    } catch (error: Exception) {
        track.release()
        throw error
    }
}

private fun pcmFormat(channelMask: Int): AudioFormat = AudioFormat.Builder()
    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
    .setSampleRate(PCM_RATE)
    .setChannelMask(channelMask)
    .build()
