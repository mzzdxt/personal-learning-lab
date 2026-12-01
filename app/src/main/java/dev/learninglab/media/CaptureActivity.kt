package dev.learninglab.media

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.Future

class CaptureActivity : ComponentActivity() {
    private val audioWorker = Executors.newSingleThreadExecutor()
    private val cameraWorker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var recording: Future<*>? = null
    private var pcm: PcmCapture? = null
    private var playback: AudioTrack? = null
    private var audioRun = 0
    private var cameraRun = 0
    private var pendingMode = CameraProbeMode.BASELINE
    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraUseCases = emptyArray<UseCase>()
    private lateinit var audioStatus: TextView
    private lateinit var cameraStatus: TextView
    private lateinit var recordButton: Button
    private lateinit var playButton: Button
    private lateinit var previewView: PreviewView

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else audioStatus.text = "需要麦克风权限才能录制 PCM。"
    }
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startCamera(pendingMode) else cameraStatus.text = "需要相机权限才能分析帧。"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val margin = dp(16)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(margin, margin, margin, margin)
        }

        content.addView(TextView(this).apply {
            text = "PCM · 48 kHz / 单声道 / 16 bit"
            textSize = 18f
        })
        recordButton = content.addButton("录制 3 秒") {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startRecording()
            } else {
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        playButton = content.addButton("回放刚才的录音") { playRecording() }
        playButton.isEnabled = false
        audioStatus = TextView(this).apply { text = "录制后显示样本数、峰值和读取耗时。" }
        content.addView(audioStatus)

        content.addView(TextView(this).apply {
            text = "相机 · YUV 帧与背压"
            textSize = 18f
            setPadding(0, margin, 0, 0)
        })
        for (mode in CameraProbeMode.entries) {
            content.addButton(mode.label) {
                pendingMode = mode
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    startCamera(mode)
                } else {
                    cameraPermission.launch(Manifest.permission.CAMERA)
                }
            }
        }
        cameraStatus = TextView(this).apply { text = "选择一种分析策略，每次统计 24 帧。" }
        content.addView(cameraStatus)
        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        content.addView(previewView, MATCH_PARENT, dp(200))
        setContentView(ScrollView(this).apply { addView(content) })
    }

    override fun onStop() {
        audioRun++
        if (recording != null) {
            recording?.cancel(true)
            recording = null
            recordButton.isEnabled = true
            playButton.isEnabled = pcm != null
            audioStatus.text = "录制已取消。"
        }
        if (playback != null) audioStatus.text = "回放已停止。"
        releasePlayback()
        cameraRun++
        unbindCamera()
        handler.removeCallbacksAndMessages(null)
        super.onStop()
    }

    override fun onDestroy() {
        audioWorker.shutdownNow()
        cameraWorker.shutdownNow()
        super.onDestroy()
    }

    private fun startRecording() {
        releasePlayback()
        val run = ++audioRun
        recordButton.isEnabled = false
        playButton.isEnabled = false
        audioStatus.text = "正在录制 PCM…"
        recording = audioWorker.submit {
            val result = runCatching { recordPcm() }
            runOnUiThread {
                if (run != audioRun) return@runOnUiThread
                recording = null
                recordButton.isEnabled = true
                result.onSuccess { clip ->
                    pcm = clip
                    audioStatus.text = "${clip.samples.size} 个采样 · ${clip.samples.size * Short.SIZE_BYTES} 字节\n" +
                        "录音缓冲 ${clip.nativeBufferBytes} 字节 · 读取耗时 ${clip.wallMillis} ms\n" +
                        "幅度峰值 ${clip.peak} / 32768"
                }.onFailure { error ->
                    audioStatus.text = "录音失败：${error.message ?: error.javaClass.simpleName}"
                }
                playButton.isEnabled = pcm != null
            }
        }
    }

    private fun playRecording() {
        val clip = pcm ?: return
        releasePlayback()
        try {
            val track = preparePcmPlayback(clip)
            playback = track
            track.notificationMarkerPosition = clip.samples.size
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(reachedTrack: AudioTrack) {
                    if (playback !== reachedTrack) return
                    val frames = reachedTrack.playbackHeadPosition
                    releasePlayback()
                    audioStatus.text = "回放完成 · 播放头 $frames 帧 · 录音峰值 ${clip.peak}"
                    playButton.isEnabled = true
                }

                override fun onPeriodicNotification(track: AudioTrack) = Unit
            }, handler)
            track.play()
            playButton.isEnabled = false
            audioStatus.text = "正在回放 ${clip.samples.size} 帧…"
        } catch (error: Exception) {
            releasePlayback()
            playButton.isEnabled = true
            audioStatus.text = "回放失败：${error.message ?: error.javaClass.simpleName}"
        }
    }

    private fun releasePlayback() {
        playback?.release()
        playback = null
        playButton.isEnabled = pcm != null && recording == null
    }

    private fun startCamera(mode: CameraProbeMode) {
        val run = ++cameraRun
        unbindCamera()
        cameraStatus.text = "${mode.label} · 正在采样…"
        val providerFuture = ProcessCameraProvider.getInstance(this)
        val timeout = Runnable {
            if (run == cameraRun) {
                cameraRun++
                unbindCamera()
                cameraStatus.text = "相机采样超时。"
            }
        }
        handler.postDelayed(timeout, 15_000)
        providerFuture.addListener({
            if (run == cameraRun) {
                try {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                        .setBackpressureStrategy(mode.strategy)
                        .setImageQueueDepth(6)
                        .build()
                    val probe = CameraCaptureProbe(mode)
                    analysis.setAnalyzer(cameraWorker) { image ->
                        val result = try {
                            probe.analyze(image)
                        } catch (_: InterruptedException) {
                            null
                        } finally {
                            image.close()
                        }
                        if (result != null) {
                            analysis.clearAnalyzer()
                            runOnUiThread {
                                if (run == cameraRun) {
                                    handler.removeCallbacks(timeout)
                                    cameraStatus.text = result
                                }
                            }
                        }
                    }
                    cameraProvider = provider
                    cameraUseCases = arrayOf(preview, analysis)
                    provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                } catch (error: Exception) {
                    handler.removeCallbacks(timeout)
                    unbindCamera()
                    cameraStatus.text = "相机启动失败：${error.message ?: error.javaClass.simpleName}"
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun unbindCamera() {
        cameraUseCases.filterIsInstance<ImageAnalysis>().forEach(ImageAnalysis::clearAnalyzer)
        cameraProvider?.unbind(*cameraUseCases)
        cameraUseCases = emptyArray()
    }

    private fun LinearLayout.addButton(label: String, onClick: () -> Unit): Button =
        Button(context).also { button ->
            button.text = label
            button.setOnClickListener { onClick() }
            addView(button, MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
