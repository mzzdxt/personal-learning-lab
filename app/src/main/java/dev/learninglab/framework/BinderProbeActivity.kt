package dev.learninglab.framework

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.RemoteException
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.UUID
import java.util.concurrent.Executors

class BinderProbeActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private var connection: ServiceConnection? = null
    private var activeToken: String? = null
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        status = TextView(this).apply { text = "Binder Lab" }
        controls.addView(status)
        for (mode in Mode.entries) {
            controls.addView(Button(this).apply {
                text = mode.label
                setOnClickListener { runProbe(mode, UUID.randomUUID().toString()) }
            })
        }
        setContentView(controls)

        val requestedMode = Mode.entries.firstOrNull { it.id == intent.getStringExtra(CASE_EXTRA) }
        if (requestedMode != null) {
            runProbe(requestedMode, intent.getStringExtra(TOKEN_EXTRA) ?: UUID.randomUUID().toString())
        }
    }

    private fun runProbe(mode: Mode, token: String) {
        releaseConnection()
        activeToken = token
        status.text = mode.label
        val service = if (mode.remote) RemoteProbeService::class.java else LocalProbeService::class.java
        val probeConnection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                probeEvent(token, "client_connected")
                val probe = ILatencyProbe.Stub.asInterface(binder)
                executor.execute { callProbe(mode, token, probe) }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                probeEvent(token, "service_disconnected")
            }
        }
        val request = Intent(this, service).putExtra(TOKEN_EXTRA, token)
        probeEvent(token, "bind_request")
        if (bindService(request, probeConnection, BIND_AUTO_CREATE)) {
            connection = probeConnection
        } else {
            status.text = "Unable to bind ${mode.label}"
            probeEvent(token, "bind_failed")
        }
    }

    private fun callProbe(mode: Mode, token: String, probe: ILatencyProbe) {
        try {
            probeEvent(token, "client_call")
            when {
                mode.async -> probe.enqueue(token, object : IProbeCallback.Stub() {
                    override fun finished(token: String) {
                        probeEvent(token, "client_callback")
                        displayResult(token, "${mode.label} · Complete")
                    }
                })
                else -> {
                    val serverPid = probe.echo(token)
                    displayResult(token, "${mode.label} · PID $serverPid")
                }
            }
            probeEvent(token, "client_return")
        } catch (error: RemoteException) {
            probeEvent(token, "remote_error")
            displayResult(token, "${mode.label} · Connection lost")
        }
    }

    private fun displayResult(token: String, message: String) {
        runOnUiThread {
            if (!isDestroyed && activeToken == token) status.text = message
        }
    }

    private fun releaseConnection() {
        connection?.let(::unbindService)
        connection = null
    }

    override fun onDestroy() {
        releaseConnection()
        executor.shutdownNow()
        super.onDestroy()
    }

    private enum class Mode(val id: String, val label: String, val remote: Boolean, val async: Boolean) {
        LOCAL_SYNC("local_sync", "Same process · synchronous", false, false),
        REMOTE_SYNC("remote_sync", "Remote process · synchronous", true, false),
        REMOTE_ASYNC("remote_async", "Remote process · oneway", true, true),
        LOCAL_ASYNC("local_async", "Same process · oneway", false, true),
    }

    internal companion object {
        const val CASE_EXTRA = "binder_case"
        const val TOKEN_EXTRA = "binder_token"
    }
}
