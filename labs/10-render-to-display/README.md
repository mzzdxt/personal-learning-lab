# 实验 10 · 沿同一个显示帧观察应用绘制与系统合成

实验用普通 View Canvas 绘制移动圆形。两组各收到 90 次 Choreographer 回调，第二组每五次绘制刻意在 `onDraw` 等待约 28 ms。Perfetto 采集动画边界、主线程、RenderThread 以及 FrameTimeline 数据。

```bash
./gradlew :app:assembleDebug
labs/10-render-to-display/run.sh
```

需要 JDK 17、Android SDK 36、ADB、Python 3、Perfetto Trace Processor 与已解锁的 API 31 以上设备。可以通过 `TRACE_PROCESSOR` 指定二进制文件，多个设备时设置 `ANDROID_SERIAL`。脚本只结束实验包进程，在 `out/10-render-to-display/` 保存设备、trace 与导出的 CSV。

用 `threads.sql` 核对 `Choreographer#doFrame`、应用 `onDraw` 和 RenderThread 的 DrawFrame。用 `frame-path.sql` 将应用的 surface frame 连到对应的 display frame，然后查看 SurfaceFlinger 采到的时间线与标记。检查慢组存在人为注入切片。回调次数、应用缓冲区交付次数和显示帧数各有自己的口径，禁止把三组计数强行当成相等。

[文章](../../articles/10-render-to-display.md) · [实测](results.md)
