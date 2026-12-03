# 12 · 对照 ART 编译状态

在 Android 16 设备或模拟器上对同一个 APK 交替执行 `verify` 和 `speed` dexopt。核对真实过滤器，再比较应用准备切片、线程 CPU 时间和首帧初始显示。

## 环境与步骤

使用 JDK 17、Android SDK 36、ADB、Python 3 和 Perfetto Trace Processor。ADB 连接多台设备时通过 `ANDROID_SERIAL` 选择实验设备。实验 APK 与其他 Framework 实验共用包名和 debug 签名，脚本会更新设备上的 APK 并改变该包的编译状态。

```bash
./gradlew :app:assembleArtProbe
TRACE_PROCESSOR=/path/to/trace_processor ./labs/12-art-compilation/run.sh
```

`artProbe` 变体沿用 release 配置，使用实验签名并允许 shell profiling。脚本固定 APK 和首个 DEX 的 SHA-256，按 `verify → speed → speed → verify → verify → speed` 运行冷启动，对前两次录制相同配置的 trace。每次 force-stop 后重编译，保留实际编译输出和启动前 ART 状态。数据写入 `out/12-art-compilation/`。

## 验收

- 六次均为 `LaunchState: COLD`，且各自的命令和 ART dump 都报告请求的过滤器。
- 六次启动的校验值一致。对照准备阶段的墙钟与线程 CPU，并查看首帧耗时分布。
- 两份 trace 均可定位到主线程的 `ArtLab/prepare`。用 `prepare.sql` 查执行和可运行状态重叠，检查是否存在其他等待。
- 单独记录 dexopt 产物字节数，不用它替代 APK 大小。

[实测记录](results.md) · [对应文章](../../articles/12-art-compilation.md)
