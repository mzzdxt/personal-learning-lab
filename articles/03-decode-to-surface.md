# 压缩数据怎样变回画面？

打开一个六秒的 MP4，我从 Android 的解封装器里读到了这四个视频样本。它们的呈现时间依次是 0、100、33、67 毫秒。解码之后，交给预览窗口的顺序变成了 0、33、67、100 毫秒。

我做了一个只有解封装、解码和画面输出的 Android 实验。用同一份带 B 帧的 H.264 素材，分别记录喂进解码器的数据、取出的帧和 Surface 渲染回调。最后关掉画面输出，再跑一遍。

## 从 MP4 里拿到的是压缩样本

在 App 里选完文件，`MediaExtractor` 先识别容器和轨道。我选中第一条视频轨，每次把一个样本读入 `MediaCodec` 的输入缓冲，连同它的 PTS 一起提交。这个 PTS 来自 `extractor.sampleTime`，以微秒计，表示对应画面预计出现的位置。

在这段 320×180 的 H.264 视频里，头几个输入样本的字节数已经相差很多。解码器根据码流还原像素。对这份开启 B 帧的素材，部分画面依赖一个呈现时间更晚的参考画面。所以在给解码器喂数据时，我沿用解封装器给出的顺序。按 PTS 自己排序，会把依赖关系弄乱。[MediaExtractor](https://developer.android.com/reference/android/media/MediaExtractor)

## 解码输出把画面排回时间线

桌面上，我用 ffprobe 分别列出 `-show_packets` 和 `-show_frames`。下面每一列按自己的顺序排列，精确到毫秒。

| 顺位 | 压缩包 PTS | 解码帧 PTS | 解码帧类型 |
| --- | ---: | ---: | --- |
| 1 | 0 | 0 | I |
| 2 | 100 | 33 | B |
| 3 | 33 | 67 | B |
| 4 | 67 | 100 | P |

包和帧各有 180 项，呈现时间相同，顺序不同。Android 端也把最早四帧的输出 PTS 恢复到 0、33、67、100 毫秒。等解封装器读到末尾，我还要向解码器送一个 EOS（结束标记），再继续取输出，直到输出也带上 EOS。这样才能把此前还留在解码器里的帧拿全。[ffprobe](https://ffmpeg.org/ffprobe.html) · [MediaCodec](https://developer.android.com/reference/android/media/MediaCodec)

## 取到了帧，为什么还可以黑屏

配置解码器时，我给它一个 Surface。当 `dequeueOutputBuffer` 交出一个输出索引，App 再决定如何处理。提交给 Surface 时，我把首帧 PTS 对应到当前设备的单调时钟，再用之后的 PTS 差安排提交时刻。如果只想完成解码，调用 `releaseOutputBuffer(index, false)` 就能归还这帧。

这样就能分别观察三个环节。压缩样本进了多少，解码器交出了多少，以及其中有多少被送入显示链路。我在 API 34 模拟器上切换开关，两轮都解出了 180 帧。打开时提交了 180 帧，收到 180 次渲染回调，预览区能看到测试图。关闭时没有提交新帧，两个计数都是 0。页面用提示层遮住可能留在预览区的旧帧，这一轮是否提交由计数判断。至于画面是否真的显示，还可以结合 Surface 回调与预览检查，尤其是在渲染回调可能漏报的系统版本上。[MediaCodec](https://developer.android.com/reference/android/media/MediaCodec)

以后遇到黑屏，我会先各看一眼这三个计数。只输入样本还看不到输出时，可以查输入格式和是否正确结束。已经解出了帧，就继续检查 Surface、释放方式和提交时间。下一篇把这套观察方法用到拖动进度条，看看关键帧怎样影响定位时看到的第一帧。

[复现步骤与素材](../labs/03-decode-to-surface/README.md)
