# 实验 02 实测记录

2026-12-03。使用 JDK 17 构建 Debug APK，`compileSdk=36`、`targetSdk=34`。运行于 Android Emulator 36.1.9 的 Pixel_2_API_34（x86_64），系统为 Android 14，fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:14/UE1A.230829.036.A4/12096271:user/release-keys`。每种调用运行一次，独立启动客户端进程。时间取自同一个设备的单调时钟，以客户端开始调用为零点。400 ms 是服务内模拟的固定等待。

| 调用 | 客户端 PID / TID | 服务端 PID / TID | 方法返回 | 服务完成 | 客户端收到回调 |
| --- | --- | --- | ---: | ---: | ---: |
| 同进程同步 | 15444 / 15513 | 15444 / 15513 | 408.48 ms | 407.45 ms | — |
| 跨进程同步 | 15531 / 15577 | 15554 / 15571 | 441.51 ms | 405.18 ms | — |
| 跨进程 `oneway` | 15593 / 15638 | 15615 / 15632 | 1.10 ms | 409.04 ms | 429.88 ms |
| 同进程 `oneway` | 15656 / 15681 | 15656 / 15681 | 410.93 ms | 409.20 ms | 409.70 ms |

每组服务 `onBind()` 的 TID 都等于服务 PID，客户端 `onServiceConnected()` 的 TID 都等于客户端 PID。远端方法则由远端进程的非主线程接收。跨进程 `oneway` 的客户端在业务结束前返回，本地组的返回仍在服务完成与回调之后。回调与返回间隔只用于解释这次调度顺序，不作为性能目标或 Binder 固定开销。

[四组汇总](results/summary.tsv) · [本地同步](results/local_sync.log) · [远端同步](results/remote_sync.log) · [远端 oneway](results/remote_async.log) · [本地 oneway](results/local_async.log)
