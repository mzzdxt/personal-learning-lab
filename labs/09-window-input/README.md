# 实验 09 · 用两个窗口对照事件目标

同一个 Activity 提供中心触摸入口。第一次点击打开模态 Dialog，第二次用完全相同的屏幕坐标在 Dialog 内点击并关闭它。三次快照各记录 WMS 当前窗口、当前 Activity record，以及 InputDispatcher 的 focused window。App 同时记录 Activity 或 Dialog 收到的 ACTION_DOWN。

```bash
./gradlew :app:assembleDebug
labs/09-window-input/run.sh
```

需要 JDK 17、Android SDK 36、ADB、Python 3 和已解锁设备。多设备时设置 `ANDROID_SERIAL`。脚本只结束实验包。稳定焦点后再读快照。两个窗可能打印同一个组件名称；校验使用本次 dumpsys 中的窗口标识，要求前后 Activity 窗相同、Dialog 窗不同且当前 Activity record 一致。输出在 `out/09-window-input/`。

本实验注入的是屏幕触摸坐标，输入驱动与触摸硬件时延不在测量范围。遇到系统输出格式变化，按窗口身份重新核对，不必硬套名称字段。

[文章](../../articles/09-window-input.md) · [实测记录](results.md)
