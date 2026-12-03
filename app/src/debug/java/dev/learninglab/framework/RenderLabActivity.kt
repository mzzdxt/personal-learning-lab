package dev.learninglab.framework

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.view.Choreographer
import android.view.View

class RenderLabActivity : Activity() {
    private lateinit var view: FrameCanvas

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        view = FrameCanvas(this, intent.getBooleanExtra("render_slow", false),
            intent.getStringExtra("render_token").orEmpty())
        setContentView(view)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) view.schedule()
    }
}

private class FrameCanvas(context: Context, private val slow: Boolean, private val token: String) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(22, 103, 135) }
    private val choreographer = Choreographer.getInstance()
    private var scheduled = false
    private var tracing = false
    private var frameIndex = 0
    private val start = Runnable {
        Trace.beginAsyncSection("RenderLab/animate", 1)
        tracing = true
        choreographer.postFrameCallback(frame)
    }
    private val frame = Choreographer.FrameCallback(::tick)

    fun schedule() {
        if (scheduled) return
        scheduled = true
        postDelayed(start, 800)
    }

    private fun tick(frameTimeNanos: Long) {
        if (frameIndex == 90) {
            finishTrace()
            Log.i("RenderLab", "token=$token completed=$frameIndex vsync_ns=$frameTimeNanos")
            return
        }
        frameIndex += 1
        invalidate()
        choreographer.postFrameCallback(frame)
    }

    override fun onDraw(canvas: Canvas) {
        if (frameIndex == 0) {
            canvas.drawColor(Color.WHITE)
            return
        }
        val delayed = tracing && slow && frameIndex % 5 == 0
        Trace.beginSection(if (delayed) "RenderLab/onDrawSlow" else "RenderLab/onDraw")
        try {
            if (delayed) SystemClock.sleep(28)
            canvas.drawColor(Color.WHITE)
            val x = width * (0.1f + (frameIndex % 80) * 0.01f)
            canvas.drawCircle(x, height / 2f, width / 14f, paint)
        } finally {
            Trace.endSection()
        }
    }

    private fun finishTrace() {
        if (!tracing) return
        Trace.endAsyncSection("RenderLab/animate", 1)
        tracing = false
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(start)
        choreographer.removeFrameCallback(frame)
        finishTrace()
        super.onDetachedFromWindow()
    }
}
