# 实验 02 · 用线程状态分辨同一段 UI 延迟

使用 Debug APK 中的诊断 Activity。三组分别在主线程执行约 160 ms CPU 工作、等待另一线程持有的锁，以及在其他工作线程争用 CPU 时执行相同的约 160 ms CPU 工作。单独启动三次并记录调度事件，可以核对 wall time 如何分配。

```bash
./gradlew :app:assembleDebug
labs/02-read-a-system-trace/run.sh
for scenario in running blocked runnable; do
  trace_processor query "out/02-read-a-system-trace/$scenario.perfetto-trace" \
    --query-file labs/02-read-a-system-trace/probe-thread-state.sql
done
```

需要 JDK 17、Android SDK 36、ADB、Perfetto Trace Processor 和已解锁的实验设备。脚本只结束和安装实验 App，记录文件默认写入 `out/02-read-a-system-trace/`。运行时保持目标独占，并记录 fingerprint 和设备逻辑核数。

## 验收

1. `FeedProbe/cpuWork` 大部分时间处于 Running。它的墙钟耗时允许随调度环境改变。
2. `FeedProbe/lockWait` 大部分时间休眠。检查 `FeedProbe/lockOwner` 位于哪个线程，并观察锁工作结束和主线程恢复之间的先后。
3. 比较 `FeedProbe/contendedCpu` 与 `FeedProbe/cpuWork` 的 Running、`R` 和 `R+`。如果设备未复现增加的 runnable 时间，保留实测结果并检查 CPU 布局与竞争线程实际分布。
4. 用 `feed-create-thread-state.sql` 核对第 1 篇中的一份冷启动 trace。进入查询之前先对照报告中的迭代编号，确认 trace 的相同 PID 和数据健康状态。

[文章](../../articles/02-read-a-system-trace.md) · [Perfetto CPU 调度事件](https://perfetto.dev/docs/data-sources/cpu-scheduling)
