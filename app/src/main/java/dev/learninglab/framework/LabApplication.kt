package dev.learninglab.framework

import android.app.Application
import android.os.Process
import android.os.Trace
import android.util.Log

class LabApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        recordStartup("Application.onCreate")
    }
}

internal fun recordStartup(name: String, block: () -> Unit = {}) {
    Trace.beginSection("FrameworkLab/$name")
    try {
        Log.i("FrameworkLab", "$name pid=${Process.myPid()} tid=${Process.myTid()}")
        block()
    } finally {
        Trace.endSection()
    }
}
