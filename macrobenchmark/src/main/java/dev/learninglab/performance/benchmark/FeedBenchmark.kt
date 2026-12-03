package dev.learninglab.performance.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeedBenchmark {
    @get:Rule
    val benchmark = MacrobenchmarkRule()

    @Test
    fun coldStartup() = benchmark.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.COLD,
        iterations = 10,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
    }

    @Test
    fun scrollFeed() = benchmark.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        iterations = 6,
        setupBlock = {
            killProcess()
            startActivityAndWait()
        },
    ) {
        val list = checkNotNull(device.wait(Until.findObject(By.res(TARGET_PACKAGE, "feed_list")), 5_000)) {
            "Feed list never appeared"
        }
        list.setGestureMargin(device.displayWidth / 5)
        repeat(5) {
            check(list.scroll(Direction.DOWN, 0.7f)) { "Feed ended before the sequence completed" }
        }
    }

    private companion object {
        const val TARGET_PACKAGE = "dev.learninglab.performance"
    }
}
