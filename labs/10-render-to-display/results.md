# 实验 10 实测记录

2026-12-04。Android Emulator 36.1.9，API 36 x86_64，JDK 17，`compileSdk=36`、`targetSdk=34`、Debug APK。Perfetto Trace Processor 59.1。两组均收到 90 次应用登记的 frame callback；系统 `Choreographer#doFrame` 切片还包括其他调度。

| 组别 | App surface frames | 匹配 SurfaceFlinger | App Deadline Missed | DrawFrame | 延迟绘制切片 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 正常 | 90 | 90 | 8 | 90 | 0 |
| 每五次绘制等待 | 89 | 89 | 17 | 90 | 18 |

延迟组最长注入切片 36.589 ms，正常组最长 `onDraw` 3.057 ms。延迟组的一个具体样本是 surface token 140203 对应 display token 140241，应用行标记 App Deadline Missed 和 SurfaceFlinger CPU Deadline Missed，合成器行标记 SurfaceFlinger CPU Deadline Missed。两段都留下等待线索。不能据此把合成侧所有迟到归因于应用注入，也不能把单轮模拟器的帧差外推到真机。

开机后较早开始采集时，Perfetto 的进程名偶尔仍显示 zygote64。查询用本实验的唯一绘制标记定位 UPID，再关联线程和帧，避免仅因进程命名缺失漏掉数据。

[设备 fingerprint](results/device.txt) · [两组汇总](results/summary.tsv) · [延迟组线程切片](results/delayed.threads.csv) · [延迟组帧关联](results/delayed.frame-path.csv)
