package dev.learninglab.media

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal class SignalClient(
    private val endpoint: String,
    private val onJoined: (String) -> Unit,
    private val onSignal: (JSONObject) -> Unit,
    private val onFailure: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadScheduledExecutor()
    private val closed = AtomicBoolean()
    private var token: String? = null
    private var received = 0L
    private var missedPolls = 0

    fun join(room: String) {
        io.execute {
            try {
                val joined = request("/join", JSONObject().put("room", room))
                token = joined.getString("token")
                val role = joined.getString("role")
                deliver { onJoined(role) }
                if (!closed.get()) io.scheduleWithFixedDelay(::poll, 0, 350, TimeUnit.MILLISECONDS)
            } catch (error: Exception) {
                failure(error)
            }
        }
    }

    fun send(message: JSONObject) {
        if (closed.get()) return
        io.execute {
            if (closed.get()) return@execute
            val membership = token ?: return@execute
            try {
                request("/signal", JSONObject().put("token", membership).put("message", message))
            } catch (error: Exception) {
                failure(error)
            }
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        io.execute {
            token?.let { runCatching { request("/leave", JSONObject().put("token", it)) } }
        }
        io.shutdown()
    }

    private fun poll() {
        if (closed.get()) return
        val membership = token ?: return
        try {
            val events = request("/events?token=$membership&after=$received").getJSONArray("events")
            for (index in 0 until events.length()) {
                val event = events.getJSONObject(index)
                received = event.getLong("seq")
                deliver { onSignal(event) }
            }
            missedPolls = 0
        } catch (error: Exception) {
            if (error is SignalError || ++missedPolls >= 3) failure(error)
        }
    }

    private fun deliver(action: () -> Unit) {
        main.post { if (!closed.get()) action() }
    }

    private fun failure(error: Exception) {
        val note = error.message ?: error.javaClass.simpleName
        deliver { onFailure(note) }
    }

    private fun request(path: String, body: JSONObject? = null): JSONObject {
        val connection = URL(endpoint + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 4_000
            connection.readTimeout = 4_000
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val result = JSONObject(text.ifBlank { "{}" })
            if (status !in 200..299) throw SignalError(result.optString("error", "HTTP $status"))
            return result
        } finally {
            connection.disconnect()
        }
    }

    private class SignalError(message: String) : Exception(message)
}
