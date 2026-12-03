# GPU 工作量实验记录

实验日期 2026-12-04。Android 16 API 36、x86_64 Google APIs Debug，fingerprint 为 `google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`。渲染器为 `Android Emulator OpenGL ES Translator (ANGLE … SwiftShader Device (Subzero) …)`，Perfetto Trace Processor v59.1。四种运行的 512×512 结束帧 CRC 相同，均为 2026370920。

| 运行顺序 | 绘制次数/帧 | 提交 P50 ms | 围栏 P50 ms | 围栏 P95 ms | EGL 交换 | 交换间隔 P95 ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 9 → 1 · 多次 | 9 | 0.106 | 21.122 | 67.034 | 60 | 159.992 |
| 9 → 1 · 单次 | 1 | 0.088 | 27.698 | 96.221 | 60 | 160.208 |
| 1 → 9 · 单次 | 1 | 0.102 | 14.510 | 91.819 | 60 | 196.446 |
| 1 → 9 · 多次 | 9 | 0.126 | 24.008 | 116.186 | 60 | 169.903 |

GPU render-stage 行为 0，四次各只有一个根窗口 FrameTimeline Surface 记录。GLSurfaceView 的交换序列由 GLThread `eglSwapBuffers` 独立核对。围栏和交换结果在两轮间未表现出一致改善，本实验未测真机 GPU、计数器或呈现时延。
