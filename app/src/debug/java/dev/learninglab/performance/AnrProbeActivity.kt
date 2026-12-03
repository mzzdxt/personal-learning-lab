package dev.learninglab.performance

import android.app.Activity
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.view.MotionEvent
import android.widget.TextView
import java.util.concurrent.Executors

class AnrProbeActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor { task -> Thread(task, "AnrFixtureWorker") }
    private val monitor = Any()
    private var scheduled = false
    private var bound = false
    private lateinit var token: String
    private lateinit var mode: String
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            val delay = IAnrDelay.Stub.asInterface(service)
            val call = Runnable {
                anrTrace(if (mode == "worker") "BinderOnWorker" else "BinderOnMain") {
                    anrEvent(token, "blocking")
                    delay.waitForFixture(token)
                    anrEvent(token, "finished")
                }
            }
            handler.postDelayed({
                if (mode == "worker") work.execute(call) else call.run()
            }, 500)
        }

        override fun onServiceDisconnected(name: ComponentName) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        token = intent.getStringExtra("anr_token").orEmpty()
        mode = intent.getStringExtra("anr_mode") ?: "worker"
        setContentView(TextView(this).apply {
            text = "Input dispatch laboratory · $mode"
            textSize = 24f
            isClickable = true
        })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || scheduled) return
        scheduled = true
        handler.postDelayed({
            if (mode == "lock") blockOnLock()
            else bound = bindService(Intent(this, AnrDelayService::class.java), connection, BIND_AUTO_CREATE)
        }, 500)
    }

    private fun blockOnLock() {
        work.execute {
            synchronized(monitor) {
                anrTrace("HoldMonitor") {
                    handler.post {
                        anrTrace("WaitForMonitor") {
                            anrEvent(token, "blocking")
                            synchronized(monitor) {
                                anrEvent(token, "finished")
                            }
                        }
                    }
                    SystemClock.sleep(9_500)
                }
            }
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) anrEvent(token, "input_delivered")
        return super.dispatchTouchEvent(event)
    }

    override fun onDestroy() {
        if (bound) unbindService(connection)
        handler.removeCallbacksAndMessages(null)
        work.shutdownNow()
        super.onDestroy()
    }
}

class AnrDelayService : Service() {
    private val binder = object : IAnrDelay.Stub() {
        override fun waitForFixture(token: String) {
            anrTrace("RemoteWait") {
                anrEvent(token, "remote_enter")
                SystemClock.sleep(9_500)
                anrEvent(token, "remote_exit")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder
}

private fun anrTrace(label: String, work: () -> Unit) {
    Trace.beginSection("FeedAnr/$label")
    try {
        work()
    } finally {
        Trace.endSection()
    }
}

private fun anrEvent(token: String, event: String) {
    Log.i(
        "FeedAnr",
        "token=$token event=$event pid=${Process.myPid()} tid=${Process.myTid()} uptime_ms=${SystemClock.uptimeMillis()}",
    )
}
