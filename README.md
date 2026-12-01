# Android 音视频实验室

面向已有 Android/Kotlin 经验的移动端开发者。用一个实验室应用学习音视频采集、解码、播放、剪辑与实时通话，再把可复现的工程问题写成公众号文章。

- [学习目标、12 篇路线与验收标准](docs/roadmap.md)
- [第 01 篇 · 一个 MP4 里到底装了什么？](articles/01-inside-an-mp4.md)
- [实验 01 · 拆开两份 MP4，比较轨道和视频包](labs/01-inspect-mp4/README.md)
- [第 02 篇 · 麦克风和摄像头交给 App 的是什么？](articles/02-capture-samples.md)
- [实验 02 · 读取原始音频与相机帧](labs/02-capture-samples/README.md)

实验室目前提供媒体轨道检查、PCM 录制回放和 CameraX 帧分析。Android Studio 可打开仓库根目录，也可用 JDK 17 和 Android SDK 36 运行 `./gradlew :app:assembleDebug`。命令行实验需要 FFmpeg（含 libx264）和 ffprobe。
