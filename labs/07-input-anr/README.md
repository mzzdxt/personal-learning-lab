# 实验 07 · 复现输入 ANR 并复测调用线程

三组实验都从同一诊断页面触发。第一组让主线程等待工作线程持有的 monitor；第二组从主线程发起同步 Binder，目标进程等 9.5 秒；第三组保持同一远端延迟，但在工作线程发起 Binder。每次同样在阻塞开始后向窗口注入触摸。

```bash
./gradlew :app:assembleDebug
labs/07-input-anr/run.sh
```

此实验会让测试 App 故意无响应，请使用专用、可丢弃的 userdebug Android 模拟器。脚本要求设备已解锁，使用 JDK 17、Android SDK 36、ADB、Python 3 和 Perfetto Trace Processor。可设 `TRACE_PROCESSOR`、`ANDROID_SERIAL`。为了读取同一 PID 的系统 ANR 栈，脚本临时使用 `adb root`，退出时恢复先前 adbd 的启动身份。仅将实验进程的主线程和相关证据摘录入库。

在 `out/07-input-anr/` 用 `am_anr` 确认输入超时，用主栈判断等待类型，再用 `anr.sql` 复核线程状态。 `binder-path.sql` 把同步交易联结到测量切片，确认调用线程与服务端线程。工作线程组必须在远端返回之前接收输入，并在同一 PID 的观测窗口内没有输入 ANR。不要用其他进程或其他采样时间的栈解释本次实验。

[文章](../../articles/07-input-anr.md) · [实测](results.md)
