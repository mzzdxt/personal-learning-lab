package dev.learninglab.framework

import android.app.Activity
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        recordStartup("Activity.onCreate") {
            if (intent.getBooleanExtra("lab_delay", false)) {
                recordStartup("controlledDelay") { SystemClock.sleep(250) }
            }
            setContentView(TextView(this).apply {
                text = "Android Framework Lab\n\nPID ${Process.myPid()}"
                textSize = 24f
                val inset = (resources.displayMetrics.density * 24).toInt()
                setPadding(inset, inset, inset, inset)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        recordStartup("Activity.onResume")
    }
}
