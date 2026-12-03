# Electron 桌面开发

面向有 Android/Kotlin 经验、第一次接触 Electron 的开发者。从 Electron 是什么和第一个桌面窗口开始，逐步学习进程间通信、安全设计、性能排障和多平台交付，最后用原生与跨平台方案的对照练习技术选型。

[从零到专家的 Electron 开发路线图](docs/roadmap.md)

## 已完成的文章与实验

| 文章 | 配套实验 |
| --- | --- |
| [01 · Electron 是什么？一张网页怎样进入桌面窗口？](articles/01-what-is-electron.md) | [从空目录打开第一个窗口](labs/01-first-window/README.md) |
| [02 · 点了「打开文件」，哪段代码去找操作系统？](articles/02-process-model-and-ipc.md) | [追踪一次文件选择请求](labs/02-file-picker/README.md) |
| [03 · 同一个应用里，哪些页面可以读本地文件？](articles/03-trust-boundary.md) | [隔离日志工作区与文档预览](labs/03-trust-boundary/README.md) |
| [04 · 点下导出后，继续编辑会改变导出的文件吗？](articles/04-desktop-state-and-files.md) | [用日志工作台验证多窗口、导出与设置迁移](labs/04-desktop-data/README.md) |
| [05 · 一行 Logcat 怎样到达窗口，关闭后谁来收尾？](articles/05-background-capture.md) | [验证真实 Logcat、批量投递与子进程退出](labs/05-background-capture/README.md) |
| [06 · 日志窗口为什么卡，崩溃后怎么找到证据？](articles/06-performance-and-diagnostics.md) | [测量日志投递并验证渲染进程恢复](labs/06-performance-and-diagnostics/README.md) |
| [07 · 打包后找不到 ADB，升级和回退怎么验？](articles/07-build-release-and-rollback.md) | [打包、安装和双版本恢复演练](labs/07-release/README.md) |
| [08 · 同一个桌面需求，什么时候选 Electron，什么时候选原生？](articles/08-choosing-a-desktop-stack.md) | [比较三种桌面实现并写出选型记录](labs/08-framework-choice/README.md) |

[综合演练 · 复现并修复采集故障，从旧版到发布和回退](labs/09-capstone/README.md) · [实测记录](labs/09-capstone/results.md)

## 运行日志工作台

使用 Node.js 22.12 或更新版本。在仓库根目录运行：

```bash
cd workbench
npm ci
npm start -- ../labs/04-desktop-data/example.log
```

实时采集需要 Android SDK Platform-Tools 和一台已授权设备或模拟器。在「实时 Logcat」区域选择 ADB、指定设备并开始采集。[实时采集实验](labs/05-background-capture/README.md)
