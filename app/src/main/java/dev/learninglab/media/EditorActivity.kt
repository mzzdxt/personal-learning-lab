package dev.learninglab.media

import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future

@OptIn(UnstableApi::class)
class EditorActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var clip: Uri? = null
    private var previewUri: Uri? = null
    private var player: ExoPlayer? = null
    private var operation: Future<*>? = null
    private var runId = 0
    private var transformer: Transformer? = null
    private var pendingOutput: File? = null
    private var exported: File? = null
    private var saving = false
    private lateinit var preview: PlayerView
    private lateinit var startField: EditText
    private lateinit var endField: EditText
    private lateinit var status: TextView
    private lateinit var keyframeResult: TextView
    private lateinit var exactResult: TextView
    private lateinit var choose: Button
    private lateinit var previewSource: Button
    private lateinit var previewExport: Button
    private lateinit var sync: Button
    private lateinit var exact: Button
    private lateinit var cancel: Button
    private lateinit var save: Button

    private val chooseVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            clip = uri
            exported?.delete()
            exported = null
            keyframeResult.text = ""
            exactResult.text = ""
            showPreview(uri)
            status.text = "设置起止时间，然后选一种裁剪方式。"
            updateButtons()
        }
    }
    private val saveVideo = registerForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val file = exported
        if (uri == null || file == null) {
            saving = false
            updateButtons()
        } else {
            saveCopy(file, uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clip = savedInstanceState?.getString(CLIP_URI)?.let(Uri::parse)
        exported = savedInstanceState?.getString(EXPORT_NAME)?.let { File(cacheDir, it) }?.takeIf(File::isFile)
        saving = savedInstanceState?.getBoolean(CHOOSING_DESTINATION) ?: false
        previewUri = clip
        val inset = (16 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(inset, inset, inset, inset)
        }
        choose = content.addButton("选择剪辑素材") { chooseVideo.launch(arrayOf("video/*")) }
        preview = PlayerView(this)
        content.addView(preview, MATCH_PARENT, (180 * resources.displayMetrics.density).toInt())
        previewSource = content.addButton("预览原视频") { clip?.let(::showPreview) }
        previewExport = content.addButton("预览最近导出") { exported?.let { showPreview(Uri.fromFile(it)) } }
        val timing = LinearLayout(this)
        startField = timing.addTimeField("开始时间（ms）", savedInstanceState?.getString(START) ?: "2400")
        endField = timing.addTimeField("结束时间（ms）", savedInstanceState?.getString(END) ?: "4400")
        content.addView(timing)
        sync = content.addButton(TrimMode.SYNC.label) { startExport(TrimMode.SYNC) }
        exact = content.addButton(TrimMode.EXACT.label) { startExport(TrimMode.EXACT) }
        cancel = content.addButton("取消导出") { cancelExport() }
        save = content.addButton("保存 MP4") {
            saving = true
            updateButtons()
            saveVideo.launch("media-lab-trim.mp4")
        }
        status = TextView(this).apply {
            text = "选择本地视频后开始剪辑。关键帧裁剪的起点可能提前。"
        }
        keyframeResult = TextView(this).apply { text = savedInstanceState?.getString(SYNC_RESULT) }
        exactResult = TextView(this).apply { text = savedInstanceState?.getString(EXACT_RESULT) }
        content.addView(status)
        content.addView(keyframeResult)
        content.addView(exactResult)
        setContentView(ScrollView(this).apply { addView(content) })
        updateButtons()
    }

    override fun onStart() {
        super.onStart()
        if (player == null) previewUri?.let(::showPreview)
    }

    override fun onStop() {
        releasePlayer()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(CLIP_URI, clip?.toString())
        outState.putString(START, startField.text.toString())
        outState.putString(END, endField.text.toString())
        outState.putString(EXPORT_NAME, exported?.name)
        outState.putString(SYNC_RESULT, keyframeResult.text.toString())
        outState.putString(EXACT_RESULT, exactResult.text.toString())
        outState.putBoolean(CHOOSING_DESTINATION, saving && operation == null)
    }

    override fun onDestroy() {
        runId++
        transformer?.cancel()
        operation?.cancel(true)
        pendingOutput?.delete()
        if (!isChangingConfigurations) exported?.delete()
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun showPreview(uri: Uri) {
        previewUri = uri
        releasePlayer()
        val next = ExoPlayer.Builder(this).build()
        player = next
        preview.player = next
        next.setAudioAttributes(AudioAttributes.DEFAULT, true)
        next.setMediaItem(MediaItem.fromUri(uri))
        next.prepare()
    }

    private fun releasePlayer() {
        preview.player = null
        player?.release()
        player = null
    }

    private fun startExport(mode: TrimMode) {
        val source = clip ?: return
        val startMs = startField.text.toString().toLongOrNull()
        val endMs = endField.text.toString().toLongOrNull()
        if (startMs == null || endMs == null || startMs < 0 || endMs <= startMs || endMs > Long.MAX_VALUE / 1000) {
            status.text = "请输入有效的毫秒数，结束时间需要大于开始时间。"
            return
        }
        player?.pause()
        val run = ++runId
        status.text = "正在检查视频切点…"
        operation = worker.submit {
            val planned = runCatching { findTrimPlan(applicationContext, source, startMs * 1000, endMs * 1000, mode) }
            runOnUiThread {
                if (run != runId || isDestroyed) return@runOnUiThread
                operation = null
                planned.onSuccess { plan -> export(source, plan, mode, run) }
                    .onFailure { error -> showFailure(error) }
                updateButtons()
            }
        }
        updateButtons()
    }

    private fun export(source: Uri, plan: TrimPlan, mode: TrimMode, run: Int) {
        status.text = "正在导出 ${mode.label}…"
        // Release the preview decoder during export so the two paths do not compete for a codec.
        releasePlayer()
        try {
            val file = File.createTempFile("trim-${mode.name.lowercase()}-", ".mp4", cacheDir)
            pendingOutput = file
            val started = SystemClock.elapsedRealtime()
            val callback = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (run != runId) return
                    transformer = null
                    pendingOutput = null
                    val previous = exported
                    exported = file
                    if (previous != null) {
                        if (previewUri == Uri.fromFile(previous)) previewUri = source
                        previous.delete()
                    }
                    val elapsed = SystemClock.elapsedRealtime() - started
                    val video = conversionLabel(exportResult.videoConversionProcess)
                    val audio = conversionLabel(exportResult.audioConversionProcess)
                    val size = file.length()
                    val result = if (mode == TrimMode.SYNC) keyframeResult else exactResult
                    result.text = "${mode.label} · 源裁剪起点 ${plan.startUs} µs（计划）\n" +
                        "视频 $video · 音频 $audio\n" +
                        "导出 ${elapsed} ms · ${exportResult.durationMs} ms · $size 字节"
                    Log.i("MediaLabEditor", "mode=${mode.name} requested_us=${plan.requestedStartUs} " +
                        "start_us=${plan.startUs} end_us=${plan.endUs} elapsed_ms=$elapsed " +
                        "duration_ms=${exportResult.durationMs} bytes=$size " +
                        "video=${exportResult.videoConversionProcess} audio=${exportResult.audioConversionProcess} file=${file.name}")
                    status.text = "导出完成。可以预览或保存 MP4。"
                    updateButtons()
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    if (run == runId) showFailure(exportException)
                }
            }
            transformer = trimTransformer(this, mode, callback).also {
                it.start(trimItem(source, plan, mode), file.absolutePath)
            }
        } catch (error: Exception) {
            showFailure(error)
        }
    }

    private fun cancelExport() {
        runId++
        operation?.cancel(true)
        operation = null
        transformer?.cancel()
        transformer = null
        pendingOutput?.delete()
        pendingOutput = null
        status.text = "导出已取消。"
        updateButtons()
    }

    private fun showFailure(error: Throwable) {
        transformer = null
        pendingOutput?.delete()
        pendingOutput = null
        val reason = if (error is ExportException) error.errorCodeName else error.message
        status.text = "导出失败：${reason ?: error.javaClass.simpleName}"
        updateButtons()
    }

    private fun saveCopy(file: File, destination: Uri) {
        status.text = "正在保存…"
        val run = ++runId
        operation = worker.submit {
            val result = runCatching {
                file.inputStream().use { input ->
                    val output = checkNotNull(contentResolver.openOutputStream(destination, "w"))
                    output.use { input.copyTo(it) }
                }
            }
            runOnUiThread {
                if (run != runId || isDestroyed) return@runOnUiThread
                operation = null
                saving = false
                status.text = result.fold(
                    onSuccess = { "MP4 已保存 · $it 字节" },
                    onFailure = { "保存失败：${it.message ?: it.javaClass.simpleName}" },
                )
                updateButtons()
            }
        }
    }

    private fun updateButtons() {
        val idle = !saving && operation == null && transformer == null
        choose.isEnabled = idle
        previewSource.isEnabled = idle && clip != null
        previewExport.isEnabled = idle && exported != null
        sync.isEnabled = idle && clip != null
        exact.isEnabled = sync.isEnabled
        cancel.isEnabled = !idle && !saving
        save.isEnabled = idle && exported != null
    }

    private fun LinearLayout.addButton(label: String, onClick: () -> Unit): Button =
        Button(context).also { button ->
            button.text = label
            button.setOnClickListener { onClick() }
            addView(button, MATCH_PARENT, WRAP_CONTENT)
        }

    private fun LinearLayout.addTimeField(label: String, value: String): EditText {
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(TextView(context).apply { text = label })
        val field = EditText(context).apply {
            contentDescription = label
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine()
            setText(value)
        }
        column.addView(field)
        addView(column, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        return field
    }

    private companion object {
        const val CLIP_URI = "clip_uri"
        const val START = "start"
        const val END = "end"
        const val EXPORT_NAME = "export_name"
        const val SYNC_RESULT = "sync_result"
        const val EXACT_RESULT = "exact_result"
        const val CHOOSING_DESTINATION = "choosing_destination"
    }
}
