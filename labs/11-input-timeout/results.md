# 实验 11 实测记录

2026-12-04。Android Emulator 36.1.9、API 36 x86_64，JDK 17，`compileSdk=36`、`targetSdk=34`。Perfetto Trace Processor 59.1。系统 fingerprint 见 [设备记录](results/device.txt)。

| 模式 | 工作墙钟 | Running | R 与 R+ | Sleeping | 最长相邻帧间隔 | 触摸到 App | 输入 ANR |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 计算 | 400.64 ms | 376.03 ms | 24.61 ms | 0 ms | 434.774 ms | 65 ms | 否 |
| CPU 竞争 | 521.85 ms | 360.62 ms | 161.23 ms | 0 ms | 551.514 ms | 8 ms | 否 |
| 同步 Binder | 9507.71 ms | 2.56 ms | 0.17 ms | 9504.99 ms | 9565.446 ms | 9010 ms | 是 |

两组短工作的实际触摸都在工作结束后才注入，不能按两个回调迟到数判断哪个场景更妨碍输入。这两组用于区分 Running、Runnable 与帧间断。Binder 组触摸落在等待区间内，同一 PID 5453 的系统事件记录等待该触摸约 5001 ms。远端 Service 在 PID 5479、TID 5493 处理调用约 9.5 秒。

[三组摘要](results/summary.tsv) · [Binder 输入超时](results/binder.anr.txt) · [Binder 应用事件](results/binder.log) · [CPU 竞争线程状态](results/runnable.thread-states.csv)
