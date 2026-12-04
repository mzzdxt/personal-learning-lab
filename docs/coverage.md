# 原规划逐周覆盖索引

从原定的 56 个周次核对讲义。每行指向对应的原理、例题、练习解析和验收任务，可用作结项时的知识点检查表。

## 第 1–8 周 · 图形数学与可编程管线

| 周次 | 原规划知识点 | 练习与验收 |
| --- | --- | --- |
| [01](lessons/01-pipeline.md#w01) | GL 上下文、清屏、顶点与片元着色器、首次绘制 | 检查设备信息、三角形像素、Shader 编译失败和零 Viewport |
| [02](lessons/01-pipeline.md#w02) | VBO、VAO、EBO、交错布局、索引 | 画索引四边形，从 stride、偏移和 VAO 追查顶点数据 |
| [03](lessons/01-pipeline.md#w03) | 向量、矩阵、齐次点与方向、变换次序 | 比较平移与缩放的乘法次序，手算点和局部坐标轴 |
| [04](lessons/01-pipeline.md#w04) | 模型到窗口空间、正交与透视、裁剪和相机 | 用已知点核对透视除法、Viewport 和宽高比 |
| [05](lessons/01-pipeline.md#w05) | 图元、剔除、光栅化、重心和透视正确插值 | 手算透视校正属性，复现反向绕序下的背面剔除 |
| [06](lessons/01-pipeline.md#w06) | 深度测试与写入、模板、透明混合和顺序 | 做遮挡与模板描边，按绘制顺序对照线性 RGB/Alpha |
| [07](lessons/01-pipeline.md#w07) | UV、寻址、过滤、Mipmap 与缩小混叠 | 对照棋盘纹理的三种过滤，区分轮廓锯齿和纹理闪烁 |
| [08](lessons/01-pipeline.md#w08) | GLSL 与 ESSL 接口、版本和精度、基础复测 | 验收纹理立方体，独立定位至少两类黑屏 |

## 第 9–16 周 · 资源、颜色与多通道

| 周次 | 原规划知识点 | 练习与验收 |
| --- | --- | --- |
| [09](lessons/02-resources.md#w09) | GL 状态机、对象绑定和资源所有权 | 识别纹理单元冲突与 scissor 状态泄漏 |
| [10](lessons/02-resources.md#w10) | FBO、附件、完整性、Viewport 和反馈回路 | 离屏再采样，核对缺附件和未覆盖区域，验证读写图像分离 |
| [11](lessons/02-resources.md#w11) | 像素格式、PACK/UNPACK 对齐、上传与读回 | 用 3×2 RGB8 检查奇数宽度的行错位及方向 |
| [12](lessons/02-resources.md#w12) | 线性光、sRGB、直通 Alpha、预乘 Alpha | 用灰阶与透明彩边复核编码、合成因子和 Alpha |
| [13](lessons/02-resources.md#w13) | MSAA、Resolve、多渲染目标 | 比较斜边，分别读取两张颜色附件并排查 Read Buffer |
| [14](lessons/02-resources.md#w14) | 全屏通道、Ping-Pong、颜色和深度读取 | 用 3×3 冲激逐通道核对横竖处理与输入尺寸 |
| [15](lessons/02-resources.md#w15) | Uniform、UBO、材质参数、更新与对齐 | 让两个程序共享相机块，核对 std140 偏移和绑定点 |
| [16](lessons/02-resources.md#w16) | 通道依赖、资源生命周期、尺寸重建与回归 | 记录通道依赖，改变大小并复现错误执行顺序 |

## 第 17–24 周 · 特效专项

| 周次 | 原规划知识点 | 练习与验收 |
| --- | --- | --- |
| [17](lessons/03-effects.md#w17) | UV、时间函数、SDF、抗锯齿边缘 | 测量两种分辨率下的圆角遮罩、扫描线与边缘宽度 |
| [18](lessons/03-effects.md#w18) | 噪声、位移采样、扭曲与溶解 | 固定种子，验证像素位移、纹理边界与溶解进度 |
| [19](lessons/03-effects.md#w19) | 颜色矩阵、曲线、曝光和 3D LUT | 用恒等 LUT、灰阶、RGB 色块和超界亮块核对颜色 |
| [20](lessons/03-effects.md#w20) | 卷积、高斯近似、分离核、降采样 | 用冲激比较直接和分离卷积，按相同模糊宽度测开销 |
| [21](lessons/03-effects.md#w21) | HDR 中间缓冲、亮区提取、Bloom、色调映射及降级 | 逐级读取亮块，验证浮点目标能力、通道顺序与降分辨率 |
| [22](lessons/03-effects.md#w22) | 双输入合成、擦除、位移、遮罩溶解与关键帧 | 对照进度端点、半程、PTS 与异形素材的 UV 映射 |
| [23](lessons/03-effects.md#w23) | 粒子发射和生命周期、广告牌、实例化、透明覆盖 | 分开改变提交次数和覆盖面积，复现错误深度写 |
| [24](lessons/03-effects.md#w24) | 屏幕空间描边、深度重建、景深和特效组合 | 用 Sobel 与前背景对照定位边缘溢出，为工作台留参考帧和基线 |

## 第 25–32 周 · 进阶 3D 渲染

| 周次 | 原规划知识点 | 练习与验收 |
| --- | --- | --- |
| [25](lessons/04-rendering.md#w25) | 网格、法线、切线空间、漫反射与高光 | 手算非均匀缩放后的法线逆转置，用斜面和镜像 UV 对照 |
| [26](lessons/04-rendering.md#w26) | 阴影贴图、光空间投影、偏移和 PCF | 读影图验证四点比较，复现痤疮和阴影脱离 |
| [27](lessons/04-rendering.md#w27) | PBR、粗糙度、金属度、BRDF 与材料颜色空间 | 用材质球单变量对比，手算 F₀ 与菲涅耳项 |
| [28](lessons/04-rendering.md#w28) | Cubemap、环境光、漫反射与镜面 IBL | 查六面方向、预滤波层和接缝，比较粗糙度变化 |
| [29](lessons/04-rendering.md#w29) | 前向、延迟、G-buffer、透明物体和带宽 | 用同一多光源场景对照两条路径与透明排序 |
| [30](lessons/04-rendering.md#w30) | glTF 子集、场景树、Accessor、坐标与材质 | 生成静态三角形，核对字节范围、父子变换和贴图参数 |
| [31](lessons/04-rendering.md#w31) | 四元数插值、绑定姿态、骨骼矩阵和蒙皮权重 | 用双关节顶点对照绑定位移、混合权重与符号处理 |
| [32](lessons/04-rendering.md#w32) | 模型查看器、相机、光照、阴影和材质调试视图 | 固定场景复查法线、影图和最终帧，定位首个异常缓冲 |

## 第 33–40 周 · Android EGL、相机与视频

| 周次 | 原规划知识点 | 练习与验收 |
| --- | --- | --- |
| [33](lessons/05-android.md#w33) | 自管 EGLDisplay、EGLConfig、Context、Surface | 复现创建、绑定、交换和释放，验证 Window 与 Pbuffer |
| [34](lessons/05-android.md#w34) | 渲染线程、生命周期、旋转、Surface 和 Context 重建 | 用代次日志隔离过期任务，验收资源恢复 |
| [35](lessons/05-android.md#w35) | BufferQueue、SurfaceTexture、OES 纹理、相机输入 | 用四角图核对每帧矩阵、裁剪、旋转和镜像 |
| [36](lessons/05-android.md#w36) | MediaCodec 解码、PTS、解码与呈现顺序 | 比对编号和时间戳，追查丢帧、重帧和时间轴漂移 |
| [37](lessons/05-android.md#w37) | YUV/RGB、转换矩阵、量化范围、色域和传递函数 | 用灰阶与颜色块区分黑白位偏移、错矩阵和重复转换 |
| [38](lessons/05-android.md#w38) | OES 到 2D、解码帧滤镜链、调色与模糊和遮罩的共享输入 | 用恒等通道和中间纹理逐步定位错误目标、偏色和反馈 |
| [39](lessons/05-android.md#w39) | 编码 Surface、呈现时间、导出、EOS 与复用 | 检查方向、效果、首中尾帧、帧数和 PTS |
| [40](lessons/05-android.md#w40) | 可切换输入的视频效果原型、预览导出与稳定性 | 固定片源复测重复进入退出、后台恢复和持续处理 |

## 第 41–48 周 · 抓帧、性能、同步与设备兼容

| 周次 | 原规划知识点 | 练习与验收 |
| --- | --- | --- |
| [41](lessons/06-performance.md#w41) | 抓帧、调试标签、GL 错误、状态与最小复现 | 从 draw 的纹理单元、FBO 和 Viewport 定位首次变黑 |
| [42](lessons/06-performance.md#w42) | CPU 提交、GPU 执行、计时有效性和帧节奏 | 记录三段时间线，用帧间隔和尾部延迟识别卡顿 |
| [43](lessons/06-performance.md#w43) | 批处理、实例化、状态切换、视锥剔除 | 固定画质比较 draw 数，复现实例数据步进和透明顺序问题 |
| [44](lessons/06-performance.md#w44) | Overdraw、带宽、附件格式和分辨率 | 算附件字节数，改变覆盖、分辨率和通道工作量复测 |
| [45](lessons/06-performance.md#w45) | 流式资源、PBO、Fence、同步和异步传输 | 用缓冲槽关联帧号、完成事件和像素，定位 CPU 等待 |
| [46](lessons/06-performance.md#w46) | Compute Shader、SSBO、Dispatch 边界和内存屏障 | 对照 CPU 数值及片元 Shader 路径，验证非整倍数尺寸 |
| [47](lessons/06-performance.md#w47) | 版本与扩展探测、格式能力、降级与 Context 丢失 | 强制缺能力路径，检查基础输出和资源重建 |
| [48](lessons/06-performance.md#w48) | 性能基线、假设、单变量对照、画质复核与设备条件 | 提交可证伪的优化报告、失败反例和补测条件 |

## 第 49–56 周 · 两个综合项目

| 周次 | 原规划知识点 | 练习与验收 |
| --- | --- | --- |
| [49](lessons/07-capstones.md#w49) | 桌面渲染器规格、通道图、固定场景和 glTF 子集 | 固定相机、光源、材质、附件和参考输出 |
| [50](lessons/07-capstones.md#w50) | 整合 PBR、阴影、HDR、深度/法线/材质/高亮调试 | 对同一帧检查中间资源，追查色彩和阴影故障 |
| [51](lessons/07-capstones.md#w51) | 3D 画质诊断、抓帧、性能因果验证 | 交付一个画质故障和一个性能假设的证据链 |
| [52](lessons/07-capstones.md#w52) | 独立构建、3D 项目交付、参考帧、诊断与优化记录 | 从空目录验证命令、像素容差和适用环境 |
| [53](lessons/07-capstones.md#w53) | Android 相机或视频输入、调色、模糊、遮罩和转场 | 校验效果顺序、开关、参数、恒等路径与固定帧 |
| [54](lessons/07-capstones.md#w54) | Android 预览与导出的一致性 | 用固定素材核对首中尾帧、颜色、方向、帧数和 PTS |
| [55](lessons/07-capstones.md#w55) | 重复进入退出、Surface 重建、持续负载与故障恢复 | 保留故障复现、资源趋势、帧耗时和恢复时间线 |
| [56](lessons/07-capstones.md#w56) | 两项目最终交付、能力边界、技术复盘与改进 | 汇总可复现命令、验证数据和具体补验任务 |

每章的学习任务可随读者环境复测。构建、实际渲染、Android 视频导出和真机性能各有对应的证据口径，已取得的结果和设备条件见[验证记录](verification.md)。两个项目的输入、输出、扩展练习和通过依据见[项目规格](projects.md)。
