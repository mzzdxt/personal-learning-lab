package dev.learninglab.performance

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.os.Trace
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import kotlin.math.roundToInt

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Trace.beginSection("Feed.create")
        try {
            val entries = when (BuildConfig.FEED_RELEASE_EXPERIMENT) {
                "off" -> null
                else -> readReleaseSnapshot(BuildConfig.FEED_RELEASE_EXPERIMENT)
            }
            val list = ListView(this).apply {
                id = R.id.feed_list
                adapter = FeedAdapter(this@MainActivity, entries)
            }
            setContentView(list)
            list.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    list.viewTreeObserver.removeOnPreDrawListener(this)
                    list.post { reportFullyDrawn() }
                    return true
                }
            })
        } finally {
            Trace.endSection()
        }
    }
}

private class FeedAdapter(
    private val context: Context,
    private val entries: List<ReleaseFeedEntry>?,
) : BaseAdapter() {
    override fun getCount(): Int = entries?.size ?: 240
    override fun getItem(position: Int): Int = position
    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView as? FeedRow ?: FeedRow(context)
        row.bind(position, entries?.get(position))
        return row
    }
}

private class FeedRow(context: Context) : LinearLayout(context) {
    private val thumbnail = TextView(context).apply {
        gravity = Gravity.CENTER
        textSize = 20f
        setTextColor(Color.WHITE)
    }
    private val title = TextView(context).apply { textSize = 17f }
    private val subtitle = TextView(context).apply { textSize = 14f }

    init {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(104)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        thumbnail.setBackgroundColor(Color.WHITE)
        addView(thumbnail, LayoutParams(dp(64), dp(64)))
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(14), 0, 0, 0)
            addView(title)
            addView(subtitle)
        })
    }

    fun bind(position: Int, entry: ReleaseFeedEntry?) {
        val number = position + 1
        title.text = entry?.title ?: "第 $number 条笔记"
        subtitle.text = entry?.subtitle ?: "信息流性能实验 · 固定数据集"
        thumbnail.text = number.toString()
        thumbnail.backgroundTintList = ColorStateList.valueOf(
            Color.rgb(38, 82 + position % 3 * 20, 112 + position % 5 * 12),
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
}
