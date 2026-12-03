# 同样是滚动卡顿，瓶颈在哪一环？

用户说信息流「滑几下就顿一下」。开发侧有三种初步猜测：新行组成时计算太多，RenderThread 生成一帧来不及，或者提交后的合成阶段错过显示时点。只看掉帧数无法回答瓶颈在哪。这里从滚动手势复现问题，再用同一条显示帧关联应用、RenderThread 和 SurfaceFlinger。

本实验用固定的 120 条合成数据。Compose 行内组在每个新行渲染时做一次可见的排序和格式化。Compose 预处理组将完全相同的计算放到工作线程，完成后再显示列表。RecyclerView 也使用这份准备好的数据，帮助核对采样方法能否沿用到 View 实现。对照以同一 UI 内移走一项热路径工作为核心，额外实现提供工程背景。

## 从 expected 和 actual 两条时间线查起

滚动窗口持续输出许多帧。Perfetto 的 FrameTimeline 给应用与合成侧分别提供预期和实际时间线。找到 App 目标进程后，用 surface token 联结 expected 与 actual。两条切片的结束时间相减，可以判断实际完成是否落在预计截止时间之后。设备刷新率和调度动态变化时，直接拿一个固定 16.7 ms 来判所有帧会遗漏实际 deadline。[FrameTimeline 文档](https://perfetto.dev/docs/data-sources/frametimeline)

先按同一手势找到有代表性的慢帧，再看 jank 分类。App Deadline Missed 提示应用侧错过了提交时点，后续要查看本帧涉及的 UI 工作、RenderThread 时间线与等待。若标为 SurfaceFlinger CPU 或 GPU Deadline Missed，要沿 display token 进入合成进程去检查。两类标签可以并存，预测差异、Buffer Stuffing 和 Display HAL 等也会产生其他分类。每条标签是定位证据的一部分，还需结合其前后提交与实际呈现顺序。

## 用局部切片检验优化确实发生

看主线程时，先造一条已知差异。把固定排序加工包进 `FeedRow.prepare`，滚动时每出现若干新行，应用都可能运行这段代码。预处理组仍执行相同计算，但在滚动之前完成。比较两条 trace，先验证该 marker 是否退出滚动窗口，再看相邻的 doFrame、RenderThread 和 deadline。即使总体 P95 波动很大，也可以用这一控制组确认哪项工作已移开。

应用内这种工作常来自数据转换、文字高亮或图像尺寸计算。把它从热路径移除有多种做法，比如列表上游派生数据、稳定 key、或者把可重复的计算缓存到合适的状态作用域。只加 `remember` 可能减少同一行重复计算，第一次进入视口还会支付计算成本。缓存策略要和更新频率及失效条件一起设计。把所有工作移到首屏之前，也要复测完整显示和第一条可交互的时间。[Compose 性能实践](https://developer.android.com/develop/ui/compose/performance/bestpractices)

## UI、RenderThread 与合成如何对齐

在 UI 轨道先找包含输入和 doFrame 的区间，确认布局、测量或行准备大概落在哪些帧。再展开相同进程的 RenderThread，检查它是否接收到该帧的绘制工作、是否等待缓冲、绘制相关切片跨度有多长。最后在 FrameTimeline 上用 display token 连接 SurfaceFlinger。如果一帧既有 App Deadline Missed，又有 SurfaceFlinger CPU Deadline Missed，诊断报告要保留两段证据。只缩短应用代码不会自动解决独立的合成瓶颈。

实验的一个具体例子是 display token 79750。应用的 surface token 是 79714，报告应用与 SurfaceFlinger 两种 deadline miss。SurfaceFlinger 的实际帧以同一个 display token 标识，也报告合成 CPU deadline miss。把这两个记录跟 UI 和 RenderThread 对照，可以描述一次帧交付的多段状态，避免把一次卡顿简单归给某个库或渲染 API。

## 要把移位成本也写进结果

实测行内组滚动里有 19 个排序切片，合计约 84.35 ms；预处理组这类切片为 0。三组截止差值的 P95 都在 108–113 ms，环境是 Debug 构建和单轮模拟器，不能用近似结果支撑发布收益。至少有一个结论可直接复核：这批资料准备确实从 Compose 的滚动阶段移开。真机上下一步要按同一手势重复对照，并同时记录初始化、滚动和可能的缓存内存代价。[完整例子和读数](../labs/05-frame-timeline/results.md)

面对真实项目的卡顿反馈，保留当前构建、数据、刷新率和滚动路径，从一帧的截止时间出发，顺着 UI、RenderThread 与合成证据找等待点。改动后先用 trace 验证修复打在预期阶段，再比较分布和常见尾部。追到线程状态仍无法解释长时间空档时，可回到第 2 篇的 Scheduling 视角继续归因。
