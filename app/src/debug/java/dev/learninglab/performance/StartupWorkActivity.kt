package dev.learninglab.performance

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors

class StartupWorkActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var openButton: Button
    private var loadedTitle: String? = null
    private var firstPendingTapMs: Long? = null
    private var token = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        token = intent.getStringExtra("startup_token").orEmpty()
        val deferred = intent.getBooleanExtra("startup_deferred", false)
        status = TextView(this).apply { text = "Loading the feed" }
        openButton = Button(this).apply {
            text = "Open first item"
            setOnClickListener { openFirstItem() }
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(status)
            addView(openButton)
        }
        setContentView(root)
        if (intent.getBooleanExtra("startup_probe_tap", false)) {
            afterNextTraversal { openButton.postDelayed({ openButton.performClick() }, 100) }
        }

        if (deferred) {
            afterNextTraversal {
                worker.execute {
                    val title = loadFirstTitle()
                    runOnUiThread { if (!isDestroyed) finishLoading(title) }
                }
            }
        } else {
            finishLoading(loadFirstTitle())
        }
    }

    private fun loadFirstTitle(): String {
        Trace.beginSection("FeedStartup/readFixture")
        try {
            // Simulate the same I/O wait in both variants.
            SystemClock.sleep(450)
            return "First feed item"
        } finally {
            Trace.endSection()
        }
    }

    private fun finishLoading(title: String) {
        status.text = title
        afterNextTraversal {
            loadedTitle = title
            reportFullyDrawn()
            event("ready")
            val tapMs = firstPendingTapMs
            if (tapMs != null) {
                firstPendingTapMs = null
                showFirstItem(title, tapMs)
            }
        }
    }

    private fun openFirstItem() {
        val tapMs = SystemClock.uptimeMillis()
        val title = loadedTitle
        event("click ready=${title != null}")
        if (title == null) {
            if (firstPendingTapMs == null) firstPendingTapMs = tapMs
            status.text = "Opening when content is ready"
        } else {
            showFirstItem(title, tapMs)
        }
    }

    private fun showFirstItem(title: String, tapMs: Long) {
        status.text = "Details · $title"
        afterNextTraversal {
            event("action_completed latency_ms=${SystemClock.uptimeMillis() - tapMs}")
        }
    }

    private fun afterNextTraversal(handle: () -> Unit) {
        if (root.isAttachedToWindow) {
            registerPreDraw(handle)
            return
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                view.removeOnAttachStateChangeListener(this)
                registerPreDraw(handle)
            }

            override fun onViewDetachedFromWindow(view: View) = Unit
        })
    }

    private fun registerPreDraw(handle: () -> Unit) {
        root.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                root.viewTreeObserver.removeOnPreDrawListener(this)
                root.post { if (!isDestroyed) handle() }
                return true
            }
        })
    }

    private fun event(message: String) = Log.i("FeedStartupLab", "token=$token event=$message")

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
