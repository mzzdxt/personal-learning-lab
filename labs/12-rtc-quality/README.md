# 实验 12 · 在同一条通话里模拟弱网并观察恢复

对应文章 [通话为什么会突然变糊或停住？](../../articles/12-rtc-quality.md)。

## 准备一条可持续观测的中继通话

构建并安装最新的实验室 App。复用 [实验 11 的依赖、信令服务与 ADB 映射](../11-ice-turn/README.md)。以下命令使用独立的 TURN 端口 3482 和信令端口 8771，在仓库根目录运行。TURN 和信令进程使用相同的账号与密码环境变量。

```bash
python3 labs/12-rtc-quality/set_profile.py labs/12-rtc-quality/out/profile.json clean
(cd labs/11-ice-turn/relay && go run . -listen 127.0.0.1:3482 \
  -relay-ip 127.0.0.1 -profile ../../12-rtc-quality/out/profile.json)
```

在另一终端启动信令，并将下列设备序列号替换成实际值。

```bash
python3 -u labs/10-webrtc-call/signal.py --port 8771 \
  --turn-url 'turn:127.0.0.1:3482?transport=tcp'
```

```bash
for device in emulator-5554 emulator-5558; do
  adb -s "$device" reverse tcp:8766 tcp:8771
  adb -s "$device" reverse tcp:3482 tcp:3482
done
```

给两端勾选「仅 TURN 中继」，加入同一房间。看到 `relay → relay (udp)` 和远端画面后，在两个终端分别开启日志。

```bash
adb -s emulator-5554 logcat -v threadtime -s MediaLabCall:I > labs/12-rtc-quality/out/left.log
adb -s emulator-5558 logcat -v threadtime -s MediaLabCall:I > labs/12-rtc-quality/out/right.log
```

## 保持通话，改两次条件

1. 先维持无额外延迟和丢包至少 15 秒，记录一组稳定基线。
2. 执行以下命令并记录时间。确认 TURN 打印新的 `profile` 参数后，保持通话至少 30 秒。

```bash
python3 labs/12-rtc-quality/set_profile.py labs/12-rtc-quality/out/profile.json weak
```

3. 清除弱网设置，继续通话至少 20 秒，观察恢复。

```bash
python3 labs/12-rtc-quality/set_profile.py labs/12-rtc-quality/out/profile.json clean
```

弱网配置在中继之间的两个转发方向各增加 120 ms 延迟，逐个报文随机浮动 ±30 ms，并以 22% 概率丢弃。信令走自己的端口。中继日志的 `random_drop` 和 `queue_drop` 计数从启动开始累计，配置切换时打印一次。前者用于核对实际发生的随机丢弃，后者可帮助识别是否触及延迟队列上限。房间、摄像头和 App 实例在整个对照期间保持一致。

## 保存证据

- 核对 `ice_selected`、连接状态、远端首帧和媒体计数。在每端选取各阶段内的 `quality` 记录，避开切换后最初 4 秒。RTT 取最近一次 ICE 连通检查结果，更新可能慢于每 2 秒一次的 App 统计。
- RTT 和 RTP 抖动从秒换算为毫秒。相邻采样以同一个视频 RTP 统计项的时间戳相减，接收与解码帧率使用各自的帧数增量除以采样时长。
- 视频丢包率用 `max(ΔpacketsLost, 0) / (ΔpacketsReceived + max(ΔpacketsLost, 0))` 估算。迟到包可能使丢包计数回落，日志保留带符号的 `lost_delta`；缺字段或分母为零时保留 `na`。
- 对比同一端三个阶段的中位数和最低接收、解码帧率。端点的 RTP 丢包估计会受重传和统计窗口影响，与中继的随机丢包概率分别记录。

[本次测量与设备记录](results.md) · [WebRTC Stats 字段定义](https://www.w3.org/TR/webrtc-stats/)
