# 综合演练 · 信息流版本发布回归

发布演练收到两条反馈，冷启动变慢且滚动偶发掉帧。先沿用第 11 篇的分层办法明确设备、版本与场景。本案例有可复现的冷启动回归，滚动作为独立场景跟踪。任务是用同一数据复现启动退化、解释根因、复测修复并给出发布判定。

## 复现回归

使用 JDK 17、SDK 36、ADB、API 36 测试设备、Python 3、Perfetto Trace Processor。先使用第 12 篇构建并测量三个 benchmark APK，再采集每个 APK 的代表性启动 trace。

```bash
./labs/12-regression-gate/build.sh
./labs/12-regression-gate/run.sh
TRACE_PROCESSOR=/path/to/trace_processor ./labs/capstone-release-regression/run.sh
```

三个 APK 使用相同 240 行本地快照和相同 Activity，逐轮确认 ART `verify`、冷启动及内容哈希。上一个 APK 的实际绝对耗时或全量线上平均值不能作为新 APK 的参考。脚本保留实际 APK 哈希、系统指纹、启动日志与 trace 的 SQL 结果。

## 定位与修改

1. 从 `am start -W` 和 Perfetto 的启动事件核对冷启动的首帧口径。主线程 `Feed.release/snapshot` 在首帧以前。用 `startup.sql` 找其子切片及对应主线程状态。
2. 旧版只解析一次。引入分组时，回归版为每个组解码同一份序列化快照，共 120 次。代表性 trace 中，解析合计 908 ms，快照窗口内主线程 Running 831 ms。重复解析是可定位的应用开销。
3. 一次解码后按组建立内存索引，再按原位置还原列表顺序。回归前后检查渲染输入的行数和顺序校验值，在 trace 核对解码只剩一次、首帧前的长计算阶段已收缩。
4. 用同一门槛复测完整冷启动。首次候选仍超限时保留报告，再用同 APK 控制轮和候选轮在同一配置重复五次。原门槛不变。再次通过后，仍保留首次超限和重跑数据。

## 单独核对滚动与发布判定

单次 trace 解决归因，发布门槛使用多次冷启动。滚动反馈使用已有的 `scrollFeed` Macrobenchmark。每轮在列表可见之后，按相同动作向下滚动。读取 `FrameTimingMetric` 的帧耗时和超期数据，并核对每组录制的迭代数。模拟器命令如下，依次把 `baseline` 置换为 `regressed` 或 `fixed`，每次保存一份 benchmark 输出供比较。

```bash
./gradlew :macrobenchmark:connectedBenchmarkAndroidTest \
  -PfeedReleaseExperiment=baseline \
  '-Pandroid.testInstrumentationRunnerArguments.class=dev.learninglab.performance.benchmark.FeedBenchmark#scrollFeed' \
  '-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR'
```

发现一版独有的滚动退化后，保留 APK 哈希，交换旧版与修复版的测试顺序。取两组相同编号的滚动 trace，用 `scroll.sql` 只分析 `measureBlock` 中的 RenderThread `DrawFrames`。对每个切片分别合计系统记录的 Running 与 runnable（R、R+）重叠时间，再比较各自的 P95。这些线程状态有助于划定排查范围，归因还需要帧内子切片、CPU 采样或真机对照。

若只能在模拟器上复现，再用 `scroll_stages.sql` 对比 `DrawFrames`、命令提交、交换缓冲和取缓冲切片。用支持宿主 GPU 的专用 AVD 时，可以在软件渲染和 `-gpu host` 两种启动方式下保持 APK 和滚动脚本相同，分别保留每组迭代的 P95。用 `adb shell dumpsys SurfaceFlinger` 中的 `GLES:` 行确认实际后端。切片存在嵌套关系，应分别看分布。更换后端会重启模拟器，跨后端对照用于判断结果对测试环境的敏感性。 [模拟器图形加速](https://developer.android.com/studio/run/emulator-acceleration)

在发布环境，按目标设备层持续观测 TTID、内容就绪、滚动、错误率和内容一致性。门槛反复超限、旧版对照漂移或数据缺失时暂停扩大灰度，确认负向影响后回滚。

[本次实测与发布判定](results.md) · [回归门槛实验](../12-regression-gate/README.md)
