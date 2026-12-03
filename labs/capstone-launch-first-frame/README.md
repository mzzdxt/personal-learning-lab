# 综合演练 · 首帧迟迟不出现

一个目录页加上副标题后，测试反馈冷启动时启动画面停留得更久。目录标题和副标题都依赖同一份初始化快照。以测试给出的入口复现，先证明新增的等待发生在哪里，再核对修复前后的画面内容、初始显示和调用次数。

## 复现与取证

使用 Android 16 测试设备或模拟器、ADB、Python 3、Perfetto Trace Processor、JDK 17 与 SDK 36。设备会安装实验 Debug APK。一次构建内提供旧路径、引入重复请求的回归路径和复用快照的修复路径。

```bash
./gradlew :app:assembleDebug
TRACE_PROCESSOR=/path/to/trace_processor ./labs/capstone-launch-first-frame/run.sh
```

脚本采集九次冷启动，轮换三种模式。前三次另存 Perfetto trace。每种模式运行前 force-stop，保存系统显示时长、服务端 PID、Binder 线程 TID 和首个可绘制内容的哈希。输出在 `out/capstone-launch-first-frame/`。

## 排查过程

1. 确认 Activity 和应用进程都处于冷启动。用 `android_startups` 和 `am start -W` 核对初始显示口径。日志中的内容标记在首次允许绘制时发出，系统的初始显示另从启动事件和 FrameTimeline 获取。
2. 以应用切片找到 `onCreate`、绑定请求与 `onServiceConnected`。绑定请求本身很短，从发出请求到连接回调还有一段等待，单独记录。回归样本的第二次读取发生在连接回调内，且位于首次允许绘制之前。
3. 用 `android_binder_txns` 把每个读取切片关联到远端 PID 和 Binder 线程。回归样本两个客户端切片均超过 360 ms，其中绝大部分是主线程的可中断睡眠状态。服务端处理区间同时落在客户端切片内。结合远端日志和同步事务，可以把这段时间归因于等待远端回复。
4. 检查首个内容帧时间范围包含 `firstContentPreDraw`，比较等待消失的跨度与内容帧的持续时间。实测中后者维持在 55–64 ms，新增的远端读发生在它之前。首次允许绘制的时刻、应用帧预测起点和系统报告显示时刻各有自己的边界。
5. 在同一启动中复用不可变目录快照，标题和副标题继续使用相同输入。用候选修复查请求次数与内容哈希，再跑相同冷启动量化总耗时。线上验收可按启动类型和机型比较 TTID，同时核对快照版本和内容错误率；若复用导致一致性异常，可回退复用改动。

本案例故意等快照就绪才提交首个内容帧。若产品改为先展示骨架，需要另外测到真实内容可用及首次交互的时间。远端 360 ms 在实验应用中由固定延迟模拟，Binder 调用、应用进程和系统首帧来自本次运行。 [Android 启动指标](https://developer.android.com/topic/performance/issues/launch-time)

[实测记录](results.md) · [学习路线](../../docs/roadmap.md)
