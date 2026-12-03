package dev.learninglab.framework

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.widget.TextView
import java.util.concurrent.atomic.AtomicBoolean

class InputDelayActivity : Activity() {
    private lateinit var label: TextView
    private val choreographer = Choreographer.getInstance()
    private var frames = 0
    private var launched = false
    private var bound = false
    private val token by lazy { intent.getStringExtra("input_token").orEmpty() }
    private val mode by lazy { intent.getStringExtra("input_mode").orEmpty() }
    private val animation = Choreographer.FrameCallback { animate() }
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            label.postDelayed({
                measure { ILatencyProbe.Stub.asInterface(service).waitForInputProbe(token) }
            }, 1_200)
        }

        override fun onServiceDisconnected(name: ComponentName) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        label = TextView(this).apply { textSize = 26f }
        setContentView(label)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || launched) return
        launched = true
        choreographer.postFrameCallback(animation)
        when (mode) {
            "binder" -> bound = bindService(Intent(this, RemoteProbeService::class.java), connection, BIND_AUTO_CREATE)
            "execute" -> label.postDelayed({ measure { busyFor(350) } }, 1_200)
            "runnable" -> label.postDelayed(::compete, 1_200)
        }
    }

    private fun compete() {
        val stop = AtomicBoolean(false)
        val count = (Runtime.getRuntime().availableProcessors() * 3).coerceIn(4, 16)
        val end = SystemClock.uptimeMillis() + 3_000
        repeat(count) { index ->
            Thread({
                while (!stop.get() && SystemClock.uptimeMillis() < end) busyFor(20)
            }, "InputCpu-$index").start()
        }
        label.postDelayed({
            try {
                measure { busyFor(350) }
            } finally {
                stop.set(true)
            }
        }, 100)
    }

    private fun busyFor(cpuMs: Long) {
        val end = SystemClock.currentThreadTimeMillis() + cpuMs
        while (SystemClock.currentThreadTimeMillis() < end) {
            Thread.onSpinWait()
        }
    }

    private fun animate() {
        frames += 1
        label.text = "$mode · $frames"
        if (frames < 120) choreographer.postFrameCallback(animation)
    }

    private fun measure(work: () -> Unit) {
        Trace.beginSection("InputLab/$mode")
        try {
            event("work_start")
            work()
            event("work_end")
        } finally {
            Trace.endSection()
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) event("touch_down event_ms=${event.eventTime}")
        return super.dispatchTouchEvent(event)
    }

    private fun event(value: String) {
        Log.i("InputLab", "token=$token event=$value pid=${Process.myPid()} uptime_ms=${SystemClock.uptimeMillis()}")
    }

    override fun onDestroy() {
        choreographer.removeFrameCallback(animation)
        if (bound) unbindService(connection)
        super.onDestroy()
    }
}
