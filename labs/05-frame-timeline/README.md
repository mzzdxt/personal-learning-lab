# 实验 05 · 批量滚动并沿 FrameTimeline 定位慢帧

同一个 Debug 构建，以四次固定手势滚动 120 条同样的数据。Compose 两组分别在行渲染时排序格式化，或先在工作线程准备好相同内容再开始滚动。第三组用 RecyclerView 渲染同一批已准备内容，保留平台实现对照。对照关注哪段工作发生在滚动帧里。

```bash
./gradlew :app:assembleDebug
labs/05-frame-timeline/run.sh
```

需要 JDK 17、Android SDK 36、ADB、Python 3、API 31 以上已解锁设备以及支持 FrameTimeline 表的 Perfetto Trace Processor。也可用 `TRACE_PROCESSOR` 指定二进制路径。测量时固定屏幕尺寸与手势路径，退出其他前台操作。所有产物位于 `out/05-frame-timeline/`。

用 `frames.sql` 对齐应用帧的 actual 和 expected，`overrun_ms` 为两个结束时刻之差。用 `stages.sql` 查应用主线程和 RenderThread 的已标记切片。 `display-link.sql` 按 display token 关联 SurfaceFlinger。不同阶段的标签可以同时命中，不应累加为独立慢帧数。P95 按 nearest rank 对有 expected 匹配的观察帧计算。脚本记录的是 Debug APK 和模拟器，真机对比需重新使用同一发布构建、重复手势并记录启动后数据准备等代价。

[文章](../../articles/05-frame-timeline.md) · [实测](results.md)
