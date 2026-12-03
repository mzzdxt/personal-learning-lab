# 实验 01 · 建立启动与滚动的性能基线

固定一个 release 派生的、非 debuggable 且可由 shell 采样的应用版本，在同一设备重复测两轮。冷启动每轮 10 次、固定滚动每轮 6 次，列表由 App 生成同一份 240 行数据。两项都记录 `CompilationMode.None()`。

## 运行

准备 JDK 17、Android SDK 36、Python 3 和一台已解锁的设备。多个 ADB 目标连接时设置 `ANDROID_SERIAL`，测试前暂停其他高负载任务。运行脚本前保持相同的亮度、刷新率和电源状态。真机上分批采样时记录机型、温度与电量。

```bash
labs/01-measure-a-baseline/run.sh
```

只验证模拟器流程时运行 `labs/01-measure-a-baseline/run.sh --emulator`。这个参数只放开 Macrobenchmark 的模拟器环境提示，其他错误仍会报告。建议正常使用平台工具在设备上解锁屏幕，脚本内会让 App 返回 Home、重启应用或操作列表。

脚本在 `out/01-measure-a-baseline/` 创建带时间戳的目录，保存每轮 Gradle 输出、Macrobenchmark JSON 和 trace。可以在 Perfetto 里打开各轮 trace，用 `Feed.create` 找到内容视图创建。冷启动数据按一次启动一个样本记录，帧数据按帧记录，所以帧样本数与手势迭代数不同。JSON 保留每个迭代的分组。

## 验收

1. 每轮两个 Benchmark 均成功。核对设备、构建类型、编译状态和原始样本。
2. 对照两轮 TTID 中位数和取值范围。结合原始散点判断是否有首个样本异常或整轮漂移。
3. 分别核对 `frameDurationCpuMs` 与 `frameOverrunMs`。保留所有帧样本和迭代分组，同一次手势产生的帧通常有关联。
4. 对这两轮写一句可重测的结论，说明测了什么、波动多大，以及下一份 trace 要追哪一段。用同平台、同版本和同口径的数据复查后再建立门槛。

[文章](../../articles/01-measure-a-baseline.md) · [实测记录](results.md) · [Macrobenchmark 指标](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics)
