# 14 · 怎样定位信息流 Native CPU 热点？

当 trace 只显示一个 JNI 调用占满线程时，下一步需要知道 Native CPU 在哪个函数消耗。用同一数据和线程入口采样，先按共享库和线程归类，再读叶子函数与调用栈。CPU 采样回答正在执行的位置，锁和 I/O 等等待需要用线程状态与系统事件补证。 [Simpleperf 指南](https://developer.android.com/ndk/guides/simpleperf)

## 把地址对应到本次构建

保留设备 APK、ABI、目标库 Build ID 以及同一链接产物的未剥离版本。线上或测试 APK 可以只携带 stripped 库，独立保留 DWARF 和符号表。工具会以加载记录里的 Build ID 与符号库对应；APK 名、包版本和库文件名只能用于检索。采样栈帧缺失时检查编译时的 frame pointer 与 unwind 信息。保留符号前后的同一份 `perf.data`，让解析差异可复查。 [Android NDK 符号化](https://developer.android.com/ndk/guides/ndk-stack)

## 减掉查找成本，再采一次

模拟一次信息流评分。固定 8192 条数据，每批查找 2048 个条目并运行同一评分函数。第一种实现逐条扫描，第二种对有界键建立一次索引。两个入口返回同一校验值，索引有构建时和运行态内存代价。真实项目还要测索引构建、缓存失效和更新高峰。

在模拟器的线性扫描组，未符号化时大部分样本显示为 `unknown`。加入同 Build ID 的符号后，3418 个该库样本中有 3307 个定位到 `feed_lookup_scan`。索引组中扫描函数没有样本，热点移到共有的 `feed_score`。每批耗时中位数从 8.065 ms 变为 0.070 ms。两轮的 CPU 采样都采用相同长度和频率，所以库样本总数接近；完成的工作量与批耗时要另看。该收益数值针对实验输入和模拟器。

[复现实验](../labs/14-native-cpu/README.md) · [本次实测](../labs/14-native-cpu/results.md)
