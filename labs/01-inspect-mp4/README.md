# 实验 01 · 拆开两份 MP4

对应文章 [一个 MP4 里到底装了什么？](../../articles/01-inside-an-mp4.md)。

## 生成素材并查看轨道

在仓库根目录运行，需 Bash、FFmpeg（含 libx264）与 ffprobe。

```bash
./labs/01-inspect-mp4/run.sh
cd labs/01-inspect-mp4/out
ffprobe -v error -show_format -show_streams -of json flash-tone.mp4
ffprobe -v error -show_format -show_streams -of json video-only.mp4
cmp flash-tone.video.framehash video-only.video.framehash
head -n 8 flash-tone.video-packets.csv
awk -F, '$4 ~ /K/' flash-tone.video-packets.csv
```

`flash-tone.mp4` 是脚本合成的 6 秒、320×180、30 fps 视频。第 1 至 5 秒的起点设计为同时出现白块和短音。脚本以 H.264 与 AAC 编码。第二份文件通过流复制封装同一条视频轨。生成文件和完整报告位于 `out/`。

`cmp` 返回 0 表示两份视频包报告逐字节相同。报告记录包的时间戳、时长、字节数与散列。CSV 的列依次为段标记、PTS（秒）、DTS（秒）、标志。两份素材都使用 MP4 容器。ffprobe 的 `format_name` 会输出共用解封装器的格式名列表。

## 用 Android 核对

1. 构建并安装 App。可在 Android Studio 中运行 `app`，或用以下命令。
2. 在 App 内点「选择视频」，分别导入两个 MP4。先对照轨道数量，再检查 MIME、分辨率、采样率和声道数。

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb push labs/01-inspect-mp4/out/flash-tone.mp4 /sdcard/Download/
adb push labs/01-inspect-mp4/out/video-only.mp4 /sdcard/Download/
```

预期第一份有 `video/avc` 与 `audio/mp4a-latm` 两条轨道，第二份只有 `video/avc`。页面读取的是当前系统解封装器可识别的轨道元数据。后续解码实验会专门检查解码和渲染。

[本次测量与设备记录](results.md)

[ffprobe 官方选项](https://ffmpeg.org/ffprobe.html) · [Android MediaExtractor](https://developer.android.com/reference/android/media/MediaExtractor)
