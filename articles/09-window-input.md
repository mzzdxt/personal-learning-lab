# 窗口怎样建立，触摸怎样找到目标？

一个 Activity 显示 Dialog 后，点同样的屏幕位置，点击先前进入 Activity，现在进入 Dialog。系统任务列表里的当前 Activity 却保持同一个 record。理解这个现象需要同时看两个层次：Activity 表示应用组件与任务历史，窗口表示屏幕上的承载面和输入边界。它们在常见页面里看起来像一对一，遇到 Dialog、输入法或其他窗口时就会分开。

实验对屏幕中心注入两次触摸。第一次进入 Activity 并展示 Dialog，第二次进入 Dialog 并关闭它。每次焦点稳定后采集 WindowManager 和 InputDispatcher 状态。应用另外记录实际 ACTION_DOWN 接收者。这样可以同时判断「窗口变了吗」「应用任务变了吗」「这次触摸送给谁了」。

## 从应用的 View 根到 WindowManager

应用通常从 Activity 或 Dialog 获得一个 `Window`，再将内容设置到该窗口的 decor 层级。阅读窗口附着路径时，可以沿 `WindowManagerGlobal.addView()` 找到新建或关联的 `ViewRootImpl`，跟进 `setView()` 与窗口 session 的调用。这里跨进程进入系统端 WindowManager。系统端管理窗口状态、显示层级与输入相关信息，应用端的 View 树继续负责测量、布局、绘制和事件分发。[WindowManagerGlobal 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/view/WindowManagerGlobal.java) · [ViewRootImpl 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/view/ViewRootImpl.java) · [WindowManagerService 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/wm/WindowManagerService.java)

Dialog 没有创建新的 Activity。它增加了另一个窗口，仍与当前页面的应用上下文配合。用同一个名称或者同一个包来匹配窗口容易混淆。在这台设备上，系统两套快照把具体的聚焦窗口与不同的标识绑在一起，三次的 Activity record 则保持一致。若实际排查浮层焦点，先打印当前窗口和当前焦点应用，再核对窗口 surface 或绘制状态。

## 触摸事先要命中一个可接收的窗口

真实触摸通常从系统处理输入设备事件开始，原生输入系统将事件转换成可分发形式。实验使用 `adb shell input tap` 的注入路径，因此能对照目标选择，但不覆盖触摸设备和驱动的前段时延。InputDispatcher 根据显示、触摸区域、窗口层次和输入策略选择目标。指针事件一般需要命中测试，按键则主要从焦点窗口开始判断，两条路径不能只靠一个 mCurrentFocus 字段解释。[Android 输入系统](https://source.android.com/docs/core/interaction/input) · [InputDispatcher 源码](https://android.googlesource.com/platform/frameworks/native/+/android-16.0.0_r1/services/inputflinger/dispatcher/InputDispatcher.cpp)

在这个受控的模态 Dialog 场景，两次触摸都在目标窗口内部，当前焦点与触摸日志吻合。其他场景还要考虑可触摸区域、是否可聚焦、是否允许把外部触摸给后方窗口，以及输入是否被系统策略拒绝。已开始的手势也携带其触摸目标状态，移动途中不能把每个点都当作一条全新的点击重新命中。阅读 InputDispatcher 时，可从首次触摸目标的选择继续检查后续事件的触摸状态处理。

## 到了应用窗口之后还要分发给 View

目标明确后，输入经窗口对应的 InputChannel 送到客户端。在应用侧从 `ViewRootImpl` 的输入接收和分发路径追到窗口回调、DecorView 和后续 View 层级。某一次触摸没有触发按钮，可能是窗口没有收到，也可能是 View 吞掉或改变了事件路径。这里在 Activity 和 Dialog 的 `dispatchTouchEvent()` 分别记录实际 ACTION_DOWN。第一次是 Activity，第二次是 Dialog，恰好对应系统快照里两个不同窗口的身份。

[实测记录](../labs/09-window-input/results.md) 保留了三次窗口、Activity record 与分发回调。类似业务问题可以按「系统当前有哪些窗口」「事件目标是哪个窗口」「应用窗口内由哪个 View 处理」的顺序排查。下一篇继续沿窗体产生的画面，追踪一次绘制从 UI 线程交到 RenderThread，再到 SurfaceFlinger 的过程。
