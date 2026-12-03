# 同一个 Activity 为什么有时新建、有时复用？

通知打开详情时，有一次进入了 `onCreate()`，另一次进入了 `onNewIntent()`。更容易误判的是，两次按返回都直接回桌面，任务栈看上去一样。要给这类问题一个可以复核的答案，至少要知道请求进入了哪个 task、候选 Activity 是否处于栈顶、最终收到 Intent 的是不是原来的实例。

实验采用默认 `standard` 的 A 和 B。ADB 只用来打开根页 A，随后 A、B 在同一任务中执行真正的 App 内跳转。每个 Activity 对象生成一个实验 ID，日志带上对象 ID、task ID、请求阶段和回调名。这样可以把「这个类显示了」「这个任务留下了一个页面」「原对象处理了请求」区分开来。[任务与返回栈](https://developer.android.com/guide/components/activities/tasks-and-back-stack)

## 服务端先决定怎么放，再决定怎么交付

从 App 侧读 `Activity.startActivityForResult()` 与 `Instrumentation.execStartActivity()`，可以找到把请求交给 Activity Task Manager 的入口。Intent 是请求，调用者传入的 token 等上下文有助于系统定位来源 Activity 和 task。进入 `system_server` 后，`ActivityStarter` 解析启动条件，处理 flags、launchMode、task 选择和顶层 Activity。观察实验时，要先确定这些输入，再解释客户端回调。[Instrumentation 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/app/Instrumentation.java) · [ActivityStarter 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/wm/ActivityStarter.java)

当系统决定新建实例，需要准备 Activity 相关记录，并安排应用进程执行启动事务。复用时，将新 Intent 交给已有 Activity record，必要时安排交付，应用侧由 `ActivityThread` 和客户端事务执行这些工作。跟着 `LaunchActivityItem` 与 `NewIntentItem` 两条支线读，可以定位两类回调从哪进来。已有实例有可能先经历暂停或随后恢复，生命周期顺序还要与当前状态一起读。[LaunchActivityItem 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/app/servertransaction/LaunchActivityItem.java) · [NewIntentItem 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/app/servertransaction/NewIntentItem.java)

## SINGLE_TOP 检查栈顶

实验先让 A 启动 A。无 flags 时，为新 Intent 创建第二个 A。加上 `FLAG_ACTIVITY_SINGLE_TOP` 后，A 已在目标 task 顶部，原实例收到新 Intent。随后把 B 放到顶部，再由 B 带同一 flag 启 A。此时原 A 虽然还在栈内，顶部的却是 B，结果会新建一个 A，栈变为 A、B、A。

这个对照用同一 flag 改变栈顶，隔离了「顶层匹配」与「任务中存在同类页面」。如果产品需要从通知定位到已有详情实例，先检查用户当前任务和页面路径。仅依据目标类名判断会复用，会漏掉中间页面和多任务等场景。系统的 Intent flag 也不会为业务详情 ID 自动做匹配，复用时应用仍需处理新请求里的有效载荷。

## CLEAR_TOP 处理目标以上的历史

把 A 和 B 放在同一个 task，B 以 `CLEAR_TOP` 请求 A。系统清理 A 上方的 B。本实验的 A 是 `standard`，没有同时使用 `SINGLE_TOP`，原 A 也会被替换，新 A 进入 `onCreate()`。给同一请求再加 `SINGLE_TOP`，B 同样出栈，但原 A 收到 `onNewIntent()`。两组最后都只有一个 A，只有对象 ID 和回调差异能说明它们是不是同一个对象。[Intent flags 参考](https://developer.android.com/reference/android/content/Intent#FLAG_ACTIVITY_CLEAR_TOP)

这也给排查返回异常一个顺序。先看 `dumpsys activity activities` 里是否有多个 Activity record，再看目标 task 顶部是谁，最后对照回调和请求内容。只看导航组件里的路由栈，会遗漏由 Android 管理的 Activity/task 一层。只看系统栈，又无法知道同一 Activity 内部的页面状态和业务动作。

## 在两条客户端入口里处理同一请求

复用语义有一个常见后果。代码只在 `onCreate()` 读取 Intent，就会漏掉已有实例收到的新参数。在 `onNewIntent()` 处理本次参数；需要后续通过 `getIntent()` 读最新 Intent 时，明确调用 `setIntent()`。实验就是这样保持日志的请求阶段和实际 Intent 对齐。应用还要决定新参数到达时哪些已有界面状态保留，哪些操作需要幂等处理。例如两条通知指向同一记录时，可以保留滚动位置，同时避免重复触发网络写入。

[五组实测](../labs/05-activity-task/results.md) 展示了栈、实例与回调三种证据如何互证。实际项目可能通过 Launcher、通知、深链或其他 App 进入，多入口使用的 flags 和 task affinity 往往不同。要复现线上问题，保留真实入口的 Intent 条件、两次点击间的操作步骤，再用同一套日志判断当前是新建、复用还是整个任务回到前台。
