# 输入迟迟没响应，怎样判断哪里在等？

第 9 篇验证触摸会交给命中的窗口。第 10 篇看到一帧跨过应用和显示端的多段工作。两者都变慢时，用户可能说「页面冻结」。系统在判定输入超时和记录帧时间线时各有观察点，本篇把同一个动画放进计算、调度争用和同步 Binder 三种情形，再检查它们各留下哪种证据。

## InputDispatcher 等的是收到确认

InputDispatcher 将事件发往输入连接后，会等待客户端确认。应用侧沿 ViewRootImpl 的输入接收和分发路径处理当前事件。系统端可以把已发出但尚未确认的事件留在对应连接的等待队列中。超过窗口对应时限后，系统可以记录连接超时。这个判断依据是连接与输入时序，可独立于合成是否产出下一帧。[InputDispatcher 源码](https://android.googlesource.com/platform/frameworks/native/+/android-16.0.0_r1/services/inputflinger/dispatcher/InputDispatcher.cpp) · [ViewRootImpl 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/view/ViewRootImpl.java)

还有一种输入 ANR 是一直没有满足条件的焦点窗口。排查时先读系统 reason 和事件类型。若点名某个窗口并说明等待触摸，应核对该窗口连接、PID 和客户端线程。若提示没有焦点窗口，则应从窗口附着、可见性和焦点变更时序找起。本实验使用的是前一种。

## 三种等待在时间线上的差别

计算组里，主线程完成约 350 ms 的 CPU 工作，Running 占主要部分。CPU 竞争组做同样的工作，同时启动几个有上限的计算线程。主线程 Running 与前组量级接近，但 Runnable 从约 25 ms 增至 161 ms。这段提高对应的是具备运行条件后等待 CPU 的时间。两组的动画都留下数百毫秒的帧间隔，系统没有为这些 PID 记录输入超时。

同步 Binder 组把主线程挡在 9.5 秒远端响应上。远端服务独立运行，当前回调仍在等回复，主线程主要处于 Sleeping。触摸在该区间被注入，系统记录约 5 秒的输入等待；App 后来收到 ACTION_DOWN 时，该事件已过去约 9 秒。回调最终到达和系统此前判定 ANR 可以同时成立。[ANR 诊断文档](https://developer.android.com/topic/performance/anrs/diagnose-and-fix-anrs)

## 对齐同一次操作的证据

先用应用标记确定正在计算或等待的操作，再核对系统事件、触摸自带时戳和应用回调。两组短工作中的触摸实际上在工作结束后才注入，所以不能将它们的触摸迟到差直接归给本次 CPU 负载。它们仍可以在同一条时间线上说明短期帧间断和线程状态。

处理没有完整日志的卡顿时，短时间的帧间断可先看 UI、RenderThread 和合成；长时间的输入停滞再看 InputDispatcher 记录和目标进程主线程。长时间 Running 时查业务回调，长时间 Runnable 时查系统负载和调度，Sleeping 时继续查锁、I/O 或 IPC 的解除等待方。改动后用同样操作复测，看改善是否发生在预期路径。[三组实测](../labs/11-input-timeout/results.md)
