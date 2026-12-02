# 点了「打开文件」，哪段代码去找操作系统？

上一回的「加一」按钮只改网页里的数字。这回我把它换成「打开文件」。点击依然发生在网页，但弹出来的是系统窗口。把负责连接网页和主进程的脚本暂时拿掉，网页和按钮依然看得见，再点却只会显示「文件选择接口未加载」。这个差异让我们能把一次点击拆开，观察代码究竟跑到了哪一层。[配套实验](../labs/02-file-picker/README.md)

在 Android 用系统文件选择器时，我们会区分三件事。界面发起请求，用户在系统界面里选择，结果回到应用。通过 Storage Access Framework 打开文档时，应用拿到的是 `Uri`。本例里的 Electron 系统对话框返回文件路径，选中和取消也沿同一条调用链回来。两边都有这三步，区别在于 Electron 的网页和负责打开对话框的代码处于不同进程。[Android 文档选择](https://developer.android.com/training/data-storage/shared/documents-files) · [Electron 对话框](https://www.electronjs.org/docs/latest/api/dialog)

## 先找点击和对话框各在哪儿

Android 应用通常在 UI 主线程处理按钮点击。Electron 的网页由 Chromium 的**渲染进程**运行，页面 DOM 和按钮回调都在那里。上一回写在 `main.cjs` 里的入口则在另一个操作系统进程里运行。这个**主进程**拥有 `BrowserWindow`，用 Electron 的 `dialog` API 打开系统对话框。遇到问题时，先确认要查的是进程，还是某个进程里的线程或 JavaScript 环境。[Android 进程与线程](https://developer.android.com/guide/components/processes-and-threads) · [Electron 进程模型](https://www.electronjs.org/docs/latest/tutorial/process-model)

两边之间还有一个 `preload.cjs`。它由窗口配置指定，在页面脚本执行前加载。本例启用了上下文隔离，`preload` 与页面脚本同在渲染进程，各有自己的 JavaScript 全局对象。`contextBridge` 把我们选定的函数放到页面能访问的 `window.files` 上。沙箱中的 `preload` 可以用这里所需的 Electron API，页面自己的代码继续使用 DOM 和网页标准接口。[上下文隔离](https://www.electronjs.org/docs/latest/tutorial/context-isolation) · [进程沙箱](https://www.electronjs.org/docs/latest/tutorial/sandbox)

```text
渲染进程                                主进程
网页按钮 → window.files.choose()
               ↓ 在同一进程跨 JavaScript 上下文
preload → ipcRenderer.invoke('file:choose') ──→ 窗口注册的处理函数
                                               ↓
页面更新 ← Promise 结果                   ←─ 系统文件对话框
```

## 把请求收敛成一个具体动作

`preload` 里公开的是 `choose()`。页面发起一次文件选择，频道名和参数由桥接代码决定。这个约定以后可以在底层更换实现，页面继续使用同一个方法。[Electron IPC](https://www.electronjs.org/docs/latest/tutorial/ipc)

```js
contextBridge.exposeInMainWorld('files', {
  choose: () => ipcRenderer.invoke('file:choose'),
  // 完整示例还提供一个菜单事件订阅接口。
});
```

`invoke` 会返回一个 Promise。主进程在目标窗口的 `webContents.ipc` 上注册 `file:choose`，先核对来源 frame、页面 URL 和参数数量，再调用 `dialog.showOpenDialog(window, ...)`。窗口参数让选择器和发起请求的窗口保持关联。处理函数把 Electron 的返回对象缩成页面需要的数据，选中时给路径，取消时给状态。尚有一个选择器在等待时，第二个请求得到「忙」状态。处理函数抛出的错误则会让页面等待的 Promise 拒绝。[WebContents IPC](https://www.electronjs.org/docs/latest/api/web-contents#contentsipc-readonly) · [对话框返回值](https://www.electronjs.org/docs/latest/api/dialog#dialogshowopendialogwindow-options)

| 实际情况 | 页面看到的结果 |
| --- | --- |
| 选中文件 | 显示路径，页面尚未读取文件内容。 |
| 取消选择 | 保留上次所选路径，显示已取消。 |
| 另一个选择器仍在等待 | 保留页面内容，提示已有一个选择器。 |
| 处理函数报错 | 显示失败并恢复按钮，DevTools 控制台保留诊断线索。 |

取消表示用户完成了一次交互，返回正常结果。错误表示操作执行失败，页面要能恢复到可以重试的状态。以后接入文件读写、日志采集和后台任务时，也要先决定调用方分别能观察到什么。

## 菜单从反方向通知页面

桌面菜单由主进程管理。点「文件 → 打开文件…」时，主进程用当前焦点窗口的 `webContents.send` 发送 `file:open-requested` 事件。`preload` 订阅这个固定频道，在事件到达后调用页面提供的函数。页面复用按钮的处理逻辑，保持按钮禁用和状态提示一致。订阅返回一个取消函数，页面离开时移除监听。[主进程向渲染进程发送消息](https://www.electronjs.org/docs/latest/tutorial/ipc#pattern-3-main-to-renderer)

一个是「请打开对话框，我要等待结果」，一个是「用户刚选了菜单项」。先区分请求和通知，再决定接口是否应返回结果、结果去哪个窗口、监听要何时移除。

## 用三个故障现象定位调用停在哪儿

- **窗口能显示，接口未加载。** 在 DevTools 查 `typeof window.files?.choose`。如果得到 `undefined`，先查窗口指定的 `preload` 路径和 `exposeInMainWorld`。
- **接口存在，Promise 拒绝。** 看控制台的错误，再到主进程核对频道名、注册在哪个窗口以及处理函数是否抛错。
- **重载以后路径消失。** 路径只存在页面里，文档重建后回到初始状态。观察窗口 ID 和应用 PID，再判断窗口或主进程有没有一起重建；渲染进程 PID 也可以独立检查。关闭窗口和退出应用则沿各自的生命周期发生。[Electron 应用生命周期](https://www.electronjs.org/docs/latest/api/app)

设备日志工具里的「选择 ADB」可以沿用这条链路。页面发起一个明确的动作，主进程拿到用户选中的路径，再判断它能否作为工作台的工具使用。下一阶段会把这里已经出现的来源、上下文和系统能力画进同一张信任边界图。[配套实验](../labs/02-file-picker/README.md) · [第 3 篇](03-trust-boundary.md)
