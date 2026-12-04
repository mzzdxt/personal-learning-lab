# OpenGL 56 周学习路线

每周约 7 小时。桌面实验以 OpenGL 3.3 Core 的能力为基线，Android 以 GLES 3.0 为基线。需要计算着色器、特定附件格式或 GPU 计时的章节，先检查实际设备能力，再运行对应实验。桌面环境确认版本和是否使用 Core Profile，移动设备同时记录 EGL、GL、GLSL 与相关扩展。 [Khronos OpenGL Registry](https://registry.khronos.org/OpenGL/index_gl.php) · [OpenGL ES Registry](https://registry.khronos.org/OpenGL/index_es.php) · [EGL Registry](https://registry.khronos.org/EGL/)

学习前能写最小 Kotlin 或 C++ 程序即可开始。第 3–5 周补齐向量、矩阵、齐次坐标和插值，第 12 周补颜色与 Alpha。原有 56 周内容按同一顺序保留。已具备的知识可直接通过本周练习与验收。

## 每周学习与验收

| 时段 | 内容 | 留下的证据 |
| --- | --- | --- |
| 2 小时 | 读规范相关段落，手算一个最小输入 | 输入、所处空间、公式和成立条件 |
| 3 小时 | 完成实验并独立改一个参数 | 运行方式、参考帧或像素样本 |
| 1 小时 | 故意注入一个错误，定位后修复 | 错误现场、第一次产生错误的通道和修复前后证据 |
| 1 小时 | 闭卷练习和阶段补习 | 答案、错因、复测题和结果 |

基础题用于检查定义和计算，应用题用于检查实现与诊断。实验在目标环境记录设备、驱动、分辨率、画质、输入和测量范围。硬件未覆盖的项目先保存参考推导、运行步骤和待测条件，设备就绪后补测。

规范里查对象状态、错误条件和版本。用 [Android GLES 说明](https://developer.android.com/develop/ui/views/graphics/opengl/about-opengl)及 [AOSP 图形架构](https://source.android.com/docs/core/graphics/architecture) 理解平台行为，用 [RenderDoc](https://github.com/baldurk/renderdoc) 或设备支持的跟踪工具观察真实提交。

## 逐周目录

课程自检运行 `python3 examples/reference/audit.py --through 56`。验证环境见[课程验证记录](verification.md)。

原规划的学习内容和对应的验收任务见[逐周覆盖索引](coverage.md)。


### 图形数学与可编程管线

- [第 1 周 上下文与第一个三角形](lessons/01-pipeline.md#w01)
- [第 2 周 VBO、VAO、EBO 与索引](lessons/01-pipeline.md#w02)
- [第 3 周 向量、矩阵与变换顺序](lessons/01-pipeline.md#w03)
- [第 4 周 坐标空间、相机与投影](lessons/01-pipeline.md#w04)
- [第 5 周 图元、光栅化与插值](lessons/01-pipeline.md#w05)
- [第 6 周 深度、模板与混合](lessons/01-pipeline.md#w06)
- [第 7 周 UV、纹理过滤和 Mipmap](lessons/01-pipeline.md#w07)
- [第 8 周 GLSL 接口与基础复测](lessons/01-pipeline.md#w08)


### GL 资源、颜色与多通道渲染

- [第 9 周 GL 状态、绑定与资源所有权](lessons/02-resources.md#w09)
- [第 10 周 FBO、附件与 Viewport](lessons/02-resources.md#w10)
- [第 11 周 像素格式、行对齐、上传与读回](lessons/02-resources.md#w11)
- [第 12 周 线性光、sRGB 与预乘 Alpha](lessons/02-resources.md#w12)
- [第 13 周 MSAA、Resolve 与多个渲染目标](lessons/02-resources.md#w13)
- [第 14 周 全屏通道与 Ping-Pong](lessons/02-resources.md#w14)
- [第 15 周 Uniform、UBO 与参数更新](lessons/02-resources.md#w15)
- [第 16 周 通道依赖、资源生命周期与回归](lessons/02-resources.md#w16)


### 特效专项

- [第 17 周 UV、时间函数与 SDF 抗锯齿](lessons/03-effects.md#w17)
- [第 18 周 噪声、位移采样与溶解](lessons/03-effects.md#w18)
- [第 19 周 调色矩阵、曲线和 3D LUT](lessons/03-effects.md#w19)
- [第 20 周 高斯近似、可分离卷积与降采样](lessons/03-effects.md#w20)
- [第 21 周 HDR、Bloom 与色调映射](lessons/03-effects.md#w21)
- [第 22 周 双输入合成、转场与关键帧](lessons/03-effects.md#w22)
- [第 23 周 粒子生命周期、广告牌与实例化](lessons/03-effects.md#w23)
- [第 24 周 屏幕空间描边、景深与特效工作台](lessons/03-effects.md#w24)


### 进阶 3D 渲染

- [第 25 周 网格、法线、切线空间与基础光照](lessons/04-rendering.md#w25)
- [第 26 周 阴影贴图、深度偏移与 PCF](lessons/04-rendering.md#w26)
- [第 27 周 PBR、粗糙度、金属度与 BRDF](lessons/04-rendering.md#w27)
- [第 28 周 Cubemap、环境光与 IBL](lessons/04-rendering.md#w28)
- [第 29 周 前向、延迟渲染与透明合成](lessons/04-rendering.md#w29)
- [第 30 周 glTF、场景树与材质读取](lessons/04-rendering.md#w30)
- [第 31 周 四元数、骨骼与蒙皮](lessons/04-rendering.md#w31)
- [第 32 周 模型查看器与 3D 渲染阶段验收](lessons/04-rendering.md#w32)


### Android EGL、相机与视频

- [第 33 周 EGLDisplay、EGLConfig、Context 与 Surface](lessons/05-android.md#w33)
- [第 34 周 渲染线程、生命周期与 Surface 重建](lessons/05-android.md#w34)
- [第 35 周 BufferQueue、SurfaceTexture 与外部纹理](lessons/05-android.md#w35)
- [第 36 周 MediaCodec 解码、时间戳与帧顺序](lessons/05-android.md#w36)
- [第 37 周 YUV、RGB、色域与传递函数](lessons/05-android.md#w37)
- [第 38 周 OES 到 2D 纹理及视频效果链](lessons/05-android.md#w38)
- [第 39 周 编码 Surface、呈现时间与导出](lessons/05-android.md#w39)
- [第 40 周 视频链路阶段验收](lessons/05-android.md#w40)


### 抓帧、性能、同步与设备兼容

- [第 41 周 抓帧、调试标签与最小复现](lessons/06-performance.md#w41)
- [第 42 周 CPU 提交、GPU 执行与呈现节奏](lessons/06-performance.md#w42)
- [第 43 周 批处理、实例化与剔除](lessons/06-performance.md#w43)
- [第 44 周 Overdraw、带宽、格式与分辨率](lessons/06-performance.md#w44)
- [第 45 周 流式上传、PBO、Fence 与读回](lessons/06-performance.md#w45)
- [第 46 周 Compute Shader、SSBO 与内存屏障](lessons/06-performance.md#w46)
- [第 47 周 能力表、上下文丢失和降级](lessons/06-performance.md#w47)
- [第 48 周 性能与故障综合复测](lessons/06-performance.md#w48)


### 综合项目：桌面 3D 渲染器与 Android 视频特效

- [第 49 周 冻结 3D 渲染器的功能与测试场景](lessons/07-capstones.md#w49)
- [第 50 周 整合光照、阴影、HDR 与调试缓冲](lessons/07-capstones.md#w50)
- [第 51 周 3D 画质诊断与性能定位](lessons/07-capstones.md#w51)
- [第 52 周 3D 渲染器交付验收](lessons/07-capstones.md#w52)
- [第 53 周 整合 Android 实时特效链](lessons/07-capstones.md#w53)
- [第 54 周 对齐 Android 预览与导出](lessons/07-capstones.md#w54)
- [第 55 周 稳定性、持续负载和故障恢复](lessons/07-capstones.md#w55)
- [第 56 周 最终验收与技术复盘](lessons/07-capstones.md#w56)
