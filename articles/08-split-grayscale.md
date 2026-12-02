# 视频画面怎样经过一段着色器？

我想在 Android 编辑器上做一个可以当场检查的滤镜。画面左半边保留颜色，右半边变灰。只要中线落错位置，或其中一半意外被翻转，测试素材就会露出问题。这个简单效果能把一帧画面怎样变成纹理、怎样被着色器读写说清楚。

## 给同一张纹理两套处理规则

解码器输出的画面进入 Media3 的视频处理管线。到自定义 GL 程序这一步，我收到的是一张二维纹理的标识，另有输出目标和当前帧时间。顶点着色器把四个顶点放到裁剪坐标的四角。它同时把横纵坐标从 −1 到 +1 换算成纹理坐标的 0 到 1。这个换算决定了输出每个像素该向原帧的哪里取色。

片元着色器用纹理坐标采样。横坐标小于 0.5 时原样交出颜色，从 0.5 起则计算亮度并写入三个 RGB 通道。三个通道相等，颜色就落在灰度轴上。

```glsl
vec4 color = texture2D(uInputTexture, vTexturePosition);
if (vTexturePosition.x >= 0.5) {
    float gray = dot(color.rgb, uLumaWeights);
    color.rgb = vec3(gray);
}
```

这里所用的权重取决于输入的颜色空间。Media3 为 SDR 效果提供线性 BT.709，为 HDR 效果提供线性 BT.2020。我给两种输入分别设了亮度权重。这一次的设备测量使用 SDR 素材。[Media3 GlEffect](https://developer.android.com/reference/androidx/media3/effect/GlEffect)

## Android 代码负责把一帧交给 GPU

每次处理新帧时，Kotlin 代码绑定输入纹理，将顶点和统一变量传给 OpenGL ES，再提交四个顶点绘制整个画面。输出尺寸仍沿用输入尺寸。Media3 管理场景里的输入输出纹理，着色器程序在工作结束后释放。预览和精确导出从同一个效果定义各自创建程序，前者把画面交给屏幕，后者把处理过的帧交给编码器。[BaseGlShaderProgram](https://developer.android.com/reference/androidx/media3/effect/BaseGlShaderProgram) · [Media3 自定义视频效果](https://developer.android.com/media/media3/transformer/transformations)

## 用像素判断到底灰了哪一边

我分别测量左右两块区域。一个像素的最大和最小 RGB 通道相差越大，代表三个通道越不相等。实验把差大于 16 的像素计为有明显色彩。它也避开了中线附近，那里容易受缩放和色度采样的影响。

在 API 34 模拟器上，同一首帧勾选滤镜前后，左侧有明显色彩的像素均约 99.3%，右侧则从 100% 变为 0%。我随后解码精确导出的 MP4，确认右半仍为灰度，画面尺寸和 AAC 音轨也保留了下来。

下一篇会再把预览与导出定位到同一张画面，同时检查效果处理之后的音画时间差。

[复现步骤与数据](../labs/08-split-grayscale/README.md)
