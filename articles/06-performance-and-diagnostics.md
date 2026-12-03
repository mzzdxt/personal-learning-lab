# 日志窗口为什么卡，崩溃后怎么找到证据？

用户说「日志一多，窗口就不太跟手」。从 Android 的排查习惯出发，可以先问复现时做了什么、UI 线程在做什么、结果怎么量。Electron 多了一条需要定位的边界。后台可能在解码和安排投递，渲染进程可能在重建预览，或者两边之间有消息在等。先找一个每次相同的输入，把这些成本分别量出来。[Android Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview) · [Electron 性能指南](https://www.electronjs.org/docs/latest/tutorial/performance)

## 先对账，再解释图上的波动

实验用一个外部程序替代测试设备。它走同一套选择 ADB、设备枚举、子进程、字节流、IPC 和界面逻辑，在约一秒里按固定节奏输出 1,200 行。只在临时副本里修改投递策略。基线一次发一行并等待确认，工作台策略约每 24 毫秒合并一批，每批最多 200 行。每个版本运行三次，使用各自的临时应用数据目录。[配套实验](../labs/06-performance-and-diagnostics/README.md)

先核对输入、交付、丢弃和历史淘汰。如果某次输入更少或悄悄丢了行，那次的完成时间就需要用另一组证据解释。在这组实验里，两版都交付了 1,200 行，交付前丢弃 0 行，渲染历史各淘汰 200 行。逐行版每轮发送 1,200 个批次，工作台版每轮发送 28 批。每次收到批次都会重写一次预览文本。一次聚合同时减少主进程的发送次数和渲染进程的文本更新次数。[实测数字与口径](../labs/06-performance-and-diagnostics/results.md)

接着问这次测量究竟能说明什么。

| 测量 | 它回答的问题 | 下一步怎么追 |
| --- | --- | --- |
| `window.ready` | 从主进程入口的计时点到页面装好事件处理器并通知主进程需要多久？ | 按设置读取、创建窗体和页面初始化切分。需要看首次绘制时，再采集渲染时间线。 |
| 主进程 `monitorEventLoopDelay` | 10 毫秒采样下，主进程事件循环能多及时地处理定时器？ | 主进程出现长尾时，查 IPC 处理、同步 I/O 和 CPU 热点。 |
| 渲染进程的 16 毫秒定时器、预览更新次数 | 页面计时器有多常延后，预览文本重写了多少次？ | 用 DevTools Performance 找实际交互与长任务，区分脚本、布局和绘制。 |
| 渲染进程 `workingSetSize` | 采集前后，各用了多少进程驻留内存？ | 重复采集、清空和关窗并观察趋势。追对象保留用堆快照，追进程内存用系统进程指标。 |

定时器数字要看口径。主进程记录 `monitorEventLoopDelay` 的 p95，渲染进程记录实际间隔超过 16 毫秒的部分。两者用于各自的基线对照。渲染文本更新次数是界面工作量的证据，帧耗时和用户输入延迟还需要相应的时间线。工作集是两个取样点的进程内存，查增长应记录更多时间点，并在多轮后检查内存是否回落。[Node.js 性能测量](https://nodejs.org/api/perf_hooks.html) · [Electron 进程内存](https://www.electronjs.org/docs/latest/api/structures/memory-info) · [DevTools Performance](https://developer.chrome.com/docs/devtools/performance)

## 崩溃时先确定哪个进程退出

当窗口突然失去内容时，先确认主进程是否还在，再看 `render-process-gone` 的原因与退出码。如果应用仍在，窗口可以提供重新加载或关闭的选择。此时旧采集应随渲染退出而清理。重新加载会从原文打开一个新页面，先前仅存在渲染进程里的编辑和采集状态随旧进程一起结束。这和 Android 遇到界面重建时回头确认状态存在哪里的思路相通。[WebContents 进程事件](https://www.electronjs.org/docs/latest/api/web-contents#event-render-process-gone) · [Android 界面状态](https://developer.android.com/topic/libraries/architecture/saving-states)

工作台在用户数据目录写有界的 `diagnostics.jsonl`。少量事件足以串起 `app.ready`、`window.ready`、采集启动和渲染退出。每条有版本、架构、主进程 PID，窗口事件另有窗口编号。采集只记录本机子进程 PID 和结束状态。写入器从允许字段取值，输入文本、设备序列号、文件路径和原始错误详情留在各自的操作上下文。文件按 128 KiB 轮换，保留当前文件和上一份。[本地诊断实现](../workbench/diagnostics.cjs)

如果主进程自身退出，就从下一次启动可读的本地事件或外部崩溃报告还原上下文。JavaScript 异常可以看相应进程的堆栈，原生崩溃可以用 minidump 配合与该二进制匹配的符号文件。实验只在临时应用中打开 Crashpad，文件留在临时目录。真实产品要把这类可能含进程内存的数据当成独立的诊断材料来管理访问与保留期限。[Electron 崩溃报告](https://www.electronjs.org/docs/latest/tutorial/crash-reporting)

## 把常见故障留成回归测试

逐字节拆行和暂缓确认的测试负责验证管道边界，诊断单元测试检查字段清理与轮换。窗口级回归用受控日志流启动采集，然后由测试让渲染进程崩溃，核对旧子进程退出、主进程与窗口保持原来的编号、恢复后的渲染进程换了 PID。这个测试可以和正常的多窗口、导出及设置迁移验收一起通过。后续改动如果只让按钮看起来恢复了，旧采集还在跑，回归测试会在 PID 检查处指出问题。[实验与核验](../labs/06-performance-and-diagnostics/README.md)

下一篇从已经打包的二进制起步，继续核对系统启动环境、旧设置、升级和回退。[第 7 篇](07-build-release-and-rollback.md)
