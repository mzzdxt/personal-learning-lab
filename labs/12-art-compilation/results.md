# ART 编译状态实测

实验日期 2026-12-04。Android 16、API 36、x86_64 Google APIs 模拟器，fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`。Gradle 8.14.4、JDK 17、Perfetto Trace Processor v59.1。设备系统镜像与文章源码 tag 各自独立。

测试 APK SHA-256 为 `7b75464000fc642fc96980bf99a5003dced77ea74efba29c2e23249ef086e923`；其中 `classes.dex` 为 `5d54ee261347230e671909116248c65d624fdf5e0eb81d8d3313eca5ac73cbf8`。六次均为冷启动，校验值均为 167176128，`pm art dump` 与 `actualCompilerFilter` 一致。

| 顺序 | 过滤器 | dexopt 字节数 | 初始显示 ms | 准备墙钟 ms | 准备线程 CPU ms |
| --- | --- | ---: | ---: | ---: | ---: |
| 1 | verify | 58068 | 1238 | 65.650 | 50.401 |
| 2 | speed | 4317524 | 1162 | 37.018 | 31.906 |
| 3 | speed | 4317524 | 1214 | 34.944 | 27.983 |
| 4 | verify | 58068 | 1161 | 91.492 | 62.791 |
| 5 | verify | 58068 | 1149 | 81.848 | 67.773 |
| 6 | speed | 4317524 | 1130 | 43.754 | 32.323 |

| Trace 样本 | 主线程 TID | `prepare` ms | Running ms | R + R+ ms |
| --- | ---: | ---: | ---: | ---: |
| verify 第 1 次 | 5864 | 65.37 | 57.11 | 8.26 |
| speed 第 2 次 | 5925 | 36.69 | 35.12 | 1.57 |

准备阶段的墙钟和线程 CPU 中位数都下降。首帧中位数相差 1 ms，且两组样本重叠。本轮未采集真机性能、温度或长时 JIT 演进。
