# Zygote、system_server 和应用进程是怎样起来的？

第 1 篇用 PID 判断实验 App 有没有冷启动，第 3 篇沿消息队列看到主线程怎样工作。现在把时间往前移一个层次。实验 App 尚未启动时，谁在运行？为什么负责应用管理的 `system_server` 与后来出现的 App 明明是两种进程，却可能拥有同一个父进程？

在已启动的设备上取三次进程快照。第一份在 App 停止时，后两份分别在两次冷启动后。用 PID、PPID 和进程名画出两条链，再打开固定版本的 init 配置、Zygote 与 SystemServer 入口补齐时间顺序。进程树能验证亲缘关系，源码用来解释谁初始化了什么、由谁请求下一个进程。

## 从 PID 1 往下找

找到 PID 1 的 `init`，接着看 Zygote 的 PPID。Zygote 是 Android 的运行时进程模板。系统通过 init 配置启动它，并决定主 Zygote 的 ABI、运行参数和通信 socket。Android 有支持单一 ABI 与多个 ABI 的配置；同一个教程截图里的 `zygote64` 或 `zygote` 名称，未必与另一台设备完全一样。应用先看设备上的 `ro.zygote` 和实际进程表，再决定读哪份 rc 文件。[Zygote 官方说明](https://source.android.com/docs/core/runtime/zygote) · [AOSP 的 init.zygote64.rc](https://android.googlesource.com/platform/system/core/+/android-16.0.0_r1/rootdir/init.zygote64.rc)

64 位 rc 配置调用 `app_process64` 并传入 Zygote 参数。native 入口负责识别模式、建立运行时并进入 Java 端的 `ZygoteInit`。这一步发生在 App 自己的代码之前。Java 端会做预加载，让随后 fork 出来的进程继承一部分已准备好的运行时状态。Linux fork 后有写时复制机制，所以在写入之前，父子进程可以共享部分物理内存页。这也说明预加载是启动与内存的一项工程取舍，预加载的范围需要考虑不同设备的开机和资源成本。[app_process 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/cmds/app_process/app_main.cpp) · [ZygoteInit 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/com/android/internal/os/ZygoteInit.java)

## system_server 是先启动的服务进程

配置中的系统服务进程启动参数让 Zygote 进入对应的 fork 分支。子进程继续启动 `SystemServer`，准备自己的主线程与系统服务运行环境，再按阶段启动服务。在 Activity、窗口这些主题里经常会遇到这一进程，因为应用组件、任务和窗口的系统侧决策主要由它承担。相机等后续主题也会遇到其他 native 服务进程。画系统地图时，先从正在追踪的接口和真实服务进程出发。

实验通过 `service check activity`、`service check activity_task` 和 `service check window` 确认三个 Binder 服务名已经注册。它们对照的是当前系统可发现的服务名。若要看具体服务在开机时哪一阶段启动，要回到 SystemServer 里的 bootstrap、core 和 other 等启动阶段，查真实的初始化顺序及前置依赖。仅从进程存在与服务名可发现，无法量出系统启动耗时。[SystemServer 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/java/com/android/server/SystemServer.java)

应用第一和第二次启动之间，目标 App 的 PID 发生了变化，系统服务进程依然保持。利用这一点可以解释服务端管理状态为什么跨越某次 App 实例的结束。按 Home 或结束一个 Activity 也有自己的语义。要验证应用进程确实重新创建，拿新 PID 和启动事件交叉核对，比依赖「看起来像重新进去了」更可靠。

## 应用启动是 system_server 请求 Zygote 处理

当需要新应用进程时，服务端的进程管理逻辑确认目标进程和所需参数，沿 Java 侧 `ZygoteProcess` 把请求送到实际的 Zygote 通道。在普通按需路径中，Zygote 收到请求后创建并专门化子进程。根据版本和设备配置，也可能预先持有未专门化的 App 进程（USAP）；应用请求到来后，再把其中一个进程设置为目标应用身份。两个机制都能得到来自同一 Zygote 的应用进程。仅凭 PPID 不能区分本次创建用了哪条具体路径。[ProcessList 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/am/ProcessList.java) · [ZygoteProcess 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/os/ZygoteProcess.java)

子进程准备好之后才逐步进入应用入口。第 1 篇看到的 `ActivityThread.main()` 在这里接上。它开始准备当前进程的主线程、连接系统服务并等待应用绑定与组件调度。实验的 `Application.onCreate()` 回调又在后面。定位冷启动前段时，可以先用系统日志判断进程何时启动，再与应用入口 trace 对齐。给新 App 的 Application 回调里加更多日志，仍无法直接解释 PID 出现之前发生的工作。[ActivityThread 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/app/ActivityThread.java)

## 用快照和事件画进程地图

实验输出中，PID 描述当前进程，PPID 描述直系父进程。先跟系统进程的 PPID 往上走，再分别跟两个 App PID 往上走。把 `am_proc_start` 中的目标包与 PID 放在同一张表中，检查它记录的触发类型。如果同一设备改走另一种进程启动配置，先记录本次 `ro.zygote`、进程树和事件，不必硬套示意图。

[实测记录](../labs/04-zygote-and-system-server/results.md) 展示了在同一台设备上，App 两次冷启动、系统服务仍运行时的进程谱系。下一篇继续留在 `system_server`，把同一条启动请求的目标从「创建进程」缩到「选择一个 Activity 实例和 task」，解释为什么有的请求进入 `onCreate()`，有的走到 `onNewIntent()`。
