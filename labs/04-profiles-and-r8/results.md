# 实验 04 实测记录

2026-12-04。AGP 8.13.2、R8 8.13.19、JDK 17、`compileSdk=36`、`targetSdk=34`。Android Emulator 36.1.9，API 36 x86_64，系统 fingerprint 见 [设备记录](results/device.txt)。四组均用相同应用、ProfileInstaller 1.4.1 和签名配置。

| 构建 | APK 字节 | DEX 总字节 | DEX 数 | baseline.prof 字节 | R8 标记 Startup 的 DEX |
| --- | ---: | ---: | ---: | ---: | ---: |
| plain | 2406090 | 2383928 | 1 | 106 | 0 |
| baseline | 2406114 | 2383928 | 1 | 126 | 0 |
| r8 | 62546 | 40392 | 1 | 93 | 0 |
| startup | 64532 | 42252 | 2 | 110 | 1 |

plain 与 baseline 的主 DEX SHA-256 相同，规则二进制不同。R8 删除了演示 App 依赖的大量未用代码；这个包体缩幅与项目大小和依赖规模有关。Startup 组比 R8 组大 1986 字节，R8 元数据标记主 DEX 为 startup。另用 SDK 35.0.1 的 dexdump 核对 `MainActivity` 在 startup 的 `classes.dex` 中。R8 和 Startup 两组 APK 都能冷启动首页。这个小型样本验证布局和体积变化，未单独测量 Startup 相对 R8 的速度收益。

同一个 baseline APK 的 `verify` 三次 TTID 为 1111、1070、1065 ms，中位 1070 ms。 `speed-profile` 三次为 1023、1058、1108 ms，中位 1058 ms。两区间重叠，12 ms 中位差不足以证明目标设备收益。测试中曾出现 `pm compile -m speed-profile -f` 成功但仍为 `verify`；加 `--force-merge-profile` 后，本次六次正式样本的实际 filter 均符合记录。模拟器用于验证实验链路，正式收益需要同条件真机对照。

[构建汇总](results/builds.tsv) · [APK 与 DEX 指纹](results/build-fingerprints.tsv) · [启动样本](results/runtime.tsv) · [ART 实际状态](results/filters.tsv)
