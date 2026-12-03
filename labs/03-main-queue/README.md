# 实验 03 · 同一条 Handler 消息的三种排队情况

在主线程用 `postAtTime()` 给一条消息设定 150 ms 后到期，分别让当前回调马上返回、计算约 400 ms、同步等待第 2 篇的远程 Binder 服务。记录消息到期与实际分发的差值，结合调度数据区分原因。

```bash
./gradlew :app:assembleDebug
labs/03-main-queue/run.sh
for scenario in idle cpu binder; do
  trace_processor query "out/03-main-queue/$scenario.perfetto-trace" \
    --query-file labs/03-main-queue/main-queue.sql
done
```

使用 JDK 17、Android SDK 36、ADB 和已解锁的 Android 设备或模拟器。脚本结束和安装实验 App，三个场景均保存独立 trace 与当前 token 的日志，输出位于 `out/03-main-queue/`。

1. 核对 `idle` 组的 `IdleHandler` 可以在延迟消息到期前运行，说明队列可以在还有未来消息时进入空闲阶段。
2. 核对 `cpu` 和 `binder` 都出现到期后的分发，且分发发生在此前回调退出之后。
3. 用主线程状态区分两种延迟。CPU 组主要处于 Running。Binder 组主要在休眠，远端日志可沿同一 token 追到服务进入、退出。
4. 如果 trace 的 Binder 事件在设备上不可获取，用应用主线程、服务端事件和进程 PID 核对可见范围，在记录中注明缺失项。

[文章](../../articles/03-main-queue.md) · [实测记录](results.md)
