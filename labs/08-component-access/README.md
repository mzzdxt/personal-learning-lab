# 实验 08 · 在两个 APK 间验证可见、可达与获准

实验提供目标 APK 和一个调用模块。目标声明公开、私有和有签名权限门槛的三个组件。调用模块的三种 APK 使用不同应用 ID，从而避免上一轮的 UID 可见关系进入下一轮。每一轮只有调用 APK 与目标 APK 交互，两边使用同一个实验调试签名。

```bash
./gradlew :app:assembleDebug :access-probe:assembleDebug
labs/08-component-access/run.sh
```

需要 JDK 17、Android SDK 36、ADB、Python 3 和已解锁的 API 36 实验设备。多设备时设置 `ANDROID_SERIAL`。ADB 安装两个 APK 并打开调用页；查询和三个跨包 Intent 均在调用 App 自己的 UID 内执行。 `check.py` 核对设备上的查询结果、权限结果、请求结局，以及目标实际执行的 UID。API 或 ROM 若在不可见条件下给出另一公开异常，应保留实际记录并单独确认失败阶段。

三个探针都属于 Debug 实验。公开目标只显示临时标记并结束，不处理真实数据。设备记录和输出保存到 `out/08-component-access/`。

[文章](../../articles/08-component-access.md) · [实测](results.md)
