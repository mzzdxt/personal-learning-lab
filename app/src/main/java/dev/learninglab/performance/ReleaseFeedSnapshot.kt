package dev.learninglab.performance

import android.os.SystemClock
import android.os.Trace
import android.util.Log
import org.json.JSONArray

internal data class ReleaseFeedEntry(
    val position: Int,
    val section: Int,
    val title: String,
    val subtitle: String,
)

private const val SECTION_COUNT = 120
private const val ITEM_COUNT = 240

internal fun readReleaseSnapshot(mode: String): List<ReleaseFeedEntry> {
    val start = SystemClock.elapsedRealtimeNanos()
    val snapshot = traceFeed("snapshot") {
        val document = createSnapshot()
        when (mode) {
            "baseline" -> decode(document)
            "regressed" -> (0 until SECTION_COUNT).flatMap { section ->
                decode(document).filter { it.section == section }
            }.sortedBy { it.position }
            "fixed" -> {
                val sections = decode(document).groupBy { it.section }
                (0 until SECTION_COUNT).flatMap { sections.getValue(it) }.sortedBy { it.position }
            }
            else -> error("Unknown feed release experiment: $mode")
        }
    }
    val elapsed = SystemClock.elapsedRealtimeNanos() - start
    Log.i("FeedRelease", "mode=$mode snapshot_ns=$elapsed rows=${snapshot.size} digest=${snapshot.hashCode()}")
    return snapshot
}

private fun createSnapshot(): String = buildString {
    append("[")
    repeat(ITEM_COUNT) { index ->
        if (index != 0) append(',')
        append(
            """{"position":$index,"section":${index % SECTION_COUNT},"title":"第 ${index + 1} 条笔记","subtitle":"信息流性能实验 · 固定数据集","meta":{"lang":"zh","tags":["feed","android","reading"],"schema":3,"expires":1800000000}}"""
        )
    }
    append("]")
}

private fun decode(document: String): List<ReleaseFeedEntry> = traceFeed("decode") {
    val json = JSONArray(document)
    List(json.length()) { index ->
        val item = json.getJSONObject(index)
        ReleaseFeedEntry(item.getInt("position"), item.getInt("section"), item.getString("title"), item.getString("subtitle"))
    }
}

private inline fun <T> traceFeed(path: String, action: () -> T): T {
    Trace.beginSection("Feed.release/$path")
    try {
        return action()
    } finally {
        Trace.endSection()
    }
}
