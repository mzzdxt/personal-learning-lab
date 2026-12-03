# 从点击图标到首帧，中间发生了什么？

你点了一下桌面的应用图标。屏幕快亮起来了，`Application.onCreate()` 的日志却晚了一拍。按 Home 回到桌面，再点同一个图标，应用出现得很快，终端里也没有新的 `Application.onCreate()`。两个动作看起来一样，系统做的事却有多少是一样的？

我把问题缩到一个显示 PID 的 Activity。用同一入口启动三次，每次同时读 shell 的启动结果、生命周期日志和 Perfetto。第一次先结束进程，第二次保留任务和进程，第三次重新结束进程，再让 Activity 创建时多等 250 ms。实验把「有没有重新创建进程」与「新进程里哪段代码在等」变成两件分别可核对的事。

## 启动前先确定要观察的终点

本文说「首帧」，具体指应用的初始显示。启动窗口、系统启动画面和应用首帧可以在不同时间出现。冷启动时先看到图标和主题颜色，说明启动过渡已经可见。应用什么时候交出自己的内容，还有后续阶段要完成。首页的真实数据和主要交互若在第一帧以后才就绪，还需要另外定义完整显示的结束条件。官方把初始显示和完整显示分别称为 TTID（Time to Initial Display）与 TTFD（Time to Full Display）。[Android 启动时间文档](https://developer.android.com/topic/performance/issues/launch-time)

在实验里，`am start -W` 负责提交启动请求并等待系统结果。它给出的 `TotalTime` 和 `WaitTime` 可以各自记录。前者反映系统这次启动报告的耗时，后者反映命令等待结果的耗时。命令输出还会给出 `LaunchState`。应用自己的 trace 切片则回答「这段回调花了多长时间」。几种证据的起点、终点不同，比较数据之前先看它测的是哪件事。浏览同一份 trace 时也要先找到对应启动，避免把上一帧、启动窗口或另一个应用的活动认成目标首帧。

## 第一站是 system_server

从 Launcher 点图标，调用方发起 Activity 启动请求。实验用具有同样启动 action、category 和 task flags 的显式 Intent 从 ADB 重复发起请求，调用者是 shell。这样可以控制时序并固定组件，但读 trace 时要记得桌面触摸和 Launcher 自身工作没有被计入这组实验。

服务端可以先从 `ActivityTaskManagerService` 下手。这个类位于 `system_server`。它接到启动请求，将启动交给 Activity 启动逻辑。重点看目标 Activity 属于哪个 task、现有实例能否接着用，以及目标进程有没有可以调度的应用线程。服务端保留 Activity 与 task 的记录，即使应用进程后来退出，服务端依然可以根据任务状态决定接下来的动作。从应用的 `onCreate()` 倒推整个 task 决策，会漏掉这些发生在另一进程的判断。[ActivityTaskManagerService 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/wm/ActivityTaskManagerService.java) · [ActivityStarter 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/wm/ActivityStarter.java)

第一次读代码时，在 `ActivityTaskSupervisor.startSpecificActivity()` 找到两个分支就够了。目标进程和应用线程已就绪时，服务端可以调度 Activity。目标进程还没有准备好时，系统会先发起进程启动。等目标进程可以接收事务，再继续 Activity 的创建或恢复。记下这两条支线，在实验里找哪一条发生了。权限、任务复用细则与客户端事务留到对应篇目再核对。[ActivityTaskSupervisor 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/wm/ActivityTaskSupervisor.java)

## 进程起来之后，才轮到应用生命周期

需要新进程时，Android 由 Zygote 提供孵化应用进程的能力。读源码可以沿进程启动链找到 Zygote，再在应用端回到 `ActivityThread.main()`。入口准备主线程消息循环并完成与系统服务的连接。系统可以把绑定应用与 Activity 相关的工作发给客户端。最后进入应用熟悉的 `Application.onCreate()` 与 `Activity.onCreate()`。因此第一次读日志看到 Application 回调时，系统处理启动、启动进程、应用运行环境初始化等开销已经有一部分发生了。[Zygote 概览](https://source.android.com/docs/core/runtime/zygote) · [ActivityThread 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/app/ActivityThread.java)

用两个数字确认回调落在哪里。PID 表示进程，TID 表示线程。在本实验，回调日志都在同一个应用的主线程，主线程 TID 等于进程 PID。冷启动时首次出现新的 PID，返回已存在的任务时则保持原 PID。观测到 `onResume()` 的同时，如果前面的 `Application.onCreate()` 和 Activity 新建都没有再次出现，就有证据说明是已有实例被恢复。反过来，如果 PID 没变但确实出现了 Activity 创建，应该考虑实例重建。在常见的启动分类里，已有进程内创建 Activity 与现有实例回到前台属于不同情形。

## onResume 之后还要交出一帧

代码执行到 `setContentView()` 时，视图已经交给窗口体系继续处理。后续还有布局和绘制，形成可以交给显示系统的应用画面。应用回调耗时是容易标记的局部，用它和窗口、渲染及系统记录对齐，才能知道首帧之前还等了什么。若看到 `onResume()` 切片很短，离显示却还很远，下一次采集应带上窗口和帧时间线，查看遍历、渲染及合成由哪些线程执行。

本例的埋点只包住指定回调中的代码。比如 Activity 的 `onCreate()` 先调用父类，再进入自定义切片。切片适合观测这篇加入的控件创建和受控延迟。框架创建 Activity 实例、执行父类方法等时间还在切片外。Perfetto 的视图和窗口分类可提供更宽的上下文。以后在业务里加自定义 trace 时，也可以把这个约定写进指标说明。[Perfetto Android 系统跟踪](https://perfetto.dev/docs/getting-started/system-tracing)

## 三次启动怎样互相作证

先看冷启动和进程存活两组。第一组用 `force-stop` 先结束实验 App 进程。第二组按 Home，然后以相同 Intent 把任务带回前台。这次应该一并观察 shell 报告、PID 以及回调序列。如果仅看到时间变短，可能有编译状态、文件缓存或设备调度等其他因素。PID 和回调序列则能直接回答这次是否走了应用初始化和实例创建。

第三组保持冷启动，在 `Activity.onCreate()` 创建 UI 前插入一个 250 ms 等待。额外等待用独立的 `FrameworkLab/controlledDelay` 切片包住，还被 Activity 的切片包含。先找这个子切片，再看两次冷启动的总时间。一轮实验里，总时间会受宿主与模拟器负载影响，延迟样本甚至可能比另一条冷启动更快。要归因这 250 ms，最直接的证据是标记切片落在哪里，以及内部线程当时的状态。要量化它对总体分布的影响，需要重复、交替取样并控制环境。

## 用一条 trace 找到下一段

在时间线上先定位这次启动的区间，再展开应用主线程，找到 `FrameworkLab/Application.onCreate` 和 `FrameworkLab/Activity.onCreate`。截取这段时保留上方的系统服务，以及应用线程对应的调度轨道。自定义切片内部的宽度是经过的时间。线程可以在这段时间里运行，也可能因睡眠、锁等待或调度而没有运行。第三组的等待由 `SystemClock.sleep()` 触发，局部切片会经过大约 250 ms。打开线程状态轨道时，可以检查对应区间的等待和恢复。这个步骤为后面区分主线程计算与等待提供了一个已知对照。

应用回调之前那段怎么读？冷启动先看 `system_server` 接到目标包的启动记录，再找新进程出现的位置。若 trace 上只有 Activity 创建前的 app 线程信息，系统日志中的 START、PID 与回调仍能限定时间顺序。如果 trace 里有足够的 ftrace 数据，可以进一步检查进程创建事件和线程首次运行。进程已经存在时也应该检查应用线程。保留同一 PID 只说明应用进程复用，Activity 可能仍会创建，例如原实例已经结束或需要重建。是否复用具体实例，要结合这次 `onCreate()` 日志与系统任务记录来判断。

把这个流程放到一个多模块 App 上，读法没有变。只是 Application 回调之前可能还有 ContentProvider 初始化，回调内部也可能经由 SDK、磁盘或 Binder 增加等待。遇到这类情况可以给疑似工作加更小的 trace 切片，再用同一启动类型和用户路径收集第二组对照。最终记录要能回答「这次慢在哪里」与「有什么证据指向这段」两件事，方便下一位开发者沿同一份数据复核。

本次实验的设备、PID、耗时和切片记录见 [实测记录](../labs/01-launch-to-first-frame/results.md)。源码讲解固定到 Android 16 的 `android-16.0.0_r1`；这组实验使用 API 34 模拟器。可以对照进程与回调的整体关系，具体内部方法路径与系统 trace 命名需要在相应 AOSP 版本中逐项核对。

遇到真实的「启动慢」报告，可以先确定用户指的是启动画面、应用初始帧还是内容可用。然后补齐启动类型，用 PID 和回调确定是否创建了新进程和 Activity。最后把应用埋点和系统窗口、调度与首帧对齐，再决定应该读哪个服务或检查哪段初始化。第 2 篇会把其中一条跨进程边界单独拿出来，用一次 Service 调用把 Binder 请求、线程和返回时序看清楚。
