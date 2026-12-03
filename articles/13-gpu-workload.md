# 13 · 怎样确认卡顿来自 GPU 工作？

用户反馈图文卡片的模糊背景切换时掉帧。先找这一帧的 UI、渲染线程、缓冲提交和显示边界，再问 GPU 是否忙在重复填充、带宽、shader 或纹理上传。单个 RenderThread 切片较长，可能包含 CPU 提交，也可能等待驱动或围栏。它只能决定下一步要看的证据。

## 从帧标识追到 GPU 证据

使用 FrameTimeline 找需要解释的显示帧和应用 Surface。若目标设备支持 GPU render stages 或厂商计数器，按同一时间窗口检查 GPU 活跃区间、shader 或带宽负载。用 AGI 的帧分析核对实际提交的 draw call、framebuffer 和渲染状态。每种计数器的含义、取样频率和适用硬件不同，保留 GPU、驱动、分辨率、刷新率和源 Frame ID。 [Android GPU Inspector](https://developer.android.com/agi) · [帧分析](https://developer.android.com/agi/frame-trace/frame-profiler) · [Android 过绘制](https://developer.android.com/topic/performance/rendering/inspect-gpu-rendering)

在手写 GLES 路径中，可以逐帧记录提交和围栏等待。本实验有意在每一帧同步等待，这样能验证已发出的命令完成，并会改变应用与 GPU 的重叠方式。围栏等待也会包含调度和命令队列的影响。再从 `eglSwapBuffers` 验证实际交给 Surface 的帧序列，不能把交换间隔当作最终呈现时间。OpenGL ES 工作可用 GPU 时间查询等独立证据继续验证，前提是设备暴露相应能力。 [Khronos glClientWaitSync](https://registry.khronos.org/OpenGL-Refpages/es3.0/html/glClientWaitSync.xhtml)

## 用相同像素做减法

实验在固定 512×512 buffer 上画同一个全屏效果，重复九个不透明覆盖层，再只保留最后一层。两种模式的结束帧 CRC 相同。两轮各有 60 次 EGL 交换，提交中位数略有下降，围栏时间和交换间隔变化随轮次改变。记录的渲染器为 ANGLE/SwiftShader，没有 GPU render stage 或芯片执行数据。本轮证实命令减少和实验输出一致，实际 GPU 瓶颈与帧收益需要在目标真机复测。

[复现实验](../labs/13-gpu-workload/README.md) · [本次实测](../labs/13-gpu-workload/results.md)
