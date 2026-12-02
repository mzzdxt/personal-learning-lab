# Android 音视频实验室

面向已有 Android/Kotlin 经验的移动端开发者。用一个实验室应用学习音视频采集、解码、播放、剪辑与实时通话，再把可复现的工程问题写成公众号文章。

- [学习目标、12 篇路线与验收标准](docs/roadmap.md)

## 公共基础

- [第 01 篇 · 一个 MP4 里到底装了什么？](articles/01-inside-an-mp4.md)
- [实验 01 · 拆开两份 MP4，比较轨道和视频包](labs/01-inspect-mp4/README.md)
- [第 02 篇 · 麦克风和摄像头交给 App 的是什么？](articles/02-capture-samples.md)
- [实验 02 · 读取原始音频与相机帧](labs/02-capture-samples/README.md)
- [第 03 篇 · 压缩数据怎样变回画面？](articles/03-decode-to-surface.md)
- [实验 03 · 跟踪压缩包、解码帧与 Surface](labs/03-decode-to-surface/README.md)

## 播放器

- [第 04 篇 · 拖到 2.4 秒，为什么画面会停在第 2 秒？](articles/04-local-playback-seek.md)
- [实验 04 · 对比精确定位与就近关键帧定位](labs/04-local-playback-seek/README.md)
- [第 05 篇 · 同一个网络视频，为什么能切换清晰度？](articles/05-hls-adaptation.md)
- [实验 05 · 让 HLS 在三档清晰度之间切换](labs/05-hls-adaptation/README.md)
- [第 06 篇 · 播放器卡住，是在等数据，还是来不及画？](articles/06-playback-stalls.md)
- [实验 06 · 定位一次播放卡顿](labs/06-playback-stalls/README.md)

## 剪辑与特效

- [第 07 篇 · 同一段视频裁两次，为什么一次更快、一次更准？](articles/07-trim-precision.md)
- [实验 07 · 对照裁剪精度](labs/07-trim-precision/README.md)
- [第 08 篇 · 视频画面怎样经过一段着色器？](articles/08-split-grayscale.md)
- [实验 08 · 给一半画面去掉色彩](labs/08-split-grayscale/README.md)
- [第 09 篇 · 预览和导出是同一帧，为什么看起来还是有差别？](articles/09-editor-parity.md)
- [实验 09 · 对齐预览与导出，测量音画偏差](labs/09-editor-parity/README.md)

## 实时通话

- [第 10 篇 · 两台 Android 怎样建立一对一通话？](articles/10-webrtc-call.md)
- [实验 10 · 建立并结束一对一通话](labs/10-webrtc-call/README.md)
- [第 11 篇 · 为什么能交换信令，却不一定能通话？](articles/11-ice-turn.md)
- [实验 11 · 核对 ICE 直连与 TURN 中继](labs/11-ice-turn/README.md)
- [第 12 篇 · 通话为什么会突然变糊或停住？](articles/12-rtc-quality.md)
- [实验 12 · 在同一条通话里模拟弱网并观察恢复](labs/12-rtc-quality/README.md)

## 运行实验室

Android Studio 可打开仓库根目录，也可用 JDK 17 和 Android SDK 36 运行 `./gradlew :app:assembleDebug`。各实验列出所需依赖和运行命令。素材实验用到 FFmpeg（含 libx264）和 ffprobe，中继与弱网实验需要 Go。
