# 实验 07 · 对照裁剪精度

对应文章 [同一段视频裁两次，为什么一次更快、一次更准？](../../articles/07-trim-precision.md)。

## 桌面对照

从仓库根目录运行。需要 Bash、FFmpeg（含 libx264）、ffprobe 和 Python 3。

```bash
./labs/07-trim-precision/run.sh
```

脚本重建实验 01 的六秒有声样本。目标区间是 2,400–4,400 ms。关键帧方案把起点取到前一个同步样本 2,000 ms，再复制压缩流。精确方案从 2,400 ms 解码到需要的画面，重新编码 H.264 和 AAC。实际文件时长由 ffprobe 测得。

两份结果位于 `labs/07-trim-precision/out/`。脚本取输出的第一帧，与源视频各帧的缩小灰度图算均方差，报告最相近的源帧和次近误差，避免把新文件归零的 PTS 当作原始切点。

## 用 Android 编辑器重做

```bash
./gradlew :app:installDebug
adb push labs/01-inspect-mp4/out/flash-tone.mp4 /sdcard/Download/
```

1. 从 App 首页进入「剪辑与特效」，选择 `flash-tone.mp4`，保留起止值 2400 与 4400。
2. 点击「关键帧裁剪」，查看计划起点、Transformer 报告的音视频处理路径、导出耗时、时长和大小。可用「预览最近导出」播放结果。用「保存 MP4」另存为 `android-sync.mp4`。
3. 点击「精确裁剪」，检查同样的指标，另存为 `android-exact.mp4`。
4. 若将两个文件保存到了设备的 Download 目录，可拉回电脑重新识别首帧。

```bash
adb pull /sdcard/Download/android-sync.mp4 labs/07-trim-precision/out/
adb pull /sdcard/Download/android-exact.mp4 labs/07-trim-precision/out/
python3 labs/07-trim-precision/identify_start.py \
  labs/01-inspect-mp4/out/flash-tone.mp4 \
  labs/07-trim-precision/out/android-sync.mp4 \
  labs/07-trim-precision/out/android-exact.mp4
```

表中的起点偏差以源视频为基准。导出的时长和大小也会受结束点、音频包和编码设置影响。

[本次测量与设备记录](results.md)

[Media3 Transformer 编辑](https://developer.android.com/media/media3/transformer/transformations) · [ExportResult](https://developer.android.com/reference/androidx/media3/transformer/ExportResult)
