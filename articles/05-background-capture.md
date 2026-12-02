# 一行 Logcat 怎样到达窗口，关闭后谁来收尾？

在终端运行 `adb logcat` 时，程序会一行一行显示日志。把这条命令接进 Electron 后，主进程收到的是一块块字节。块边界可能落在一个汉字中间，也可能一口气带来几十行。页面还会重载，设备也可能断开。要让这个功能经得起反复操作，得从启动子进程开始，跟到最后一批日志和进程退出。[实验步骤](../labs/05-background-capture/README.md) · [Android Logcat](https://developer.android.com/tools/logcat)

## 先确定采集目标

Android 开发时，`adb devices -l` 常用于确认手机或模拟器是否在线。工作台从原生文件选择器得到 `adb` 的绝对路径，再调用同一条命令，区分 `device`、`offline`、`unauthorized` 和 `no permissions`。只有 `device` 可以开始采集。用户明确选择序列号，主进程会在启动前复查，因为列表显示后设备仍可能断开。文件名和可执行检查帮助判断路径是否可用，ADB 应来自用户安装的 SDK。[设备枚举代码](../workbench/adb.cjs) · [Android Debug Bridge](https://developer.android.com/tools/adb)

枚举有超时，适合用 `execFile` 等待一个最终结果。Logcat 要持续输出，工作台用 `spawn` 取得子进程和输出流，把可执行路径和参数分别传入。等价命令是 `adb -s SERIAL logcat -v brief -T 1`。`SERIAL` 始终来自刚检查过的设备列表，`brief` 让每行带有 `I/` 或 `E/` 这类级别前缀。`-T 1` 从近期日志开始，然后继续接收。[采集代码](../workbench/logcat.cjs) · [Node.js 子进程](https://nodejs.org/api/child_process.html)

```text
Android 日志缓冲区
    ↓ ADB 连接
桌面 adb logcat 子进程
    ├─ stdout 字节 → UTF-8 解码 → 按行组装 → 有界队列 → IPC 批次
    └─ stderr → 保留末尾的诊断信息                            ↓
                                                     页面历史与筛选
                                                       ↓       ↓
                                                     更新界面  发送 ACK
```

## 先解码字符，再按换行组记录

把每个数据块独立转成字符串时，正好跨块的 UTF-8 字符可能变成替换字符。工作台使用同一个 `StringDecoder` 处理连续缓冲区，让它保留未完成的字节。解码后的文本再按 `\n` 处理，将不完整的一行留到下一次。收到 `close` 后清空解码器，最后一行即使没有换行也能送出。固定测试逐字节输入 `中文🙂`、CRLF、空行和尾部半行；超长行保留前缀并标记截断，后续行仍能正常解码。[解码实现](../workbench/logcat.cjs) · [Node.js StringDecoder](https://nodejs.org/api/string_decoder.html)

这个区分在 Android 的字节流里同样常见。读到多少字节由 IO 决定，一份业务记录何时结束由格式决定。程序通常要分别照顾这两个边界。

## 用确认控制在途批次，用上限限制等待队列

每来一行就跨一次进程，消息和重绘会跟着日志速率一起增长。工作台以约 24 毫秒为合并间隔，每批最多 200 行。同一时间只允许一个已发送、未确认的批次。渲染进程更新完历史和预览，才用批次 ID 回 ACK。主进程收到匹配 ID 后再安排下一批。等待队列保存最多 2,000 行，满时淘汰一批旧的等待行，并把丢弃数随下一批交给页面。[投递实现](../workbench/log-delivery.cjs)

页面另有自己的历史上限，每个窗口最多保留 1,000 行或 500,000 个 UTF-16 代码单元。历史到上限会淘汰已交付的旧记录。这里要区分两类数字。交付前丢弃表示页面没收到，历史淘汰表示曾经收到但当前记录已从窗口移除。固定试验先暂缓首批 ACK，再累计输入 2,800 行。待收尾完成，共交付 2,200 行，丢弃 600 行。要做完整归档，应另设计磁盘写入和溢出处理，让解码、持久化和界面预览各自有可见的处理结果。[固定输入核验](../labs/05-background-capture/capture.test.cjs)

## 用窗口拥有采集，用子进程退出证明收尾

Kotlin 协程里，作用域可以说明谁有权取消任务。这里可以沿用「先找拥有者」的习惯。一个窗口持有一个采集控制器，控制器先占住启动位置，再检查设备。这样即使第一个设备检查尚未返回，第二次开始也会被拒绝。取消时要处理两种资源。枚举期间中止 `execFile`，Logcat 已启动就结束这个具体子进程并等待 `close`。点击停止时先发 `SIGTERM`，超过 1.2 秒仍未从 `close` 收尾就发 `SIGKILL`。页面重载、渲染进程退出或窗口关闭时，作废旧页面的投递队列并结束其子进程。[会话控制](../workbench/capture.cjs) · [IPC 与窗口生命周期](../workbench/capture-ipc.cjs)

收尾结果等最后一批 ACK 再通知正常停止或连接中断。界面重新进入可操作状态后，可以刷新设备并开始新一轮。拿到 PID 时，ADB 客户端已经启动，连接还可能处于建立过程中。断线实验先等窗口收到来自目标设备的标记，再断开连接。实验单独记录重载、断线、停止和关窗四次的实际 PID，再核对旧 PID 全部退出。上一章的导出快照也用真实日志再验了一遍。保存等待期间还有新行到达，写出的文件仍对应点击时的筛选结果。[实测记录](../labs/05-background-capture/results.md)

## 哪类后台工作适合放在哪里？

| 场景 | 优先考虑 |
| --- | --- |
| 运行现成的 SDK 工具并消费输出 | 用外部子进程。本例是 ADB，有独立 PID、标准流和退出状态。 |
| 大量 CPU 密集的 JavaScript 计算 | 对照 `worker_threads` 或浏览器 Worker，先量化分发、复制和计算成本。 |
| 独立的 Electron 后台 Node 进程 | 用 `utilityProcess`，明确消息接口、启动成本和故障恢复。 |
| 必须调用现成的本地库或系统接口 | 考虑 Node 原生扩展，并把架构、ABI、构建和发行纳入判断。 |

先在真实负载下量出瓶颈，再决定拆进线程、进程还是原生库。本篇把流、队列和生命周期跑通。下一篇会用相同的输入观察批量投递之后，事件循环、IPC 和页面更新各有哪些变化。[Node.js Worker](https://nodejs.org/api/worker_threads.html) · [Electron UtilityProcess](https://www.electronjs.org/docs/latest/api/utility-process) · [第 6 篇](06-performance-and-diagnostics.md)
