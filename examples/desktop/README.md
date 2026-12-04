# 桌面 OpenGL Core 基础实验

这组实验用 macOS CGL 建立离屏 Core 上下文，在显式 FBO 中绘制并读回 RGBA8 和深度。源代码使用 GLSL 330 和 C++17，需要 macOS 的 OpenGL framework 和 Xcode Command Line Tools。 [OpenGL 3.3 Core 规范](https://registry.khronos.org/OpenGL/specs/gl/glspec33.core.pdf)

从本目录运行。

~~~sh
./run.sh self-test
./run.sh triangle /tmp/opengl-triangle.ppm
./run.sh quad /tmp/opengl-quad.ppm
./run.sh cube /tmp/opengl-cube.ppm
./run.sh cube-rotated /tmp/opengl-cube-rotated.ppm
~~~

脚本用临时目录编译和执行。PPM 文件只在传入输出路径时写入。像素断言使用 GL 的左下原点，保存的 PPM 将行反转为从上到下。可用支持 PPM 的查看器查看，或用 macOS 的 sips 将结果转换为 PNG。

~~~sh
sips -s format png /tmp/opengl-cube.ppm --out /tmp/opengl-cube.png
~~~

## 和第 1–8 周对照使用

| 实验 | 观察结果 | 可改的一个变量 |
| --- | --- | --- |
| 三角形 | 中心红色，角落保留背景 | 改一个顶点，使原先覆盖的采样点露出背景 |
| 索引四边形 | 左下为红、右下为绿、左上为蓝、右上为黄 | 对比正确 UV 偏移和误读位置分量的 UV 偏移 |
| 纹理立方体 | 四色纹理可见，中心写入深度，两个姿态输出不同 | 改 MVP 的因子顺序，先在纸上预测变化 |
| 黑屏复现 | 编译失败和零大小 Viewport 都输出黑帧 | 对照编译状态、编译日志、视口和恢复后的像素 |

~~~sh
./run.sh bad-shader /tmp/opengl-invalid-shader.ppm
./run.sh zero-viewport /tmp/opengl-zero-viewport.ppm
./run.sh triangle /tmp/opengl-recovered.ppm
~~~

第一种情况下，故意省掉分号，读出驱动返回的编译日志，停止绘制并保留黑色清屏结果。第二种情况下，合法程序完成绘制调用，Viewport 是 0×0，目标仍是黑色，GL 错误检查通过。恢复正常 Shader 和正常 Viewport 后，中心样本为 (255,0,0,255)。

立方体的透视、平移、旋转和缩放按列向量约定用 P·V·M 组合。网格每面使用独立 UV，背面剔除与深度测试都已开启。实验默认读取两个不同姿态，便于用相同输入复现。

## 一次实测

macOS 26.7.3 x86_64，CGL 返回 OpenGL Core 4.1 APPLE-23.1.1，GLSL 4.10。当前离屏实现为 Apple Software Renderer。记录可用于像素、资源状态和 Shader 行为检查，硬件 GPU 或真机性能需要在对应设备上另测。

| 检查 | 实测 |
| --- | --- |
| 三角形 | 中心 RGBA (255,0,0,255)，角落 (12,24,40,255) |
| 索引四边形 | 红、绿、蓝、黄四个像素都与预期一致 |
| 立方体 | 中心 RGBA (0,0,255,255)，深度约 0.967236；两姿态有 1,904 个像素不同 |
| 错误 Shader | 取到顶点 Shader 编译日志，中心 (0,0,0,255) |
| 零 Viewport | 视口 0×0，中心与角落都为 (0,0,0,255) |
