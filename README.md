# 从 Android 应用开发到 Framework

面向已经做过 Android 应用的开发者。跟着一次启动、一次 IPC 和一帧画面，从 App API 找到负责决策的系统组件，再用设备上的证据验证自己的理解。

[完整学习路线与验收标准](docs/roadmap.md)

| 笔记 | 配套实验 |
| --- | --- |
| [01 · 从点击图标到首帧，中间发生了什么？](articles/01-launch-to-first-frame.md) | [对照冷启动、进程存活的启动与受控延迟](labs/01-launch-to-first-frame/README.md) |
| [02 · 一次 bindService 和一次远程方法调用，分别经过谁？](articles/02-binder-calls.md) | [对照本地与远程 AIDL 调用](labs/02-binder-calls/README.md) |
| [03 · 主线程有消息却处理不了，它在等什么？](articles/03-main-queue.md) | [同一条 Handler 消息的三种排队情况](labs/03-main-queue/README.md) |
| [04 · Zygote、system_server 和应用进程是怎样起来的？](articles/04-zygote-and-system-server.md) | [从设备进程树定位系统与应用入口](labs/04-zygote-and-system-server/README.md) |
| [05 · 同一个 Activity 为什么有时新建、有时复用？](articles/05-activity-task.md) | [用 Intent flags 对照 Activity 实例和任务栈](labs/05-activity-task/README.md) |
| [06 · Activity 停了，进程为什么还在？](articles/06-process-reclaim.md) | [对照后台退出、内存回收与状态恢复](labs/06-process-reclaim/README.md) |
| [07 · 前台能启动的服务为什么在后台被拒绝？](articles/07-service-start-policy.md) | [对照普通 Service 和前台服务的启动资格](labs/07-service-start-policy/README.md) |
| [08 · 安装 APK 后，一次组件访问怎样获准？](articles/08-component-access.md) | [对照包可见性、导出属性和签名权限](labs/08-component-access/README.md) |
| [09 · 窗口怎样建立，触摸怎样找到目标？](articles/09-window-input.md) | [用 Dialog 对照窗口焦点和触摸分发](labs/09-window-input/README.md) |
| [10 · onDraw 之后，这一帧怎样送到屏幕？](articles/10-render-to-display.md) | [关联应用绘制与系统合成帧](labs/10-render-to-display/README.md) |
| [11 · 输入迟迟没响应，怎样判断哪里在等？](articles/11-input-timeout.md) | [对照线程状态、帧间断与输入超时](labs/11-input-timeout/README.md) |
| [12 · ART 怎样执行 APK 中的代码？](articles/12-art-compilation.md) | [对照 ART 编译状态](labs/12-art-compilation/README.md) |
| [13 · 一次 Camera2 请求怎样经过相机 HAL？](articles/13-camera-hal.md) | [对齐 Camera2、CameraService 与 provider](labs/13-camera-hal/README.md) |
| [14 · 怎样验证一处 Framework 修改？](articles/14-cuttlefish-framework-change.md) | [在 Cuttlefish 对照原版和修改版](labs/14-cuttlefish-framework-change/README.md) |

[综合演练 · 追查一次首帧延迟](labs/capstone-launch-first-frame/README.md)

使用 JDK 17、Android SDK 36 和 Gradle Wrapper 构建实验应用。第 1 篇需要 API 31 或更高的设备或模拟器、ADB 和 Perfetto。每篇实验说明自己的环境和验收条件。
