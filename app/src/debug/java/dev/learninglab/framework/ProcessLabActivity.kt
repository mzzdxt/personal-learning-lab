package dev.learninglab.framework

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.util.Log
import android.widget.TextView

class ProcessLabActivity : Activity() {
    private lateinit var draft: String
    private var bound = false
    private val manager by lazy { getSystemService(ActivityManager::class.java) }
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            event("bound", "component=${name.className}")
        }

        override fun onServiceDisconnected(name: ComponentName) {
            event("disconnected")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        draft = savedInstanceState?.getString(DRAFT_KEY) ?: "position-42"
        setContentView(TextView(this).apply {
            text = "Draft $draft · PID ${Process.myPid()}"
            textSize = 24f
        })
        event("create", "restored=${savedInstanceState?.getString(DRAFT_KEY) != null} draft=$draft")
        manager.getHistoricalProcessExitReasons(packageName, 0, 8).forEach { info ->
            event(
                "past_exit",
                "past_pid=${info.pid} reason=${info.reason} status=${info.status} description=${info.description}",
            )
        }
        event("low_memory_reporting", "supported=${ActivityManager.isLowMemoryKillReportSupported()}")
        if (intent.getBooleanExtra("process_bind", false)) {
            bound = bindService(Intent(this, RemoteProbeService::class.java), connection, BIND_AUTO_CREATE)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(DRAFT_KEY, draft)
        event("save", "draft=$draft")
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        super.onStop()
        event("stop")
    }

    override fun onDestroy() {
        if (bound) unbindService(connection)
        super.onDestroy()
    }

    private fun event(name: String, details: String = "") {
        val detailsSuffix = if (details.isEmpty()) "" else " $details"
        Log.i(
            "ProcessLab",
            "token=${intent.getStringExtra("process_token")} event=$name pid=${Process.myPid()} " +
                "task=$taskId$detailsSuffix",
        )
    }

    private companion object {
        const val DRAFT_KEY = "draft"
    }
}
