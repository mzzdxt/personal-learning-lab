# 实验 02 实测记录

2026-12-03。Intel macOS 宿主、Pixel_2_API_34 模拟器（x86_64、4 核、2 GiB、Android Emulator 36.1.9），Android 14 fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:14/UE1A.230829.036.A4/12096271:user/release-keys`。实验用 JDK 17 构建 Debug APK，`compileSdk=36`、`targetSdk=34`。Perfetto Trace Processor 为 59.1。下表取同一轮三条独立 trace，按主线程 PID/TID 核对。

| 主线程条件 | PID / TID | 墙钟总时长 | Running | R 与 R+ | S |
| --- | --- | ---: | ---: | ---: | ---: |
| 计算 | 15771 / 15771 | 190.98 ms | 172.37 ms | 18.39 ms | 0.22 ms |
| 等工作线程持有的锁 | 15828 / 15828 | 454.23 ms | 1.89 ms | 0.33 ms | 452.01 ms |
| 有计算线程争用 CPU | 15882 / 15882 | 350.35 ms | 171.46 ms | 178.89 ms | — |

等锁组的持有者 TID 为 15855，`FeedProbe/lockOwner` 墙钟跨度为 478.15 ms。第三组与第一组的主线程 Running 相差约 0.91 ms，但 `R` 与 `R+` 合计相差约 160.50 ms。三组覆盖的状态交集与 marker 时长在四舍五入误差内。模拟器宿主会影响调度等待，另一轮同样能看到争用组增加的 runnable 时间，但增量只有约 34 ms。这里验证的是三种延迟来源，不用该差值建立门槛。

对第 1 篇同一轮冷启动，最快的迭代 006 的 TTID 为 1244.51 ms，`Feed.create` 为 55.57 ms，查询同时报告 9 个乱序事件和 5 次 flush 失败。最慢的迭代 001 的 TTID 为 1786.19 ms，`Feed.create` 为 74.23 ms。最慢样本中该切片的 Running 为 41.44 ms，`R` 与 `R+` 共 21.36 ms。两次启动都看到了该 marker；较快样本的 trace 健康度和切片范围限制了原因比较。两者需要重新采集同条件对照，才能对整体启动差异归因。

[计算 CSV](results/running.csv) · [等锁 CSV](results/blocked.csv) · [CPU 争用 CSV](results/runnable.csv) · [实验步骤](README.md)
