# 综合演练 · 接手一次丢失采集预览的故障

> 保存前，我停止了采集。ADB 被工具更新挪走后，我点了一次「开始采集」，窗口报错，同时上一份还能导出的日志消失了。重新指定 ADB 之后可以采集新的日志。

接手工作台 v0.2.0 和这份报告。交付要求是同一个窗口在重启采集失败后还能查看、筛选和导出上一份日志。下一次成功收到批次时，新日志要接替旧内容和统计。要能把修复安装到已有用户配置上，也要验证回退能继续使用该配置与原有导出文件。[第 7 篇双版本演练](../07-release/README.md)

## 先复现并收集证据

在有桌面会话的 macOS 上运行，用已授权的 Android 设备或模拟器以及可用的 ADB。这些步骤用该设备写入少量带实验标记的日志。工作台通过一个临时的 ADB 链接调用实际工具，复现时只移动这条链接，设备的 SDK 保持原样。

在仓库根目录准备 v0.2.0 产物。以下命令会从第 7 篇的 Git 提交提取源码。

```bash
npm ci --prefix workbench
old=$(mktemp -d)
git archive 092c804 workbench | tar -xf - -C "$old"
arch=$(node -p 'process.arch')
npm --prefix workbench run build:release -- darwin "$arch" "$old/workbench"
```

先用 `adb devices -l` 查序列号。以下命令用实际 ADB 绝对路径和序列号替换示例值。只传 v0.2.0 清单时，脚本走旧版验证并自动判断旧版是否复现故障。

```bash
node labs/09-capstone/verify.cjs /absolute/path/to/adb SERIAL \
  "workbench/out/releases/0.2.0/darwin-$arch/release.json"
```

复盘时画出从按钮到 ADB 的调用链，写明哪一级拥有预览，哪一级能调用外部进程。核对诊断日志中成功启动了几次，错误时有没有产生新的 `capture.started`。沿用 Android 中检查启动失败后原界面数据如何变化的思路，再追踪 Electron 的 IPC、子进程启动和主进程投递的事件顺序。保留运行时版本、系统、时间点和失败现象即可，真实用户日志与路径留在本地。[运行模型](../../articles/02-process-model-and-ipc.md) · [生产诊断](../../articles/06-performance-and-diagnostics.md)

## 修复、打包、验证

旧版在点击开始时清空 `history`、字符数和计数器。此时尚未通过主进程的 ADB 路径及设备检查。修复把替换点移到新任务的第一个批次。失败或无数据时，旧预览仍可查看与导出，统计标记为「上次采集」。第一批到达时，在处理同一个回调的过程中一起替换行和计数。主进程会等最后一批被确认后才发送旧任务结束，下一次开始由现有的任务状态和交付队列约束。这样可以继续使用已有的窗口退出清理、来源验证和日志筛选。[实现](../../workbench/capture-ui.js) · [批次交付](../../workbench/log-delivery.cjs)

再打当前修复版，并在同一次演练传入两份清单。当前工作台 v0.2.1 沿用设置 v3。

```bash
npm --prefix workbench run build:release -- darwin "$arch"
node labs/09-capstone/verify.cjs /absolute/path/to/adb SERIAL \
  "workbench/out/releases/0.2.0/darwin-$arch/release.json" \
  "workbench/out/releases/0.2.1/darwin-$arch/release.json"
```

脚本使用临时安装位置和同一份用户数据。先运行旧版复现，再安装修复版。修复版保留并完整导出失败前的预览，恢复 ADB 后收到新批次并替换预览。然后切换回旧版，核对设置、历史导出文件和导出默认位置。回退后的旧版仍包含用户报告中的缺陷，发布决策应把这一点和它能恢复的其他行为一道记录。[实测记录](results.md)

## 把交付证据整理成评审材料

| 评审项 | 能交代清楚的证据 |
| --- | --- |
| 运行结构与安全 | 画出渲染器、桥接、主进程、ADB 和设备的关系。指出文件由谁选择、允许哪个页面请求、结束时由谁关闭子进程。用一次失败跟踪说明状态实际改在了哪里。 |
| 工程修复 | 旧版能复现。新版同样看到启动错误并保留旧预览，能导出当时的精确字节。下一次有效数据到达后切换统计和预览。补查取消、断线、关闭与重载。 |
| 性能和发布 | 记录运行环境、归档清单、安装后烟测、版本切换与数据恢复证据。明确哪些目标待原生验证，以及何时暂停扩大放量。 |
| 架构取舍 | 说明把修复放在界面还是切换宿主会带来哪些具体改动。用现有证据写出当前选择与重审条件，能说明下一项实验怎样改变决定。 |

做变体时可选择「加一项导出前的日志筛选」或「设备断线后允许重连」。沿着同一份评审表复跑相关失败用例，为改动留下独立的验收证据。[选型实验](../08-framework-choice/README.md)
