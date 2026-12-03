# 从零到专家的 Electron 开发路线图

面向做过 Android/Kotlin 开发、第一次接触 Electron 的读者。先弄清 Electron 是什么，亲手打开第一个窗口，再用 Android 日志工作台学习桌面开发中真正费功夫的事。系列的最终目标是能接手一个 Electron 工程，解释它的运行结构，定位故障，交付修复版本，并判断它是否适合下一项桌面需求。

路线按能力组织。需要独立解释原理、做取舍或验证失败场景的主题单独展开。工具、API 和业务细节随用例介绍。每个阶段都列出动手验收，用来确定后续文章和实验的范围。遇到熟悉的任务，先回想 Android 上怎样实现，再追一遍 Electron 的调用链，核对哪些经验可以沿用、哪些行为需要重新验证。

## 1. Electron 是什么？从第一个窗口开始

Electron 是用 HTML、CSS 和 JavaScript 构建桌面应用的框架。Chromium 负责显示网页界面，Node.js 给主进程提供文件、进程等本机能力，Electron 提供窗口、菜单和系统对话框等桌面 API。从 Android 里应用入口怎样挂上 Compose 或 View 界面讲起，跟着一份 HTML 看它怎样进入桌面窗口，再用一张图交代浏览器、PWA、系统 WebView 和原生应用在运行与交付上的区别。

