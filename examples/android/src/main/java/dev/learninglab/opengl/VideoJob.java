package dev.learninglab.opengl;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.opengl.EGLSurface;
import android.os.Handler;
import android.os.HandlerThread;
import android.system.Os;
import android.util.Log;
import android.view.Surface;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** 工作线程按序解码固定 SDR 样本。预览和导出共用处理后的 2D 颜色附件。 */
final class VideoJob {
    private static final String FIXTURE = "orientation-test.mp4";
    private static final int FRAME_RATE = 30;
    private static final int EXPECTED_FRAMES = 60;
    private static final int OUTPUT_WIDTH = 320, OUTPUT_HEIGHT = 240;
    private static final long STALL_NS = TimeUnit.SECONDS.toNanos(8);
    private static final int CODEC_TIMEOUT_US = 10_000;

    private VideoJob() {}

    static String run(AssetManager assets, Surface preview, int previewWidth, int previewHeight,
                      int effect, File output, BooleanSupplier cancelled) throws Exception {
        File staging = output == null ? null : File.createTempFile("video-effect-", ".mp4", output.getParentFile());
        try {
            int count = process(assets, preview, previewWidth, previewHeight, effect, staging, cancelled);
            if (count != EXPECTED_FRAMES) {
                throw new IllegalStateException("应处理 " + EXPECTED_FRAMES + " 帧，实得 " + count);
            }
            if (staging != null) {
                checkCancelled(cancelled);
                Os.rename(staging.getAbsolutePath(), output.getAbsolutePath());
                return "已导出 " + output.getName() + " · " + count + " 帧";
            }
            return "已预览 " + count + " 帧";
        } finally {
            if (staging != null && staging.exists() && !staging.delete()) {
                Log.w(PipelineRenderer.TAG, "Could not remove incomplete export");
            }
        }
    }

