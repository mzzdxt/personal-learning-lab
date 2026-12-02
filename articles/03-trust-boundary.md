# 同一个应用里，哪些页面可以读本地文件？

给日志工具加一个帮助窗口时，有个容易跳过去的决定。自己的工作区要读本地日志，帮助页只负责展示文档。如果两个窗口直接复用同一套配置，文档页也可能拿到页面调用桌面功能的入口。做这个功能之前，先列清楚每个窗口加载谁提供的内容、需要哪些能力、允许向哪里导航。[配套实验](../labs/03-trust-boundary/README.md)

在 Android 上，把网页嵌进 `WebView`，再提供 JavaScript 到宿主的接口，就要考虑加载的内容以及发起调用的 frame。`addJavascriptInterface` 暴露的对象可被 WebView 中各个 frame 访问。Electron 也需要先决定接口暴露给谁，再核对运行时提供的隔离手段和发送方信息。[Android WebView 原生桥](https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges) · [Electron 安全指南](https://www.electronjs.org/docs/latest/tutorial/security)

## 先画两个窗口的信任边界

实验里，工作区加载应用打包进来的 `workbench://workspace/index.html`。它的 `preload` 只公开 `readSample()` 和 `openPreview()`。文档预览加载由本机回环服务器提供的 HTTP 页面，模拟由独立来源提供的内容。它使用自己的会话，窗口配置省略 `preload`。两个窗口都启用上下文隔离和沙箱，并关闭页面的 Node.js 集成。[Electron 会话](https://www.electronjs.org/docs/latest/api/session) · [Electron 沙箱](https://www.electronjs.org/docs/latest/tutorial/sandbox)

```text
工作区页面 ── preload ── 两个固定 IPC 动作 ── 主进程
   │                                           ├─ 读内置样例
   └─ 工作区会话，提供 workbench:// 资源        └─ 创建文档预览

文档预览 ── 独立会话 ── 本机回环服务器提供的测试文档
```

从 Android 的习惯迁移过来时，可以把两个窗口当作两种内容容器来审查。画图时记下是谁决定初始 URL、文档能否打开新窗口，以及哪个 JavaScript 上下文拿得到桥接函数。两份代码是否出自同一个仓库，对这些运行时条件没有影响。

## 每一层检查它能看到的东西

| 位置 | 本实验做了什么 | 怎么检查 |
| --- | --- | --- |
| 渲染进程 | 沙箱约束渲染进程的系统能力，页面关闭 Node 集成。 | 查运行时窗口配置，在两类页面中确认 `require` 的类型。 |
| JavaScript 上下文 | 上下文隔离让页面代码和 `preload` 运行在不同的 JavaScript 上下文中，`contextBridge` 明确公开所需函数。 | 工作区只看到两个业务方法，预览的 `window.workbench` 为 `undefined`。 |
| 页面资源 | 工作区的 CSP 响应头只允许同源脚本，资源处理器只提供两个固定的应用文件。 | 让浏览器处理一段只设置标记的内联脚本，观察 CSP 拒绝事件。 |
| 窗口和会话 | 主进程控制初始地址，阻止页面导航、重定向和弹窗。每个会话都明确拒绝浏览器权限。 | 在预览内点击切换文档、新开窗口和检查定位权限。 |
| 主进程 IPC | 按窗口注册处理函数。处理前核对发送 frame、精确页面地址和参数数量。 | 正常工作区能读取样例，实验副本里来源不符或参数不符的请求会失败。 |

这几层的检查时机不同。CSP 约束页面加载和执行的资源，通常在 IPC 之前起作用。发到了主进程的请求仍要核对来源和接口约定。在 Android 中，操作系统授权是访问系统能力的一道门。这里同样有浏览器权限检查，另有一套由应用自己制定的桌面接口授权。[Electron 上下文隔离](https://www.electronjs.org/docs/latest/tutorial/context-isolation) · [Electron 安全清单](https://www.electronjs.org/docs/latest/tutorial/security)

## 用固定资源路径和业务动作缩小接口

第 2 篇用 `loadFile()` 加载最小本地 HTML。本篇把工作区资源放进自定义协议。主进程先注册 `workbench` 这一 scheme，在工作区的会话里用确切 URL 查表，表里的值是应用内已知的文件路径。预览会话没有注册这套资源。`standard` 让相对脚本 URL 可正常解析，响应仍使用 CSP。[Electron 自定义协议](https://www.electronjs.org/docs/latest/api/protocol)

IPC 同样采用明确的名字和参数。`readSample()` 读的是应用放进去的固定样例。文件名来自主进程代码，网页没有传入路径的参数。处理函数用真正发起请求的 frame 确认页面身份，再检查参数个数。这样的接口以后改成保存日志或选择设备时，可以接着解释哪条路径来自用户选择、哪一步才允许读写。[WebContents IPC](https://www.electronjs.org/docs/latest/api/web-contents#contentsipc-readonly)

导航也要区分由谁发起。`will-frame-navigate` 能挡住页面发起的导航。代码主动调用 `loadURL` 时，目标则由调用它的主进程负责检查。实验只从主进程加载两项固定内容。真正接入线上帮助时，需要为线上地址做精确的 HTTPS 目的地规则，再决定通过预览还是系统浏览器打开。[Electron 导航事件](https://www.electronjs.org/docs/latest/api/web-contents#event-will-frame-navigate) · [Electron 安全清单](https://www.electronjs.org/docs/latest/tutorial/security)

## 在打包产物里重做验证

先观察页面有没有桥接，再执行真正的读取请求。随后看预览能否切换地址、打开窗口或获得定位权限。开发实验还在一次性副本里发送带意外参数的请求，又由主进程把带桥接的原窗口加载到测试文档。两次都应在主进程拒绝，从而单独验证它在收到消息后做了来源与参数检查。最后把同样的窗口配置、页面来源和权限检查跑在打包产物上，记录实际覆盖的平台。[实验步骤](../labs/03-trust-boundary/README.md) · [实测记录](../labs/03-trust-boundary/results.md)

下一篇把受控的文件操作接进日志工作台，让不同窗口各自保有编辑状态，再看导出时该把哪一份内容交给主进程。[第 4 篇](04-desktop-state-and-files.md)
