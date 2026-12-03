package dev.learninglab.accessprobe

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.widget.TextView

class AccessProbeActivity : Activity() {
    private var tested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply { text = "Component access probe" })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || tested) return
        tested = true
        val token = intent.getStringExtra("access_token").orEmpty()
        val visible = try {
            packageManager.getPackageInfo(TARGET, PackageManager.PackageInfoFlags.of(0))
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        val granted = checkSelfPermission(REQUIRED) == PackageManager.PERMISSION_GRANTED
        log(token, "visible=$visible permission=$granted caller_uid=${Process.myUid()}")
        for (name in listOf("LabPrivateActivity", "LabProtectedActivity", "LabPublicActivity")) {
            try {
                startActivity(
                    Intent().setComponent(ComponentName(TARGET, "$TARGET.$name"))
                        .putExtra("access_token", token),
                )
                log(token, "component=$name outcome=accepted")
            } catch (denied: SecurityException) {
                log(token, "component=$name outcome=denied exception=${denied.javaClass.simpleName}")
            } catch (_: ActivityNotFoundException) {
                log(token, "component=$name outcome=not_found")
            }
        }
    }

    private fun log(token: String, data: String) {
        Log.i("AccessLab", "token=$token $data")
    }

    private companion object {
        const val TARGET = "dev.learninglab.framework"
        const val REQUIRED = "$TARGET.permission.ACCESS_LAB_DETAIL"
    }
}
