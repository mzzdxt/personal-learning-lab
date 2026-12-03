# onDraw 之后，这一帧怎样送到屏幕？

在自定义 View 的 `onDraw()` 里画完一个圆，应用代码返回了。是否意味着用户已经在屏幕上看到了它？要回答这个问题，可以把动画拆成与显示时序有关的几次交接：主线程决定画什么，图形栈生成并提交缓冲区，合成器将多个层的内容送往显示输出。

本实验反复请求重绘同一个圆。一组正常绘制，另一组每五次进入 `onDraw()` 时多等待约 28 ms。两组都运行 90 次 Choreographer 回调。用 trace 检查人为延迟落在哪段工作里，再从一条应用 surface frame 追到对应 display frame。

## Choreographer 为主线程组织工作

应用不能随时在屏幕上刷新一个像素。渲染管线沿显示时序进行调度，`Choreographer` 收到帧信号后安排输入、动画、遍历等工作。实验用 frame callback 更新圆的位置，再请求 View 无效化。应用侧的 `ViewRootImpl` 负责推进窗口 View 树的遍历，在需要时测量、布局并绘制。连续多次 invalidation 可以被合并，主线程错过时机也会影响实际产帧。业务的 frame callback 数不等于系统最终呈现的帧数。[VSync 文档](https://source.android.com/docs/core/graphics/implement-vsync) · [Choreographer 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/view/Choreographer.java) · [ViewRootImpl 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/view/ViewRootImpl.java)

在硬件加速的普通 View 路径中，Canvas 绘制通常先记录指令和渲染节点，交给硬件渲染栈为窗口构建输出。主线程会经 `ThreadedRenderer` 同步或提交工作给 RenderThread。打开 trace 先看主线程的 `Choreographer#doFrame`、View 侧切片，再沿应用进程的 RenderThread 找 `DrawFrame`。两条轨道可能重叠，其跨度中也可能含等待。这个故事与手工调用 `Surface.lockCanvas()` 或其他自建渲染线程的 API 不完全相同。[ThreadedRenderer 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/view/ThreadedRenderer.java) · [RenderThread 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/libs/hwui/renderthread/RenderThread.cpp)

## 缓冲区把应用与合成器连接起来

应用侧渲染产生像素缓冲区。可以用 BufferQueue 的生产者与消费者模型理解它的生命周期。生产方获取空闲缓冲区，填好后提交，消费方取得它，使用完成后归还。图形系统以句柄与同步 fence 协调异步读写，避免提交者或消费方在时机不正确时使用同一份内容。Android 不同版本的窗口管线还可能通过 BLAST 和 SurfaceControl 事务协调缓冲和几何状态。跟源码时先找当前窗口使用的路径，再确认每个承担的是缓冲交接还是窗口事务。[BufferQueue 和 Gralloc](https://source.android.com/docs/core/graphics/arch-bq-gralloc) · [BLASTBufferQueue 源码](https://android.googlesource.com/platform/frameworks/native/+/android-16.0.0_r1/libs/gui/BLASTBufferQueue.cpp)

如果 App 没能及时准备好新缓冲，下一个合成时点可以继续使用已就绪的内容。另一方面，就算 App 准时提交，合成侧也可能因为其他层、GPU 或显示设备的时间限制迟到。这些路径的等待有时表现为应用 RenderThread 获取缓冲变慢。要继续定位，应看它为什么等，避免仅凭 `onDraw` 结束就断定帧可以呈现。

## SurfaceFlinger 交付的是整块显示输出

SurfaceFlinger 接收多个层的缓冲和状态，决定交给 Hardware Composer 的合成方式，必要时通过设备的图形能力合成输出。一帧显示可能包含多个窗口的内容。FrameTimeline 中应用的 surface frame 有自己的 token，并带有对应的 display frame token。沿后者可以把应用窗口与 SurfaceFlinger 的显示帧匹配起来。它适合说明两段工作如何相接，实际呈现的硬件行为还需结合设备支持的跟踪源。[Android 图形架构](https://source.android.com/docs/core/graphics/architecture) · [Perfetto FrameTimeline](https://perfetto.dev/docs/data-sources/frametimeline)

排查时还需要区分期望与实际。应用 surface frame 晚于 deadline 可以提示 UI 或渲染路径有延迟。显示帧晚于预计，则继续看合成侧的证据。它们可以同时出现。实验的慢组只在应用侧植入等待，因此可以先用局部 marker 验证该变量确实改变，再用相邻帧观察变化，避免把模拟器上的每个显示标签都解释成同一个原因。

## 把一条帧证据保存下来

实验文件同时保存应用绘制切片、RenderThread 切片、应用与合成器的 token、以及两种负载的结果。对照时可以任选一条匹配到 SurfaceFlinger 的应用帧，写出它的 surface token 与 display token，再标出主线程和 RenderThread 的对应范围。 [实测记录](../labs/10-render-to-display/results.md)

回到项目中的「首帧已经画完但还没显示」问题，先核对主线程的提交边界，再确认渲染、缓冲交接和合成阶段分别推进到哪里。下一篇把等待时间放大，观察系统如何判断输入长时间无法获得回应。
