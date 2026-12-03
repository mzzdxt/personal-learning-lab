# 实验 01 实测记录

2026-12-03。Android Emulator 36.1.9，Pixel_2_API_34（x86_64、4 核、2 GiB，Play Store 镜像），宿主为 Intel macOS，应用 `compileSdk=36`、`targetSdk=34`，使用 JDK 17 构建 Debug APK。设备为 Android 14、API 34，fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:14/UE1A.230829.036.A4/12096271:user/release-keys`。Perfetto Trace Processor 为 59.1。正文中的 Android 16 路径来自固定版本源码，本文的二进制 trace 来自 Android 14。

| 场景 | `am` 状态 | PID | `TotalTime` | `WaitTime` | Perfetto startup | Activity 创建自定义切片 |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| 冷启动 | COLD | 5184 | 2114 ms | 2128 ms | 2113.95 ms | 70.63 ms |
| 按 Home 后重新发起相同 Intent | HOT | 5184 | 137 ms | 176 ms | 137.27 ms | 未再次出现 |
| Activity 内加入 250 ms 等待，再冷启动 | COLD | 5293 | 1715 ms | 1722 ms | 1715.95 ms | 288.85 ms |

第一组有 Application 创建、Activity 创建和恢复切片，三个回调 PID 与 TID 都等于 5184。第二组的 shell 给出 `current task has been brought to the front`，主线程只出现 Activity 恢复切片，PID 与 TID 都仍是 5184。第三组两个 ID 改为 5293，同样经过三种回调。

在第三组 trace 中，嵌在 Activity 创建里的 `controlledDelay` 为 251.36 ms。计算主线程状态与切片的交集后，约 251.12 ms 处于 `S`（Sleeping），0.25 ms 处于 Running。两者独立四舍五入，与切片时长可能差 0.01 ms。延迟确实发生在应用主线程，虽然这组模拟器的整体启动反而比第一组短。当前样本为每场景一次，能验证进程与切片关系；要给整体启动增量定量，需要同环境交替重复测量。

[实验步骤](README.md) · [读数查询](startup.sql)
