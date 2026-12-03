# 同一个桌面需求，什么时候选 Electron，什么时候选原生？

为现有的 Web 日志工具做 Windows、macOS 和 Linux 版本，需要保留页面、接入 ADB 和交付离线安装。为 Mac 单独做一款和 Finder、系统文档深度集成的工具，需要考虑文档类型、窗口恢复和辅助技术。两项需求都能打开一个桌面窗口，值得优先验证的地方不同。[选型实验与两份决策记录](../labs/08-framework-choice/README.md)

如果做过 Android，可以从两个熟悉的入口想起。Compose 界面由应用的 UI 框架组织和更新，平台 API 的调用通常始于 Kotlin 或 Java。把现有网页装进 `WebView` 时，页面由 Web 引擎运行，宿主处理 Activity 和系统能力，还要决定网页可以调用哪些接口。这个区别可以帮助理解桌面方案。Electron 会随应用交付自己的 Chromium 和 Node.js。Tauri 通常使用目标平台的 WebView，并通过 Rust 核心和授权命令提供本机能力。使用 Compose Multiplatform 时，Android 的可复用部分是符合跨平台约束的 Kotlin、状态与 UI 代码，Activity、`Context` 和 Android 专用 API 留在平台实现。[Android WebView](https://developer.android.com/develop/ui/views/layout/webapps/webview) · [Electron 进程模型](https://www.electronjs.org/docs/latest/tutorial/process-model) · [Tauri 进程模型](https://v2.tauri.app/concept/process-model/) · [Compose 平台差异](https://kotlinlang.org/docs/multiplatform/compose-platform-specifics.html)

## 把界面、系统调用和发行渠道拆开比较

| 方案 | 界面由谁渲染 | 本机能力和现有代码 | 决定交付成本的因素 |
| --- | --- | --- | --- |
| Electron | 随应用提供的 Chromium 承载 HTML/CSS/JS。 | Web UI、JS 领域逻辑可沿用。主进程通过 Electron 和 Node API 调用系统，渲染器通过限定的 IPC 访问所需操作。 | 团队随发行包维护 Chromium、Node.js 和 Electron 的版本。按系统和架构验证安装、签名、更新与原生依赖。 |
| Tauri | Windows 用 WebView2，macOS 用 WKWebView，Linux 用 WebKitGTK。 | Web 页面可沿用，Node 后端需核对 Rust 命令、插件或独立工具是否能承接。以 capability 配置划分 WebView 可调用的命令。 | 检查最低系统上的 WebView 版本、安装前置条件、浏览器差异和实际发行包。[WebView 版本](https://v2.tauri.app/reference/webview-versions/) · [Capabilities](https://v2.tauri.app/security/capabilities/) |
| Flutter | Flutter 引擎绘制 widget，桌面宿主接入每个平台。 | 适合已有 Dart UI，或计划共享移动与桌面界面。系统接入由插件、平台通道或本地库完成。 | 核对每个必需插件是否支持交付平台，测实际引擎包和图形、输入、无障碍行为。[Flutter 架构](https://docs.flutter.dev/resources/architectural-overview) · [平台通道](https://docs.flutter.dev/platform-integration/platform-channels) |
| Compose Multiplatform | 桌面在 JVM 上运行 Compose UI。 | 可以提取已有 Kotlin/Compose UI 和领域逻辑，文件、窗口与应用生命周期接入留给桌面。 | 独立发行物可以用 `jpackage` 附带所需 Java 运行时模块。按目标系统打包并验证平台集成。[Compose 桌面发行](https://kotlinlang.org/docs/multiplatform/compose-native-distribution.html) |
| macOS 原生 | SwiftUI 管理声明式界面，AppKit 提供窗口、菜单、文档和控件。两者可以混用。 | 系统 API 可从应用进程直接调用。浏览器专用组件需要重写或局部嵌入 WebKit。 | 按支持的 macOS 版本、架构和发行渠道验收。文档生命周期、键盘与辅助技术仍要实测。[AppKit](https://developer.apple.com/documentation/appkit) · [SwiftUI 与 AppKit 集成](https://developer.apple.com/documentation/swiftui/appkit-integration) |
| Windows 原生 | WinUI 3 用 Windows App SDK 的控件和 XAML 组织界面。 | 可复用 .NET 或 C++ 领域逻辑，调用 Windows API。可为局部 Web 功能嵌入 WebView2。 | 在目标机器确认 App SDK 依赖、包身份、安装与更新模式。需要 macOS 或 Linux 时评估额外实现。[WinUI](https://learn.microsoft.com/windows/apps/winui) · [Windows App SDK 部署](https://learn.microsoft.com/windows/apps/package-and-deploy/deploy-overview) |

拿「打开日志」拆一次。Android 用 Activity Result 合同接收系统选择器返回的 URI，通常通过 `ContentResolver` 读取。Electron 的渲染器发出有用途的请求，主进程调用 `dialog` 后读取所选路径，再返回文本。Tauri 的页面也跨一条能力边界，把相应工作交给宿主。AppKit 的 `NSOpenPanel` 和文件读取可以在同一个应用进程协调，结果更新文档视图。因为直接调用系统 API，权限仍受系统策略和发行方式约束。对照的是这条操作链以及谁拥有资源，窗口和选择结果的生命周期各自对应所在平台。[Android 文档选择](https://developer.android.com/training/data-storage/shared/documents-files) · [Electron dialog](https://www.electronjs.org/docs/latest/api/dialog) · [AppKit NSOpenPanel](https://developer.apple.com/documentation/appkit/nsopenpanel)

## 用能影响决策的最小流程做实验

实验用三份应用包在同一台 Mac 读取同一份 UTF-8 日志，保留 Warn 和 Error，并逐字比较界面上的输出。Electron 与 WKWebView 共用 HTML 和筛选脚本。AppKit 直接用 `NSTextView` 展示 Swift 筛选结果。记录同一归档格式的交付字节，以及新进程启动到窗口回报结果的时间。由此可以区分应用自行交付的运行时、系统已提供的运行时，以及老 Web 页面能复用到哪里。完整应用的内存、滚动、输入法和其他平台的行为，需要拿实际工作负载补测。[实验方法与数据](../labs/08-framework-choice/results.md)

架构选型先过硬约束。例如下载上限按包含依赖的实际安装链计算，WebView 方案要把最低系统的运行时准备和 UI 回归算进去。再用相关证据比较候选，尤其是旧 Web 功能能运行到哪一步、系统 API 需要写多少适配层、关键路径出了问题由谁诊断，以及安全更新由谁交付。把待确认的行为写成小实验。延迟和包大小只对同一环境、任务和测量口径有直接比较意义。[两份决策记录](../labs/08-framework-choice/README.md#两份选型记录)

## 先迁移一个可以恢复的边界

工作台可先把日志筛选从界面提成纯函数。约定输入格式、优先级、未知等级、换行和 UTF-8，固定一批用例，再让新宿主通过相同用例。下一步可通过 `start`、批次接收和 `stop` 的能力接口隔离采集任务。保持现有 ADB 路线可用，在指定的试点窗口启用新方案。记录不支持的设备状态、批次统计和终止结果，避免两个宿主同时占用同一个采集目标。Android 上把 `ViewModel` 或界面组件中的领域逻辑移出 UI，逐步更换仓储实现，也有类似的演进机会。跨宿主后还要重新校验 IPC 的信任边界、取消和生命周期。[后台任务实验](../labs/05-background-capture/README.md)

切换入口前保留前一版的安装包、兼容设置和导出数据。遇到窗口恢复、打包或采集结果退化时，可以回到原实现，照第 7 篇的顺序验证程序和数据。这样可以逐项判断更换窗口宿主、抽离后台服务或只修一个瓶颈分别带来多少收益。[双版本升级与回退](../labs/07-release/README.md)

最后用一条工作台旧版故障练习这个决定。复现后指出故障属于哪部分、交付一个修复包，再判断更换宿主是否会改善这次故障。[综合演练](../labs/09-capstone/README.md)
