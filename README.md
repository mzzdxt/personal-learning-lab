# 从 Android 应用开发到性能优化

面向已经做过 Android 应用的开发者。用同一个 Kotlin 信息流项目训练测量、归因、修复、复测、线上监控和回归治理。

[完整学习路线与验收标准](docs/roadmap.md)

| 笔记 | 配套实验 |
| --- | --- |
| [01 · “变慢了”怎么量？](articles/01-measure-a-baseline.md) | [建立启动与滚动的 Macrobenchmark 基线](labs/01-measure-a-baseline/README.md) |
| [02 · 这段时间花在哪了？](articles/02-read-a-system-trace.md) | [用线程状态分辨 UI 延迟](labs/02-read-a-system-trace/README.md) |
| [03 · 首页为什么迟迟不可用？](articles/03-first-frame-and-content-ready.md) | [分开测首帧、内容就绪与首次操作](labs/03-first-frame-and-content-ready/README.md) |
| [04 · Baseline Profile、Startup Profile 和 R8 各改变了什么？](articles/04-profiles-and-r8.md) | [把编译、DEX 布局与构建优化拆开](labs/04-profiles-and-r8/README.md) |
| [05 · 同样是滚动卡顿，瓶颈在哪一环？](articles/05-frame-timeline.md) | [对照 Compose 与 RecyclerView 的帧时间线](labs/05-frame-timeline/README.md) |
| [06 · 页面越用越占内存，原因是什么？](articles/06-memory-evidence.md) | [对照保留对象、分配量与 Bitmap 缓存](labs/06-memory-evidence/README.md) |
| [07 · 点击无响应，怎样从一条 ANR 找到等待源？](articles/07-input-anr.md) | [复现锁与同步 Binder 引发的输入超时](labs/07-input-anr/README.md) |
| [08 · 详情加载慢，是网络、数据库还是解析？](articles/08-detail-load.md) | [拆分详情加载的关键路径](labs/08-detail-load/README.md) |
| [09 · 为什么信息流运行一会儿才开始卡？](articles/09-sustained-load.md) | [对照持续负载、并发与热信号](labs/09-sustained-load/README.md) |
| [10 · 后台刷新为什么可能更耗电？](articles/10-background-refresh.md) | [对照轮询与批量后台刷新](labs/10-background-refresh/README.md) |
| [11 · 线上只有某类设备变慢，怎样确认？](articles/11-observe-field-data.md) | [拆分版本、设备和场景的现场指标](labs/11-observe-field-data/README.md) |
| [12 · 怎样让性能回归在发布前暴露？](articles/12-regression-gate.md) | [用同版本波动校准门槛并验证回归](labs/12-regression-gate/README.md) |
| [13 · 怎样确认卡顿来自 GPU 工作？](articles/13-gpu-workload.md) | [对照 GPU 提交、围栏与交换序列](labs/13-gpu-workload/README.md) |
| [14 · 怎样定位信息流 Native CPU 热点？](articles/14-native-cpu.md) | [对照 Native 采样、Build ID 与符号](labs/14-native-cpu/README.md) |
[综合演练 · 排查一次信息流版本回归](labs/capstone-release-regression/README.md)

使用 JDK 17、Android SDK 36 和 Gradle Wrapper，应用与测量代码分别位于 `app/` 和 `macrobenchmark/`。模拟器用来跑通测量流程，发布性能基线以真机样本为准。
