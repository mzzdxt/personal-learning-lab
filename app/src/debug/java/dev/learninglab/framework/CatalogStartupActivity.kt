package dev.learninglab.framework

import android.app.Activity
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import android.view.ViewTreeObserver
import android.widget.TextView

class CatalogStartupActivity : Activity() {
    private lateinit var screen: TextView
    private lateinit var token: String
    private var contentReady = false
    private var bound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val catalog = ICatalogSnapshot.Stub.asInterface(binder)
            phase("serviceConnected") {
                try {
                    val title = read(catalog, "primary")
                    val subtitle = if (intent.getStringExtra("catalog_mode") == "regressed") {
                        read(catalog, "duplicate")
                    } else {
                        title
                    }
                    showContent("$title · $subtitle")
                } catch (error: RemoteException) {
                    Log.e("CatalogStartup", "token=$token failure=remote", error)
                    showContent("Catalog unavailable")
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName) {
            if (!contentReady) showContent("Catalog unavailable")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        token = intent.getStringExtra("catalog_token").orEmpty()
        val mode = intent.getStringExtra("catalog_mode")
        require(mode in setOf("baseline", "regressed", "fixed"))
        phase("create") {
            screen = TextView(this).apply { textSize = 28f }
            screen.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (!contentReady) return false
                    screen.viewTreeObserver.removeOnPreDrawListener(this)
                    phase("firstContentPreDraw") {
                        Log.i("CatalogStartup", "token=$token first_content=true hash=${screen.text.hashCode()}")
                    }
                    return true
                }
            })
            setContentView(screen)
            bound = phase("bindRequest") {
                bindService(Intent(this, CatalogSnapshotService::class.java), connection, BIND_AUTO_CREATE)
            }
            if (!bound) showContent("Catalog unavailable")
        }
    }

    private fun read(catalog: ICatalogSnapshot, request: String): String = phase("client/$request") {
        catalog.read("$token-$request")
    }

    private fun showContent(content: String) {
        screen.text = content
        contentReady = true
        screen.invalidate()
    }

    override fun onDestroy() {
        if (bound) unbindService(connection)
        super.onDestroy()
    }
}

class CatalogSnapshotService : Service() {
    private val endpoint = object : ICatalogSnapshot.Stub() {
        override fun read(token: String): String = phase("server/read") {
            Log.i("CatalogStartup", "token=$token server_pid=${Process.myPid()} server_tid=${Process.myTid()}")
            // Represent a slow provider with a deterministic delay and a stable response.
            SystemClock.sleep(360)
            "Local catalog v7"
        }
    }

    override fun onBind(intent: Intent): IBinder = endpoint
}

private inline fun <T> phase(name: String, block: () -> T): T {
    Trace.beginSection("CatalogStartup/$name")
    try {
        return block()
    } finally {
        Trace.endSection()
    }
}
