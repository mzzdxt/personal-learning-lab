# 13 · 对照 GPU 提交次数、围栏与交换序列

使用带 GLES 3.0 的 Android 设备或模拟器、ADB、JDK 17、SDK 36、Python 3 和 Perfetto Trace Processor。实验模拟一块全屏装饰图层，用固定 512×512 缓冲和同一 shader 每次运行 60 帧。模式区别是九次覆盖或一次覆盖。每帧等待 fence，最后一帧读取 RGBA 进行 CRC32 比较，读回在该帧的计时结束后。

```bash
./gradlew :app:assembleDebug
TRACE_PROCESSOR=/path/to/trace_processor ./labs/13-gpu-workload/run.sh
GPU_FIRST=single TRACE_PROCESSOR=/path/to/trace_processor ./labs/13-gpu-workload/run.sh out/13-gpu-workload-reverse
```

输出包含图形驱动字符串、两个命令时间切片、设备声明的数据源、实际 EGL 交换与 FrameTimeline。不把应用中 GLThread 的交换次数当作 SurfaceFlinger 实际显示帧数。若 `gpu.renderstages` 无数据，将它记录为采集不可见，再从目标真机获取可用证据。验证脚本丢弃前十帧的提交与围栏统计，仍保留全部交换帧。

真机复测先用 `perfetto --query` 检查可用的 GPU 数据源，再用 AGI 或设备厂商的工具采集渲染阶段、硬件计数和帧时间。跑两种模式并交换顺序，核对 framebuffer 内容、分辨率与 shader 输出相同。和代表性用户界面的证据一起决定是否减少覆盖绘制。 [AGI 系统分析](https://developer.android.com/agi/sys-trace/system-profiler)

[实测记录](results.md) · [对应文章](../../articles/13-gpu-workload.md)
