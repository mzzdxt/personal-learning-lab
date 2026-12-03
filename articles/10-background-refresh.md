# 10 · 后台刷新为什么可能更耗电？

信息流后台有四条待更新内容。分四次轮询可缩短早到内容的等待，也会增加调度、网络和活跃区间。一次批量刷新减少工作启动次数，但会把部分内容的就绪时间推迟。判断收益需要同时量相同内容是否完成、何时完成，以及设备用什么成本完成。

## 先保留能验证的指标

用同一数据和网络路径，记录每次任务开始、结束、实际 HTTP 请求、有效载荷和内容就绪时间。分开看系统进程的调度、作业分配的 partial WakeLock，以及实际唤醒休眠硬件的事件。系统可以在已醒时执行一个作业，也能把分开调度的任务集中执行，所以不能用作业数换算设备唤醒数。若要调查内核唤醒，在设备具备相关事件和权限时采集 suspend/resume 与 wakeup source，并与作业按时间对齐。

实验两轮每轮都取回相同的四条内容和 28 字节正文。轮询有四次作业和四次 HTTP 请求，批量各一次。PowerManager 日志中的作业锁获取从八条降到两条；这包含了 JobScheduler 内部的锁操作。批量的第一条内容在该实验中约晚 16–23 s，因此需要让业务确认新鲜度和后台刷新时限。

## 在目标设备量系统成本

如果刷新可以延后，使用 WorkManager 的网络、电池或充电约束，合并同一刷新窗口能一起完成的工作。若服务端支持批量更新和增量游标，检查重试是否仍覆盖同一批内容。生产中的渠道、网络、待机和充电状态都会影响延迟。对齐刷新完成率、延迟分布和重试次数再比较收益。 [任务调度与电池优化](https://developer.android.com/topic/performance/background-work/background-tasks/optimize-battery) · [批量网络请求](https://developer.android.com/develop/connectivity/minimize-effect-regular-updates)

支持 Power Rails 的真机可以在同样的屏幕、网络、供电、温度和背景活动条件下多轮采样。选择相关 rail 的累计能量，比较每组开始与结束的差值，并与空载窗口和完成内容量对照。rail 是设备级数据，模拟器的 ADB 转发不经过真实蜂窝链路，本实验的作业锁计数只用于核对调度行为。 [Power Profiler](https://developer.android.com/studio/profile/power-profiler) · [Perfetto 功耗数据](https://perfetto.dev/docs/data-sources/battery-counters)

[复现实验](../labs/10-background-refresh/README.md) · [本次实测](../labs/10-background-refresh/results.md)
