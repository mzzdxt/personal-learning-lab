package dev.learninglab.performance

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.widget.TextView
import java.util.concurrent.atomic.AtomicBoolean

class TraceProbeActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = TextView(this).apply {
            textSize = 24f
            text = "Performance Lab"
        }
        setContentView(status)

        val scenario = intent.getStringExtra("trace_case")
        val token = intent.getStringExtra("trace_token").orEmpty()
        status.postDelayed({
            when (scenario) {
                "running" -> report(token, scenario, measure("FeedProbe/cpuWork") { burnCpu(160) })
                "blocked" -> measureLockWait(token)
                "runnable" -> measureContendedCpu(token)
            }
        }, 300)
    }

    private fun measureLockWait(token: String) {
        val lock = Any()
        Thread({
            synchronized(lock) {
                measure("FeedProbe/lockOwner") {
                    status.post {
                        val waited = measure("FeedProbe/lockWait") {
                            synchronized(lock) { "acquired" }
                        }
                        report(token, "blocked", waited)
                    }
                    SystemClock.sleep(450)
                }
            }
        }, "FeedLockOwner").start()
    }

    private fun measureContendedCpu(token: String) {
        val stop = AtomicBoolean(false)
        val workerCount = (Runtime.getRuntime().availableProcessors() * 2).coerceIn(4, 12)
        val deadline = SystemClock.uptimeMillis() + 2_000
        repeat(workerCount) { index ->
            Thread({
                while (!stop.get() && SystemClock.uptimeMillis() < deadline) burnCpu(25)
            }, "FeedCpu-$index").start()
        }
        status.postDelayed({
            try {
                val result = measure("FeedProbe/contendedCpu") { burnCpu(160) }
                report(token, "runnable", result)
            } finally {
                stop.set(true)
            }
        }, 60)
    }

    private fun burnCpu(cpuMs: Long): String {
        val end = SystemClock.currentThreadTimeMillis() + cpuMs
        var checksum = 17L
        do {
            repeat(512) { checksum = checksum * 31 + it }
        } while (SystemClock.currentThreadTimeMillis() < end)
        return checksum.toString()
    }

    private fun <T> measure(name: String, operation: () -> T): T {
        Trace.beginSection(name)
        try {
            return operation()
        } finally {
            Trace.endSection()
        }
    }

    private fun report(token: String, scenario: String, result: String) {
        status.text = "$scenario complete\n$result"
        Log.i("FeedTraceLab", "token=$token scenario=$scenario complete")
    }
}
