# Activity 停了，进程为什么还在？

一个页面按 Home 后执行了 `onStop()`，应用继续留在进程表里。几分钟后从最近任务回到那个页面，界面内容有时还在，有时却重新加载。判断这类现象需要拆出三层：Activity 的回调表示其当前可见状态；进程重要性决定系统对资源紧张的处理顺序；保存状态决定原进程消失后能恢复多少 UI。

实验用一个可恢复的阅读位置做对照，先看普通后台退出，再在专用模拟器运行内存压力，比较两类退出的证据。

## 重要性可以来自别的进程

Activity 位于前台时，进程正在为用户交互提供工作。进程还可能托管服务或被其他进程依赖。这些组件状态与关联都是进程重要性计算的输入。在实验中，应用绑定独立进程服务。客户端 `fg / TOP`，远端虽然没有界面，却在系统快照标记为 `vis / BTOP`，可以再用绑定记录解释它的等级。若只从服务 APK 判断哪个进程更容易被回收，会遗漏消费者状态传递。[应用进程生命周期](https://developer.android.com/guide/components/activities/process-lifecycle)

从 AOSP 源码可先读 `OomAdjuster` 的进程状态与依赖计算，随后观察 `ProcessList` 对进程记录以及内存相关通道的管理。应用不需要把 dumpsys 标签当成 API。做诊断时保留系统版本、进程 PID、时点和组件状态，就能比较同一设备上的变化。返回到应用层，在必要时可用进程重要性等公开 API 辅助定位，仍需结合组件生命周期解释。[OomAdjuster 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/am/OomAdjuster.java) · [ProcessList 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/am/ProcessList.java)

## 后台与低内存回收需要两份证据

按 Home 以后，实验 Activity 停止并保存位置，PID 在检查时还在，快照中的进程状态降为 `prev / LAST`。这只表明它在该时点的等级。系统之后可能把这个进程移入另一类，也可能继续保留。Android 的 lmkd 监测内存压力，结合阈值、swap 和进程重要性选择可回收目标。应用走到 `onStop()` 时，不能从这条回调推导接下来何时会退出。[Android lmkd](https://source.android.com/docs/core/perf/lmkd)

打开压力组的两份记录，先确认 lmkd 点名目标进程 PID 10039，再看新进程读到原 PID 的退出原因 3。两者一致，这才支持低内存回收。对照的 shell 组也发生 PID 变化，退出原因为 10，详细描述为 KILL BACKGROUND。重启表象一致，系统记录能区分人工退出和低内存退出。某些设备不会单独上报低内存原因；遇到通用信号退出需要核对平台支持和对应的系统日志。[ApplicationExitInfo API](https://developer.android.com/reference/android/app/ApplicationExitInfo)

## 任务可以继续，应用内存会消失

实验进入后台时将 `position-42` 存入实例状态。通过同一 Launcher 形式的 Intent 返回任务，两组都在新进程重建 Activity 并恢复该状态。对应用来说，之前的 Activity 对象、单例和所有在内存中的状态已随旧进程结束；任务记录和可恢复数据在不同的生命周期里处理。

保存实例状态适合少量 UI 恢复数据，比如已选 ID 或阅读位置。用户编辑中的关键内容应另外写入持久层，视图重建后从已有来源重新查询。用量大的对象不宜直接塞进 Bundle，也不该用单例模拟持久化。在排查具体问题时，记录一次发生在 Home 后的保存回调、同一个 task ID、新旧 PID，以及重建时是否读取到状态。这样能区分状态从未保存、按新入口打开了另一个任务，以及有状态但业务还未加载完成。

## 实际排障先定位发生了哪次退出

应用可读取自己的历史退出信息，筛对发生时间和 PID，并按原因分类，然后与用户触发路径、构建版本和机型相关联。历史中还包含测试安装、用户操作或别的进程记录，只看最新一条可能归错因。遇到「切出去就重新登录」一类问题，可以从进程状态、退出证据和持久状态三个节点缩小范围。实验的 [两组实测](../labs/06-process-reclaim/results.md) 保留了复核时所需的 PID、task 和原始日志。
