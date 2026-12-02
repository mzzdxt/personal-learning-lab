# 实验 06 · 定位一次播放卡顿

对应文章 [播放器卡住，是在等数据，还是来不及画？](../../articles/06-playback-stalls.md)。

## 从同一档编码准备两个入口

从仓库根目录运行，需要 Bash、FFmpeg（含 libx264）和 Python 3。

```bash
./labs/06-playback-stalls/run.sh
./gradlew :app:installDebug
adb push labs/06-playback-stalls/out/local-low.mp4 /sdcard/Download/
adb reverse tcp:8765 tcp:8765
printf '160\n' > labs/05-hls-adaptation/out/rate-kbps
python3 -u labs/05-hls-adaptation/serve.py
```

脚本复用[实验 05](../05-hls-adaptation/README.md)的低档 HLS，流复制成 `local-low.mp4`。它解码并比对两个输入的前 60 帧内容。实验统一使用 256×144、30 fps 的素材。服务按请求开始时的设定发送分段。多个设备同时连接时，在 adb 命令加 `-s <设备序列号>`。

## 先播本地，再播限速 HLS

1. 在另一终端运行 `adb logcat -v brief -s MediaLabPlayback:I`。
2. App 的「播放器」打开 `local-low.mp4`。等首帧，点「播放」，让它向前播十几秒后暂停。记录打开到首帧、再缓冲和渲染器丢帧。
3. 点「打开 HLS」，输入 `http://127.0.0.1:8765/low/index.m3u8`，确认后点「播放」。这里用低档媒体列表固定清晰度。服务保持 160 kb/s，等播放器已开始播放并出现 `rebuffer_start`。
4. 在第三个终端写入 `printf '6000\n' > labs/05-hls-adaptation/out/rate-kbps`。等 `rebuffer_end reason=ready` 和播放位置继续前进，再对照两边日志。已经开始的分段沿用之前的限速。

## 日志怎么读

- `first_frame` 统计本次播放器开始准备到首帧到达 Surface 的时间。初次加载等待纳入这项指标。
- `rebuffer_start` 出现在已经正常播放、仍希望继续播放的情况下进入缓冲。主动定位触发的等待单独处理。恢复、暂停或中断时，`rebuffer_end` 记录这段已经发生的等待。
- `state` 包含播放位置、当前缓冲量、累计再缓冲次数及总时长，以及视频渲染器累计丢弃的缓冲数。

[本次测量与设备记录](results.md)

[Media3 播放分析](https://developer.android.com/media/media3/exoplayer/analytics) · [Media3 DecoderCounters](https://developer.android.com/reference/androidx/media3/exoplayer/DecoderCounters)
