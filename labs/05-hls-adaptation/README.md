# 实验 05 · 让 HLS 在三档清晰度之间切换

对应文章 [同一个网络视频，为什么能切换清晰度？](../../articles/05-hls-adaptation.md)。

## 生成播放列表与分段

从仓库根目录运行，需要 Bash、FFmpeg（含 libx264）和 Python 3。

```bash
./labs/05-hls-adaptation/run.sh
python3 -u labs/05-hls-adaptation/serve.py
```

生成文件位于 `labs/05-hls-adaptation/out/`。主播放列表 `master.m3u8` 指向低、中、高三档媒体列表。每档有 48 个两秒 MPEG-TS 分段，包含 H.264 视频和 AAC 音频，使用统一关键帧间隔。

## 在同一次播放中变更速率

另开一个终端，安装应用并桥接设备到开发机的回环端口。如果连接了多个 Android 设备，给 adb 增加 `-s <设备序列号>`。

```bash
./gradlew :app:installDebug
adb reverse tcp:8765 tcp:8765
rate_file=labs/05-hls-adaptation/out/rate-kbps
printf '6000\n' > "$rate_file"
adb logcat -v brief -s MediaLabPlayback:I
```

1. 在 App 的「播放器」选择「打开 HLS」，确认 `http://127.0.0.1:8765/master.m3u8`，等第一帧出现在暂停预览。
2. 诊断刚显示 640×360 时，在第三个终端写入 `printf '420\n' > labs/05-hls-adaptation/out/rate-kbps`，随后点「播放」，直到看到 256×144。
3. 写回 `printf '6000\n' > labs/05-hls-adaptation/out/rate-kbps`，继续播放直到恢复 640×360。
4. 对照两边日志。服务器记录实际请求的分段、限速、字节数与完成时间。App 日志用 `video` 记录视频渲染器输入格式，用 `bandwidth` 记录带宽估算。留意估算变化、分段请求、输入格式变化分别出现的时间。

限速按每个媒体分段请求开始时读取的值执行。已在传输的分段沿用原速率，已缓冲的画面也会继续播放。降速恢复期间允许经过中档。若停在高档很久，可以重新打开流并在播放刚开始时降速，以免大部分点播素材已经缓冲完毕。服务仅监听开发机回环。App 也接受 HTTPS HLS 地址。

[本次测量与设备记录](results.md)

[Media3 HLS](https://developer.android.com/media/media3/exoplayer/hls) · [自适应轨道选择](https://developer.android.com/reference/androidx/media3/exoplayer/trackselection/AdaptiveTrackSelection)
