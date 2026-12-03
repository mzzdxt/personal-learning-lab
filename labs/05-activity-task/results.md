# 实验 05 实测记录

2026-12-04。在 API 36、x86_64 Android Emulator 36.1.9 上运行 JDK 17 构建的 Debug APK，`compileSdk=36`、`targetSdk=34`。设备 fingerprint 见 [原始记录](results/device.txt)。A 为 `TaskProbeActivity`，B 为 `TaskOverlayActivity`，均使用默认 `standard`。栈按顶到底列出。

| 请求 | Task ID | 第二个 Intent 的目标回调 | 初始 A 是否复用 | 最终栈 |
| --- | ---: | --- | --- | --- |
| A 在顶，无 flags | 30 | `onCreate()` | 否 | A → A |
| A 在顶，SINGLE_TOP | 31 | `onNewIntent()` | 是 | A |
| B 在顶，SINGLE_TOP 启 A | 32 | `onCreate()` | 否 | A → B → A |
| B 在顶，CLEAR_TOP 启 A | 33 | `onCreate()` | 否 | A |
| B 在顶，CLEAR_TOP 与 SINGLE_TOP 启 A | 34 | `onNewIntent()` | 是 | A |

最后两组的栈都只剩 A。第四组的新 A 与原 A 的 ID 不同，第五组的 ID 相同。每组自己的回调和栈记录都使用同一个 task ID。该对照固定当前 task 和默认 launchMode，跨任务或其他启动模式需要另做组合实验。

[五组汇总](results/summary.tsv) · [CLEAR_TOP 回调](results/clear.log) · [SINGLE_TOP 组合回调](results/clear_top.log) · [复现步骤](README.md)
