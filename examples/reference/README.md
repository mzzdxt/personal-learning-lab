# CPU 参考计算

在课程目录运行 `python3 examples/reference/checks.py`，可以核对矩阵、Viewport、透视插值、Alpha、Mip 层数、sRGB、视频归一化与时间戳、Compute 工作组边界。修改输入前先写出预期，再将输出作为设备实验的对照。

CPU 参考定义输入和数学口径。真实 GL 状态、像素格式、Shader 精度与生命周期仍由 [桌面实验](../desktop/README.md) 和 [Android 实验](../android/README.md) 验证。
