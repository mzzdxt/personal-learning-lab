package dev.learninglab.performance

import android.graphics.Color
import android.os.Bundle
import android.os.Trace
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

class ScrollProbeActivity : ComponentActivity() {
    private val preparation = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("scroll_mode") ?: "compose_prepared"
        val token = intent.getStringExtra("scroll_token").orEmpty()
        if (mode == "compose_inline") {
            showCompose(prepared = null)
            ready(mode, token)
        } else {
            val context = this
            preparation.execute {
                val prepared = POST_IDS.map(::prepareRow)
                runOnUiThread {
                    if (!isDestroyed) {
                        if (mode == "recycler") {
                            setContentView(RecyclerView(context).apply {
                                layoutManager = LinearLayoutManager(context)
                                adapter = PreparedAdapter(prepared)
                            })
                        } else {
                            showCompose(prepared)
                        }
                        ready(mode, token)
                    }
                }
            }
        }
    }

    private fun showCompose(prepared: List<String>?) {
        setContentView(ComposeView(this).apply {
            setContent {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(POST_IDS, key = { it }) { id ->
                        val title = if (prepared == null) {
                            Trace.beginSection("FeedRow.prepare")
                            try {
                                prepareRow(id)
                            } finally {
                                Trace.endSection()
                            }
                        } else {
                            prepared[id]
                        }
                        Box(
                            Modifier.fillMaxWidth().height(96.dp)
                                .background(if (id % 2 == 0) ComposeColor.White else ComposeColor(0xffe6f3fa))
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            BasicText(title, style = TextStyle(fontSize = 17.sp))
                        }
                    }
                }
            }
        })
    }

    private fun ready(mode: String, token: String) {
        Log.i("ScrollLab", "token=$token mode=$mode ready rows=${POST_IDS.size}")
    }

    override fun onDestroy() {
        preparation.shutdownNow()
        super.onDestroy()
    }
}

private val POST_IDS = (0 until 120).toList()

private fun prepareRow(id: Int): String {
    // Fixed synthetic ranking work. It is identical in the three renderers.
    var checksum = id + 1
    repeat(20) { pass ->
        val ranked = List(220) { item -> (item * 73 + pass * 37 + checksum) % 997 }.sorted()
        checksum = (ranked[pass] + ranked[ranked.lastIndex - pass]) % 997
    }
    return "第 ${id + 1} 条笔记 · 排序码 $checksum"
}

private class PreparedAdapter(private val rows: List<String>) : RecyclerView.Adapter<PreparedHolder>() {
    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PreparedHolder {
        val density = parent.resources.displayMetrics.density
        return PreparedHolder(TextView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (96 * density).toInt())
            gravity = Gravity.CENTER_VERTICAL
            textSize = 17f
            val padding = (16 * density).toInt()
            setPadding(padding, 0, padding, 0)
        })
    }

    override fun onBindViewHolder(holder: PreparedHolder, position: Int) {
        holder.text.text = rows[position]
        holder.text.setBackgroundColor(if (position % 2 == 0) Color.WHITE else 0xffe6f3fa.toInt())
    }
}

private class PreparedHolder(val text: TextView) : RecyclerView.ViewHolder(text)
