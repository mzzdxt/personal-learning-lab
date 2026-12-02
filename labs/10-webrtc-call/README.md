# 实验 10 · 建立并结束一对一通话

对应文章 [两台 Android 怎样建立一对一通话？](../../articles/10-webrtc-call.md)。

## 在开发机启动信令服务

从仓库根目录运行，服务仅监听开发机回环，使用 Python 3 标准库。

```bash
python3 -u labs/10-webrtc-call/signal.py
```

端点为 `http://127.0.0.1:8766`。服务按房间分配发起方与应答方，转发 Offer、Answer、ICE 候选和离开事件。日志记录事件类型。媒体走 WebRTC 选中的网络路径。

## 两端加入

准备两台处于可互通网络上的 Android 设备，或两个处于同一虚拟 Wi-Fi 的模拟器。每个设备分别安装与转发信令端口，以下用模拟器序列号举例。

```bash
./gradlew :app:assembleDebug
for device in emulator-5554 emulator-5558; do
  adb -s "$device" install -r app/build/outputs/apk/debug/app-debug.apk
  adb -s "$device" reverse tcp:8766 tcp:8766
done
```

1. 两端进入「实时通话」，保留回环信令地址，填写相同房间。
2. 第一端点「加入房间」，授权相机和麦克风，再让第二端加入。
3. 两端应进入「通话已连接」，本机与对端应有画面。等两次统计刷新，检查两种媒体的双向 RTP 字节数。真机可各说一句短语验证语音收听。
4. 一端点「挂断」，另一端应收到「对端已挂断」，两端释放相机和媒体连接。可以用相同房间重新发起。

```bash
adb -s emulator-5554 logcat -v brief -s MediaLabCall:I
adb -s emulator-5558 logcat -v brief -s MediaLabCall:I
```

## 模拟器说明

同一 AVD 启动两份实例时，两边都需用 `-read-only`，指定不同 `-port`，并使用合成前摄。实验在 Emulator 36.1.9 上显式开启 `-feature WiFiPacketStream`，启动两份 Pixel 2 API 34；新版模拟器可用默认共享虚拟 Wi-Fi。用 `adb -s 序列号 shell ip -4 addr show wlan0` 查看各自地址。若两边只有信令成功，重点检查虚拟媒体网络是否互通。

[本次测量与设备记录](results.md)

[WebRTC Peer connections](https://webrtc.org/getting-started/peer-connections) · [Android Emulator 多设备互联](https://developer.android.com/studio/run/emulator-networking-interconnect) · [Android WebRTC SDK 构建来源](https://github.com/webrtc-sdk/android)
