# 09 · 对照持续负载、并发与热信号

使用 JDK 17、Android SDK 36、Python 3、ADB 和 Perfetto Trace Processor。模拟器用来核对实验，真机复现可记录设备型号、亮度、刷新率、充电状态和环境温度。两种模式的工作持续约 40 s，会持续占用 CPU，适合在独立测试设备上运行。

```bash
./gradlew :app:assembleDebug
TRACE_PROCESSOR=/path/to/trace_processor ./labs/09-sustained-load/run.sh out/09-sustained-load-ab
SUSTAIN_FIRST=saturated TRACE_PROCESSOR=/path/to/trace_processor ./labs/09-sustained-load/run.sh out/09-sustained-load-ba
```

脚本安装同一实验 Debug APK，每组前 force-stop。应用以 10 s 为窗口记录 Choreographer 帧间隔、工作批次数、thermal status 和 headroom。bounded 一个 worker，saturated 按 CPU 数计算并限制在 3–12 个 worker。worker 每完成 16 个计算批次才发布进度。帧回调间隔衡量 UI 更新节奏，FrameTimeline 用于核查实际提交帧，二者各有自己的样本数。默认组间休息 15 s，可用 `SUSTAIN_REST_SECONDS` 延长到能回到初始热状态的时间。实测脚本不会主动修改设备温控状态。

对照 `summary.tsv`、`trace.csv` 及两份 `dumpsys thermalservice`。主线程状态按照第一段与最后一段 UI 切片之间的重叠时间统计。运行时间更长或设备记录大量事件时，检查是否有 trace 丢失，再按设备调整采样。若要复现实际热退化，延长负载和 trace 时长、保持工作需求一致、多轮复测，并记录设备暴露的频率和温控来源。

[实测记录](results.md) · [对应文章](../../articles/09-sustained-load.md)
