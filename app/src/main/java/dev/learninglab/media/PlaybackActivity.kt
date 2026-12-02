package dev.learninglab.media

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.PlayerView
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(UnstableApi::class)
class PlaybackActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var playbackDiagnostics: PlaybackDiagnostics? = null
    private var clip: Uri? = null
    private var isHls = false
    private var savedPositionMs = 0L
    private var trial: SeekTrial? = null
    private var scrubbing = false
    private lateinit var playerView: PlayerView
    private lateinit var play: Button
    private lateinit var progress: SeekBar
    private lateinit var position: TextView
    private lateinit var choose: Button
    private lateinit var openHls: Button
    private lateinit var diagnostics: TextView
    private lateinit var exact: Button
    private lateinit var closest: Button
    private lateinit var status: TextView
    private lateinit var exactResult: TextView
    private lateinit var closestResult: TextView
    private val progressTick = object : Runnable {
        override fun run() {
            updateProgress()
            playbackDiagnostics?.publish()
            if (player?.isPlaying == true) handler.postDelayed(this, 250)
        }
    }

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) selectSource(uri, hls = false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clip = savedInstanceState?.getString(CLIP_URI)?.let(Uri::parse)
        isHls = savedInstanceState?.getBoolean(IS_HLS) ?: false
        savedPositionMs = savedInstanceState?.getLong(POSITION_MS) ?: 0L
        val inset = (16 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(inset, inset, inset, inset)
        }
        choose = content.addButton("打开本地视频") { filePicker.launch(arrayOf("video/*")) }
        openHls = content.addButton("打开 HLS") { promptForHls() }
        playerView = PlayerView(this).apply { useController = false }
        content.addView(playerView, MATCH_PARENT, (204 * resources.displayMetrics.density).toInt())
        play = content.addButton("播放") {
            val active = player ?: return@addButton
            if (active.playWhenReady && active.playbackState != Player.STATE_ENDED) {
                active.pause()
            } else {
                if (active.playbackState == Player.STATE_ENDED) active.seekTo(0)
                active.play()
            }
        }
        progress = SeekBar(this).apply {
            contentDescription = "播放进度"
            max = 1000
            minimumHeight = (48 * resources.displayMetrics.density).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(seekBar: SeekBar) {
                    scrubbing = true
                }

                override fun onProgressChanged(seekBar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val requestedMs = positionFor(value)
                        showPosition(requestedMs)
                        if (!scrubbing && trial == null) player?.seekTo(requestedMs)
                    }
                }

                override fun onStopTrackingTouch(seekBar: SeekBar) {
                    scrubbing = false
                    if (trial == null) player?.seekTo(positionFor(seekBar.progress))
                }
            })
        }
        position = TextView(this)
        content.addView(progress, MATCH_PARENT, WRAP_CONTENT)
        content.addView(position)
        exact = content.addButton("精确定位到 2.4 秒") { beginTrial(SeekParameters.EXACT) }
        closest = content.addButton("就近关键帧定位到 2.4 秒") { beginTrial(SeekParameters.CLOSEST_SYNC) }
        status = TextView(this).apply { text = "打开视频后可以播放、拖动进度条或运行定位对照。" }
        exactResult = TextView(this)
        closestResult = TextView(this)
        diagnostics = TextView(this)
        content.addView(status)
        content.addView(diagnostics)
        content.addView(exactResult)
        content.addView(closestResult)
        setContentView(ScrollView(this).apply { addView(content) })
        updateButtons()
        updateProgress()
    }

    override fun onStart() {
        super.onStart()
        if (player == null) clip?.let { loadPlayer(it, savedPositionMs) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(CLIP_URI, clip?.toString())
        outState.putBoolean(IS_HLS, isHls)
        outState.putLong(POSITION_MS, player?.currentPosition ?: savedPositionMs)
    }

    override fun onStop() {
        savedPositionMs = player?.currentPosition ?: savedPositionMs
        if (trial != null) status.text = "定位对照已停止。"
        trial = null
        handler.removeCallbacksAndMessages(null)
        scrubbing = false
        releasePlayer()
        super.onStop()
    }

    private fun promptForHls() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
            setText(if (isHls) clip.toString() else LAB_HLS_URI)
            setSelection(text.length)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("HLS 播放地址")
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("打开", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val uri = Uri.parse(input.text.toString().trim()).normalizeScheme()
                val loopback = uri.host in setOf("localhost", "127.0.0.1")
                if (uri.host.isNullOrBlank() || (uri.scheme != "https" && !(uri.scheme == "http" && loopback))) {
                    input.error = "请输入 HTTPS 地址，或用本机 HTTP 地址运行实验。"
                } else {
                    dialog.dismiss()
                    selectSource(uri, hls = true)
                }
            }
        }
        dialog.show()
    }

    private fun selectSource(uri: Uri, hls: Boolean) {
        clip = uri
        isHls = hls
        savedPositionMs = 0
        exactResult.text = ""
        closestResult.text = ""
        loadPlayer(uri, 0)
    }

    private fun beginTrial(parameters: SeekParameters) {
        val uri = clip ?: return
        val probe = SeekTrial(parameters)
        trial = probe
        loadPlayer(uri, 0, probe)
        handler.postDelayed({
            if (trial === probe) finishTrial("没有在 8 秒内观察到定位后的首帧。")
        }, 8_000L)
    }

    private fun loadPlayer(uri: Uri, startMs: Long, probe: SeekTrial? = null) {
        releasePlayer()
        status.text = if (probe == null) "正在准备视频…" else "正在准备 0 秒处的对照帧…"
        diagnostics.text = ""
        val active = ExoPlayer.Builder(this).build()
        player = active
        playerView.player = active
        active.setAudioAttributes(AudioAttributes.DEFAULT, true)
        if (probe == null) {
            val listener = PlaybackDiagnostics(isHls) { summary ->
                if (player === active && diagnostics.text.toString() != summary) diagnostics.text = summary
            }
            playbackDiagnostics = listener
            active.addAnalyticsListener(listener)
        }
        if (probe != null) {
            active.setVideoFrameMetadataListener { ptsUs, _, _, _ ->
                if (probe.awaitingFrame.compareAndSet(true, false)) {
                    val elapsedMs = (System.nanoTime() - probe.requestedAtNs) / 1_000_000L
                    handler.post {
                        if (trial === probe && player === active) {
                            val result = if (probe.parameters == SeekParameters.EXACT) exactResult else closestResult
                            result.text = buildString {
                                appendLine(if (probe.parameters == SeekParameters.EXACT) "精确定位" else "就近关键帧定位")
                                appendLine("请求 ${TARGET_MS} ms · 播放器位置 ${active.currentPosition} ms")
                                appendLine("首帧 PTS $ptsUs µs · 偏差 ${ptsUs - TARGET_MS * 1000} µs")
                                append("请求到首帧待渲染 ${elapsedMs} ms")
                            }
                            finishTrial("定位完成。初始画面与定位结果均保持暂停。")
                        }
                    }
                }
            }
        }
        active.addListener(object : Player.Listener {
            override fun onEvents(source: Player, events: Player.Events) {
                if (player !== active) return
                if (trial == null && status.text == "正在准备视频…" && active.playbackState == Player.STATE_READY) {
                    status.text = if (isHls) {
                        "HLS 已准备。点播放观察视频输入与带宽估算。"
                    } else {
                        "视频已准备。可以播放、拖动进度条或运行定位对照。"
                    }
                }
                updateButtons()
                handler.removeCallbacks(progressTick)
                progressTick.run()
            }

            override fun onRenderedFirstFrame() {
                if (probe != null && trial === probe && probe.requestedAtNs == 0L) {
                    probe.requestedAtNs = System.nanoTime()
                    status.text = "正在等待定位后的首帧…"
                    active.setSeekParameters(probe.parameters)
                    probe.awaitingFrame.set(true)
                    active.seekTo(TARGET_MS)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player !== active) return
                val message = "无法播放：${error.errorCodeName}"
                if (trial != null) finishTrial(message) else status.text = message
            }
        })
        val item = MediaItem.Builder().setUri(uri)
        if (isHls) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        active.setMediaItem(item.build(), startMs)
        active.prepare()
        updateButtons()
    }

    private fun finishTrial(message: String) {
        trial?.awaitingFrame?.set(false)
        trial = null
        player?.setSeekParameters(SeekParameters.DEFAULT)
        status.text = message
        updateButtons()
    }

    private fun releasePlayer() {
        val previous = player
        player = null
        playbackDiagnostics = null
        playerView.player = null
        previous?.release()
        handler.removeCallbacks(progressTick)
    }

    private fun updateButtons() {
        choose.isEnabled = trial == null
        openHls.isEnabled = choose.isEnabled
        val active = player
        val canProbe = !isHls && trial == null && active != null && active.isCurrentMediaItemSeekable &&
            active.duration > TARGET_MS
        exact.isEnabled = canProbe
        closest.isEnabled = canProbe
        progress.isEnabled = trial == null && active?.isCurrentMediaItemSeekable == true && durationMs() > 0
        play.isEnabled = trial == null && active != null && active.playbackState != Player.STATE_IDLE
        play.text = if (active?.playWhenReady == true && active.playbackState != Player.STATE_ENDED) "暂停" else "播放"
    }

    private fun durationMs(): Long = player?.duration?.coerceAtLeast(0L) ?: 0L

    private fun positionFor(progressValue: Int): Long = durationMs() * progressValue / progress.max

    private fun updateProgress() {
        if (scrubbing) return
        val current = player?.currentPosition ?: 0L
        val duration = durationMs()
        progress.progress = if (duration == 0L) 0 else (current * progress.max / duration).toInt()
        showPosition(current)
    }

    private fun showPosition(current: Long) {
        position.text = "${current} ms / ${durationMs()} ms"
    }

    private fun LinearLayout.addButton(label: String, onClick: () -> Unit): Button =
        Button(context).also { button ->
            button.text = label
            button.setOnClickListener { onClick() }
            addView(button, MATCH_PARENT, WRAP_CONTENT)
        }

    private class SeekTrial(val parameters: SeekParameters) {
        var requestedAtNs = 0L
        val awaitingFrame = AtomicBoolean()
    }

    private companion object {
        const val CLIP_URI = "clip_uri"
        const val IS_HLS = "is_hls"
        const val LAB_HLS_URI = "http://127.0.0.1:8765/master.m3u8"
        const val POSITION_MS = "position_ms"
        const val TARGET_MS = 2400L
    }
}
