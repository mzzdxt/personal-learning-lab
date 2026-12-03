# 实验 07 实测记录

2026-12-04。专用 Pixel 2 配置 API 36 x86_64 Android Emulator 36.1.9，`userdebug`，`compileSdk=36`、`targetSdk=34`，JDK 17，Perfetto Trace Processor 59.1。镜像版本见 [设备记录](results/device.txt)。每次在业务开始阻塞后注入相同屏幕中心触摸。

| 场景 | 等待线程 | 切片墙钟 | 系统结果 |
| --- | --- | ---: | --- |
| 主线程等 monitor | PID/TID 12948/12948 | 9496.122 ms | 输入等待 5001 ms，报告 ANR |
| 主线程等同步 Binder | 13083/13083 | 9505.908 ms | 输入等待 5001 ms，报告 ANR |
| 工作线程等同步 Binder | 13175/13260 | 9507.873 ms | 主线程在远端返回之前收到了输入，观测窗口内该 PID 无 ANR |

lock 栈显示 main 等待由 JVM thread 20 持有的 monitor；同进程 `HoldMonitor` marker 落在系统 TID 12993，覆盖约 9501.671 ms。持有线程的独立栈采样较晚，相关状态以等待者栈和同时间线的 marker 互证。binder 栈有 `BinderProxy.transactNative`，Perfetto 通过同步交易从 13083/13083 追到 13109/13120，交易跨度 9505.076 ms。修复组的相同远端等待仍存在，调用 TID 改为 13260；主线程 TID 13175 在 8103121 ms 收到触摸，工作线程直到 8109402 ms 才返回。

这些样本用于复现实验条件划定的输入 ANR 类型。真机阈值和采集时机可能不同。锁组和 Binder 组在超时后仍恢复并收到输入，ANR 判定与进程是否立即被杀是两件事。

另用完整脚本重新运行了一轮，设备再次确认锁与同步 Binder 组发生输入 ANR、工作线程组在远端回复前接收输入。[独立复测](results/retest.txt)

[锁超时](results/lock.system.log) · [锁主栈](results/lock.main-stack.txt) · [Binder 主栈](results/binder.main-stack.txt) · [Binder 调用路径](results/binder.binder.csv) · [修复组事件](results/worker.events.log)
