# 实验 08 实测记录

同一台 Intel Mac（macOS 26.7.3，x86_64）构建、签名并运行三份应用。Electron 使用 `45.6.0` 和 Node.js `22.15.0` 的构建工具，Swift 使用 Xcode 26.5、Swift 6.3.2。`otool -L` 确认系统 WebView 版依赖 macOS 提供的 WebKit，原生文本版依赖 AppKit。[复现与计时口径](README.md)

| 应用 | `.tar.gz` 字节 | 热身首轮 | 九轮中位数 | 九轮区间 |
| --- | ---: | ---: | ---: | ---: |
| Electron | 126,977,595 | 5,721 ms | 909 ms | 857–1,052 ms |
| WKWebView | 31,182 | 1,656 ms | 996 ms | 917–1,085 ms |
| AppKit | 27,259 | 1,054 ms | 435 ms | 411–539 ms |

```text
Electron   908  857  862  937  869  915  932  909 1052
WKWebView  996  954 1016  996  917 1085 1084  961  933
AppKit     423  435  470  411  424  539  422  454  503
```

三种应用每次都返回相同的窗口文本，包含一条 Warn 和一条 Error，共两个中文行。两个网页版本使用同一份筛选脚本。AppKit 版在这组样本中最快，两个 Web 版本的多轮区间有重叠。WKWebView 版归档只含宿主和页面资源，系统已安装的 WebKit 不计入下载字节。Electron 归档包含完整桌面运行时。第一轮单独保留，签名校验、首次加载和系统缓存状态均可能影响这次计时。

这些数据覆盖一个极小的离线读取流程和应用侧就绪回报。采集、安装依赖、闲置及负载内存、辅助技术和长期维护成本需用目标应用再验。WKWebView 原型直接调用 Apple API，实测范围到 macOS 的系统 WebView 和这份复用页面为止。Tauri 的 Rust 命令、capability、插件与其他系统的 WebView 行为沿官方文档比较。Flutter、Compose Multiplatform 和 WinUI 无本轮实测数据。[选型正文](../../articles/08-choosing-a-desktop-stack.md) · [Tauri 进程模型](https://v2.tauri.app/concept/process-model/)
