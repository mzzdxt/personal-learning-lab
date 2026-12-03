package dev.learninglab.framework

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.MessageQueue
import android.os.RemoteException
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.widget.TextView

class LooperProbeActivity : Activity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var idleHandler: MessageQueue.IdleHandler? = null
    private var serviceConnection: ServiceConnection? = null
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = TextView(this).apply {
            text = "Looper Lab"
            textSize = 24f
        }
        setContentView(status)

        val token = intent.getStringExtra("looper_token").orEmpty()
        when (intent.getStringExtra("looper_case")) {
            "idle" -> mainHandler.postDelayed({ queueProbe("idle", token) {} }, 300)
            "cpu" -> mainHandler.postDelayed({ queueProbe("cpu", token, ::computeOnMain) }, 300)
            "binder" -> connectBinderProbe(token)
        }
    }

    private fun connectBinderProbe(token: String) {
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                val probe = ILatencyProbe.Stub.asInterface(binder)
                mainHandler.postDelayed({
                    queueProbe("binder", token) {
                        try {
                            probe.echo(token)
                        } catch (error: RemoteException) {
                            Log.e("LooperLab", "token=$token remote_error", error)
                        }
                    }
                }, 300)
            }

            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        val request = Intent(this, RemoteProbeService::class.java)
            .putExtra(BinderProbeActivity.TOKEN_EXTRA, token)
        if (bindService(request, connection, BIND_AUTO_CREATE)) {
            serviceConnection = connection
        } else {
            Log.e("LooperLab", "token=$token bind_failed")
        }
    }

    private fun queueProbe(scenario: String, token: String, workload: () -> Unit) {
        val dueAtMs = SystemClock.uptimeMillis() + 150
        Log.i("LooperLab", "token=$token case=$scenario event=queued due_ms=$dueAtMs")
        mainHandler.postAtTime({
            val dispatchMs = SystemClock.uptimeMillis()
            mark("dispatch") {
                val lateMs = dispatchMs - dueAtMs
                status.text = "$scenario · dispatch lateness $lateMs ms"
                Log.i("LooperLab", "token=$token case=$scenario event=dispatch late_ms=$lateMs")
            }
        }, dueAtMs)
        val observer = MessageQueue.IdleHandler {
            mark("idle") {
                val now = SystemClock.uptimeMillis()
                Log.i("LooperLab", "token=$token case=$scenario event=idle time_ms=$now")
            }
            idleHandler = null
            false
        }
        idleHandler = observer
        Looper.myQueue().addIdleHandler(observer)
        if (scenario != "idle") mark(scenario, workload)
    }

    private fun computeOnMain() {
        val end = SystemClock.currentThreadTimeMillis() + 400
        var value = 17L
        do {
            repeat(512) { value = value * 31 + it }
        } while (SystemClock.currentThreadTimeMillis() < end)
        status.text = "cpu · checksum $value"
    }

    private fun mark(name: String, operation: () -> Unit) {
        Trace.beginSection("LooperLab/$name")
        try {
            operation()
        } finally {
            Trace.endSection()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        idleHandler?.let { Looper.myQueue().removeIdleHandler(it) }
        serviceConnection?.let(::unbindService)
        super.onDestroy()
    }
}
