# Android GLES 3.0 教学实验

同一个 Activity 提供三角形、索引四边形、纹理立方体和两个可复现故障。代码使用 Android SDK 平台类，不依赖 AndroidX 或 Gradle 下载。源码采用 Android 标准目录结构，使用 Java 展示对应的 GLES API。适用于 Android API 24 及以上且支持 GLES 3.0 的设备。

有 Kotlin 工程时，可先接入[独立的 Kotlin 三角形练习](kotlin/README.md)。

## 构建和运行

安装 JDK 17、Android SDK Platform 36 和 Build Tools 35.0.1，将 Android SDK 路径写入 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`。如本机对应版本不同，可用 `ANDROID_COMPILE_SDK` 和 `ANDROID_BUILD_TOOLS` 传入已安装且兼容的版本。构建需要 `zip`，部署需要 `adb`。

```sh
bash build.sh
adb install -r .build/opengl-lab.apk
adb shell am start -n dev.learninglab.opengl/.MainActivity --ez self_test true
adb logcat -d -s OpenGLLab:I
```

`.build/` 内只有本地实验产物和用于调试签名的私钥。手机或模拟器可用时，固定一个设备序列号，通过 `adb -s "$serial"` 避免误装到其他设备。

## 基础管线核对

- **三角形**。中心 RGB 约为 `[230,72,53]`，左下角背景约为 `[12,25,51]`。
- **索引四边形**。同四点通过 6 个索引构成两个三角形，中心约为 `[43,210,190]`。
- **纹理立方体**。按旋转按钮改变模型矩阵。中心应读取到检查纹理的两种颜色之一，`[238,213,105]` 或 `[53,105,169]`。
- **故障一**。零视口仍能看到完整清屏背景，中心与背景值相同。恢复三角形后，先前丢失的图元重新可见。
- **故障二**。编译错误按钮编译包含未声明标识符的着色器，`GL_COMPILE_STATUS` 必须失败，日志包含 `EXPECTED_SHADER_ERROR`。有效程序随后仍可绘制。

按「像素自检」会顺序执行上述检测。日志应包含渲染器、GLES 与 GLSL 版本，以及 `SELFTEST PASS`。数值允许每通道 ±2 的帧缓冲误差。自检的同步像素读回仅用于验收。

## 本次验证

已用 JDK 17、Platform 36 和 Build Tools 35.0.1 编译、打包与签名。在只读模式启动的 LearningLab_API_36 模拟器（GLES 3.1、ANGLE/SwiftShader）上，三角形中心、背景、索引四边形中心依次读到 `[230,72,53]`、`[12,25,51]`、`[43,210,190]`。零视口读到背景值，错误着色器输出未声明变量的编译日志，纹理立方体中心为 `[53,105,169]`，最终报告 `SELFTEST PASS`。

## 视频特效教学项目

在基础实验首页横向滑动按钮，进入「视频特效」。选择原色、灰度或 5×5 均值模糊，点预览或导出。输入是内置的 2 秒、320×240、30 FPS、BT.709 限范围 SDR H.264 素材。四个象限分别为红、绿、蓝、黄，中心白标在 0.5 到 0.7 秒期间出现。生成脚本为 `bash make_fixture.sh`，APK 内已包含该素材。

```text
MediaExtractor → MediaCodec → SurfaceTexture / OES
  → 输入 RGBA8 FBO → 2D 特效 FBO
  → 预览 EGLSurface
  → 编码 EGLSurface → MediaCodec AVC → MediaMuxer MP4
```

`EglSession.java` 管理 EGL 对象及线程上的当前窗口。`VideoGl.java` 在 GL 工作线程取帧、应用每帧采样变换，并确保两次 FBO 绘制各写入独立附件。`VideoJob.java` 用源视频 PTS 控制预览的间隔和编码的呈现时间。导出与预览读取同一张效果附件，预览按窗口尺寸等比缩放，输出保持源分辨率。灰度在视频纹理的编码 RGB 值上计算 BT.709 亮度近似，便于固定当前实验的数值参考。

视频项目需要支持 ESSL 3.00 外部纹理的 GLES 驱动。导出还需要 AVC 解码器、带 Surface 输入的 AVC 编码器、可录制 EGLConfig 和 EGL 呈现时间扩展。课程项目使用固定 SDR 素材、单视频轨和一个正在处理的任务。改变页面状态或销毁窗口会请求取消，工作线程随后释放会话，重新预览即可建立新的 EGL 资源。

### 核对两个输出

1. 先预览原色，核对四象限方向和约 0.6 秒的白标。再预览灰度，从日志里的 `VIDEO_EFFECT_RGB TL/TR/BL/BR` 核对四点读回值。
2. 保持灰度效果导出，等页面报告「已导出」，从调试 APK 的私有目录取出 MP4。
3. 在电脑上用 FFmpeg、ffprobe 和 Python 3 对照原始素材。脚本检查 60 帧、逐帧 PTS、四象限颜色和白标。开头 PTS 与逐帧 PTS 偏差的容差为 3 ms，象限 RGB 容差为 28，以容纳色彩转换和有损压缩的误差。

```sh
adb exec-out run-as dev.learninglab.opengl cat files/effect-gray.mp4 > .build/effect-gray.mp4
python3 verify_export.py src/main/assets/orientation-test.mp4 .build/effect-gray.mp4 --effect gray
adb logcat -d -s OpenGLLab:I
```

测试设备也可通过启动参数等待窗口就绪后自动导出。将 `video_export` 改为 `false` 即以正常节奏预览。

```sh
adb shell am force-stop dev.learninglab.opengl
adb shell am start -n dev.learninglab.opengl/.MainActivity --es video_effect gray --ez video_export true
```

原色和模糊导出对应 `effect-copy.mp4`、`effect-blur.mp4` 及 `--effect copy/blur`。模糊的象限中心接近原输入，边界上的变化可另取一条跨象限的像素剖面检查。

### 证据与待测项

| 环节 | 本次证据 |
| --- | --- |
| APK | Java、DEX、签名构建通过，固定媒体素材以未压缩 asset 形式写入 APK |
| ESSL | 使用 SDK 自带的 glslangValidator 检查四组实际着色器的编译与链接，覆盖纯色、2D 纹理、外部 OES 纹理与视频效果 |
| 素材 | ffprobe 检查为 320×240、30 FPS、60 帧，BT.709 限范围 |
| 验证脚本 | 源文件自比较和宿主机生成的灰度对照通过。水平翻转对照因方向检查失败，拉长 PTS 的对照因最大误差 39.3 ms 失败 |
| Android 运行 | API 36 只读模拟器跑通灰度预览与导出。原生视频链处理 60 帧，首末 PTS 为 0 和 1,966,666 µs。导出 MP4 逐帧 PTS 最大偏差 0 ms，四象限方向、灰度和白标均通过，RGB 最大误差 22（容差 28） |
| 真机性能 | 用同一设备、源视频和输出设置比较原色与模糊。记录 CPU 提交、帧间隔和可用的 GPU 计时 |

[Android EGL14](https://developer.android.com/reference/android/opengl/EGL14) · [SurfaceTexture](https://developer.android.com/reference/android/graphics/SurfaceTexture) · [MediaCodec](https://developer.android.com/reference/android/media/MediaCodec)
