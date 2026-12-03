# Native 流式评分采样记录

实验日期 2026-12-04。Android 16 API 36 Google APIs x86_64 模拟器，fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`。NDK r27、nativeProbe 构建、ADB shell 平台 Simpleperf、NDK r27 ReportLib。采样事件 `cpu-clock`，请求频率 500 Hz，每组录制约 6.95 s，系统日志报告均未丢样本。

实验 APK SHA-256 为 `7090cec1cd46725d8cfbb495f07659567404c35e78b755e39be21beb14da804c`。APK 中的 x86_64 `libfeed_probe.so`、未剥离库与录制中的 Build ID 均为 `5f98115926a5229fcbbe3099e0ed72b56037e89a`。业务校验值均为 4387867149367。

| 方式 | 约 16 s 内完成批次 | 每批耗时中位数 ms | 总 CPU 样本 | 库样本 | 最大热点 |
| --- | ---: | ---: | ---: | ---: | --- |
| 线性扫描 | 4429 | 8.065 | 3436 | 3418 | `feed_lookup_scan` 3307 |
| 索引查找 | 173142 | 0.070 | 3436 | 3399 | `feed_score` 3246 |

线性扫描组未加载符号时，3415 个库叶子为 `unknown`，另有 3 个位于 JNI 导出函数。符号补全后，调用栈中可见 JNI 入口到 `feed_score` 的调用；录制范围内采到的线性查找叶子没有同库调用者。索引组采到 57 个 `feed_lookup_index` 样本，未采到旧扫描函数。结果未测目标真机、真实数据规模、索引构建时间或常驻内存。
