# 09 · 为什么信息流运行一会儿才开始卡？

用户描述「滑了一阵才变卡」，需先拆开时间尺度。先看问题从哪一段窗口开始，再检查当时主线程在运行、等 CPU，还是睡眠等待。另记后台吞吐、温控状态和可获取的频率轨迹，避免把相近变化直接写成因果。

## 在同一时间轴对齐三类信号

用固定帧率和亮度，从相同起始温度开始，录制一段可重复的动画和后台工作。逐窗口计算帧间隔或帧超期分布，保存吞吐。如果 `R` 和 `R+` 增加，主线程已有可运行工作，调度证据支持竞争加剧。按同一个范围看 `Running`，再看 worker 所在线程、CPU 和处理的任务。主线程的 `S` 包含正常的事件等待，具体原因需回到相交的应用和系统切片。 [Perfetto CPU scheduling](https://perfetto.dev/docs/data-sources/cpu-scheduling)

热限制需要独立的证据。Android 提供当前 thermal status 和相对热阈值的 headroom。记录头部空间 API 的返回值和轮询间隔，其中 `NaN` 需要标记为不可用。结合相同负载的 CPU 频率、温控时刻和帧变化，才能提出热限频的归因并做额外对照。 [Android Thermal API](https://developer.android.com/games/optimize/adpf/thermal) · [PowerManager.getThermalHeadroom](https://developer.android.com/reference/android/os/PowerManager#getThermalHeadroom(int))

## 降低并发之后再量一次

实验用同一段固定大小的 CPU 工作模拟刷新后台队列，比较持续填满单 worker 与十二 worker，同时用 UI 动画产生连续帧。两轮交换运行顺序。模拟器两轮的主线程可运行等待 `R + R+` 分别从 5.65 s、5.38 s 降到 2.25 s、2.60 s。逐窗口帧间隔 P95 的变化受测试顺序影响，热状态和 headroom 均固定，trace 没录到 CPU 频率变化。证据支持这台模拟器的调度压力在两组之间不同。

生产环境可以对图像准备、解析等后台任务设置并发上限。用代表性机型、多分钟负载和相同的数据集复测，同时检查页面与后台队列是否还能在时限内完成。负载越重越要保留排队、完成和取消数据，才能判断代价是否只是从 UI 转移到了任务尾部。

[复现实验](../labs/09-sustained-load/README.md) · [本次实测](../labs/09-sustained-load/results.md)
