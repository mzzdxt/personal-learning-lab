# 14 · 为 Native CPU 样本匹配符号

使用 Android SDK 36、NDK 27.0.12077973、JDK 17、Python 3、ADB 和支持 Simpleperf app 采样的 Android 设备。构建支持 x86_64 与 arm64-v8a，实验版本启用 debuggable。将 `ANDROID_HOME` 指向 SDK，或用 `ANDROID_NDK_HOME` 指向同版本的 NDK。运行需要该 NDK 的宿主 Simpleperf report library。

```bash
./labs/14-native-cpu/build.sh
./labs/14-native-cpu/run.sh
```

构建采用 `-O2 -g -fno-omit-frame-pointer` 和 SHA-1 Build ID，并从一次链接产物复制剥离版与未剥离版。测试 APK 中的库和独立符号库 Build ID 必须一致。App 分别运行线性查找和索引查找，保持输入及评分逻辑一致。每组先预热一次，收集 40 次用于耗时中位数的样本，并在约 16 s 的连续循环内用 Simpleperf 录制 7 s 的 `cpu-clock` 带栈采样。

脚本将两份 `perf.data` 各分析两次，输出未符号化与符号化的叶子样本、调用者、ABI、设备和 APK 指纹。分析对每个库样本核对录制中的 Build ID。核对两组业务校验值，确定原热点消失且样本出现在相同评分函数上。内核符号或部分用户态调用栈不可见时，按当前取证范围解释。

[实测记录](results.md) · [对应文章](../../articles/14-native-cpu.md)
