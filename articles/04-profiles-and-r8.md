# Baseline Profile、Startup Profile 和 R8 各改变了什么？

一个信息流版本同时启用了 Profile 与代码优化，包体变小，首帧也稍微早了。很难仅凭这一组结果解释收益来自哪一步。这里至少有三个变量：设备安装后编译了哪些运行时热点，构建时把启动代码摆在哪个 DEX，以及 R8 是否改变了程序体积和代码结构。本篇把它们拆成四个构建和一次同 APK 的编译对照。

## Baseline Profile 先回答要编哪些运行路径

Baseline Profile 的文本规则可以标记类与方法，例如 Launcher 的 `onCreate()`、首屏列表适配器的绑定，以及用户进入列表后反复走的路径。AGP 会将规则转换为与 APK DEX 对应的二进制 Profile。到了系统安装或后台编译阶段，ART 可以使用该数据挑选部分代码提前编译。覆盖典型用户旅程比只写入口组件的名字更重要，页面、滚动和关键交互各有可测的区间。[Baseline Profiles 概览](https://developer.android.com/topic/performance/baselineprofiles/overview)

本实验中，plain 与 baseline 都带 ProfileInstaller 1.4.1，因此 plain 的 APK 也带有来自依赖的规则。实验增加了 App 自己的六条小型规则。两份主 DEX 的 SHA-256 一致，二进制 Profile 从 106 字节变为 126 字节。这样就有依据把这组构建差异解释为 Profile 附加规则，而后续讨论运行时编译时，也只使用 baseline 的同一个 APK。

`speed-profile` 是按 Profile 选择编译的方式，`verify` 仍允许实际运行中出现解释和 JIT。先强制冷启动，再交替测两种状态，并用设备的 ART 状态确认每一次应用到了指定 filter。实验遇到过命令返回成功、实际仍为 verify 的情况。补上强制合并小型 Profile 后才得到有效对照。复现实验时应保留实际状态这一列，免得结果把两个相同状态误标成不同组。[ART 编译配置](https://source.android.com/docs/core/runtime/configure)

## Startup Profile 告诉构建系统怎样摆放代码

Startup Profile 挑选的是进程启动时关心的代码。D8 或 R8 可以依据这些规则调整 DEX 布局，尽量把启动路径放在主 DEX。这个过程发生在构建机上，输出是重新安排后的 DEX。设备端的 `baseline.prof` 表示运行时可用的规则，打开 APK 找不到一个同用途的独立 Startup 二进制也符合这套设计。[两种 Profile 的区别](https://developer.android.com/topic/performance/baselineprofiles/difference-baseline-startup)

对照 r8 和 startup 时底层 R8 配置相同，只加了启动规则。它把本实验原来的一份 DEX 重新布局为两份，主 DEX 有启动标记，`MainActivity` 也在其中。两份 DEX 的合计大小略增。这个结果可以用 AAB 里的 R8 元数据、DEX 个数以及目标类所在位置复核。用构建结果证明它生效后，如果还需要证明启动收益，应在同一设备、同一编译 filter 下分别测完成的两个产物。[验证 Startup Profile](https://developer.android.com/topic/performance/baselineprofiles/debug-baseline-profiles)

## R8 则改变了输出代码本身

R8 可缩减无用代码、做程序优化并混淆符号。实验固定 Profile 输入再打开 R8，App 和依赖中未使用的部分会被删除。APK 从约 2.41 MB 变为约 63 KB，是这个小应用与依赖组合的构建结果。真实应用里的结果取决于依赖、资源、keep rules 和反射入口。若 release 使用反射发现类、静态注册 Native 方法或按名称读序列化模型，需要把这些业务功能放进 release 冒烟和回归范围。验证路径出错时，应按最小需要调整 keep rules，再核对包体和功能。[Android 应用优化](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization)

构建输出名也值得记录。相同 APK 的运行时对照可以复查编译 filter；不同 APK 的构建对照则要保留哈希、构建任务和测试版本。正式发布时还需为混淆堆栈保存与版本对应的 mapping。使用 Profile 规则时建议观察启动和滚动的代表性轨道，避免把编译更多路径等同于必然取得用户收益。

## 这次试验能下什么结论

三个测量重点各有证据。Baseline 规则差异落在运行时 Profile，固定同一 DEX 时可以继续比较 ART filter。Startup 规则改变了 DEX 布局，构建元数据可复核。打开 R8 明显改变了演示 App 的包体，并通过了首页启动冒烟。运行时两组的启动中位数分别为 1070 和 1058 ms，样本范围大量重叠。这轮适合验证对照确实成立，正式收益需改用目标设备重复测量。[构建和运行数据](../labs/04-profiles-and-r8/results.md)

迁移到自己的项目时，可以先固定 release 构建基线，选清楚需要覆盖的旅程。再分开做 ART、DEX 布局和 R8 的实验，报告首帧、体积和关键路径功能是否变化。下一篇会从启动扩展到滚动，用帧时间线判断慢帧究竟出现在哪个阶段。
