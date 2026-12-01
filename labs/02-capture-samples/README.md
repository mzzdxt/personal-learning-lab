# 实验 02 · 读取原始音频与相机帧

对应文章 [麦克风和摄像头交给 App 的是什么？](../../articles/02-capture-samples.md)。

## 用同一份 PCM 做两次回放

在仓库根目录运行。需要 Bash、FFmpeg、ffprobe 和 Python 3。

```bash
./labs/02-capture-samples/run.sh
```

脚本生成 48 kHz、单声道、16 bit 小端 PCM 的 880 Hz 合成音，保存在 `out/tone.pcm`。用 48 kHz 与 24 kHz 两种采样率把相同字节写入 WAV 容器，再用 ffprobe 查看两个 WAV 的时长，用 Python 根据正向过零次数估算音高。可用任意播放器顺次打开 `out/tone-as-48000.wav` 和 `out/tone-as-24000.wav` 听差别。后者只改变播放端理解这些样本的速率，两个 WAV 的 PCM 负载相同。

## 用 Android 录制并回放

1. 在 Android Studio 中运行 `app`，或运行 `./gradlew :app:installDebug`。
2. 从首页进「采集实验」，点击「录制 3 秒」，授予麦克风权限。真机验证时，录音期间拍手一次。
3. 记录录音状态中的采样数、字节数、缓冲区大小、读取耗时和幅度峰值。点击「回放刚才的录音」，确认播放头到达 144,000 帧。真机上听拍手是否回放出来。
4. 该实验把录音保存在当前页面的内存里。退出页面即丢弃录音；应用无需文件权限。

## 对照相机背压

模拟器可选择后置合成摄像头（启动参数 `-camera-back emulated`）。使用真机可观察实际取景变化。

1. 在同一台设备、同一取景环境中，依次运行「基线」「慢分析 · 只保留最新帧」和「慢分析 · 阻塞生产」。
2. 每次先预热 4 帧，再统计 24 帧。基线没有注入阻塞；两组慢分析都在释放 `ImageProxy` 前等待 120 ms。阻塞生产的队列配置深度为 6。
3. 抄下画幅、Y/U/V 三平面的行步长与像素步长，以及帧时间戳、回调到达时间各自的间隔中位数和 P95。
4. 每组测量时同时观察预览的流畅度。帧时间戳间隔和应用回调间隔各从自己的时钟计算，避免把两个时钟直接相减。相机策略对预览影响另用肉眼观察，定量验证可通过额外的预览时间戳实验完成。

[本次测量和设备记录](results.md)

[AudioRecord](https://developer.android.com/reference/android/media/AudioRecord) · [AudioTrack](https://developer.android.com/reference/android/media/AudioTrack) · [CameraX 图像分析](https://developer.android.com/media/camera/camerax/analyze)
