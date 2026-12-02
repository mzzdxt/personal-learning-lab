# 实验 08 · 给一半画面去掉色彩

对应文章 [视频画面怎样经过一段着色器？](../../articles/08-split-grayscale.md)。

## 运行着色器

```bash
./labs/01-inspect-mp4/run.sh
./gradlew :app:installDebug
adb push labs/01-inspect-mp4/out/flash-tone.mp4 /sdcard/Download/
```

1. 在「剪辑与特效」打开 `flash-tone.mp4`。暂停在打开后的第一张画面，观察左右都有颜色。
2. 勾选「分屏灰度（精确裁剪时导出）」。App 从当前源位置重新准备预览，左侧保留色彩，右侧变灰。点「播放预览」可观察分界在连续帧中的位置。
3. 保留起止值 2400 与 4400，点「精确裁剪」，再用「预览导出」和「保存 MP4」检查输出。如果保存为 `android-split.mp4`，可以在桌面验证。

## 量化左右两侧

```bash
mkdir -p labs/08-split-grayscale/out
adb pull /sdcard/Download/android-split.mp4 labs/08-split-grayscale/out/
python3 labs/08-split-grayscale/probe_rgb.py labs/01-inspect-mp4/out/flash-tone.mp4
python3 labs/08-split-grayscale/probe_rgb.py --expect-split labs/08-split-grayscale/out/android-split.mp4
```

脚本解码第一帧并缩放到 320×180。在左右各自靠内的矩形中，计算每个像素最大、最小 RGB 通道的差。差大于 16 的像素计为有明显色彩。把采样区放在离中线和边框都有距离的位置，可以减少编码色度采样及缩放边缘造成的误判。

脚本也可读取 PNG 截图。用 `--crop 宽:高:左:上` 指定视频在截图中的显示矩形，先截取视频画面再执行同一统计。截图裁剪坐标随设备大小变化。

[本次测量与设备记录](results.md)

[Media3 GlEffect](https://developer.android.com/reference/androidx/media3/effect/GlEffect) · [BaseGlShaderProgram](https://developer.android.com/reference/androidx/media3/effect/BaseGlShaderProgram)
