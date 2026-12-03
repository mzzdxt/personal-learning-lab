# 实验 04 实测记录

2026-12-03。Intel macOS 宿主、Android Emulator 36.1.9、Pixel 2 硬件配置、API 36。设备 fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`。App 使用 JDK 17 构建 Debug APK，`compileSdk=36`、`targetSdk=34`。运行时 `ro.zygote=zygote64`，主 Zygote 状态为 running，secondary 属性为空，设备 ABI 列表为 `x86_64,arm64-v8a`。ABI 列表有多项，此处仍按设备实际的 Zygote 配置与快照解释。

| 时点 | init PID | zygote64 PID / PPID | system_server PID / PPID | 实验 App PID / PPID |
| --- | ---: | --- | --- | --- |
| App 停止 | 1 | 477 / 1 | 690 / 477 | 无 |
| 首次冷启动 | 1 | 477 / 1 | 690 / 477 | 7688 / 477 |
| 结束 App 后再次冷启动 | 1 | 477 / 1 | 690 / 477 | 7729 / 477 |

三份快照均有独立的 `webview_zygote`，PID 1203、PPID 477。实验 App 并未以该 WebView Zygote 为直接父进程。两个 `am_proc_start` 都由 PID 690 记录，App PID 依次为 7688 和 7729，记录的触发为 `next-top-activity`。两次 App 启动中三个服务 `activity`、`activity_task`、`window` 均已注册，所展示的服务名查询结果来自实验起始时点。

本次确认了系统进程与应用进程的谱系和两次应用进程创建。设备已经开机，快照未捕捉 init 创建 Zygote 的时刻或服务注册的先后。文中的启动顺序由 Android 16 固定版本源码解释。PPID 与事件也不足以判断是否使用了 USAP。

[系统属性和服务状态](results/platform.txt) · [启动前快照](results/before.ps.txt) · [首次快照](results/first.ps.txt) · [第二次快照](results/second.ps.txt) · [首次进程事件](results/first.events.txt) · [第二次进程事件](results/second.events.txt)
