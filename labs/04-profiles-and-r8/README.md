# 实验 04 · 把运行时编译、DEX 布局与代码优化拆开

构建脚本从同一份信息流生成四个 benchmark APK 和 AAB。Gradle 属性 `profileExperiment` 只用于本实验，四种构建都有同版本 ProfileInstaller。手写规则对应可读的固定入口和列表路径。生产项目通常从真实用户旅程用 BaselineProfileRule 生成与更新规则。

| 构建 | 变动 |
| --- | --- |
| plain | ProfileInstaller 依赖自带 Profile，无本项目新增规则 |
| baseline | 增加信息流自己的 Baseline Profile |
| r8 | 保留自定义 Baseline 规则，打开 R8 |
| startup | 保留 R8 与 Baseline 规则，额外加入 Startup Profile |

```bash
labs/04-profiles-and-r8/build.sh
labs/04-profiles-and-r8/run.sh
```

需要 JDK 17、Android SDK 36、ADB、Python 3 及支持 `pm art dump`、`--force-merge-profile` 的实验设备。本次用 API 36 模拟器。脚本只安装和重置实验包的 dexopt 状态。避免在使用它保存个人数据的设备上测。多设备请设置 `ANDROID_SERIAL`。

构建检查按 APK 比较 DEX、规则二进制和字节数，按 AAB 检查 R8 的 `dexFiles[].startup`。设备实验一直用同一个 baseline APK。先用 ProfileInstaller 写入规则，再交替强制 `verify` 和 `speed-profile`，每次查询 ART 实际状态，冷启动取 `am start -W` 的 `TotalTime`。最后分别安装两个 R8 APK，确认首页可启动。输出在 `out/04-profiles-and-r8/`。请保留设备报告的实际编译模式；命令成功也可能降级到 verify。

[文章](../../articles/04-profiles-and-r8.md) · [实测](results.md)
