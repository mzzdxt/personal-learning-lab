# 实验 07 · 普通服务和前台服务的启动资格

同一个 Debug APK 提供可见 Activity 和无界面 BroadcastReceiver 两个入口。ADB 负责选择入口，实际服务 API 均由实验 App 调用。每轮用新 token 记录请求、接受、提升或拒绝。

```bash
./gradlew :app:assembleDebug
labs/07-service-start-policy/run.sh
```

使用 JDK 17、Android SDK 36、ADB 和已解锁的 API 31 以上设备。当前项目 `targetSdk=34`。多设备时设置 `ANDROID_SERIAL`。脚本仅结束实验包，后台入口使用显式广播，不授予临时豁免。实验服务声明 `dataSync` 与匹配权限，启动后主动停止。

验收分别确认普通前台调用进入 `onStartCommand()`、FGS 前台调用完成提升，以及后台组抛出两种不同异常。命令输出与按 token 过滤的回调保存在 `out/07-service-start-policy/`。系统或厂商政策变化时，应核对实际结果与当前豁免。

[文章](../../articles/07-service-start-policy.md) · [实测](results.md)
