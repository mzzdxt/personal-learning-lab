# 实验 05 · 用 Intent flags 对照 Activity 实例与任务栈

Debug APK 提供两个实验页面。ADB 只打开根页 A，后续跳转均由 A 或页 B 自己调用 `startActivity()`，所以可以固定 task，再单独改变 flags。每轮先结束实验 App，独立创立任务。脚本记录初始实例、新实例或新 Intent、最终恢复回调，以及 `dumpsys activity activities` 中该包的活动历史。

```bash
./gradlew :app:assembleDebug
labs/05-activity-task/run.sh
```

需要 JDK 17、Android SDK 36、ADB 和 Python 3。多设备时设置 `ANDROID_SERIAL`。系统日志和栈快照落在 `out/05-activity-task/`。两页都采用默认 `standard`。脚本用随机实例 ID、task ID 和栈顺序联合校验五组情形。若系统修改了 dumpsys 的格式，应先核对实际输出再调解析。

[文章](../../articles/05-activity-task.md) · [实测](results.md)
