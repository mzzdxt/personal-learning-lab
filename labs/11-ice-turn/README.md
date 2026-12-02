# 实验 11 · 核对 ICE 直连与 TURN 中继

对应文章 [为什么能交换信令，却不一定能通话？](../../articles/11-ice-turn.md)。

## 测直连

按[实验 10](../10-webrtc-call/README.md)启动服务和两台同网络的 Android 设备。关闭两端「仅 TURN 中继」，加入相同房间。实验模式在这一轮使用空 ICE 服务列表。两端显示选中的候选对并持续收发音视频后，记下 `ice_selected`，然后挂断。

```bash
adb -s emulator-5554 logcat -v brief -s MediaLabCall:I
adb -s emulator-5558 logcat -v brief -s MediaLabCall:I
```

## 强制走 TURN

准备 Go 1.20 或更新的工具链。以下命令在仓库根目录运行。两台设备通过 ADB 反向端口映射连接开发机上的 TURN TCP 监听端口。TURN 同时在开发机回环网卡上分配两个 UDP 端口，UDP 转发留在开发机。把示例密码换成本次实验生成的值。

```bash
export MEDIA_LAB_TURN_USER=media-lab
export MEDIA_LAB_TURN_PASSWORD=replace-with-your-lab-password
(cd labs/11-ice-turn/relay && go run . -listen 127.0.0.1:3481 -relay-ip 127.0.0.1)
```

在另一终端设置相同变量，启动带 TURN 配置的回环信令。在默认信令服务仍开着时，可用独立端口 8770。

```bash
python3 -u labs/10-webrtc-call/signal.py --port 8770 \
  --turn-url 'turn:127.0.0.1:3481?transport=tcp'
```

```bash
for device in emulator-5554 emulator-5558; do
  adb -s "$device" reverse tcp:8766 tcp:8770
  adb -s "$device" reverse tcp:3481 tcp:3481
done
```

两端保留 App 内的回环信令地址，勾选「仅 TURN 中继」，再加入房间。等两端显示 `relay → relay (udp)`，对照 `candidate`、`ice_selected` 与 `media` 日志。收到远端画面、确认四项计数增长后，从一端挂断并检查另一端收到 `peer_left`。

Go 进程只允许向同一个中继主机地址转发，适用于本双端对照。在这条路径上，客户端连接 TURN 使用 TCP，候选端口间的通信使用 UDP。Android 的实验日志只记录候选类型、协议和错误码。

[本次测量与设备记录](results.md)

[TURN RFC 8656](https://www.rfc-editor.org/rfc/rfc8656.html) · [WebRTC Stats](https://www.w3.org/TR/webrtc-stats/) · [Pion TURN](https://github.com/pion/turn)
