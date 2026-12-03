# 实验 06 · 观察进程重要性、退出原因与状态恢复

实验 Activity 只绑定本项目的独立进程 Service。脚本对照前台及 Home 后的 `dumpsys activity oom`，并记录主进程、远端绑定和 Activity 的 PID、task、保存状态。随后用同一入口回到原任务，与 `ApplicationExitInfo` 历史中的目标 PID 对照。

```bash
./gradlew :app:assembleDebug
labs/06-process-reclaim/run.sh shell
```

shell 组适合日常验证。ADB 只请求结束实验包的后台进程。设备需要已解锁，且能执行 `am kill`。保留应用返回前后的日志。多个设备时设置 `ANDROID_SERIAL`。

```bash
PRESSURE_MIB=1200 labs/06-process-reclaim/run.sh pressure
```

仅在可丢弃的专用 userdebug Android 模拟器执行压力组。该组施加系统内存压力，别的模拟器应用也可能被回收。脚本检查设备类型，使用 NDK 27.0.12077973（可通过 `ANDROID_NDK_HOME` 指定）编译并临时推送分配器。默认逐段写入 1200 MiB 上限，每次运行结束释放内存。约 2 GiB 的本次模拟器采用该值，环境不同应从较低上限开始。设备可能保留目标进程；脚本会保留日志并报出未触发。核对对应 PID 的低内存退出原因或 lmkd 记录，再声明复现了回收。输出放在 `out/06-process-reclaim/`。

[文章](../../articles/06-process-reclaim.md) · [实测记录](results.md)
