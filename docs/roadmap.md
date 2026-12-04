# 电子信息讲义阅读路线

每章按一周约 7 小时设计。建议先选一个方向，按需补公共章节，再完成方向内的 8 章和综合实验。全库 48 章可分期学习。

| 目标 | 公共章节先修顺序 | 方向项目 |
| --- | --- | --- |
| 延伸 Android 与工程交付经验 | 可直接从 [软件工程第 1 章](lessons/software-engineering.md#s01) 起步 | 支持离线记录、重试、冲突处理与恢复的同步流程 |
| 理解音频、传感数据和端侧模型 | [F01](lessons/foundations.md#f01)、[F04–F07](lessons/foundations.md#f04) | [音频事件分类与端侧评估](lessons/intelligent-information.md#a08) |
| 打通时域、频域与通信链路 | [F01](lessons/foundations.md#f01)、[F03–F07](lessons/foundations.md#f03) | [带噪 BPSK 链路及误码率对照](lessons/communications-and-dsp.md#c08) |
| 理解芯片、外设与实时采样 | [F02–F03](lessons/foundations.md#f02)、[F06](lessons/foundations.md#f06)、[F08](lessons/foundations.md#f08) | [可诊断的采样记录器](lessons/embedded-systems.md#e08) |
| 了解数字与模拟 IC 的设计方法 | [F01–F03](lessons/foundations.md#f01)、[F07–F08](lessons/foundations.md#f07) | [采样数据累加器的规格、RTL 与验证](lessons/integrated-circuits.md#i08) |

## 每章学习节奏

1. **2 小时读与推导。** 读知识点，合上讲义写出工作假设、运行机制、成立条件。电路画电流方向，通信标实数 / 复数约定，软件写状态机。
2. **2 小时闭卷做题。** 先做基础题再做应用题。核对解析后，用同一方法处理一个改过的输入，确认自己掌握的是方法。
3. **2 小时做实验。** 先复现章节给定的输入与现象，再改变一个参数。记录命令、输入、版本、期望、实际和偏差。
4. **1 小时复测。** 独立完成得 2 分，提示后完成得 1 分，待补得 0 分。关键题没通过先复做同类题。综合验收时保留日志、图或波形。

仿真和数学推导可先在本地完成。硬件方向的波形练习可以用参考设计或模拟，然后在自有低压开发板上核对数据手册与电气限制。软件实验使用合成记录，音频使用合成或许可允许的数据。

## 报考核对

选定目标院校后，分别记录招生方向代码、初试与复试科目、参考书和培养课程。电子信息同一大类下的初试科目随方向和院校而变。826 或 831 一类自命题代码应和对应学校及年度一起记，不能靠数字判断内容。 [中国科大电子信息培养方案](https://gradschool.ustc.edu.cn/static/upload/article/ueditor/1758539183902-974633.pdf) · [研招网硕士目录](https://yz.chsi.com.cn/zsml/)

## 逐章目录

### 电子信息公共基础

- [F01 复数、相量与单位](lessons/foundations.md#f01)
- [F02 电路分析与测量](lessons/foundations.md#f02)
- [F03 RC 暂态、微分方程与拉普拉斯](lessons/foundations.md#f03)
- [F04 时域、线性时不变系统与卷积](lessons/foundations.md#f04)
- [F05 傅里叶、频谱与频率分辨率](lessons/foundations.md#f05)
- [F06 采样、混叠与 Z 变换](lessons/foundations.md#f06)
- [F07 随机噪声、方差与分贝](lessons/foundations.md#f07)
- [F08 数字逻辑、寄存器与波形](lessons/foundations.md#f08)

### 软件工程

- [S01 需求、规格与验收](lessons/software-engineering.md#s01)
- [S02 模块边界与依赖](lessons/software-engineering.md#s02)
- [S03 API 契约、版本与冲突](lessons/software-engineering.md#s03)
- [S04 数据库事务与同步队列](lessons/software-engineering.md#s04)
- [S05 测试与故障注入](lessons/software-engineering.md#s05)
- [S06 构建、发布与回滚](lessons/software-engineering.md#s06)
- [S07 可观测性与维护](lessons/software-engineering.md#s07)
- [S08 综合实验：离线记录同步](lessons/software-engineering.md#s08)

### 人工智能与智能信息处理

- [A01 数据、分帧与监督任务](lessons/intelligent-information.md#a01)
- [A02 从基线到分类器](lessons/intelligent-information.md#a02)
- [A03 特征空间、距离与检索](lessons/intelligent-information.md#a03)
- [A04 卷积网络、局部性与模型容量](lessons/intelligent-information.md#a04)
- [A05 音频时频特征](lessons/intelligent-information.md#a05)
- [A06 传感器融合与时间对齐](lessons/intelligent-information.md#a06)
- [A07 端侧量化、延迟与验证](lessons/intelligent-information.md#a07)
- [A08 综合实验：音频事件分类](lessons/intelligent-information.md#a08)

### 通信工程与信号处理

- [C01 差分方程、极点与频响](lessons/communications-and-dsp.md#c01)
- [C02 DFT、FFT 与窗函数实验](lessons/communications-and-dsp.md#c02)
- [C03 FIR、IIR 与滤波器取舍](lessons/communications-and-dsp.md#c03)
- [C04 从比特到波形与码间干扰](lessons/communications-and-dsp.md#c04)
- [C05 BPSK、噪声与误码率](lessons/communications-and-dsp.md#c05)
- [C06 信息量、差错检测和纠错](lessons/communications-and-dsp.md#c06)
- [C07 OFDM、频率资源与循环前缀](lessons/communications-and-dsp.md#c07)
- [C08 综合实验：基带链路误码率](lessons/communications-and-dsp.md#c08)

### 嵌入式与电子系统

- [E01 C、位运算与内存映射寄存器](lessons/embedded-systems.md#e01)
- [E02 GPIO、定时器和中断](lessons/embedded-systems.md#e02)
- [E03 UART、I²C 与 SPI](lessons/embedded-systems.md#e03)
- [E04 ADC、PWM 与采样链路](lessons/embedded-systems.md#e04)
- [E05 实时调度与截止时间](lessons/embedded-systems.md#e05)
- [E06 DMA、环形缓冲与并发边界](lessons/embedded-systems.md#e06)
- [E07 诊断、看门狗与容错](lessons/embedded-systems.md#e07)
- [E08 综合实验：定时采样记录器](lessons/embedded-systems.md#e08)

### 集成电路与微电子

- [I01 半导体、PN 结与 MOS 管](lessons/integrated-circuits.md#i01)
- [I02 CMOS 反相器、逻辑电平与功耗](lessons/integrated-circuits.md#i02)
- [I03 偏置、小信号与模拟增益](lessons/integrated-circuits.md#i03)
- [I04 组合逻辑、位宽与 RTL](lessons/integrated-circuits.md#i04)
- [I05 时序约束与时钟域跨越](lessons/integrated-circuits.md#i05)
- [I06 有限状态机与验证](lessons/integrated-circuits.md#i06)
- [I07 综合、版图与工艺角](lessons/integrated-circuits.md#i07)
- [I08 综合实验：采样累加器的 RTL 与验收](lessons/integrated-circuits.md#i08)
