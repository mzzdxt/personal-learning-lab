package dev.learninglab.framework

import android.app.Activity
import android.app.Dialog
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.widget.TextView

class WindowFocusActivity : Activity() {
    private var popup: Dialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setTitle("FocusLabActivity")
        setContentView(plate("Tap to open the dialog") { openDialog() })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        event("activity_focus=$hasFocus")
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) event("down=activity")
        return super.dispatchTouchEvent(event)
    }

    private fun openDialog() {
        if (popup != null) return
        val dialog = object : Dialog(this) {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) event("down=dialog")
                return super.dispatchTouchEvent(event)
            }

            override fun onWindowFocusChanged(hasFocus: Boolean) {
                super.onWindowFocusChanged(hasFocus)
                event("dialog_focus=$hasFocus")
            }
        }
        dialog.setContentView(plate("Tap to close dialog") { dialog.dismiss() })
        dialog.setOnDismissListener { popup = null }
        popup = dialog
        dialog.window?.setTitle("FocusLabDialog")
        dialog.show()
        val density = resources.displayMetrics.density
        dialog.window?.setLayout((280 * density).toInt(), (180 * density).toInt())
    }

    private fun plate(message: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = message
        textSize = 22f
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private fun event(value: String) {
        Log.i("FocusLab", "token=${intent.getStringExtra("window_token")} $value")
    }

    override fun onDestroy() {
        popup?.dismiss()
        super.onDestroy()
    }
}
