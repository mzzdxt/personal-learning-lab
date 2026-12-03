# 实验 01 实测记录

2026-12-03。两轮 AndroidX Macrobenchmark 1.4.1 在同一台 Android 14 模拟器上通过，每轮冷启动 10 次，滚动 6 次。设备为 Android Emulator 36.1.9 的 Pixel_2_API_34（x86_64、4 核、2 GiB），宿主为 Intel macOS。镜像 fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:14/UE1A.230829.036.A4/12096271:user/release-keys`。构建使用 JDK 17、`compileSdk=36`、`targetSdk=34`，目标是 release 派生的 benchmark APK，SHA-256 为 `aaa4a0513763e6a20784a9bdd4c5a9ff623d47325c978d83de2110d33cee5afe`。两轮用 `CompilationMode.None()`；模拟器报告部分迭代无法清除 Runtime Image，需要考虑它对后续启动的影响。

| 指标 | 第一轮 | 第二轮 |
| --- | ---: | ---: |
| TTID 中位数 | 1495.33 ms | 1492.34 ms |
| TTID 最小至最大 | 1244.51–1786.19 ms | 1290.38–1736.26 ms |
| TTFD 中位数 | 1646.84 ms | 1690.33 ms |
| TTFD 最小至最大 | 1400.33–2011.09 ms | 1465.63–1884.06 ms |
| `frameDurationCpuMs` P50 / P90 | 64.03 / 79.49 ms | 76.93 / 96.96 ms |
| `frameOverrunMs` P50 / P90 | 68.99 / 92.93 ms | 91.78 / 115.64 ms |
| 采样帧数 | 1043 | 956 |

两轮 TTID 中位数相差约 3 ms，单轮样本范围约 446–542 ms。第二轮 TTFD 中位数增加约 43 ms。滚动 `frameOverrunMs` 的 P90 在同一构建上相差约 23 ms，且实际产出的帧数不同。这次量到了模拟器环境中的波动，尚无目标真机对照或用于发布的门槛。后续可以一起对照慢帧对应的迭代、线程状态和实际帧时间线，再在同一台真机上采多轮。

用第 1 轮冷启动第 0 次迭代的 trace 执行查询，得到 `Feed.create` 约 145.74 ms。该切片只包住列表初始创建的 App 工作，TTID 还涵盖更长的启动过程。

[第 1 轮原始 Macrobenchmark JSON](results/round-1-benchmarkData.json) · [第 2 轮原始 Macrobenchmark JSON](results/round-2-benchmarkData.json) · [复现步骤](README.md)
