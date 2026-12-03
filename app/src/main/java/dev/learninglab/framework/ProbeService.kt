package dev.learninglab.framework

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.util.Log

abstract class ProbeService : Service() {
    private val probe = object : ILatencyProbe.Stub() {
        override fun echo(token: String): Int {
            work(token)
            return Process.myPid()
        }

        override fun enqueue(token: String, callback: IProbeCallback) {
            work(token)
            callback.finished(token)
        }

        override fun waitForInputProbe(token: String) {
            work(token, durationMs = 9_500)
        }
    }

    override fun onBind(intent: Intent): IBinder {
        intent.getStringExtra(BinderProbeActivity.TOKEN_EXTRA)?.let { probeEvent(it, "service_bound") }
        return probe
    }

    private fun work(token: String, durationMs: Long = 400) {
        probeEvent(token, "server_enter")
        SystemClock.sleep(durationMs)
        probeEvent(token, "server_exit")
    }
}

class LocalProbeService : ProbeService()

class RemoteProbeService : ProbeService()

internal fun probeEvent(token: String, event: String) {
    Log.i(
        "BinderLab",
        "token=$token event=$event pid=${Process.myPid()} tid=${Process.myTid()} " +
            "elapsed_ns=${SystemClock.elapsedRealtimeNanos()}",
    )
}
