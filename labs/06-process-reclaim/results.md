# 实验 06 实测记录

2026-12-04。Android Emulator 36.1.9，API 36、x86_64、userdebug，JDK 17 与 NDK 27.0.12077973，`compileSdk=36`、`targetSdk=34`。设备 fingerprint 见 [设备记录](results/pressure/device.txt)。压力运行前可用 686316 kB，设备总内存 2018816 kB。本设备报告支持低内存退出原因。

| 组别 | 原 PID → 新 PID | Task | 已恢复状态 | 原 PID 的退出证据 |
| --- | --- | ---: | --- | --- |
| shell 结束后台进程 | 9573 → 9636 | 44 | position-42 | 退出原因 10（USER_REQUESTED），描述 KILL BACKGROUND |
| 1200 MiB 压力 | 10039 → 10116 | 48 | position-42 | 退出原因 3（LOW_MEMORY），lmkd 对应同一 PID |

在绑定对照中，调用方前台为 `fg / TOP`，独立 Service 进程为 `vis / BTOP`。未绑定的回收对照中，应用从 `fg / TOP` 切换到 `prev / LAST`，PID 当时仍存在。压力发生时 lmkd 记录该进程 `oom_score_adj=700`，原因是 memory low watermark 与低 swap。其数值来自被杀时刻，和较早的 Home 快照可能不同。此前一次 1024 MiB 的易压缩分配未触发实验进程回收，正式记录改为写满有固定伪随机内容的页面并保留上限。

[绑定状态](results/pressure/bound.oom.txt) · [Home 后状态](results/pressure/stopped.oom.txt) · [低内存退出历史](results/pressure/after.log) · [对应的 lmkd 日志](results/pressure/lmkd.log) · [shell 对照](results/shell/after.log)
