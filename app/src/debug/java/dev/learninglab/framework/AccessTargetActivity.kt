package dev.learninglab.framework

import android.app.Activity
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.widget.TextView

abstract class AccessTargetActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = javaClass.simpleName
        setContentView(TextView(this).apply {
            text = "$name · UID ${Process.myUid()}"
            textSize = 24f
        })
        val token = intent.getStringExtra("access_token").orEmpty()
        Log.i("AccessLab", "token=$token reached=$name target_uid=${Process.myUid()}")
        window.decorView.post { finish() }
    }
}

class LabPublicActivity : AccessTargetActivity()
class LabPrivateActivity : AccessTargetActivity()
class LabProtectedActivity : AccessTargetActivity()
