# Camera2 与 Camera HAL 实测

实验日期 2026-12-04。Android 16、API 36、x86_64 Google APIs 模拟器，fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`。Debug APK、targetSdk 34、Perfetto Trace Processor v59.1。实验选择虚拟相机 ID 1，`hardware_level=3`，`timestamp_source=1`。

无权限条件只产生 `permission_denied`。授权后会话正常配置，三次请求的 tag 和 frame number 均匹配，拍摄回调、结果及缓冲区的传感器时间戳一致。第 3 张图像的回调在对应的 `onCaptureStarted` 日志前到达，按时间戳仍能配对。

| 请求 tag | frame number | 三处一致的传感器时间戳 ns | ImageReader 输出 |
| --- | ---: | ---: | --- |
| 1 | 0 | 1234818784130 | 640×480 YUV |
| 2 | 1 | 1234854260220 | 640×480 YUV |
| 3 | 2 | 1234888662987 | 640×480 YUV |

CameraService 的活动客户端为包 `dev.learninglab.framework`、PID 7495。App 侧四种切片在相机回调线程 TID 7511。核对实际同步事务，app PID 7495→cameraserver PID 610 有 18 笔，cameraserver PID 610→provider PID 489 有 11 笔。事务计数包含打开、配置、查询和采集窗口内其他相机操作。provider 有 3 次 `ProcessCaptureRequest`、3 次 `CaptureYUV420`。退场后 CameraService 活动客户端为空。

注册表是 `android.hardware.camera.provider.ICameraProvider/internal/0`，CameraService dump 将相机 ID 1 列在该 provider 下。对应进程名为 `/vendor/bin/hw/android.hardware.camera.provider@2.7-service-google`，trace 有 `AidlCameraDeviceSession::configureStreams`。模拟器中部分图像时间戳晚于记录回调的 `elapsedRealtimeNanos`，本轮用时间戳关联同一次采集，没有计算传感器到应用回调的延时。未覆盖物理传感器和厂商相机管线。
