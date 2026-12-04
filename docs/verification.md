# 课程验证记录

## 第 1–8 周 · 图形数学与可编程管线

| 检查 | 环境与结果 | 复现入口 |
| --- | --- | --- |
| 变换、插值与混合计算 | Python 标准库参考通过，包含点与方向、Viewport、透视插值与 Alpha | [CPU 参考](../examples/reference/README.md) |
| 实际 OpenGL 绘制 | macOS CGL，Core 4.1 APPLE-23.1.1，GLSL 4.10，Apple Software Renderer。三角形和索引四边形的像素符合预期，立方体两姿态的输出可区分 | [桌面实验自检](../examples/desktop/README.md) |
| 两种黑屏 | 错误 GLSL 产生编译日志，零 Viewport 不写图元。两种故障均可在恢复有效配置后重新取得正常像素 | [桌面故障复现](../examples/desktop/README.md) |
| Android 构建 | JDK 17、SDK Platform 36 和 Build Tools 35.0.1 构建并校验 APK 签名 | [Android 构建与像素自检](../examples/android/README.md) |
| Android 运行 | API 36 只读模拟器，ANGLE/SwiftShader，GLES 3.1。三角形中心 RGB (230,72,53)，四边形 (43,210,190)，立方体 (53,105,169)，零视口为背景色，错误 Shader 得到预期日志。自检通过 | [Android 像素自检](../examples/android/README.md) |

桌面和模拟器结果验证对应运行环境的画面行为。物理设备上的 Surface 恢复和硬件性能需要目标设备实测，步骤见 Android 实验。

## 第 9–16 周 · 资源、颜色和多通道

同一 CGL Core 上下文实际运行了两次 FBO 处理并读取各通道像素。对不透明黑色 sRGB 附件叠 0.5 Alpha 的白色，关闭 sRGB 转换时字节为 128，启用线性光混合和编码后为 188。 [FBO 与线性光混合实验](../examples/desktop/EFFECTS.md)

## 第 17–24 周 · 特效

桌面样例用 17×17 的冲激图验证水平及垂直通道和边界。两步模糊的红色中心、轴向、对角像素为 60、30、15，复制边界的左下蓝色为 135，对边为 0。SDF、LUT、Bloom、粒子、转场与景深讲义各有独立的输入、失败步骤与采样条件。 [特效实验自检](../examples/desktop/EFFECTS.md)

## 第 25–32 周 · 进阶 3D

桌面教学样例运行了 GGX 材质和阴影通道。CGL 软件渲染器上的 256×256 深度附件约覆盖 0.287983 到 1，阴影调试视图读到 359 个全遮挡像素与 14,586 个全可见像素，低偏移故障可稳定复现。颜色及深度导出已检查。W30 的 glTF 生成器也做过 CPU 核验，检查了 42 字节缓冲、索引和父子节点变换。 [桌面 3D 项目](../examples/desktop/CAPSTONE.md)

## 第 33–40 周 · Android EGL 和视频

| 检查 | 实际结果 |
| --- | --- |
| 构建与离线检查 | Android 平台 SDK 完成 Java、DEX 与 APK 签名，四组 ESSL Shader 通过编译和链接检查。Kotlin 三角形单独用 Platform 36 编译通过 |
| 模拟器预览 | API 36 只读模拟器上的灰度模式处理了 60 帧。GL 读回四角 RGB 分别为 (57,57,57)、(174,174,174)、(41,41,41)、(195,195,195) |
| 模拟器导出 | MP4 有 60 帧，首末 PTS 为 0 与 1,966,666 µs。逐帧 PTS 最大偏差 0 ms，方向、灰度和 0.6 s 白标通过。ROI 的最大 RGB 误差 22，容差 28 |
| 色彩元数据 | 原片与导出均为 320×240、BT.709、限范围。比较使用同一源短片和同一解码方式 |
| 错误对照 | 宿主机生成的水平翻转样本被方向检查拒绝，拉长时间戳样本被 PTS 检查拒绝，最大偏差约 39.3 ms |

复现所需素材、启动参数和导出校验工具见 [Android 视频项目](../examples/android/README.md)。灰度预览和导出已有模拟器运行证据。相机接入、物理设备表现和更长时间连续运行按目标设备补测。
