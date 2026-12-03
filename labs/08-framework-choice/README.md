# 实验 08 · 用一份日志比较三种桌面实现

从同一份 UTF-8 文件筛出 Warn 和 Error，再把结果放进一个窗口。三个小应用分别使用 Electron、`WKWebView` 和 AppKit。Electron 和 `WKWebView` 加载同一份 HTML 和 JavaScript。AppKit 用 Swift 筛选，再把结果交给系统文本控件。下面有两份示例决定，实际项目要替换其中的约束。[对应文章](../../articles/08-choosing-a-desktop-stack.md)

## 构建并重复运行

在 macOS 的本地图形会话中运行。需要 Node.js 22.12 或更新版本、可用的 Swift 工具链和第 7 篇安装好的工作台依赖。以下命令从仓库根目录开始。

```bash
npm ci --prefix workbench
node labs/08-framework-choice/compare.cjs
```

[核验脚本](compare.cjs) 使用工作台的打包工具生成独立的 Electron v0.0.8 实验包，用 `swiftc -O` 构建两个 Swift 应用包。三个包经过本地 ad hoc 签名并用 `tar -czf` 归档。脚本给每个应用传入同一个[样例文件](../04-desktop-data/example.log)的绝对路径，核对两个中文结果行及顺序，然后结束该次进程。应用也可独立运行，用产物内 `Contents/MacOS` 下的可执行文件加一个日志绝对路径作参数，查看窗口结果。

启动计时从脚本创建新进程开始，到收到窗口回报时结束。两种网页实现更新文本后经过两次 `requestAnimationFrame`，AppKit 把数据交给 `NSTextView` 并调用 `displayIfNeeded()`。这是应用侧就绪信号，屏幕实际显示的首帧还需通过系统工具单独测量。先各做一次热身，再轮换顺序各跑九次，Electron 每次使用新的临时配置目录。系统和文件缓存保持正常状态。[实测数据](results.md)

## 两份选型记录

### 现有 Web 工具交付到三个桌面平台

**约束。** 两个月内保留既有日志页面和 JavaScript 过滤，支持 Windows、macOS、Linux 上离线读取与导出，沿用用户已有 ADB。团队已有 Node 开发与维护能力，发行渠道能接受带浏览器运行时的包。验收包括最低支持系统上的打开、取消、导出、采集断线与升级后重启。

**决定。** 首版选 Electron。第 4 至 7 篇已有文件和采集的实际运行证据，Electron 实验包承担了随包交付 Chromium 的成本。系统 WebView 在 Mac 样本里复用了同一份网页代码，值得保留为候选。更换前需要用实际页面过最低系统的 CSS、快捷键和无障碍回归，并替换 Node 侧的 ADB、文件与发布操作。Compose Multiplatform 和 Flutter 适合有共享 UI 团队的另一种约束，这里的既有页面通常还要继续保留一套宿主或逐步重做。[Tauri WebView 版本](https://v2.tauri.app/reference/webview-versions/)

**何时重审。** 如果浏览器运行时使发布带宽或补丁时限达不到要求，先把离线查阅入口接入 WebView 候选，保留原应用采集和导出。两边用相同的日志样例、导出字节和失败状态做核对，并测包含运行时安装在内的下载字节。任何一类平台的最低系统无法通过关键路径时，原 Electron 入口继续提供服务。[双版本演练](../07-release/README.md)

### 单平台文档工具深度依赖系统能力

**约束。** 只交付 macOS，市场确认没有其他操作系统计划。文档从 Finder 进入，要能识别自身类型，支持独立文档窗口、关闭恢复后的状态和 VoiceOver 键盘操作。团队熟悉 Swift。维护一套符合目标系统的窗口和文档生命周期是主要工程成本。

**决定。** 选 SwiftUI 和 AppKit。界面从 SwiftUI 起步，文件与文档生命周期可由 `NSDocument` 或已选的 SwiftUI 文档 API 管理，需要细粒度控制的窗口和控件再接 AppKit。实验用系统文本控件验证了这条 UI 路径和交付体量。文档打开、自动保存、恢复和 VoiceOver 用独立原型逐项验收。Windows 上同类需求重新从 WinUI、Windows App SDK 和实际文件关联机制评估。[AppKit NSDocument](https://developer.apple.com/documentation/appkit/nsdocument) · [WinUI](https://learn.microsoft.com/windows/apps/winui)

**何时重审。** 如果后续必须交付其他桌面系统，先把文档格式与解析移出窗口层，由跨平台库或交换格式承接，再评估共享 UI。只有明确出现必须复用的 Web 视图时，先在局部引入 WebKit 并验证窗口、键盘和文档恢复。

复用这份记录时，列出三条硬约束、两种真正可行的方案、已有的证据和需要补做的实验。最后标出什么观测会改变决定，以及旧入口在什么条件下可以下线。
