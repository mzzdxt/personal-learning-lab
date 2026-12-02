# Electron 是什么？一张网页怎样进入桌面窗口？

假设你要给 Android 同事做一个桌面工具，把设备上的日志读出来、筛选后存成文件。界面可以是一个列表和几颗按钮。你还要决定谁创建系统窗口、谁启动电脑上的 `adb`、用户最后从哪里安装这个应用。**Electron 是一个让你用 HTML、CSS 和 JavaScript 构建这种桌面应用的框架。** 它把 Chromium 和 Node.js 随应用一起交付，再提供创建窗口、打开菜单和调用系统对话框的接口。[Electron 简介](https://www.electronjs.org/docs/latest/)

先把日志放一边。从一个看得见的对照开始。准备同一份本地 HTML 和一个计数按钮。用浏览器打开，点一次，数字从 0 变成 1。再写一个很小的 Electron 入口，让它加载同一份 HTML。你会看到一个由自己创建、能调整大小的桌面窗口，里面的按钮仍然从 0 数到 1。页面可以复用，启动入口和窗口的管理方式发生了变化。[动手实验](../labs/01-first-window/README.md)

## Chromium、Node.js 和 Electron 各管什么？

读一个 Android 工程，可以先找应用入口，再看它怎么挂上 Compose 或 View 界面。读 Electron 应用也可以顺着相同的问题。先看是谁开的窗口，再看是谁把按钮画出来，最后看点击在哪里执行。[Android Activity](https://developer.android.com/guide/components/activities/intro-activities) · [Electron 进程模型](https://www.electronjs.org/docs/latest/tutorial/process-model)

| 组件 | 在这个例子里的职责 |
| --- | --- |
| Chromium | 解析 HTML，把按钮和数字画出来，执行响应点击的页面 JavaScript。 |
| Node.js | 给 Electron 主进程提供 JavaScript 运行环境。后续会在这里用到读文件和启动本机进程的能力。 |
| Electron | 用 `app` 管理应用生命周期，用 `BrowserWindow` 创建桌面窗口并加载网页。后续也会用它打开系统文件选择器。 |

熟悉 Android WebView 的话，可以从「应用拥有一个窗口，窗口里的某一部分显示网页」来理解这里的做法。Android 例子里的宿主由 Activity 提供，WebView 嵌入它的布局。这个 Electron 例子里，窗口由自己的入口代码创建，整块内容交给随应用带来的 Chromium。[Android WebView](https://developer.android.com/develop/ui/views/layout/webapps/webview) · [Electron 进程模型](https://www.electronjs.org/docs/latest/tutorial/process-model)

## 从 `npm start` 跟到按钮

示例项目把 `start` 配置为 `electron .`。npm 运行项目里安装的 Electron，`.` 表示用当前目录作为应用目录。Electron 读 `package.json` 里的 `main`，进入 `main.cjs`。这个文件等 Electron 初始化完成，创建 `BrowserWindow`，再用 `loadFile` 装入本地的 `index.html`。[Electron 首个应用](https://www.electronjs.org/docs/latest/tutorial/tutorial-first-app)

```text
npm start → electron . → package.json 的 main → main.cjs
                                            ↓
                              BrowserWindow 加载 index.html
                                            ↓
                            页面执行 renderer.js，处理按钮点击
```

其中最值得亲手试的是两处改动。改 `main.cjs` 里的宽度，重启后窗口就变宽。改 `index.html` 的标题，重载页面后马上能看到新标题。这个练习让你把桌面窗口的属性和网页内容分开观察。按钮计数存在页面内存里，所以重载会重新从 0 开始。以后加上文件操作，就能用同样的办法判断状态和工作该放在哪里。[动手实验](../labs/01-first-window/README.md)

## 和网页、PWA、原生应用有什么关系？

同样一个计数器，用户看到的界面可能很像。要判断采用哪种方式，先问谁提供界面运行环境、用户如何启动它。

| 方案 | 界面怎么运行 | 用户怎么打开 |
| --- | --- | --- |
| 普通网页 | 由浏览器解释 HTML、CSS 和 JavaScript。 | 在浏览器打开网址。本实验也可以打开本地 HTML。 |
| PWA | 仍使用浏览器提供的能力。满足安装条件的应用可以有独立窗口。 | 通过支持的浏览器安装，再从应用入口启动。 |
| Electron | 由随应用交付的 Chromium 渲染，主进程用 Node.js 和 Electron API 提供桌面能力。 | 安装或解包对应平台的应用，再从系统启动。 |
| 原生桌面应用 | 由平台界面框架提供窗口和控件，例如 macOS 的 SwiftUI/AppKit。 | 安装或打开对应平台的应用。 |

开发时本机的 Node.js 和 npm 负责安装依赖、执行命令。打包交付时，Electron 运行时连同应用代码进入发行产物。因为产物带着运行时，包体和运行时升级都要纳入考虑。后面的选型篇会用同一个桌面需求检验这些取舍。[PWA 安装](https://web.dev/learn/pwa/installation) · [Electron 打包](https://www.electronjs.org/docs/latest/tutorial/tutorial-packaging)

窗口已经能显示界面，普通点击也能在页面里处理。等我们真的要打开系统文件选择器时，页面代码就需要把请求交给管理窗口的主进程。[下一篇跟踪这次调用](02-process-model-and-ipc.md)，讲清渲染进程、`preload` 和 IPC 在哪里参与。[Electron IPC](https://www.electronjs.org/docs/latest/tutorial/ipc)
