package dev.learninglab.framework

import android.app.Activity
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.widget.TextView

class ArtStartupActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getStringExtra("art_token").orEmpty()
        val begin = SystemClock.elapsedRealtimeNanos()
        val cpuStarted = Debug.threadCpuTimeNanos()
        Trace.beginSection("ArtLab/prepare")
        val result = try {
            prepare()
        } finally {
            Trace.endSection()
        }
        val cpuNs = Debug.threadCpuTimeNanos() - cpuStarted
        val elapsedNs = SystemClock.elapsedRealtimeNanos() - begin
        Log.i("ArtLab", "token=$token startup_work_ns=$elapsedNs cpu_ns=$cpuNs checksum=$result")
        setContentView(TextView(this).apply {
            text = "ART startup work · $result"
            textSize = 24f
        })
    }

    private fun prepare(): Long {
        val input = IntArray(8_192) { (it * 11_917 + 73) ushr 2 }
        var total = 0L
        repeat(160) { round ->
            for (item in input) total += weight(item, round)
        }
        return total
    }

    private fun weight(input: Int, round: Int): Int {
        var state = input xor (round * 541)
        repeat(8) {
            state = state xor (state shl 13)
            state = state xor (state ushr 17)
            state = state xor (state shl 5)
        }
        return state and 255
    }
}
