# 实验 09 · 对齐预览与导出，测量音画偏差

对应文章 [预览和导出是同一帧，为什么看起来还是有差别？](../../articles/09-editor-parity.md)。

## 准备同一段素材

从仓库根目录运行，需要 Bash、FFmpeg 7（含 libx264）、ffprobe 和 Python 3。脚本生成实验 01 的原始视频和无 B 帧版本。无 B 帧版本重新编码视频，复制原音轨。

```bash
./labs/09-editor-parity/run.sh
./gradlew :app:installDebug
adb push labs/01-inspect-mp4/out/flash-tone.mp4 /sdcard/Download/
adb push labs/09-editor-parity/out/flash-tone-no-b.mp4 /sdcard/Download/
```

## 对齐并比较首帧

1. 在 Android 编辑器打开 `flash-tone.mp4`，勾选「分屏灰度」，设置 2400–4400 ms。
2. 点「预览区间」。等画面停在源时间码 `00:00:02.400`，截取第一帧。
3. 点「精确裁剪」，完成后点「预览导出」。保持暂停，截取第一帧。用「保存 MP4」把文件存成 `export-with-b.mp4`。
4. 把两张截图分别存成 `range-preview.png`、`export-preview.png`。用下列脚本裁出同一视频区域并逐像素比较。裁剪坐标来自 1080×1920 的测试设备，换设备时按视频显示区域更新。

```bash
out=labs/09-editor-parity/out
python3 labs/09-editor-parity/compare_frames.py --crop 838:472:121:231 \
  "$out/range-preview.png" "$out/export-preview.png"
```

## 测量音画标记与尾帧

在相同设置下导出无 B 帧素材，保存为 `export-no-b.mp4`。如要复测滤镜开关的影响，也可关闭滤镜导出原素材，保存为 `export-without-filter.mp4`。

把导出文件复制到 `out/` 后运行：

```bash
out=labs/09-editor-parity/out
python3 labs/09-editor-parity/measure_sync.py \
  labs/01-inspect-mp4/out/flash-tone.mp4 \
  "$out/export-with-b.mp4" "$out/export-no-b.mp4"
```

脚本在源素材白块范围内取左半区 24×24 像素，识别灰度值至少为 246 且覆盖区域至少 95% 的帧。闪光时间取该段首帧 PTS。声音用 FFmpeg 的 `silencedetect` 找出 40–160 ms 的短音，保留时间戳。报告为短音开始时间减去闪光时间，正数表示声音较晚。此脚本适用于本实验素材，检测阈值取自测试图和当前导出的亮度分布。

[本次测量与设备记录](results.md)

[Media3 视频效果](https://developer.android.com/media/media3/transformer/transformations#custom-video-effects) · [FFmpeg silencedetect](https://ffmpeg.org/ffmpeg-filters.html#silencedetect)
