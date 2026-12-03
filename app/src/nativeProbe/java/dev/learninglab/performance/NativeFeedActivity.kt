package dev.learninglab.performance

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.TextView
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToLong

class NativeFeedActivity : Activity() {
    private val running = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getStringExtra("native_token").orEmpty()
        val mode = intent.getStringExtra("native_mode")
        require(mode in setOf("scan", "index"))
        val title = TextView(this).apply {
            text = "Feed ranking · native $mode"
            textSize = 24f
            keepScreenOn = true
        }
        setContentView(title)
        running.set(true)
        Thread({ benchmark(token, mode == "index") }, "NativeFeed-rank").start()
    }

    private fun benchmark(token: String, indexed: Boolean) {
        val expected = nativeRank(indexed)
        val end = SystemClock.elapsedRealtimeNanos() + 16_000_000_000L
        val firstBatchTimes = mutableListOf<Long>()
        var batches = 0L
        Log.i("NativeFeed", "token=$token event=ready digest=$expected")
        while (running.get() && SystemClock.elapsedRealtimeNanos() < end) {
            val start = SystemClock.elapsedRealtimeNanos()
            check(nativeRank(indexed) == expected)
            val elapsed = SystemClock.elapsedRealtimeNanos() - start
            if (batches < 41) firstBatchTimes += elapsed
            batches += 1
        }
        if (firstBatchTimes.size == 41) {
            val median = firstBatchTimes.drop(1).sorted().let { sorted ->
                ((sorted[19] + sorted[20]) / 2.0).roundToLong()
            }
            Log.i("NativeFeed", "token=$token event=done digest=$expected batches=$batches median_ns=$median")
        }
    }

    override fun onStop() {
        running.set(false)
        super.onStop()
    }

    private external fun nativeRank(indexed: Boolean): Long

    private companion object {
        init { System.loadLibrary("feed_probe") }
    }
}
