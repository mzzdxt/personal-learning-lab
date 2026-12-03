package dev.learninglab.framework

import android.app.Activity
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.TextView

private const val TOKEN = "start_token"
private const val FOREGROUND = "start_fgs"

class ServiceStartActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var scheduled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "Service start experiment"
            textSize = 24f
        })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) schedule(400)
    }

    private fun schedule(delayMs: Long) {
        if (scheduled) return
        scheduled = true
        handler.postDelayed({ startProbe(this, intent) }, delayMs)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

class ServiceStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        startProbe(context, intent)
    }
}

private fun startProbe(context: Context, intent: Intent) {
    val state = ActivityManager.RunningAppProcessInfo()
    ActivityManager.getMyMemoryState(state)
    serviceEvent(intent, "attempt importance=${state.importance}")
    val request = Intent(context, LabStartedService::class.java).putExtras(intent)
    try {
        val component = if (intent.getBooleanExtra(FOREGROUND, false)) {
            context.startForegroundService(request)
        } else {
            context.startService(request)
        }
        serviceEvent(intent, "outcome=${if (component != null) "accepted" else "no_component"}")
    } catch (error: IllegalStateException) {
        serviceEvent(intent, "outcome=denied exception=${error.javaClass.simpleName}")
    }
}

class LabStartedService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra(FOREGROUND, false) == true) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("lab", "Framework Lab", NotificationManager.IMPORTANCE_LOW))
            val notification = Notification.Builder(this, "lab")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Framework service probe")
                .build()
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            serviceEvent(intent, "promoted")
        } else {
            serviceEvent(intent, "running")
        }
        handler.postDelayed({ stopSelf(startId) }, 1_000)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

private fun serviceEvent(intent: Intent?, event: String) {
    Log.i("StartLab", "token=${intent?.getStringExtra(TOKEN)} event=$event")
}
