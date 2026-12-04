# Android GLES 3.0 教学实验

同一个 Activity 提供三角形、索引四边形、纹理立方体和两个可复现故障。代码使用 Android SDK 平台类，不依赖 AndroidX 或 Gradle 下载。源码采用 Android 标准目录结构，使用 Java 展示对应的 GLES API。适用于 Android API 24 及以上且支持 GLES 3.0 的设备。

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

当前环境已用 JDK 17、Platform 36 和 Build Tools 35.0.1 成功编译、打包与签名。ADB 启动时的本地监听被拒绝，模拟器的启动通信也受限制。上述设备像素、故障日志及 Surface 重建留待支持 GLES 3.0 的设备实测。
