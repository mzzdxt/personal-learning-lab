package dev.learninglab.media

import android.graphics.Color
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.util.concurrent.Executors
import java.util.concurrent.Future

class DecodeActivity : ComponentActivity(), TextureView.SurfaceTextureListener {
    private val worker = Executors.newSingleThreadExecutor()
    private var outputSurface: PreviewTexture? = null
    private var pendingDecode: Future<*>? = null
    private var selectedClip: Uri? = null
    private var decodeWhenReady = false
    private var runId = 0
    private lateinit var choose: Button
    private lateinit var replay: Button
    private lateinit var stop: Button
    private lateinit var render: CheckBox
    private lateinit var previewMessage: TextView
    private lateinit var output: TextView

    private val chooseVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedClip = uri
            if (outputSurface == null) decodeWhenReady = true else startDecode()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedClip = savedInstanceState?.getString(CLIP_URI)?.let(Uri::parse)
        val margin = (16 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(margin, margin, margin, margin)
        }
        choose = Button(this).apply {
            text = "选择并解码视频"
            setOnClickListener { chooseVideo.launch(arrayOf("video/*")) }
        }
        replay = Button(this).apply {
            text = "再次解码"
            setOnClickListener { startDecode() }
        }
        stop = Button(this).apply {
            text = "停止解码"
            setOnClickListener { stopDecode() }
        }
        render = CheckBox(this).apply {
            text = "将输出帧提交到画面"
            isChecked = savedInstanceState?.getBoolean(RENDER_FRAMES, true) ?: true
        }
        content.addView(choose)
        content.addView(replay)
        content.addView(stop)
        content.addView(render)

        val preview = TextureView(this).apply { surfaceTextureListener = this@DecodeActivity }
        previewMessage = TextView(this).apply {
            setBackgroundColor(Color.BLACK)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            text = "选择视频后查看解码输出"
        }
        content.addView(FrameLayout(this).apply {
            addView(preview, MATCH_PARENT, MATCH_PARENT)
            addView(previewMessage, MATCH_PARENT, MATCH_PARENT)
        }, MATCH_PARENT, (204 * resources.displayMetrics.density).toInt())
        output = TextView(this).apply {
            text = "实验读取第一条视频轨，记录压缩样本和输出帧。"
            textSize = 15f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        content.addView(output, MATCH_PARENT, WRAP_CONTENT)
        setContentView(ScrollView(this).apply { addView(content) })
        updateButtons()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(CLIP_URI, selectedClip?.toString())
        outState.putBoolean(RENDER_FRAMES, render.isChecked)
    }

    override fun onStop() {
        if (pendingDecode != null) stopDecode()
        super.onStop()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        outputSurface = PreviewTexture(texture)
        if (decodeWhenReady) {
            decodeWhenReady = false
            startDecode()
        }
        updateButtons()
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        if (pendingDecode != null) stopDecode()
        outputSurface?.retire()
        outputSurface = null
        updateButtons()
        // The worker releases the texture after the codec relinquishes its Surface.
        return false
    }

    private fun startDecode() {
        val clip = selectedClip ?: return
        val preview = outputSurface ?: return
        if (pendingDecode != null) return
        val run = ++runId
        val renderFrames = render.isChecked
        previewMessage.text = "本次只解码，画面输出已关闭"
        previewMessage.visibility = if (renderFrames) View.GONE else View.VISIBLE
        output.text = "正在解码视频轨…"
        pendingDecode = worker.submit {
            val result = try {
                val surface = preview.acquire() ?: return@submit
                try {
                    traceVideoDecode(applicationContext, clip, surface, renderFrames)
                } finally {
                    preview.release(surface)
                }
            } catch (_: InterruptedException) {
                return@submit
            } catch (error: Exception) {
                "解码失败：${error.message ?: error.javaClass.simpleName}"
            }
            runOnUiThread {
                if (run != runId || isDestroyed) return@runOnUiThread
                pendingDecode = null
                output.text = result
                updateButtons()
            }
        }
        updateButtons()
    }

    private fun stopDecode() {
        runId++
        pendingDecode?.cancel(true)
        pendingDecode = null
        output.text = "解码已停止。"
        updateButtons()
    }

    private fun updateButtons() {
        val idle = pendingDecode == null
        choose.isEnabled = idle && outputSurface != null
        replay.isEnabled = choose.isEnabled && selectedClip != null
        stop.isEnabled = !idle
        render.isEnabled = idle
    }

    private companion object {
        const val CLIP_URI = "clip_uri"
        const val RENDER_FRAMES = "render_frames"
    }
}

private class PreviewTexture(private val texture: SurfaceTexture) {
    private var inUse = false
    private var retired = false

    @Synchronized
    fun acquire(): Surface? {
        if (retired) return null
        return Surface(texture).also { inUse = true }
    }

    @Synchronized
    fun release(surface: Surface) {
        surface.release()
        inUse = false
        if (retired) texture.release()
    }

    @Synchronized
    fun retire() {
        retired = true
        if (!inUse) texture.release()
    }
}
