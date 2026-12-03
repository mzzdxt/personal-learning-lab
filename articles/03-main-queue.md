# 主线程有消息却处理不了，它在等什么？

有一条 `postDelayed()`，明明只推迟 150 ms，日志却晚了三四百毫秒才出现。一眼看去像计时不准。把 trace 展开会发现，类似的迟到可能由完全不同的过程造成：上一条消息在计算，上一条消息正在等远端返回，或线程虽然准备就绪却还在等 CPU。先把「何时到期」与「何时被分发」分开，就能把问题提得更准确。

第 2 篇用后台线程发起 Binder 调用。本篇继续用同一个服务，有意从主线程发起一次同步调用。另设两组对照：一个空载主线程、一个在主线程运行约 400 ms 的计算。三个场景都用 `postAtTime()` 放入同一条消息，从日志读安排的到期时刻与实际分发的差值。应用逻辑固定，变的是 Looper 在消息到期前还在做什么。

## 从 Handler 到 Looper，再回到 Handler

Handler 由指定的 Looper 决定在哪条线程处理消息。主线程 Handler 把工作交给主线程关联的队列。Runnable 可以作为消息回调，在分发时运行。`postAtTime()` 使用 `SystemClock.uptimeMillis()` 的时间基准。它给出最早可调度的时刻，队列状态、当前回调与 CPU 调度决定实际开始时刻。设备深度休眠时 uptime 也会暂停，所以读取时间差时要使用与 Handler 一致的时钟。[Handler API](https://developer.android.com/reference/android/os/Handler) · [SystemClock API](https://developer.android.com/reference/android/os/SystemClock)

从 Framework 源码看，`Looper` 循环从 `MessageQueue` 取得消息，再把它交给消息的目标 Handler，随后处理下一条。Android 会在这个线程上调度许多应用与窗口相关工作，应用的 `post()` 也要和它们共享执行机会。每个回调结束，才有机会从队列领取后续可执行的消息。读一个卡顿现场时，先找正在执行的那个回调，再找受影响的下一条工作。只对迟到的回调采样，常常只能看出它开始得晚，难以解释是谁让它等了更久。[Looper 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/os/Looper.java) · [Handler 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/os/Handler.java)

这也解释了为何仅把 `postDelayed()` 改成 `post()` 有时几乎没有效果。如果目标是尽早获得主线程机会，可以调整排队条件；一旦主线程已经在运行长回调，早一些到期的另一条消息仍需等待那段工作退出。对应的修复可能是缩短一次回调、拆分工作，或调整业务的异步契约。具体选择要看线程的实际状态。

## 队列有未来的消息时也可以空闲

空载组先安排一条未来消息，然后让当前回调返回。此时注册的 `IdleHandler` 有机会先运行，而延时消息仍在等待到期。该结果能说明「暂时没有消息可分发」与「队列里没有消息」含义不同。调用栈在 `MessageQueue.nativePollOnce()` 附近也可能只是线程等待后续事件。要判断系统是否卡住，还需看当时有没有应当交付的工作、队列时点和线程状态。

继续读 native 层时，可以从 `android_os_MessageQueue.cpp` 找到 Java 队列与 native 消息循环的桥接，再看 libutils 的 `Looper::pollOnce()`。这层能等待时间到期或文件描述符事件，队列加入新的工作时也可能唤醒正在等待的线程。实验没有给每一次唤醒归因；对本篇而言，空载组的事件顺序已足以证明 Handler 消息尚可留在队列里，线程则有一段空闲机会。[MessageQueue 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/os/MessageQueue.java) · [MessageQueue.IdleHandler API](https://developer.android.com/reference/android/os/MessageQueue.IdleHandler) · [native Looper 源码](https://android.googlesource.com/platform/system/core/+/android-16.0.0_r1/libutils/Looper.cpp)

业务里利用 IdleHandler 时，做轻量、可中断或可延后的工作。首次进入空闲的时间没有固定时限，IdleHandler 本身也在当前 Looper 线程执行。它如果占用主线程太久，同样会推迟后续消息。队列空闲只应作为调度条件之一，业务必须按时完成的请求还需要明确的完成路径。

## 两种迟到有不同的修复方向

CPU 组在投递延时消息之后马上执行受控计算。trace 的 `LooperLab/cpu` 标出旧回调仍在继续，这段大部分处于 Running。150 ms 过去时，新消息早已到期，实际分发发生在计算退出之后。分析真实业务可以进一步拆分这段计算，沿调用栈找占比高的部分，再决定减少工作量或把可并行工作移出主线程。

Binder 组使用同样的入队条件。远端 Stub 在第 2 篇定义的等待区间工作，主线程同步调用始终等到回复，所以 `LooperLab/binder` 的较大部分表现为休眠。定位真实故障时可以追 Binder 交易或关联 ID，检查远端进程处理、排队和下游等待。把工作搬到另一个进程，如果调用方继续同步等结果，主线程的关键路径仍然依赖那份结果。

本篇按同一时间线核对消息到期、切片内线程状态与实际分发；[实测表](../labs/03-main-queue/results.md) 保存了三组对照。看完后应能跟一位同事解释，为什么空载时主线程可以停在 native 等待，为什么计算和 IPC 都可能造成消息迟到，以及该去哪个线程继续找。下一篇会沿应用进程生命周期再往前走，从系统启动时的 Zygote 和 `system_server` 读到这个主线程是怎样出现的。
