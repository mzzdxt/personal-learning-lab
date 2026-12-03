package dev.learninglab.performance

import android.app.Activity
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.os.SystemClock
import android.os.Trace
import android.util.JsonReader
import android.util.Log
import android.widget.TextView
import org.json.JSONObject
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class DetailLoadActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getStringExtra("detail_token").orEmpty()
        val status = TextView(this).apply { text = "Detail load" }
        setContentView(status)
        worker.execute {
            try {
                fixture().use { db ->
                    val modes = listOf("baseline", "network", "index", "stream", "cached")
                    val cached = fetch(endpoint("cached", token))
                    repeat(5) { iteration ->
                        for (offset in modes.indices) {
                            val mode = modes[(iteration + offset) % modes.size]
                            measureDetail(db, mode, token, iteration, cached)
                        }
                    }
                }
                Log.i("DetailLab", "token=$token done=true")
                runOnUiThread { if (!isDestroyed) status.text = "Detail ready" }
            } catch (failure: Exception) {
                Log.e("DetailLab", "token=$token failed=true", failure)
            }
        }
    }

    private fun measureDetail(db: SQLiteDatabase, mode: String, token: String, iteration: Int, cached: String) {
        val table = if (mode == "index") "details" else "details NOT INDEXED"
        val query = "SELECT title FROM $table WHERE item_id = ?"
        val args = arrayOf("59999")
        val plan = db.rawQuery("EXPLAIN QUERY PLAN $query", args).use {
            check(it.moveToFirst())
            it.getString(3).replace(' ', '_')
        }

        val start = SystemClock.elapsedRealtimeNanos()
        val (local, dbNs) = measured("Detail/SQLite") {
            db.rawQuery(query, args).use {
                check(it.moveToFirst())
                it.getString(0)
            }
        }
        val (body, netNs) = measured("Detail/HTTP") {
            if (mode == "cached") cached else fetch(endpoint(mode, token))
        }
        val (remote, parseNs) = measured("Detail/Parse") {
            if (mode == "stream") parseSelectively(body) else JSONObject(body).getString("title")
        }
        check(local == "item-59999" && remote == "detail-59999")
        val total = SystemClock.elapsedRealtimeNanos() - start
        Log.i("DetailLab", "token=$token-$mode sample=$iteration mode=$mode plan=$plan " +
            "bytes=${body.length} db_ns=$dbNs net_ns=$netNs parse_ns=$parseNs total_ns=$total")
    }

    private fun endpoint(mode: String, token: String): URL {
        val delay = if (mode == "network") 160 else 20
        return URL("http://127.0.0.1:18608/detail?delay=$delay&token=$token-$mode")
    }

    private fun fixture(): SQLiteDatabase {
        val db = openOrCreateDatabase("detail-lab.db", MODE_PRIVATE, null)
        db.execSQL("CREATE TABLE IF NOT EXISTS details(item_id INTEGER NOT NULL, title TEXT NOT NULL)")
        db.rawQuery("SELECT 1 FROM details LIMIT 1", null).use { existing ->
            if (!existing.moveToFirst()) {
                db.beginTransaction()
                try {
                    db.compileStatement("INSERT INTO details VALUES(?, ?)").use { insert ->
                        repeat(60_000) { row ->
                            insert.bindLong(1, row.toLong())
                            insert.bindString(2, "item-$row")
                            insert.executeInsert()
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }
        db.execSQL("CREATE INDEX IF NOT EXISTS details_by_id ON details(item_id)")
        return db
    }

    private fun fetch(url: URL): String {
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 2_000
        connection.readTimeout = 4_000
        try {
            check(connection.responseCode == 200)
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseSelectively(body: String): String =
        JsonReader(StringReader(body)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                if (reader.nextName() == "title") return@use reader.nextString()
                reader.skipValue()
            }
            error("Detail fixture omitted title")
        }

    private fun <T> measured(section: String, operation: () -> T): Pair<T, Long> {
        Trace.beginSection(section)
        val start = SystemClock.elapsedRealtimeNanos()
        try {
            val result = operation()
            return result to (SystemClock.elapsedRealtimeNanos() - start)
        } finally {
            Trace.endSection()
        }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
