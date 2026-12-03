# 10 · 对照轮询与批量后台刷新

用 Android 16 测试设备、ADB、Python 3、JDK 17、SDK 36。脚本通过 ADB reverse 连接主机固定 HTTP 服务。每组先启动实验页，再返回桌面并切到非交互态，采集后唤醒设备。使用专用测试设备，确保设备已解锁、允许后台联网且 TCP 18610 没有被占用。

```bash
./gradlew :app:assembleDebug
./labs/10-background-refresh/run.sh out/10-background-refresh-ab
REFRESH_FIRST=batch ./labs/10-background-refresh/run.sh out/10-background-refresh-ba
```

实验为四条逻辑更新分别设定 7、10、13、16 秒的最早处理时间。轮询为每条内容注册一个 JobScheduler 作业，批量在最后一个更新时间注册一个作业。每个作业有相同的网络约束及三秒的 override_deadline 偏移。实际调度以设备日志为准，节电政策和运行配额可使任务更晚。实验用秒级调度观察因果，生产周期刷新应按业务需求选择 API 和间隔。

脚本保存服务端请求记录、App 和 JobScheduler 日志、PowerManager 状态与锁操作、BatteryStats、PowerStats。比较任务完成数、HTTP 次数、总有效字节和内容过期时长。PowerManager 在该设备保留作业锁历史时，按两次快照的历史差集计数；历史不可用时会显示 `unavailable`。两组必须取回相同内容，且系统记录正常 `jobFinished`。

若具备支持 rail 的物理设备，可用 Power Profiler 或 Perfetto 的 `android.power` power rails 采集配置，另测能量差并记录硬件、电量和网络。用跑同一场景的空载窗口检查其他活动噪声。该步骤需要目标设备，可和 ADB 转发验证分开，用受控的真实网络端点采样。 [Perfetto Power Rails 配置](https://perfetto.dev/docs/data-sources/battery-counters)

[实测记录](results.md) · [对应文章](../../articles/10-background-refresh.md)
