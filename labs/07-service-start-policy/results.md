# 实验 07 实测记录

2026-12-04。JDK 17、Android SDK 36、`targetSdk=34`、Android Emulator 36.1.9、API 36 x86_64。镜像 fingerprint 见 [设备记录](results/device.txt)。四项使用同一 Service 与相同的前台服务类型配置，各自从结束实验 App 开始。

| 入口 | 方法 | 调用进程 importance | 结果 |
| --- | --- | ---: | --- |
| 可见 Activity | `startService()` | 100 | 接受，Service 运行 |
| 可见 Activity | `startForegroundService()` | 100 | 接受，服务成功提升 |
| 无界面接收器 | `startService()` | 300 | `BackgroundServiceStartNotAllowedException` |
| 无界面接收器 | `startForegroundService()` | 300 | `ForegroundServiceStartNotAllowedException` |

早期在按 Home 后几秒尝试启动普通服务时，应用 importance 为 400，调用仍被接受。正式对照改用尚未创建可见 Activity 的入口，避免用某次进程快照推断完整策略输入。后台广播完成返回 0 只说明广播已处理，服务结果以应用内同 token 的回调日志为准。

[可见界面普通服务](results/visible_service.log) · [可见界面 FGS](results/visible_fgs.log) · [后台普通服务](results/idle_service.log) · [后台 FGS](results/background_fgs.log)
