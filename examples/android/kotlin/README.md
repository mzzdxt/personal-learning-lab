# Kotlin 三角形练习

将 [TriangleRenderer.kt](TriangleRenderer.kt) 放进已有的 Android Kotlin App 源码。在 Activity 的 onCreate 中调用 `setContentView(createTriangleSurface(this))`，并将 Activity 的 onPause、onResume 对应转给返回的 GLSurfaceView。要求 GLES 3.0。用中心红色、角落背景色验证绘制。

顶点着色器通过 gl_VertexID 取得三个常量位置，便于第 1 周单独练习 Context、Viewport、编译和链接。第 2 周再把顶点位置移到 VBO。试着把 Viewport 设为 0×0，或破坏片元着色器的一行，分别用像素和日志定位。

主实验提供独立 SDK 构建脚本与视频代码。Kotlin 文件可以独立接入现有 Gradle 工程，相关代码的环境验证见[课程验证记录](../../../docs/verification.md)。
