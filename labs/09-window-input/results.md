# 实验 09 实测记录

2026-12-04。Android Emulator 36.1.9、x86_64、API 36、1080×1920。JDK 17、`compileSdk=36`、`targetSdk=34`、Debug APK。系统 fingerprint 见 [设备记录](results/device.txt)。两个触摸均注入屏幕中心。

| 阶段 | WMS 当前窗口 | InputDispatcher 焦点窗口 | WMS 当前 Activity record |
| --- | --- | --- | --- |
| Activity 显示 | e36d804 | e36d804 | 208118094 |
| Dialog 显示 | 4ca1bdf | 4ca1bdf | 208118094 |
| Dialog 关闭 | e36d804 | e36d804 | 208118094 |

第一触摸的 ACTION_DOWN 进入 Activity，随后 Activity 焦点丢失、Dialog 得到窗口焦点。第二触摸进入 Dialog，关闭后 Activity 窗重新得到焦点。三个时点的 Activity record 一致。对于这些指针事件，实际接收方以 `dispatchTouchEvent` 日志判断；焦点快照提供独立的窗口状态旁证。窗口标识为当次运行的诊断值，无法跨运行比较。

[窗口摘要](results/summary.tsv) · [事件日志](results/events.log) · [Dialog 阶段 WMS](results/dialog.wm.txt) · [Dialog 阶段 InputDispatcher](results/dialog.input.txt)
