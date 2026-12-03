# 实验 04 · 多窗口、导出与设置迁移

在日志工作台打开 UTF-8 文本，编辑、筛选并导出一份快照。检查两个窗口是否各自保存编辑状态，并核对取消、文件替换失败与设置迁移。[对应文章](../../articles/04-desktop-state-and-files.md)

## 1. 用键盘打开和编辑日志

从仓库根目录进入工作台，使用 Node.js 22.12 或更新版本运行：

```bash
cd workbench
npm ci
npm start -- ../labs/04-desktop-data/example.log
```

1. 用 Tab 和 Enter 操作「打开日志…」，或从原生「文件」菜单打开第二份测试日志。`Cmd+O`（macOS）或 `Ctrl+O`（Windows/Linux）也走该菜单。第二份文件应在新窗口打开。
2. 回到第一个窗口，在「日志文本」里追加 `E/Reader: 测试导出`，将最低级别设为 Warn。应该只看到 Warn 和 Error 两类行。两个窗口的编辑区应各自保持内容。
3. 用 Tab 和 Enter 触发「导出筛选结果…」。也可以在当前窗口使用 `Cmd+Shift+S` / `Ctrl+Shift+S`。选一个新文件，核对保存内容与预览。再导出一次后取消，已导出的文件应保持原样。

## 2. 核对点击时快照和设置恢复

仍在工作台目录运行：

```bash
npm run verify:desktop
```

[核验脚本](verify.cjs) 在临时用户目录启动真实窗口。它提供选择器的返回值，在保存对话框等待期间模拟一行日志到达，并逐字比较写入结果。它还把现有目录当作导出目标，制造一次替换错误，检查目录中的原文件、当前编辑内容和偏好设置。脚本会预先写入 v1 和未知版本配置，分别验证迁移、重启恢复和保留原文件。最后启动第二个命令行进程，检查它打开的日志是否被交给已有应用。

第 4 篇的历史验证用 v2 设置。工作台进入第 7 篇后，复跑此实验会把 v1 迁移到当前 v3，并保留导出目录。[第 7 篇的设置迁移](../../articles/07-build-release-and-rollback.md)

在 DevTools 的 Accessibility 面板可以手动查看编辑区和操作按钮的可访问名称。自动核验通过 Chromium 无障碍树检查标签和状态区域，并用键盘事件触发打开、编辑和导出。[Electron 无障碍](https://www.electronjs.org/docs/latest/tutorial/accessibility)

## 3. 在 macOS 应用包核对系统文件入口

从工作台目录运行。打包脚本会给实验用 `.app` 合入[文档类型声明](document-types.plist)。

```bash
npm run build:release
version=$(node -p 'require("./package.json").version')
arch=$(node -p 'process.arch')
npm run verify:desktop -- "out/releases/$version/darwin-$arch/Android Log Workbench-darwin-$arch/Android Log Workbench.app"
```

这个入口用 macOS Launch Services 向应用包交付测试文件，再核对已有应用进程是否创建了相应的新窗口。也可以在 Finder 中对测试文件选择「打开方式」，显式选择这份应用包，观察同一流程。[实测记录](results.md)
