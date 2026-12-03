# 实验 02 · 对照本地与远程 AIDL 调用

同一个 AIDL Stub 在应用进程和 `:binder` 进程各跑一份。服务模拟 400 ms 的工作量，客户端从后台单线程发起调用。同步模式读取返回值，`oneway` 模式通过回调记录工作完成。两边用同一个设备的 `elapsedRealtimeNanos()`，按 token 关联事件。

```bash
./gradlew :app:assembleDebug
labs/02-binder-calls/run.sh
```

需要 JDK 17、Android SDK 36、ADB、Python 3 和已解锁的设备。脚本只结束和安装实验 App，四组各从一次新启动开始。默认输出位于 `out/02-binder-calls/`，包含设备 fingerprint、启动结果、逐事件日志和计算后的 TSV。

| 组别 | 预期线程 | 预期完成顺序 |
| --- | --- | --- |
| 同进程同步 | 服务逻辑与客户端调用在同一线程 | 服务完成，随后返回 |
| 跨进程同步 | 服务逻辑在目标进程的 Binder 线程 | 服务完成，随后返回 |
| 跨进程 `oneway` | 服务逻辑在目标进程的 Binder 线程 | 客户端返回，稍后服务完成并回调 |
| 同进程 `oneway` | 服务逻辑与客户端调用在同一线程 | 服务完成并回调，随后返回 |

`onBind()` 与默认 `ServiceConnection` 回调的线程也会记录。四组脚本通过后，再在 Android Studio 的 APK Analyzer 或构建输出里看生成的 `ILatencyProbe.Stub.asInterface()`，用本地接口短路解释第四组。跨进程 `oneway` 的相对时序是本受控负载下的观测；进程调度高度拥挤时，客户端被挂起可能影响日志的先后。
