package dev.learninglab.media

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import org.webrtc.SurfaceViewRenderer

class CallActivity : ComponentActivity() {
    private var call: WebRtcCall? = null
    private lateinit var server: EditText
    private lateinit var room: EditText
    private lateinit var relayOnly: CheckBox
    private lateinit var status: TextView
    private lateinit var metrics: TextView
    private lateinit var join: Button
    private lateinit var hangup: Button
    private lateinit var local: SurfaceViewRenderer
    private lateinit var remote: SurfaceViewRenderer

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (canCapture()) joinRoom() else status.text = "加入通话需要相机和麦克风权限。"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val inset = dp(16)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(inset, inset, inset, inset)
        }
        server = content.field(
            "信令地址",
            savedInstanceState?.getString(SERVER) ?: "http://127.0.0.1:8766",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
        )
        room = content.field("房间", savedInstanceState?.getString(ROOM) ?: "lab", InputType.TYPE_CLASS_TEXT)
        relayOnly = CheckBox(this).apply {
            text = "仅 TURN 中继"
            isChecked = savedInstanceState?.getBoolean(RELAY_ONLY) ?: false
        }
        content.addView(relayOnly)
        val actions = LinearLayout(this)
        join = actions.action("加入房间") {
            if (canCapture()) joinRoom() else permissions.launch(CAPTURE_PERMISSIONS)
        }
        hangup = actions.action("挂断") { endCall("已挂断。") }
        content.addView(actions)
        val videos = LinearLayout(this)
        local = videos.renderPanel("本机")
        remote = videos.renderPanel("对端")
        content.addView(videos)
        status = TextView(this).apply {
            text = "两端填同一个房间，再依次加入。"
            accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        metrics = TextView(this)
        content.addView(status)
        content.addView(metrics)
        setContentView(ScrollView(this).apply { addView(content) })
        updateButtons()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SERVER, server.text.toString())
        outState.putString(ROOM, room.text.toString())
        outState.putBoolean(RELAY_ONLY, relayOnly.isChecked)
    }

    override fun onStop() {
        if (call != null) endCall("已离开房间。")
        super.onStop()
    }

    private fun canCapture(): Boolean = CAPTURE_PERMISSIONS.all {
        checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun joinRoom() {
        if (call != null) return
        val endpoint = Uri.parse(server.text.toString().trim().trimEnd('/')).normalizeScheme()
        val loopback = endpoint.host in setOf("127.0.0.1", "localhost")
        if (endpoint.host.isNullOrBlank() ||
            (endpoint.scheme != "https" && !(endpoint.scheme == "http" && loopback)) ||
            endpoint.query != null || endpoint.fragment != null
        ) {
            server.error = "输入本机 HTTP 地址或 HTTPS 信令地址。"
            return
        }
        val roomName = room.text.toString().trim()
        if (!roomName.matches(Regex("[A-Za-z0-9_-]{1,32}"))) {
            room.error = "使用 1–32 个英文字母、数字、下划线或连字符。"
            return
        }
        status.text = "正在加入房间…"
        metrics.text = ""
        val next = WebRtcCall(
            applicationContext, local, remote, endpoint.toString(), relayOnly.isChecked,
            status = { status.text = it },
            stats = { metrics.text = it },
            ended = ::endCall,
        )
        call = next
        updateButtons()
        next.start(roomName)
    }

    private fun endCall(message: String) {
        val active = call
        call = null
        active?.close()
        status.text = message
        updateButtons()
    }

    private fun updateButtons() {
        val active = call != null
        join.isEnabled = !active
        hangup.isEnabled = active
        server.isEnabled = !active
        room.isEnabled = !active
        relayOnly.isEnabled = !active
    }

    private fun LinearLayout.field(label: String, value: String, type: Int): EditText {
        addView(TextView(context).apply { text = label }, MATCH_PARENT, WRAP_CONTENT)
        return EditText(context).apply {
            contentDescription = label
            inputType = type
            setSingleLine()
            setText(value)
            addView(this, MATCH_PARENT, WRAP_CONTENT)
        }
    }

    private fun LinearLayout.action(label: String, press: () -> Unit): Button = Button(context).also {
        it.text = label
        it.setOnClickListener { press() }
        addView(it, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    }

    private fun LinearLayout.renderPanel(label: String): SurfaceViewRenderer {
        val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(TextView(context).apply { text = label })
        val renderer = SurfaceViewRenderer(context)
        panel.addView(renderer, MATCH_PARENT, dp(170))
        addView(panel, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        return renderer
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        val CAPTURE_PERMISSIONS = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        const val SERVER = "server"
        const val ROOM = "room"
        const val RELAY_ONLY = "relay_only"
    }
}