    private static int process(AssetManager assets, Surface preview, int previewWidth, int previewHeight,
                               int effect, File staging, BooleanSupplier cancelled) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        HandlerThread notifications = new HandlerThread("video-frame-available");
        try {
            try (AssetFileDescriptor clip = assets.openFd(FIXTURE)) {
                extractor.setDataSource(clip.getFileDescriptor(), clip.getStartOffset(), clip.getLength());
            }
            MediaFormat input = selectVideo(extractor);
            int width = input.getInteger(MediaFormat.KEY_WIDTH);
            int height = input.getInteger(MediaFormat.KEY_HEIGHT);
            if (width != OUTPUT_WIDTH || height != OUTPUT_HEIGHT) {
                throw new IllegalStateException("实验素材的分辨率应为 320×240");
            }
            boolean export = staging != null;
            notifications.start();
            try (Encoder encoder = export ? new Encoder(staging, width, height) : null;
                 EglSession egl = new EglSession(export)) {
                EGLSurface previewWindow = egl.window(preview);
                EGLSurface exportWindow = export ? egl.window(encoder.surface) : null;
                egl.current(previewWindow);
                try (VideoGl gl = new VideoGl(width, height, new Handler(notifications.getLooper()))) {
                    int count = decode(extractor, input, gl, egl, previewWindow, exportWindow, encoder,
                        previewWidth, previewHeight, width, height, effect, cancelled);
                    if (encoder != null) encoder.finish(cancelled, count);
                    return count;
                }
            }
        } finally {
            extractor.release();
            if (notifications.isAlive()) notifications.quitSafely();
        }
    }

    private static MediaFormat selectVideo(MediaExtractor extractor) {
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            MediaFormat format = extractor.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("video/")) {
                extractor.selectTrack(i);
                return format;
            }
        }
        throw new IllegalStateException("素材没有视频轨");
    }

    private static int decode(MediaExtractor input, MediaFormat format, VideoGl gl, EglSession egl,
                              EGLSurface preview, EGLSurface output, Encoder encoder,
                              int previewWidth, int previewHeight, int width, int height,
                              int effect, BooleanSupplier cancelled) throws Exception {
        String mime = format.getString(MediaFormat.KEY_MIME);
        if (mime == null) throw new IllegalStateException("视频 MIME 缺失");
        MediaCodec decoder = MediaCodec.createDecoderByType(mime);
        boolean started = false;
        try {
            decoder.configure(format, gl.decoderSurface(), null, 0);
            decoder.start();
            started = true;
            boolean inputEnded = false;
            boolean outputEnded = false;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long progress = System.nanoTime();
            long firstPts = -1, previousPts = -1, wallStart = 0;
            int count = 0;
            while (!outputEnded) {
                checkCancelled(cancelled);
                if (encoder != null) encoder.drain(0);
                if (!inputEnded) {
                    int in = decoder.dequeueInputBuffer(0);
                    if (in >= 0) {
                        ByteBuffer buffer = decoder.getInputBuffer(in);
                        if (buffer == null) throw new IllegalStateException("解码器输入缓冲不可用");
                        buffer.clear();
                        int bytes = input.readSampleData(buffer, 0);
                        if (bytes < 0) {
                            decoder.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputEnded = true;
                        } else {
                            decoder.queueInputBuffer(in, 0, bytes, input.getSampleTime(), 0);
                            input.advance();
                        }
                        progress = System.nanoTime();
                    }
                }
                int out = decoder.dequeueOutputBuffer(info, CODEC_TIMEOUT_US);
                if (out >= 0) {
                    boolean render = info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0;
                    outputEnded = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    long pts = info.presentationTimeUs;
                    decoder.releaseOutputBuffer(out, render);
                    if (render) {
                        if (count == 0) {
                            firstPts = pts;
                            wallStart = System.nanoTime();
                        } else if (pts <= previousPts) {
                            throw new IllegalStateException("实验素材的帧时间戳没有严格递增");
                        }
                        previousPts = pts;
                        long localPts = pts - firstPts;
                        if (encoder == null) pace(wallStart + localPts * 1000L, cancelled);
                        gl.awaitAndProcessFrame(effect, cancelled);
                        if (count == 0) gl.logFirstFrame();
                        gl.present(previewWidth, previewHeight);
                        egl.swap(preview);
                        if (encoder != null) {
                            encoder.drain(0);
                            egl.current(output);
                            try {
                                gl.present(width, height);
                                egl.presentationTime(output, localPts * 1000L);
                                egl.swap(output);
                            } finally {
                                egl.current(preview);
                            }
                        }
                        count++;
                    }
                    progress = System.nanoTime();
                } else if (System.nanoTime() - progress >= STALL_NS) {
                    throw new IllegalStateException("解码超时");
                }
            }
            GlTools.check("finish rendering");
            Log.i(PipelineRenderer.TAG, "VIDEO_DECODE_END frames=" + count + " firstPtsUs="
                + firstPts + " lastPtsUs=" + previousPts);
            return count;
        } finally {
            stopAndRelease(decoder, started);
        }
    }

    private static void pace(long deadline, BooleanSupplier cancelled) throws InterruptedException {
        long delay;
        while ((delay = deadline - System.nanoTime()) > 0) {
            checkCancelled(cancelled);
            TimeUnit.NANOSECONDS.sleep(Math.min(delay, TimeUnit.MILLISECONDS.toNanos(12)));
        }
    }

    static void checkCancelled(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) throw new CancellationException("已停止");
    }

    private static void stopAndRelease(MediaCodec codec, boolean started) {
        try {
            if (started) codec.stop();
        } finally {
            codec.release();
        }
    }

    private static final class Encoder implements AutoCloseable {
        private final MediaCodec codec;
        private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        private MediaMuxer muxer;
        private Surface surface;
        private boolean started, muxing, ended;
        private int track, frames;
        private long firstPts = -1, lastPts = -1;

        Encoder(File path, int width, int height) throws IOException {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            try {
                MediaFormat output = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
                output.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
                output.setInteger(MediaFormat.KEY_BIT_RATE, 1_500_000);
                output.setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE);
                output.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
                output.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline);
                output.setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709);
                output.setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED);
                output.setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO);
                codec.configure(output, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                surface = codec.createInputSurface();
                codec.start();
                started = true;
                muxer = new MediaMuxer(path.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            } catch (IOException | RuntimeException failure) {
                close();
                throw failure;
            }
        }

        void drain(long timeoutUs) {
            while (!ended) {
                int index = codec.dequeueOutputBuffer(info, timeoutUs);
                timeoutUs = 0;
                if (index == MediaCodec.INFO_TRY_AGAIN_LATER) return;
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (muxing) throw new IllegalStateException("编码器第二次改变输出格式");
                    track = muxer.addTrack(codec.getOutputFormat());
                    muxer.start();
                    muxing = true;
                } else if (index >= 0) {
                    try {
                        boolean config = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                        if (!config && info.size > 0) {
                            ByteBuffer window = codec.getOutputBuffer(index);
                            if (!muxing || window == null) throw new IllegalStateException("编码输出未就绪");
                            window.limit(info.offset + info.size);
                            window.position(info.offset);
                            muxer.writeSampleData(track, window, info);
                            if (frames == 0) firstPts = info.presentationTimeUs;
                            lastPts = info.presentationTimeUs;
                            frames++;
                        }
                        ended = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    } finally {
                        codec.releaseOutputBuffer(index, false);
                    }
                }
            }
        }

        void finish(BooleanSupplier cancelled, int expected) {
            codec.signalEndOfInputStream();
            long deadline = System.nanoTime() + STALL_NS;
            while (!ended) {
                checkCancelled(cancelled);
                if (System.nanoTime() >= deadline) throw new IllegalStateException("编码 EOS 超时");
                drain(CODEC_TIMEOUT_US);
            }
            if (frames != expected || !muxing) {
                throw new IllegalStateException("编码帧数不匹配: " + frames + "/" + expected);
            }
            muxing = false;
            muxer.stop();
            Log.i(PipelineRenderer.TAG, "VIDEO_EXPORT_END frames=" + frames
                + " firstPtsUs=" + firstPts + " lastPtsUs=" + lastPts);
        }

        @Override public void close() {
            try {
                if (muxer != null) {
                    try {
                        if (muxing) muxer.stop();
                    } finally {
                        muxer.release();
                    }
                }
            } finally {
                try {
                    stopAndRelease(codec, started);
                } finally {
                    if (surface != null) surface.release();
                }
            }
        }
    }
}
