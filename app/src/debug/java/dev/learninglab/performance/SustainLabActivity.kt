package dev.learninglab.performance

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.view.Choreographer
import android.view.View
import android.widget.TextView
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.math.ceil

class SustainLabActivity : Activity(), Choreographer.FrameCallback {
    private val running = AtomicBoolean(false)
    private lateinit var batches: AtomicLongArray
    private lateinit var digests: AtomicLongArray
    private val frameIntervals = mutableListOf<Long>()
    private var previousFrame = 0L
    private var previousSample = 0L
    private var previousBatches = 0L
    private var window = 0
    private lateinit var token: String
    private lateinit var label: TextView
    private lateinit var thermal: PowerManager
    private val marker = "SustainLab/load"
    private val counterStride = 16

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        token = intent.getStringExtra("sustain_token").orEmpty()
        val mode = intent.getStringExtra("sustain_mode")
        val cpus = Runtime.getRuntime().availableProcessors()
        val parallelism = when (mode) {
            "bounded" -> 1
            "saturated" -> (cpus * 3).coerceIn(3, 12)
            else -> error("Use bounded or saturated")
        }
        label = TextView(this).apply {
            textSize = 24f
            text = "Feed refresh · processing"
            keepScreenOn = true
        }
        setContentView(label)
        thermal = getSystemService(PowerManager::class.java)
        label.post {
            if (!isFinishing && !isDestroyed) startWork(mode, cpus, parallelism)
        }
    }

    private fun startWork(mode: String, cpus: Int, parallelism: Int) {
        batches = AtomicLongArray(parallelism * counterStride)
        digests = AtomicLongArray(parallelism * counterStride)
        running.set(true)
        Trace.beginAsyncSection(marker, 0)
        Log.i("SustainLab", "token=$token mode=$mode cpus=$cpus workers=$parallelism")
        repeat(parallelism) { worker ->
            Thread({
                val slot = worker * counterStride
                var seed = worker + 1
                var completed = 0L
                var digest = 0L
                while (running.get()) {
                    repeat(16_384) {
                        seed = seed xor (seed shl 13)
                        seed = seed xor (seed ushr 17)
                        seed = seed xor (seed shl 5)
                    }
                    digest += seed
                    completed += 1
                    if (completed % 16L == 0L) {
                        digests.lazySet(slot, digest)
                        batches.lazySet(slot, completed)
                    }
                }
            }, "Sustain-worker-$worker").start()
        }
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running.get()) return
        Trace.beginSection("SustainLab/ui")
        try {
            updateFrame(frameTimeNanos)
        } finally {
            Trace.endSection()
        }
        if (running.get()) Choreographer.getInstance().postFrameCallback(this)
    }

    private fun updateFrame(frameTimeNanos: Long) {
        if (previousFrame != 0L) frameIntervals += frameTimeNanos - previousFrame
        previousFrame = frameTimeNanos
        val now = SystemClock.elapsedRealtimeNanos()
        if (previousSample == 0L) previousSample = now
        label.translationX = ((frameTimeNanos / 20_000_000L) % 40L).toFloat()
        if (now - previousSample < 10_000_000_000L) return

        window += 1
        val sorted = frameIntervals.sorted()
        val p95 = sorted[ceil(sorted.size * 0.95).toInt() - 1] / 1_000_000.0
        val slots = 0 until batches.length() step counterStride
        val count = slots.sumOf { batches[it] }
        val headroom = if (Build.VERSION.SDK_INT >= 30) thermal.getThermalHeadroom(0) else Float.NaN
        Log.i(
            "SustainLab",
            "token=$token window=$window elapsed_ms=${(now - previousSample) / 1_000_000} " +
                "frames=${sorted.size} frame_interval_p95_ms=$p95 batches=${count - previousBatches} " +
                "thermal_status=${thermal.currentThermalStatus} headroom=$headroom " +
                "digest=${slots.sumOf { digests[it] }}"
        )
        previousBatches = count
        previousSample = now
        frameIntervals.clear()
        if (window == 4) {
            stopWork()
            label.text = "Feed refresh · done"
            label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
            Log.i("SustainLab", "token=$token done=true")
        }
    }

    private fun stopWork() {
        if (running.getAndSet(false)) {
            Choreographer.getInstance().removeFrameCallback(this)
            Trace.endAsyncSection(marker, 0)
        }
    }

    override fun onDestroy() {
        stopWork()
        super.onDestroy()
    }
}
