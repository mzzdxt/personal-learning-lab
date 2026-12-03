# 实验 11 · 区分帧间断、输入迟到和输入超时

同一 Activity 通过 Choreographer 刷新文本。三组分别在主线程做固定 CPU 工作，在多个工作线程争用 CPU 时做同样工作，或同步等待独立进程中 9.5 秒的 Binder 调用。脚本注入一次触摸，留存线程状态、工作区间附近最长的应用帧间隔和系统 ANR 事件。

```bash
./gradlew :app:assembleDebug
labs/11-input-timeout/run.sh
```

使用已解锁的专用 API 36 模拟器、JDK 17、Android SDK 36、ADB、Python 3 和 Perfetto Trace Processor。多设备时设置 `ANDROID_SERIAL`，可设 `TRACE_PROCESSOR`。脚本故意令实验 App 暂时无响应，只可在专用模拟器上运行。

对比三组线程状态，确认只有长同步调用组记录同 PID 输入超时。触摸时间来自 MotionEvent，应用时点来自 uptime。短工作可能在 ADB 完成启动和注入之前结束，按实际日志注明重叠范围。帧间隔是应用 FrameTimeline 的相邻捕获时点。记录在 `out/11-input-timeout/`。

[文章](../../articles/11-input-timeout.md) · [实测](results.md)
