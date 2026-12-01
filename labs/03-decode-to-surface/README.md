# 实验 03 · 跟踪压缩包、解码帧与 Surface

对应文章 [压缩数据怎样变回画面？](../../articles/03-decode-to-surface.md)。

## 查看同一素材的包和帧

需要 Bash、FFmpeg（含 libx264）、ffprobe 与 Python 3。在仓库根目录运行：

```bash
./labs/03-decode-to-surface/run.sh
```

脚本用[实验 01](../01-inspect-mp4/README.md)的生成过程重建 `flash-tone.mp4`，并分别导出压缩包和解码帧列表到本实验的 `out/`。它验证两侧各有 180 项、输出按 PTS 排列、输入顺序与输出不同，以及素材包含 B 帧。保留 FFprobe 输出的秒单位，App 里用 Android API 返回的微秒单位。

## 用 Android 先渲染，再只解码

```bash
./gradlew :app:installDebug
adb push labs/01-inspect-mp4/out/flash-tone.mp4 /sdcard/Download/
```

1. 打开 App，进入「解码实验」，保留「将输出帧提交到画面」。点击「选择并解码视频」，选择刚复制的 `flash-tone.mp4`。
2. 观察预览区域约 6 秒的画面。解码结束后抄下样本数、输出帧数、提交 Surface 帧数、渲染回调次数和前几个 PTS。
3. 关闭「将输出帧提交到画面」，点击「再次解码」。比较两次的输入、输出和渲染记录。
4. 可以重新启用渲染并再次解码，点击「停止解码」后再启动一次，确认重启会从第一帧重新开始。

实验只选择第一条视频轨，预览使用固定尺寸区域。渲染开启时用首帧输出 PTS 锚定单调时钟，再用后续 PTS 的差值安排提交时刻。关闭时，把解出的帧直接归还给解码器。渲染次数是结束观测窗口内的 `onFrameRendered` 回调数，较早的系统版本可能漏报。实际屏幕显示还经过 Surface 消费方和合成过程。

典型预期是两次都输入 180 个压缩样本、输出 180 帧并收到 EOS。渲染模式提交 180 帧，关闭渲染时提交和渲染回调计数均为 0。

[本次测量与设备记录](results.md)

[MediaExtractor](https://developer.android.com/reference/android/media/MediaExtractor) · [MediaCodec](https://developer.android.com/reference/android/media/MediaCodec) · [ffprobe](https://ffmpeg.org/ffprobe.html)
