# 13 · 对齐 Camera2 请求、CameraService 与 provider

用支持 Camera2、能输出 YUV 的 Android 16 设备或模拟器，验证打开、配置会话、提交三次拍摄和收到三张图像。脚本调用 ADB 撤回再授予实验 APK 的相机权限并启动相机。结束时停止实验进程，权限保持已授予。使用虚拟相机时无需真实画面，脚本只记录像素格式的尺寸和时间戳。

```bash
./gradlew :app:assembleDebug
TRACE_PROCESSOR=/path/to/trace_processor ./labs/13-camera-hal/run.sh
```

可设置 `ANDROID_SERIAL` 和 `CAMERA_ID`。默认选第一只相机，优先选择 640×480 的 YUV 输出，缺少该尺寸时选择支持的最小尺寸。关闭占用目标相机的其他应用，保持设备解锁。JDK 17、SDK 36、Python 3 和支持 `android.binder` 模块的 Perfetto Trace Processor 用于本实验。

输出位于 `out/13-camera-hal/`。结果保存两组应用日志、服务注册表、进程列表、HAL 列表、连接前后的 CameraService 状态与 trace。 `camera.sql` 汇总调用切片；`binder.sql` 从应用 `open` 切片定位 UPID，按发送方和接收方查看事务，不依赖采集早期的进程名称。若设备不给 provider 切片或 Binder 事件，记录可见的最深一层。

## 验收

- 撤回权限时实验在应用权限检查结束。授权后能看到配置成功及 3 个请求。
- 以 tag 和 frame number 核对结果，再用 timestamp 将三个结果和三个图像缓冲逐一匹配。
- 查看实验包在 `dumpsys media.camera` 活动客户端中的 PID，核对 app→cameraserver 的事务。
- 对照注册接口、provider PID 和采集到的会话/拍摄切片，记录当前设备走到的 HAL。相机关闭后检查活动客户端已清除。

[实测记录](results.md) · [对应文章](../../articles/13-camera-hal.md)
