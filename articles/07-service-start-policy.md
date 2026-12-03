# 前台能启动的服务，为什么到了后台会被拒绝？

一段同步逻辑在用户点按钮时能启动 Service，改成后台广播触发后却收到 IllegalStateException。换成 `startForegroundService()` 后，另一台设备又给出了不同的异常。分析时可以先分三阶段：普通服务是否获准启动、前台服务创建是否获准，以及创建后是否完成提升。

本篇固定 API 36、`targetSdk=34` 与同一个 Service。可见 Activity 提供前台入口，另设未打开界面的接收器作为后台入口。分别调用两种 API，记录调用是否获准、是否进入 `onStartCommand()`、是否完成前台提升。ADB 只负责触发入口，真正的服务调用来自实验 App。这让实验避开直接用 shell 启动系统服务时调用者不同带来的偏差。

## 普通服务先过后台执行检查

普通 `startService()` 向系统请求创建或继续运行服务。从应用入口 `ContextImpl` 追到 `system_server` 的 Activity Manager 和 `ActiveServices`，可以定位系统结合调用者、目标、可见状态以及后台执行资格做判定的位置。Android 8.0 起引入后台执行限制，App 刚离开前台时可能仍在允许窗口内。Activity 执行了 `onStop()`，或某一时刻的进程等级较低，都不足以独立确认该窗口已经结束。[后台执行限制](https://developer.android.com/about/versions/oreo/background) · [ContextImpl 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/app/ContextImpl.java)

最初在 Home 后几秒尝试普通服务，虽然应用读到较低 importance，调用仍获允许。正式样本改用无界面的 BroadcastReceiver 发起。此时系统确实运行了应用进程和接收器，服务启动却被拒绝，异常是 `BackgroundServiceStartNotAllowedException`。定位生产问题可以保留广播种类、是否刚有用户交互、应用版本、准确时序与系统配置。只说「App 在后台」容易把需要分别复现的场景混在一起。

## 前台服务再过独立的启动与提升检查

`startForegroundService()` 请求启动一个必须成为前台服务的工作。从 Android 12 起，面向 API 31 及以上的 App 从后台发起这类请求，需要满足文档列出的例外条件。本试验的后台广播没有被授予临时豁免，调用直接收到 `ForegroundServiceStartNotAllowedException`。比较两个异常类，可以确定请求落在哪一类启动资格检查上。[从后台启动 FGS 的限制](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)

请求获准后，服务还要及时调用 `startForeground()` 并提供有效通知。对于较新的目标 SDK，服务类型及其权限也属于独立的检查项目。需要 while-in-use 权限的类型还有相应的访问条件。本实验使用符合目标 SDK 声明要求的 `dataSync`，让采样集中于前后台资格。两步日志分别放在发起调用与提升之后，能区别「调用已经返回」和「服务正在按前台服务运行」。[前台服务类型](https://developer.android.com/develop/background-work/services/fgs/service-types) · [ActiveServices 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/am/ActiveServices.java)

## 用四组日志确定失败阶段

可见 Activity 两组都成功返回组件，普通组记录服务运行，FGS 组记录成功提升。后台两组都没有进入服务实现，且返回不同异常。收到广播的进程存在、广播已经结束、服务调用获准，表示的都是不同阶段。系统日志有时能更直接描述拒绝原因，应用日志提供真实的交互和 API 入口，两者结合比只看 Service 回调更有诊断价值。[四组设备实测](../labs/07-service-start-policy/results.md)

面对实际限制，先判断工作是否必须立即响应用户操作、是否可延后以及用户需要持续看到什么信息。允许延后的任务可以由合适的系统调度入口管理，持续对用户可见的工作则需要匹配的前台服务类型与启动入口。无论采用哪条路径，都建议从真实触发端执行重测，记录状态、API、系统回包和业务结果，避免把单次开发机上的成功当成发布保障。
