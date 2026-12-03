package dev.learninglab.framework

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.ImageReader
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.widget.TextView

class CameraProbeActivity : Activity() {
    private val cameraThread = HandlerThread("CameraLab-callbacks")
    private lateinit var handler: Handler
    private lateinit var token: String
    private var reader: ImageReader? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        token = intent.getStringExtra("camera_token").orEmpty()
        setContentView(TextView(this).apply {
            textSize = 24f
            text = "Camera2 · capture probe"
        })
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            record("permission_denied")
            return
        }
        cameraThread.start()
        handler = Handler(cameraThread.looper)
        handler.post(::openCamera)
    }

    @SuppressLint("MissingPermission")
    private fun openCamera() = cameraStep("open") {
        val manager = getSystemService(CameraManager::class.java)
        val id = intent.getStringExtra("camera_id") ?: manager.cameraIdList.firstOrNull()
        if (id == null) {
            record("no_camera")
            return@cameraStep
        }
        val characteristics = manager.getCameraCharacteristics(id)
        val sizes = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
        val size = sizes.firstOrNull { it.width == 640 && it.height == 480 }
            ?: sizes.minByOrNull { it.width.toLong() * it.height }
        if (size == null) {
            record("unsupported_yuv")
            return@cameraStep
        }
        val output = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 4)
        reader = output
        output.setOnImageAvailableListener({ available ->
            cameraStep("image") {
                available.acquireNextImage()?.use { image ->
                    record("image", "sensor_ns=${image.timestamp} width=${image.width} height=${image.height}")
                }
            }
        }, handler)
        val level = characteristics.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
        val clock = characteristics.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE)
        record("open_request", "camera_id=$id hardware_level=$level timestamp_source=$clock")
        manager.openCamera(id, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                device = camera
                record("opened")
                configure(camera, output)
            }

            override fun onDisconnected(camera: CameraDevice) {
                camera.close()
                record("disconnected")
            }

            override fun onError(camera: CameraDevice, error: Int) {
                camera.close()
                record("device_error", "code=$error")
            }
        }, handler)
    }

    @Suppress("DEPRECATION")
    private fun configure(camera: CameraDevice, output: ImageReader) = cameraStep("configure") {
        record("configure_request")
        camera.createCaptureSession(listOf(output.surface), object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(configured: CameraCaptureSession) {
                session = configured
                record("configured")
                capture(camera, configured, output)
            }

            override fun onConfigureFailed(configured: CameraCaptureSession) {
                record("configure_failed")
            }
        }, handler)
    }

    private fun capture(camera: CameraDevice, active: CameraCaptureSession, output: ImageReader) =
        cameraStep("submit") {
            val requests = (1..3).map { index ->
                camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(output.surface)
                    setTag(index)
                }.build()
            }
            record("submit", "requests=${requests.size}")
            active.captureBurst(requests, object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureStarted(
                    session: CameraCaptureSession, request: CaptureRequest, timestamp: Long, frameNumber: Long
                ) {
                    record("started", "tag=${request.tag} frame=$frameNumber sensor_ns=$timestamp")
                }

                override fun onCaptureCompleted(
                    session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult
                ) {
                    record("result", "tag=${request.tag} frame=${result.frameNumber} " +
                        "sensor_ns=${result.get(CaptureResult.SENSOR_TIMESTAMP)}")
                }

                override fun onCaptureFailed(
                    session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure
                ) {
                    record("capture_failed", "tag=${request.tag} frame=${failure.frameNumber}")
                }
            }, handler)
        }

    private inline fun cameraStep(name: String, action: () -> Unit) {
        Trace.beginSection("CameraLab/$name")
        try {
            action()
        } catch (error: CameraAccessException) {
            record("camera_access_error", "reason=${error.reason}")
        } catch (error: SecurityException) {
            record("security_error")
        } finally {
            Trace.endSection()
        }
    }

    private fun record(event: String, data: String = "") {
        Log.i("CameraLab", "token=$token event=$event elapsed_ns=${SystemClock.elapsedRealtimeNanos()} $data".trimEnd())
    }

    override fun onDestroy() {
        if (::handler.isInitialized) {
            handler.post {
                session?.close()
                device?.close()
                reader?.close()
            }
            cameraThread.quitSafely()
        }
        super.onDestroy()
    }
}
