# 实验 04 · 从设备进程树定位 init、Zygote、system_server 与应用

在已经启动的设备上两次冷启动实验 APK。保存启动前后的精简进程树，核对 `am_proc_start` 事件、ABI 和系统服务注册状态。实验只结束目标 App 的进程。

```bash
./gradlew :app:assembleDebug
labs/04-zygote-and-system-server/run.sh
```

使用 JDK 17、Android SDK 36、ADB 和 Python 3。已启动且解锁的设备即可，多目标时设置 `ANDROID_SERIAL`。脚本把系统属性、Binder 服务查询、三次进程快照以及两次启动输出写入 `out/04-zygote-and-system-server/`。

## 验收

1. 启动前能从 PID 1、PPID 和进程名找到 Zygote 与 `system_server`。两次冷启动期间记录到相同的 `system_server` PID。
2. 核对两次 App PID 不同，并注明当前系统选择的 Zygote 类型。用父进程字段说明系统进程与应用进程在本次设备上的谱系。
3. 检查 `activity`、`activity_task` 和 `window` 已注册。尝试用过滤后的 `am_proc_start` 记录核对 App PID；事件缓冲没有该条记录时，保留快照并说明缺失。
4. 沿固定标签源码找出 `init` 如何声明 Zygote、`ZygoteInit` 如何创建系统进程、服务端怎样请求应用进程，以及 `ActivityThread.main()` 所在的分支。进程快照只能看到实验时的拓扑，推导启动先后还需源码或更早的开机 trace。

[文章](../../articles/04-zygote-and-system-server.md) · [实测记录](results.md)
