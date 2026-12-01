# 实验 04 · 对比精确定位与就近关键帧定位

对应文章 [拖到 2.4 秒，为什么画面会停在第 2 秒？](../../articles/04-local-playback-seek.md)。

## 先在桌面预测结果

在仓库根目录运行。需要 Bash、FFmpeg（含 libx264）、ffprobe 与 Python 3。

```bash
./labs/04-local-playback-seek/run.sh
```

脚本重建[实验 01](../01-inspect-mp4/README.md)的 `flash-tone.mp4`，沿用[实验 03](../03-decode-to-surface/README.md)的包、帧列表。输入为 30 fps 的六秒 MP4，每秒一个关键帧。脚本找出 2.4 秒前后的同步样本与第一个达到目标 PTS 的帧。预期同步样本在 2.0 和 3.0 秒，距离目标最近的是 2.0 秒。2.4 秒有对应的视频帧。

## 在 Android 上实验

```bash
./gradlew :app:installDebug
adb push labs/01-inspect-mp4/out/flash-tone.mp4 /sdcard/Download/
```

1. 从 App 首页进入「播放器」，打开 `flash-tone.mp4`。可以使用播放、暂停和进度条检查本地播放。
2. 点「精确定位到 2.4 秒」。页面会重新加载同一文件，等 0 秒的第一帧出现在暂停的预览中，再发出 2.4 秒定位请求。
3. 点「就近关键帧定位到 2.4 秒」。重复相同的准备过程，改用 `CLOSEST_SYNC`。
4. 比较两行结果中的请求位置、播放器位置、第一帧 PTS、偏差和等待时间。只保留其中一种策略时可以多跑几次，观察等待时间的波动。

App 用 `VideoFrameMetadataListener` 记录定位后第一帧在渲染前的 PTS，等待时间从发起定位到这个回调，准备阶段不计入。渲染前回调与最终显示之间可能还有处理。2.0 秒的素材有中央白块，2.4 秒处白块已经消失，可以进一步用暂停画面核对。

[本次测量与设备记录](results.md)

[Media3 SeekParameters](https://developer.android.com/reference/androidx/media3/exoplayer/SeekParameters) · [VideoFrameMetadataListener](https://developer.android.com/reference/androidx/media3/exoplayer/video/VideoFrameMetadataListener)
