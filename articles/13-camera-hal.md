# 13 · 一次 Camera2 请求怎样经过相机 HAL？

调用 `openCamera()` 后，页面可能已经创建，第一帧却还没到。定位时先拆成三个异步阶段：打开设备、配置输出流、提交请求并等缓冲区。每个阶段都有自己的回调，失败原因和耗时需要分别记录。

## SDK 之后的进程边界

应用进程中的 `CameraManager` 通过 Binder 接口 `ICameraService` 打开设备。Android 16 源码的 `CameraService::connectDevice` 负责连接并建立客户端，应用拿到设备级接口 `ICameraDeviceUser`。应用进程里的 `CameraDeviceImpl` 使用它配置流与提交请求，服务端由 `CameraDeviceClient` 接收这些操作，交给设备实现继续处理。 [CameraManager](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-16.0.0_r1/core/java/android/hardware/camera2/CameraManager.java) · [CameraDeviceImpl](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-16.0.0_r1/core/java/android/hardware/camera2/impl/CameraDeviceImpl.java) · [CameraService](https://android.googlesource.com/platform/frameworks/av/+/android-16.0.0_r1/services/camera/libcameraservice/CameraService.cpp) · [CameraDeviceClient](https://android.googlesource.com/platform/frameworks/av/+/android-16.0.0_r1/services/camera/libcameraservice/api2/CameraDeviceClient.cpp)

对于 Android 16 的 AIDL 路径，`CameraProviderManager` 管理 provider 和设备，provider 负责枚举，设备打开后由 `ICameraDeviceSession` 接受流配置与拍摄请求。系统也可兼容 HIDL provider，分析一台设备时应确认注册接口以及目标摄像头归属。看二进制名只能定位进程，接口类型还应从 `service list`、`lshal` 或 `dumpsys media.camera` 取证。 [CameraProviderManager](https://android.googlesource.com/platform/frameworks/av/+/android-16.0.0_r1/services/camera/libcameraservice/common/CameraProviderManager.cpp) · [AIDL Camera HAL](https://source.android.com/docs/core/camera/camera3)

## 对齐请求、元数据与图像

一个 `CaptureRequest` 指定要写入的输出 Surface。应用可以在每个请求上挂 tag，在 `onCaptureStarted` 和 `onCaptureCompleted` 核对 tag、frame number 和传感器时间戳。对于实验使用的默认 ImageReader 时间戳配置，`Image.timestamp` 可与结果的 `SENSOR_TIMESTAMP` 对齐。应用回调调度、结果返回与缓冲区可用会分别排队，回调先后顺序不能充当关联键。 [CaptureCallback](https://developer.android.com/reference/android/hardware/camera2/CameraCaptureSession.CaptureCallback) · [CaptureResult](https://developer.android.com/reference/android/hardware/camera2/CaptureResult)

实验中三张图像和三个结果逐一匹配。Perfetto 也观察到 app→cameraserver→provider 的事务。设备把 provider 注册为 AIDL `ICameraProvider/internal/0`，处理该请求的进程名仍带 `@2.7`。provider 名称、Binder 目标 PID 和 capture 切片共同给出了完整路径。模拟器的帧来自虚拟相机，结论覆盖接口、进程和回调边界。传感器、ISP 和曝光时延需要对应真机和驱动证据。

[复现实验](../labs/13-camera-hal/README.md) · [本次实测](../labs/13-camera-hal/results.md)
