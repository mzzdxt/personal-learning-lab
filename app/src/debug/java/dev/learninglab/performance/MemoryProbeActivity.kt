package dev.learninglab.performance

import android.app.Activity
import android.graphics.Bitmap
import android.content.Intent
import android.os.Bundle
import android.os.Debug
import android.util.Log
import android.util.LruCache
import android.widget.TextView
import java.lang.ref.WeakReference
import java.util.concurrent.Executors

class MemoryProbeActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var witness: WeakReference<FeedRetainedPayload>? = null
    private var bitmapOwner: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("memory_mode") ?: return
        val token = intent.getStringExtra("memory_token").orEmpty()
        val status = TextView(this).apply {
            text = "Feed memory · $mode"
            textSize = 24f
        }
        setContentView(status)
        if (mode == "retain" || mode == "release") {
            witness = makePayload(mode == "retain")
            Log.i("MemoryLab", "token=$token mode=$mode ready=true")
            return
        }
        status.post {
            worker.execute {
                val result = when (mode) {
                    "allocate", "reuse" -> measureAllocation(mode == "reuse")
                    "unbounded", "bounded" -> measureCache(mode == "bounded")
                    else -> error("Unexpected mode: $mode")
                }
                Log.i("MemoryLab", "token=$token mode=$mode $result")
                runOnUiThread { if (!isDestroyed) status.text = "$mode\n$result" }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("memory_verify", false)) {
            val token = intent.getStringExtra("memory_token").orEmpty()
            val mode = intent.getStringExtra("memory_mode").orEmpty()
            Log.i("MemoryLab", "token=$token mode=$mode witness_alive=${witness?.get() != null}")
        }
    }

    private fun makePayload(keep: Boolean): WeakReference<FeedRetainedPayload> {
        val payload = FeedRetainedPayload(ByteArray(1024 * 1024))
        retained = if (keep) payload else null
        return WeakReference(payload)
    }

    private fun measureAllocation(reuse: Boolean): String {
        val beforeBytes = runtime("art.gc.bytes-allocated")
        val beforeGc = runtime("art.gc.gc-count")
        val reusable = if (reuse) ByteArray(512 * 1024) else null
        var checksum = 0
        repeat(200) { index ->
            val bytes = reusable ?: ByteArray(512 * 1024)
            bytes[0] = index.toByte()
            checksum += bytes[0].toInt()
        }
        return "allocated_bytes=${runtime("art.gc.bytes-allocated") - beforeBytes} " +
            "gc_count=${runtime("art.gc.gc-count") - beforeGc} checksum=$checksum"
    }

    private fun measureCache(bounded: Boolean): String = if (bounded) {
        val cache = object : LruCache<Int, Bitmap>(4 * 1024 * 1024) {
            override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
        }
        repeat(12) { index -> cache.put(index, makeBitmap(index)) }
        bitmapOwner = cache
        "entries=${cache.snapshot().size} owned_bytes=${cache.size()} evictions=${cache.evictionCount()}"
    } else {
        val cache = List(12, ::makeBitmap)
        bitmapOwner = cache
        "entries=${cache.size} owned_bytes=${cache.sumOf { it.allocationByteCount }} evictions=0"
    }

    private fun makeBitmap(index: Int): Bitmap =
        Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xff000000.toInt() or (index * 11))
        }

    private fun runtime(key: String): Long = requireNotNull(Debug.getRuntimeStat(key)).toLong()

    override fun onDestroy() {
        worker.shutdownNow()
        retained = null
        bitmapOwner = null
        super.onDestroy()
    }

    private companion object {
        var retained: FeedRetainedPayload? = null
    }
}

private class FeedRetainedPayload(val bytes: ByteArray)
