# 14 · 怎样验证一处 Framework 修改？

当你从源码读出 Activity 在何处恢复、何处开始处理窗口时，可以用自己构建的系统镜像验证一处边界。实验只加一个受条件限制的日志点，让它说明「Framework 是否经过这里、运行在哪个进程与线程」。两组都使用同一 APK。

## 选择能解答问题的插入点

Android 16 AOSP 的 `ActivityThread.handleResumeActivity()` 在应用进程主线程运行。它先通过 `performResumeActivity()` 执行恢复回调，处理提前退出条件，再继续处理窗口可见性、DecorView 与 `wm.addView()`。实验在恢复完成后、窗口处理之前加日志，只在 `Build.IS_DEBUGGABLE` 且目标包名为实验应用时执行。标记能验证经过插入点，窗口可见与首帧显示还要看系统口径。 [ActivityThread.java · android-16.0.0_r1](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-16.0.0_r1/core/java/android/app/ActivityThread.java#L5265)

## 从一次真差异得到结论

在受支持的 Linux/KVM 主机上，从同一个固定 tag 构建 Cuttlefish `userdebug` 镜像。第一份用原始源码，第二份仅添加日志。保留源码清单、补丁、系统镜像哈希、设备 fingerprint 和 APK 哈希。分别在两份镜像执行相同冷启动，验证应用回调和系统初始显示，并按当前应用 PID 筛日志。 [AOSP 构建](https://source.android.com/docs/setup/build/building) · [Cuttlefish 主机与实例](https://source.android.com/docs/devices/cuttlefish/get-started)

预期两组都能冷启动，只有修改组在应用主线程出现标记，时序位于 `Activity.onResume` 日志之后。若镜像不同但运行 fingerprint 或标记对不上，回头核查实例镜像和启动配置。若日志出现但 App PID 与线程不符，核查采集过滤器和执行点。此处以位置和归属为验收，将耗时留作诊断样本。

已在 Android 16 固定 tag 的完整 `ActivityThread.java` 上应用修改，并核对变更范围。本地主机预检是 macOS，实际 AOSP 构建、两镜像启动和设备日志对照等待 Linux/KVM。

[实验步骤](../labs/14-cuttlefish-framework-change/README.md) · [当前验证记录](../labs/14-cuttlefish-framework-change/results.md)
