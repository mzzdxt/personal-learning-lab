# 实验 01 · 从启动请求到首帧

用一份小 App 对照冷启动、已有任务回前台，以及 Activity 主线程多等 250 ms 的冷启动。源码讨论采用 Android 16 AOSP；设备侧结果按记录中的 API 级别和 fingerprint 解释。

## 运行

需要 JDK 17、Android SDK 36、ADB 和 API 31 及以上的目标设备。多设备连接时设置 `ANDROID_SERIAL`。请让屏幕保持解锁，并结束其他性能测试任务。脚本仅安装和结束实验包 `dev.learninglab.framework`，第二组用 Home 把任务移到后台。

```bash
./gradlew :app:assembleDebug
labs/01-launch-to-first-frame/run.sh
```

脚本用设备自带 Perfetto 记录三个独立的 6 秒 trace，默认把产物写入 `out/01-launch-to-first-frame/`。每组有一份系统启动输出、PID、过滤后的日志和二进制 trace；`device.txt` 记录系统版本。如果采集命令返回错误，检查同组的 `*.perfetto.log`。

在 [Perfetto 界面](https://ui.perfetto.dev/) 打开 trace，找到实验包的主线程和 Android App Startups 轨道，或用 Trace Processor 导出读数。[Trace Processor 安装](https://perfetto.dev/docs/analysis/trace-processor)

```bash
for scenario in cold process_alive delayed_cold; do
  trace_processor query "out/01-launch-to-first-frame/$scenario.perfetto-trace" \
    --query-file labs/01-launch-to-first-frame/startup.sql
done
```

## 验收

1. `cold` 和 `delayed_cold` 具有不同 PID，能在日志与 trace 中找出 Application、Activity 创建和恢复。
2. `process_alive` 保留第一组 PID。检查它是把任务移到前台还是在原进程内创建新 Activity，以实际 shell 输出和回调为准。
3. `delayed_cold` 的 `controlledDelay` 落在 Activity 创建切片内。比较系统启动耗时和局部切片时，写清各自测量的区间。
4. 如果系统版本或 trace 数据源缺少 startup 行，保留启动命令、PID、应用切片和实际缺失项。含调度信息的原始文件保存在本地输出目录。

[文章](../../articles/01-launch-to-first-frame.md) · [实测记录](results.md)
