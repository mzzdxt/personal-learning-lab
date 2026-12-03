# 实验 08 实测记录

2026-12-04。JDK 17、Android SDK 36、`targetSdk=34`、Android Emulator 36.1.9、API 36 x86_64。目标 APK 和调用 APK 使用同一实验 Debug 签名，UID 不同。目标的 [安装后快照](results/provider.package.txt) 确认自定义权限保护级别为 signature。镜像版本见 [设备记录](results/device.txt)。

| 调用组 | 查询到目标 | 请求并获得权限 | 私有组件 | 签名权限组件 | 公开组件 |
| --- | --- | --- | --- | --- | --- |
| opaque | 否 | 否 | ActivityNotFound | ActivityNotFound | 到达 |
| visible | 是 | 否 | SecurityException | SecurityException | 到达 |
| authorized | 是 | 是 | SecurityException | 到达 | 到达 |

三个调用 UID 分别为 10218、10219、10220，目标收到 Intent 时的 UID 均为 10216。opaque 的查询发生在各跨包启动之前。它虽然看不见该包，仍能显式启动公开组件。对于另外两个组件，该 API 36 实验镜像在 opaque 条件下返回 not found，补足查询可见性后返回更具体的拒绝。只有授权组的签名权限组件实际执行了目标回调；私有组件在三组都没有执行。

[汇总](results/summary.tsv) · [opaque](results/opaque.log) · [visible](results/visible.log) · [authorized](results/authorized.log)
