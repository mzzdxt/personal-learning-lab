# 实验 05 实测记录

2026-12-04。JDK 17、AGP 8.13.2、`compileSdk=36`、`targetSdk=34`，Compose Foundation 1.11.2、RecyclerView 1.3.0。Android Emulator 36.1.9，x86_64、API 36，1080×1920。各模式 4 次 350 ms 的手势、一次 12 秒系统跟踪。用 Perfetto Trace Processor 59.1 查询。系统版本见 [设备 fingerprint](results/device.txt)。

| 模式 | App帧 / 有匹配 expected | 截止差值 P95 | App Deadline Missed | SurfaceFlinger Deadline Missed | 行准备切片 |
| --- | ---: | ---: | ---: | ---: | ---: |
| Compose 行内 | 77 / 77 | 110.461 ms | 33 | 38 | 19 |
| Compose 预处理 | 59 / 59 | 108.057 ms | 28 | 31 | 0 |
| RecyclerView 预处理 | 60 / 60 | 112.612 ms | 25 | 34 | 0 |

Compose 行内组有 19 条 `FeedRow.prepare` 切片，共 84.351 ms。预处理组在这次滚动窗口内查不到这项工作。三组的帧数、慢帧标签和尾部值仍有差异，P95 相近。不能根据单轮模拟器数据判定一种 UI 实现更快。工作线程预处理发生在开始捕获前，代价应另记到数据就绪或首屏阶段。

以 Compose 行内组 display token 79750 为例，应用帧同时带有 App Deadline Missed 和 SurfaceFlinger CPU Deadline Missed，SurfaceFlinger 对应帧也标记 CPU Deadline Missed。应用迟交和合成延迟可在同一显示帧出现。脚本里的应用 doFrame 和 RenderThread 切片给出可检查的时段，SurfaceFlinger 标签提供合成侧旁证。

[三组摘要](results/summary.tsv) · [行内切片](results/compose_inline.stages.csv) · [预处理切片](results/compose_prepared.stages.csv) · [对应显示帧](results/display-link.csv) · [复现步骤](README.md)
