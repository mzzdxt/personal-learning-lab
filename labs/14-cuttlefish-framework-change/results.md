# Cuttlefish 源码修改的验证记录

日期 2026-12-04。AOSP `android-16.0.0_r1` 的 `ActivityThread.handleResumeActivity()` 固定源码中，确认 `performResumeActivity()`、恢复后的 Activity 局部变量及后续窗口添加存在，且顺序与实验相符。

| 检查 | 结果 |
| --- | --- |
| 主机预检 | Darwin x86_64，按预期停在 Linux 校验，当前环境无 Linux KVM。 |
| 修改脚本 | 在保留关键锚点的临时合成 Git fixture 检查 tag、只读模式、一次写入、重复修改拒绝和 `git diff --check`。 |
| 上游完整源码 | 从 AOSP 镜像按 `android-16.0.0_r1` 获取完整的 `ActivityThread.java` 并核对 Git blob。在临时 Git fixture 执行只读预检和应用修改。diff 仅在恢复之后、窗口添加之前插入四行，`git diff --check` 通过，二次应用被拒绝。 |
| 设备选择 | API 36 SDK 模拟器报告 `sdk_gphone64_x86_64/userdebug`，设备脚本在安装前拒绝该非 Cuttlefish 实例。 |
| 设备日志验收脚本 | 用模拟 ADB 输出跑通基线与修改版三次采样，并确认缺少修改版标记会失败。 |
| 采样对象校验 | 已用 SDK 模拟器确认 kernel boot ID、系统 JAR 和已安装 APK 路径可由 ADB 读取。合成双镜像样本各通过三次采样，并验证开机未完成、挂载 JAR 与期望不符、已安装 APK 与输入不符会在采样前失败。 |
| 镜像构建和对照 | 等待 Linux/KVM。两份系统镜像、三个基线样本和三个修改版样本均尚未采集。 |

合成输入只用于检查脚本与变更范围。实际镜像构建、启动与设备时序需要按实验步骤采集验证记录。


源码记录使用 AOSP 镜像提交 `99b01a65cc4c104933788b3143285ab6bae65827`，文件 Git blob 为 `4987624be71997c03c4061b9e1eaff1998559c7f`，原始文件 SHA-256 为 `a096f6bd38a1e632a3226bee4673cd7c0f13384ad04e4e66ed49d402d17603f5`。临时 Git fixture 只包含该上游文件，镜像构建需要完整的 AOSP checkout。 [固定提交的 ActivityThread.java](https://github.com/aosp-mirror/platform_frameworks_base/blob/99b01a65cc4c104933788b3143285ab6bae65827/core/java/android/app/ActivityThread.java#L5265)
