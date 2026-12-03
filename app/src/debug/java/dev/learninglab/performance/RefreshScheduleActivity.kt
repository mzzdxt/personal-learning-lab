package dev.learninglab.performance

import android.app.Activity
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import android.util.Log
import android.widget.TextView
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask

class RefreshScheduleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getStringExtra("refresh_token").orEmpty()
        require(token.matches(Regex("[A-Za-z0-9-]+")))
        val mode = intent.getStringExtra("refresh_mode")
        val ids = (1..4).toList()
        val groups = when (mode) {
            "poll" -> ids.map(::listOf)
            "batch" -> listOf(ids)
            else -> error("Use poll or batch")
        }
        val base = SystemClock.elapsedRealtime()
        val scheduler = getSystemService(JobScheduler::class.java)
        val service = ComponentName(this, FeedRefreshJob::class.java)
        var queued = 0
        for (group in groups) {
            val jobId = 18_610 + group.last()
            val wait = 4_000L + group.last() * 3_000L
            val request = JobInfo.Builder(jobId, service)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(wait)
                .setOverrideDeadline(wait + 3_000)
                .setExtras(PersistableBundle().apply {
                    putString("token", token)
                    putString("ids", group.joinToString(","))
                })
                .build()
            if (scheduler.schedule(request) == JobScheduler.RESULT_SUCCESS) queued += 1
        }
        Log.i("RefreshLab", "token=$token mode=$mode base_ms=$base scheduled=$queued")
        setContentView(TextView(this).apply {
            textSize = 24f
            text = "Feed refresh · $queued jobs scheduled"
        })
    }
}

class FeedRefreshJob : JobService() {
    private val workers = Executors.newCachedThreadPool()
    private val main = Handler(Looper.getMainLooper())
    private val active = mutableMapOf<Int, FutureTask<Unit>>()

    override fun onStartJob(params: JobParameters): Boolean {
        val token = params.extras.getString("token").orEmpty()
        val ids = params.extras.getString("ids").orEmpty()
        val jobId = params.jobId
        Log.i("RefreshLab", "token=$token event=start job=$jobId ids=$ids at_ms=${SystemClock.elapsedRealtime()}")

        val job = object : FutureTask<Unit>({
            try {
                val response = fetch(token, ids)
                val expected = ids.split(',').joinToString("\n", postfix = "\n") { "item-$it" }
                check(response == expected)
                Log.i("RefreshLab", "token=$token event=complete job=$jobId ids=$ids bytes=${response.length} at_ms=${SystemClock.elapsedRealtime()}")
            } catch (error: IOException) {
                Log.e("RefreshLab", "token=$token event=network_failed job=$jobId", error)
            } catch (error: IllegalStateException) {
                Log.e("RefreshLab", "token=$token event=invalid_payload job=$jobId", error)
            }
        }, Unit) {
            override fun done() {
                main.post {
                    if (active[jobId] === this) {
                        active.remove(jobId)
                        jobFinished(params, false)
                    }
                }
            }
        }
        active[jobId] = job
        workers.execute(job)
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        val token = params.extras.getString("token").orEmpty()
        Log.i("RefreshLab", "token=$token event=stop job=${params.jobId}")
        active.remove(params.jobId)?.cancel(true)
        return false
    }

    override fun onDestroy() {
        active.values.forEach { it.cancel(true) }
        active.clear()
        workers.shutdownNow()
        super.onDestroy()
    }

    private fun fetch(token: String, ids: String): String {
        val connection = URI("http://127.0.0.1:18610/refresh?token=$token&ids=$ids")
            .toURL().openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 3_000
            connection.readTimeout = 3_000
            connection.useCaches = false
            connection.inputStream.bufferedReader(Charsets.US_ASCII).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
