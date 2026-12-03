# 实验 03 · 分开测首帧、内容就绪与首次操作

同一个 Debug APK 对照两种启动路径。急切路径在主线程完成同一个 450 ms 模拟 I/O 等待，再绘制启动内容。延后路径先绘制可交互外壳，再在工作线程等待相同时间。首帧后约 100 ms，以同一按钮业务入口发起一次操作。

```bash
./gradlew :app:assembleDebug
labs/03-first-frame-and-content-ready/run.sh
```

使用 JDK 17、Android SDK 36、ADB、Python 3 和一台已解锁的实验设备。多目标时设置 `ANDROID_SERIAL`。脚本按急切、延后、延后、急切、急切、延后的顺序强制冷启动，每次等待该样本的完整显示与业务回调。默认产物位于 `out/03-first-frame-and-content-ready/`，包括初始显示、完整显示、点击时就绪状态、点击到详情视图遍历结束的代理时延，以及原始日志。

这里的点击通过 `Button.performClick()` 走按钮监听器。它帮助测量业务是否转移等待。要测完整输入到呈现链，需要后续用设备输入注入、帧时间线和显示反馈对齐。

## 验收

1. 六次启动都标为冷启动，两个对照都报告首帧和完整显示。
2. 每种模式均核对三组原始数据和中位数。遇到首帧改善、完整显示持平或变慢，检查等待被移到哪段。
3. 核对按钮接到调用时的内容就绪状态与完成时延。若设备状态导致一次模拟点击跨过就绪时间，保留该样本并观察调度。
4. 可用第 2 篇的 [Perfetto 配置](../02-read-a-system-trace/scheduler.pbtxt) 对照 `FeedStartup/readFixture` 标记，确认一次在主线程、一次在工作线程。

[文章](../../articles/03-first-frame-and-content-ready.md) · [实测记录](results.md)
