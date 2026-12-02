# 实验 02 · 追踪一次文件选择请求

在实验 01 的窗口里加入文件选择。沿着页面按钮、`preload`、主进程和原生对话框，检查选中、取消、失败与重载四种情况。[对应文章](../../articles/02-process-model-and-ipc.md)

## 1. 先跑通按钮和菜单

在本目录使用 Node.js 22.12 或更新版本运行：

```bash
npm ci
npm start
```

1. 点「打开文件…」，任选一个本地测试文件。窗口应显示「已选择文件」及其路径。
2. 再次选择并取消。状态应变成「已取消选择」，原路径还在。
3. 从「文件 → 打开文件…」或 `Cmd+O`（macOS）/ `Ctrl+O`（Windows/Linux）触发同一个动作，核对返回结果。

界面来自 [index.html](index.html) 和 [renderer.js](renderer.js)，桥接在 [preload.cjs](preload.cjs)，频道的处理函数和菜单在 [main.cjs](main.cjs)。在页面 DevTools 中输入 `typeof window.files?.choose`，应得到 `function`。沿 `file:choose` 找到真正打开对话框的代码，再沿 `file:open-requested` 解释菜单怎么通知页面。

## 2. 区分接口没加载和调用失败

在可恢复的副本里分别做两个改动。每次从原始版本开始，比较完就恢复。

| 改动 | 要看什么 |
| --- | --- |
| 暂时注释 `preload.cjs` 中整个 `contextBridge.exposeInMainWorld(...)` 调用，然后重载页面。 | 页面依然能显示。点击后提示接口未加载，`typeof window.files?.choose` 为 `undefined`。 |
| 在 `main.cjs` 的 `file:choose` 处理函数中临时用 `throw new Error('实验故障')` 替换 `await dialog.showOpenDialog(...)` 所在的赋值语句，保留其余 `try/finally`。退出并重启应用。 | 接口仍是 `function`。点击后提示失败，按钮重新启用，DevTools 有 Promise 拒绝的错误信息。 |

## 3. 检查页面、窗口和应用的生命周期

恢复代码后重新运行，选择一次文件。用「视图 → 重载」刷新网页，或者用 `Cmd+R` / `Ctrl+R`。选中文件的显示应回到初始状态，再点仍可打开对话框。

想进一步核对，可以在 `main.cjs` 中创建窗口后加一条 `console.log(process.pid, window.id)`，再在 `window.webContents` 的 `did-finish-load` 回调里打印同样两个值以及 `window.webContents.getOSProcessId()`。分别重载、关掉窗口再打开、退出再启动，记录三组编号。这个示例在 macOS 关闭最后一个窗口后保留应用，重新激活应用会创建新窗口。Windows 和 Linux 走代码中的退出分支，再打开时会启动应用。[Electron 应用生命周期](https://www.electronjs.org/docs/latest/api/app)

**验收结果。** 能解释哪个操作跨了 JavaScript 上下文、哪个操作跨了进程，能从页面状态和控制台定位两种故障，并能描述重载和退出的不同影响。[实测记录](results.md)
