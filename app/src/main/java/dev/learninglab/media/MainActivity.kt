package dev.learninglab.media

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.Future

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var pendingInspection: Future<*>? = null
    private var selectedVideo: Uri? = null
    private lateinit var output: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val inset = (20 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(inset, inset, inset, inset)
        }
        val open = Button(this).apply {
            text = "选择视频"
            setOnClickListener {
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "video/*"
                }
                @Suppress("DEPRECATION")
                startActivityForResult(picker, OPEN_VIDEO)
            }
        }
        output = TextView(this).apply {
            text = "选择一个视频，查看其中的媒体轨道。"
            textSize = 16f
            accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        column.addView(open, MATCH_PARENT, WRAP_CONTENT)
        val capture = Button(this).apply {
            text = "采集实验"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, CaptureActivity::class.java))
            }
        }
        column.addView(capture, MATCH_PARENT, WRAP_CONTENT)
        val decode = Button(this).apply {
            text = "解码实验"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, DecodeActivity::class.java))
            }
        }
        column.addView(decode, MATCH_PARENT, WRAP_CONTENT)
        val playback = Button(this).apply {
            text = "播放器"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, PlaybackActivity::class.java))
            }
        }
        column.addView(playback, MATCH_PARENT, WRAP_CONTENT)
        val editor = Button(this).apply {
            text = "剪辑与特效"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, EditorActivity::class.java))
            }
        }
        column.addView(editor, MATCH_PARENT, WRAP_CONTENT)
        val call = Button(this).apply {
            text = "实时通话"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, CallActivity::class.java))
            }
        }
        column.addView(call, MATCH_PARENT, WRAP_CONTENT)
        column.addView(output, MATCH_PARENT, WRAP_CONTENT)
        setContentView(ScrollView(this).apply { addView(column) })
        savedInstanceState?.getString(SELECTED_VIDEO)?.let { inspect(Uri.parse(it)) }
    }

    @Deprecated("This activity handles the platform document picker result.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == OPEN_VIDEO && resultCode == RESULT_OK) {
            data?.data?.let(::inspect)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SELECTED_VIDEO, selectedVideo?.toString())
    }

    override fun onDestroy() {
        pendingInspection?.cancel(true)
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun inspect(uri: Uri) {
        pendingInspection?.cancel(true)
        selectedVideo = uri
        output.text = "正在读取轨道…"
        pendingInspection = worker.submit {
            val result = try {
                inspectTracks(this, uri)
            } catch (error: Exception) {
                val reason = error.localizedMessage ?: error.javaClass.simpleName
                "无法读取媒体轨道。请选择可以访问的本地视频。\n$reason"
            }
            if (!Thread.currentThread().isInterrupted) {
                runOnUiThread {
                    if (!isDestroyed && selectedVideo == uri) output.text = result
                }
            }
        }
    }

    private companion object {
        const val OPEN_VIDEO = 1
        const val SELECTED_VIDEO = "selected_video"
    }
}
