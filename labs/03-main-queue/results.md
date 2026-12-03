# 实验 03 实测记录

2026-12-03。在 Android Emulator 36.1.9 的 Pixel 2 硬件配置 x86_64 模拟器运行 Debug APK，宿主为 Intel macOS。系统 Android 16、API 36，fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`。JDK 17、`compileSdk=36`、`targetSdk=34`。用 Perfetto Trace Processor 59.1 查看数据。每次用 `uptimeMillis()` 安排 150 ms 后到期，迟到时间由实际 Handler 回调开始时刻减到期时刻得到。

| 组别 | 分发迟到 | 工作切片墙钟 | 主线程主要状态 |
| --- | ---: | ---: | --- |
| 队列暂无到期消息 | 2 ms | — | IdleHandler 在消息到期前约 130 ms 运行 |
| 当前回调做计算 | 599 ms | 745.61 ms | Running 447.76 ms，Runnable 合计 285.35 ms |
| 当前回调等待同步 Binder | 335 ms | 484.20 ms | Sleeping 483.90 ms，Running 0.24 ms |

Binder 组的应用主线程 PID 和 TID 都为 7442，服务 PID 为 7462，处理方法的 Binder TID 为 7478。远端入口和退出日志的间隔约 401 ms；客户端其余等待还包括调用和调度。CPU 组的计算目标取自线程 CPU 时钟，实际墙钟受模拟器调度影响，明显超过 400 ms。两组被推迟的消息都在当前工作切片之后执行。空载组仍有一条未来消息时，IdleHandler 已运行。以上为每组一次的对照，用来核对队列机制与等待类型。

[空载日志](results/idle.log) · [计算日志](results/cpu.log) · [Binder 日志](results/binder.log) · [运行步骤](README.md)
