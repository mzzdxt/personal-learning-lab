# 实验 06 · 测量日志投递并验证渲染进程恢复

用固定日志流比较逐行与批量投递，再记录一次窗口崩溃如何在主进程中变成可诊断、可回归的事件。[对应文章](../../articles/06-performance-and-diagnostics.md)

## 1. 用同一段输入做对照

使用 Node.js 22.12 或更新版本。在 macOS 或 Linux 图形桌面上从仓库根目录运行：

```bash
cd workbench
npm ci
npm run measure:capture
```

[采样脚本](measure.cjs) 运行真实 Electron 工作台，用同一个 [固定日志源](fixture/adb) 替代 ADB。每次按 30 行一组、25 毫秒间隔发送，共 1,200 行。临时副本中的逐行版本保留确认机制与历史上限，批量版本使用工作台的默认实现。按逐行、批量、批量、逐行、逐行、批量的顺序运行，得到六行 JSON。

1. 先核对 `sent`、`dropped` 和保留的首尾记录。两版都应交付 1,200 行、交付前丢弃 0 行，页面历史各淘汰 200 行。
2. 比较 `ipcBatches` 和 `previewWrites`，再看 `durationMs`、主进程和渲染进程两个定时器指标。`durationMs` 从测试触发开始采集到页面收到结束通知。
3. `frontendReadyMs` 从主进程入口代码中的计时点到页面安装事件处理器并发出 `workspace:ready`。`pageReadyMs` 从本次文档导航开始计时。渲染进程工作集在采集前后各取一次，单位是 KiB。

## 2. 用时间线追一次具体的卡顿

用 `npm start` 启动工作台，在「选择 ADB」中打开本实验的 `fixture/adb`，选择 `benchmark-device`。在 DevTools 的 Performance 面板开始记录后点击采集，再改变最低级别。查看 `capture:batch` 的页面回调、文本更新、布局与绘制在时间线上的位置。比较一次文本重写与一次实际绘制的时间。用 Memory 面板比较多个采集周期的对象保留时，记录清空和关闭窗口发生的时刻。[Chrome DevTools Performance](https://developer.chrome.com/docs/devtools/performance)

## 3. 验证真实崩溃和恢复

```bash
npm run test:capture
npm run test:diagnostics
npm run verify:recovery
npm run verify:desktop
```

[崩溃核验](verify-recovery.cjs) 只使用临时应用副本、虚拟日志行和临时 Crashpad 目录。测试触发一次真实渲染进程崩溃，提供恢复对话框的选择，检查 diagnostics、采集子进程退出和新渲染进程。还会读取 minidump 的文件头并报告大小。日志样例、诊断输出与 dump 均来自这个测试配置，测试完成即清理。[实测记录](results.md)
