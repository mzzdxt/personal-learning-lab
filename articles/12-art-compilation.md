# 12 · ART 怎样执行 APK 中的代码？

同一个 APK 安装到系统后，启动时执行的代码会受到设备上 ART 编译状态的影响。要回答「这一段为什么变快了」，先固定 APK 与应用路径，再核对目标 DEX 的实际编译过滤器和线程在这段时间里的运行状态。

## 从 DEX 到运行中的方法

应用进程启动后，类加载器按路径定位 DEX，ART 的类链接逻辑解析类并关联方法入口。方法执行期间，ART 可以结合解释执行、JIT 编译和可用的 AOT 代码。执行期间积累的 profile 可为后续编译提供方法信息。进程冷启动意味着应用进程重新建立，设备上已存在的 dexopt 产物仍可被使用。

Android 16 的源码可以从三个位置读。ART Service 的 `ArtManagerLocal` 提供应用 dexopt 接口，`dex2oat` 负责生成编译产物，`ClassLinker` 进入进程真正加载和链接应用类的路径。遇到版本差异时，分别记录源码 tag、设备系统版本和 ART 模块状态。 [ART Service](https://android.googlesource.com/platform/art/+/android-16.0.0_r1/libartservice/service/java/com/android/server/art/ArtManagerLocal.java) · [dex2oat](https://android.googlesource.com/platform/art/+/android-16.0.0_r1/dex2oat/dex2oat.cc) · [ClassLinker](https://android.googlesource.com/platform/art/+/android-16.0.0_r1/runtime/class_linker.cc)

`verify` 执行 DEX 校验，应用运行时仍可 JIT。`speed` 对应用 DEX 做较广的 AOT 编译，`speed-profile` 则根据 profile 选择 AOT 编译的方法，并优化 profile 中类的加载。应用初始化、磁盘访问和进程调度仍各有独立的开销。 [ART 配置](https://source.android.com/docs/core/runtime/configure) · [ART JIT 编译器](https://source.android.com/docs/core/runtime/jit-compiler)

## 先证实设备接受了切换

对同一个非 debuggable APK，先 force-stop，执行 `cmd package compile -v -f -m FILTER PACKAGE`，再核对命令的 `actualCompilerFilter`、`pm art dump` 中的当前过滤器和启动状态。使用 debuggable APK 的预检中，请求 `speed` 虽然执行完毕，设备仍报告 `verify`。比较时只有两组过滤器实际不同，才有证据归因于编译条件。

切换后，同一段准备逻辑在主线程计算固定输入的校验值。应用记录墙钟及线程 CPU 时间，Perfetto 将准备切片与线程状态相交，`am start -W` 提供冷启动到初始显示的系统口径。线程时钟和 trace 可能采用不同记账边界，先用它们核对变化方向，再解读绝对值。

## 运行时节省与用户可见结果

六次 API 36 模拟器样本中，准备逻辑的墙钟中位数从 81.85 ms 变为 37.02 ms，线程 CPU 中位数从 62.79 ms 变为 31.91 ms。首帧显示的两组中位数分别为 1161 和 1162 ms，样本重叠。两组的 dexopt 产物统计从 58,068 字节升到 4,317,524 字节，APK 和 DEX 哈希保持一致。发布时要对目标设备的启动分布、编译负担和存储开销分别复测。

[复现实验](../labs/12-art-compilation/README.md) · [本次实测](../labs/12-art-compilation/results.md)
