# 点下导出后，继续编辑会改变导出的文件吗？

日志工作台里有一条 Info、一条 Warn、一条 Error。把最低级别设为 Warn，预览剩两行。点「导出筛选结果」后，保存对话框还在等用户确认，一条新的 Error 又到了。此时预览会更新。用户点下导出的那一刻已经选定了内容，所以工作台把那一刻的两行写进文件。这个约定涉及三处状态。窗口拿着可以继续变化的内容，主进程拿着已经提交的一份文本，磁盘最后拿到一次完整的写入。[配套实验](../labs/04-desktop-data/README.md)

## 先决定状态在哪里活着

写 Android 界面时，常要判断一份状态属于当前屏幕、整个应用，还是应该随重启恢复。桌面多窗口也有这道题。Android 的 `Activity` 与应用级状态给了一个起点。到了 Electron，还要顺着窗口、渲染进程和主进程实际经过的生命周期去验证。[Android 界面状态](https://developer.android.com/topic/libraries/architecture/saving-states) · [Electron 进程模型](https://www.electronjs.org/docs/latest/tutorial/process-model)

| 状态 | 工作台放在哪里 | 什么时候变化 |
| --- | --- | --- |
| 编辑区、最低级别和筛选预览 | 当前窗口的页面 | 编辑或改变筛选就更新。打开第二份文件会创建新窗口，各窗口独立。 |
| 已加载的原文和文档名 | 主进程里当前窗口的初始文档 | 窗口打开时确定，页面重载后可以重新取得。未保存的编辑仍是页面状态。 |
| 最近一次成功导出的目录 | 主进程中的共享设置 | 各窗口共用，成功导出后写进 `userData`，重启后恢复。 |
| 本次导出的文本 | 这一次 IPC 请求携带的字符串 | 按钮或菜单触发导出时确定，随后由主进程提交。 |

打开另一份日志会新建窗口，原窗口可以继续编辑。在 Android 的 Storage Access Framework 中，选择器交回 `Uri`，随后通过内容解析器访问。在工作台里，主进程从 Electron 的本地文件对话框拿到路径，检查扩展名、大小和编码后读取，再把文档名和文本交给新窗口。IPC 接口只表达「打开日志」和「导出当前快照」，路径来自系统选择器或应用启动参数。[Android 文档选择](https://developer.android.com/training/data-storage/shared/documents-files) · [Electron 对话框](https://www.electronjs.org/docs/latest/api/dialog)

## 在等待对话框之前捕获文本

原生菜单和网页按钮都会进入页面的同一个导出函数。先读取当前预览，再调用主进程。等保存对话框返回时，主进程手上的字符串已经确定。即使用户改变筛选，或者后续接入的后台采集又送来一行，这次保存仍对应发起时的内容。[渲染进程中的导出逻辑](../workbench/renderer.js)

```js
const snapshot = preview.textContent;
await window.workbench.export(snapshot);
```

只靠禁用按钮，可以减少用户重复打开对话框。窗口重载后，按钮会重新创建，所以工作台还在主进程为同一个窗口维护对话框状态。关闭对话框或处理失败后，在 `finally` 里释放状态。不同窗口各管自己的对话框，成功提交的共享设置则由主进程按顺序写入。[主进程的窗口与文件操作](../workbench/main.cjs)

## 把文件成功写入定义在替换完成时

用户取消时，工作台结束本次请求。用户确认后，先在目标目录下把完整文本写入临时文件，再用 `rename` 提交到目标路径。临时文件和目标位于同一文件系统。在本实验的本地文件系统上，这样可以避免其他进程看到写了一半的目标文件。断电耐久性还需要单独考虑刷盘和目录同步。写入或替换失败时，界面保留编辑内容并恢复操作，最近导出目录也只在文件写成功后才更新。[本地文件实现](../workbench/local-files.cjs) · [Node.js 文件系统 API](https://nodejs.org/api/fs.html)

设置有明确的 `schemaVersion`。读到 v1 时，先检查旧 `exportDirectory`，再把它转成 `lastExportDirectory`，用相同的临时文件替换方式提交。读到不认识的版本时，文档仍然可以工作，导出目录恢复到应用默认值，原设置文件保留给能读它的版本。若文件已导出但偏好写入失败，界面单独报告这一结果。到第 7 篇，设置会进入 v3，并增加 ADB 路径和迁移备份。[设置迁移与写入](../workbench/settings.cjs) · [双版本演练](07-build-release-and-rollback.md)

## 从系统打开文件也走同一个入口

应用内部的「打开」可以从原生菜单、快捷键或网页按钮发起。系统交给应用的文件则可能在窗口尚未创建时到达。macOS 要在 `ready` 前监听 `open-file`，准备完成后再消费文件路径。命令行启动时，第二个进程会用单实例锁把参数交给原进程，原进程为新文件开一个窗口。安装产物还需要声明它支持的文件类型，Windows 和 Linux 也各有自己的关联方式。[Electron 应用事件](https://www.electronjs.org/docs/latest/api/app) · [Electron 快捷键](https://www.electronjs.org/docs/latest/tutorial/keyboard-shortcuts)

键盘和辅助技术也要有入口。工作台用带可见标签的原生 HTML 控件、可见焦点和状态区域。核验时，先用 Tab 找到打开按钮并用 Enter 触发，再编辑和导出。还要检查辅助功能树里能找到「日志文本」「最低级别」「导出筛选结果」和状态区域。拖放、托盘和通知可以沿用相同的窗口归属思路，需要时再接入。[Electron 无障碍](https://www.electronjs.org/docs/latest/tutorial/accessibility)

这一阶段用测试模拟了一行日志在保存期间到达。下一阶段会把输入换成真实的 ADB 日志流，继续验证采集、重连和停止由谁管理。[实验步骤](../labs/04-desktop-data/README.md) · [实测记录](../labs/04-desktop-data/results.md) · [第 5 篇](05-background-capture.md)