**动手验收。** 从空目录用 npm 建立项目，写出能由 `npm start` 打开的第一个窗口。能沿着 `package.json` 找到应用入口，解释 HTML 由谁加载、用户最后运行的是哪个程序。npm、模块语法和开发者工具在用到时简要介绍，前端框架随项目需要引入。[Electron 入门文档](https://www.electronjs.org/docs/latest/tutorial/tutorial-first-app)

[第 1 篇正文](../articles/01-what-is-electron.md) · [实验 01](../labs/01-first-window/README.md) · [实测记录](../labs/01-first-window/results.md)

## 2. 运行模型与进程间通信

从一次「打开文件」点击追到操作系统。Android 通常在应用的 UI 主线程处理界面事件，Electron 的网页事件在渲染进程中处理，主进程负责窗口和本例的系统对话框。顺着调用解释 `preload`、JavaScript 上下文和 IPC，再设计能表达发送方、参数、错误与取消的接口。用 Activity 生命周期建立参照，分别观察页面重载、窗口关闭和应用退出时各部分怎样变化。多窗口的资源归属和接口版本随实例讲。[Android 进程与线程](https://developer.android.com/guide/components/processes-and-threads) · [Electron 进程模型](https://www.electronjs.org/docs/latest/tutorial/process-model)

**动手验收。** 跟踪一次页面请求和结果返回，核对每一步在哪个进程。制造桥接缺失、处理函数报错和窗口重载三种情况，能指出请求停在哪一段。先把这套链路跑通，再接到工作台的 ADB 选择流程。

[第 2 篇正文](../articles/02-process-model-and-ipc.md) · [实验 02](../labs/02-file-picker/README.md) · [实测记录](../labs/02-file-picker/results.md)

## 3. 信任边界与安全设计

把本地页面、远程内容、IPC 请求和文件路径画进同一张信任边界图。重点讲沙箱、上下文隔离、内容安全策略、导航与权限控制分别保护哪一层，以及怎么将系统能力限制在用途明确的接口里。外部链接、自定义协议和嵌入页面随具体入口简要介绍。

**动手验收。** 对允许的页面请求、来源不符的请求和参数无效的请求写出可重复的检查。发布构建复查窗口配置、页面来源和权限设置。[Electron 安全指南](https://www.electronjs.org/docs/latest/tutorial/security)

[第 3 篇正文](../articles/03-trust-boundary.md) · [实验 03](../labs/03-trust-boundary/README.md) · [实测记录](../labs/03-trust-boundary/results.md)

## 4. 桌面交互、状态与本地数据

用打开、编辑和导出一份文件串起应用结构。从 Android 的系统文件选择器出发，对照桌面窗口如何发起选择、接收结果和处理取消。讲清界面状态、共享状态和持久化数据分别由谁管理，以及遇到取消、写入失败、窗口重开和旧版本数据时怎样恢复。菜单、快捷键、文件关联和单实例放进同一条操作路径。拖放、托盘、通知、输入法和高 DPI 随界面验收简述。涉及网络功能时，再介绍会话隔离、凭据存储、代理和离线处理。

**动手验收。** 从文件管理器打开文档，用键盘完成编辑与保存。检查辅助技术能否读出控件和反馈。对工作台验证采集继续进行时导出的是点击时的筛选结果，取消或保存失败时原有数据仍可用。用一份旧配置演练升级与恢复。[Electron 菜单](https://www.electronjs.org/docs/latest/tutorial/menus)

[第 4 篇正文](../articles/04-desktop-state-and-files.md) · [实验 04](../labs/04-desktop-data/README.md) · [实测记录](../labs/04-desktop-data/results.md)

## 5. 后台任务、流式数据与资源管理

用实时 Logcat 讲一条完整的数据链。主进程启动 ADB，接收字节流，把它解码成行，按负载批量送到窗口。重点是任务归属、取消、背压和资源清理。借用 Kotlin 协程中按作用域理解取消的经验，进一步追踪停止请求怎样抵达 ADB 子进程，并核对它是否真正退出。用同一个任务说明什么时候考虑 Worker、`utilityProcess`、外部程序或原生扩展。设备状态和日志格式依托工作台介绍。

**动手验收。** 用固定输入检查跨块的中文字符和半行日志。模拟高频输入、重复启动、设备断线和窗口重载，核对队列上限、处理或丢弃的行数，以及旧子进程有没有退出。

[第 5 篇正文](../articles/05-background-capture.md) · [实验 05](../labs/05-background-capture/README.md) · [实测记录](../labs/05-background-capture/results.md)

## 6. 性能、故障诊断与回归测试

从“窗口启动慢”“日志越多越卡”“用户的窗口突然消失”这类症状出发，沿用 Android 排查主线程卡顿的思路，先测哪里在等待，再把 Electron 的排查范围落到具体进程和处理阶段。讲启动到可操作的时间、事件循环延迟、渲染更新和内存增长的测量口径。用构建版本、日志和崩溃报告还原现场，说明如何清理诊断数据里的用户信息。单元、进程集成和端到端测试服务于这些故障场景，测试工具随实验介绍。

**动手验收。** 对同一份高频日志样本记录基线和修复后的结果，核对输入、送达、丢弃与淘汰的数量。用一个可复现的测试覆盖故障，并记录性能改善发生在哪个进程、依据是什么。

[第 6 篇正文](../articles/06-performance-and-diagnostics.md) · [实验 06](../labs/06-performance-and-diagnostics/README.md) · [实测记录](../labs/06-performance-and-diagnostics/results.md)

## 7. 多平台构建、发布与维护

沿一份构建产物讲打包、安装、签名、分批更新和回滚。重点解释开发和安装环境的路径差异、包内资源和外部程序的定位、原生依赖的架构适配，以及应用版本和用户数据版本怎样一起演进。用多平台 CI 验证 Electron 和依赖升级，按 macOS、Windows、Linux 及目标 CPU 架构分别记录构建、安装和关键功能实测。借熟悉的 Android release 构建与签名流程，逐项对照桌面应用包、安装器和更新产物各自的职责。打包工具和安装器在对应平台举例。

**动手验收。** 在干净环境安装发布构建，验证启动、采集和导出。准备两个版本和一份旧用户数据，测试升级成功、更新中断和回退后的恢复行为。签名、公证与更新的覆盖按实际产物和平台记录。[Electron 签名](https://www.electronjs.org/docs/latest/tutorial/code-signing) · [Electron 更新](https://www.electronjs.org/docs/latest/tutorial/updates)

[第 7 篇正文](../articles/07-build-release-and-rollback.md) · [实验 07](../labs/07-release/README.md) · [实测记录](../labs/07-release/results.md)

## 8. 桌面技术选型、渐进迁移与架构演进

把 Electron、Tauri、Flutter、Compose Multiplatform 以及 macOS 原生（SwiftUI/AppKit）、Windows 原生（WinUI）放进同一个桌面需求。围绕谁渲染界面、谁调用系统、哪些代码可复用、用户如何安装更新、团队如何维护做比较。前面讲窗口、文件和菜单时用原生调用链做小对照，这里再用完整场景作决策。

**动手验收。** 分别给「现有 Web 应用要交付多个桌面平台」和「单平台应用深度依赖系统能力」写出选型记录。先列上线约束，再用同平台、同流程的发布构建验证有疑问的候选，按需要记录冷启动、空闲内存、包体和集成工作量。为现有应用提出一次可回退的迁移或模块拆分，并说明依据。

[第 8 篇正文](../articles/08-choosing-a-desktop-stack.md) · [实验 08](../labs/08-framework-choice/README.md) · [实测记录](../labs/08-framework-choice/results.md)

## 系列验收

[综合演练](../labs/09-capstone/README.md)从一条真实可复现的旧版故障起步，用工作台的真实包和 Android 模拟器完成修复与回退。回看各阶段时，按下列能力整理自己的评审证据。[演练实测](../labs/09-capstone/results.md)

1. **解释。** 能从一个陌生工程的启动入口画到窗口、桥接、主进程和后台任务，说明每段代码能访问什么、由谁清理。
2. **构建。** 能给日志工作台加一项桌面能力，覆盖正常流程、取消、断线、重载和数据恢复中的相关情形。
3. **排障和交付。** 给定上一版安装包、旧用户数据和一条故障报告，能还原现场、定位根因、留下回归测试，产出验证过的修复版本，并演练更新失败后的恢复。
4. **决策。** 能写出框架或架构选择的约束、实验依据与重审条件。

正文从读者能观察到的问题出发，讲清怎么做、为什么以及什么时候会失败。配套实验记录版本、环境、输入、复现步骤、可观察结果和验证范围，已有工程结果以对应实验记录为准。
