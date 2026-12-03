# Cuttlefish 源码修改的验证记录

日期 2026-12-04。AOSP `android-16.0.0_r1` 的 `ActivityThread.handleResumeActivity()` 固定源码中，确认 `performResumeActivity()`、恢复后的 Activity 局部变量及后续窗口添加存在，且顺序与实验相符。

| 检查 | 结果 |
| --- | --- |
| 主机预检 | Darwin x86_64，按预期停在 Linux 校验，当前环境无 Linux KVM。 |
| 修改脚本 | 在保留关键锚点的临时合成 Git fixture 检查 tag、只读模式、一次写入、重复修改拒绝和 `git diff --check`。 |
| 设备选择 | API 36 SDK 模拟器报告 `sdk_gphone64_x86_64/userdebug`，设备脚本在安装前拒绝该非 Cuttlefish 实例。 |
| 设备日志验收脚本 | 用模拟 ADB 输出跑通基线与修改版三次采样，并确认缺少修改版标记会失败。 |
| 镜像构建和对照 | 等待 Linux/KVM。两份系统镜像、三个基线样本和三个修改版样本均尚未采集。 |

合成输入只用于检查脚本与变更范围。实际镜像构建、启动与设备时序需要按实验步骤采集验证记录。
