# 课程验证记录

## 第 1–8 周 · 图形数学与可编程管线

| 检查 | 环境与结果 | 复现入口 |
| --- | --- | --- |
| 变换、插值与混合计算 | Python 标准库参考通过，包含点与方向、Viewport、透视插值与 Alpha | [CPU 参考](../examples/reference/README.md) |
| 实际 OpenGL 绘制 | macOS CGL，Core 4.1 APPLE-23.1.1，GLSL 4.10，Apple Software Renderer。三角形和索引四边形的像素符合预期，立方体两姿态的输出可区分 | [桌面实验自检](../examples/desktop/README.md) |
| 两种黑屏 | 错误 GLSL 产生编译日志，零 Viewport 不写图元。两种故障均可在恢复有效配置后重新取得正常像素 | [桌面故障复现](../examples/desktop/README.md) |
| Android 构建 | JDK 17、SDK Platform 36 和 Build Tools 35.0.1 构建并校验 APK 签名 | [Android 构建与像素自检](../examples/android/README.md) |

Android 基础实验的真机或模拟器像素、生命周期和编译故障日志需要支持 GLES 3.0 的运行环境，步骤见 Android 实验。桌面结果来自实际 GL 调用的软件渲染上下文，硬件性能样本按设备另行记录。
