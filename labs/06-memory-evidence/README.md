# 实验 06 · 对照堆对象、累计分配和 Bitmap 缓存

同一个 Debug APK 用六次独立进程启动测试三组内存问题。每次仅清理实验包进程。保留组有一个静态字段引用固定 1 MiB 载荷，释放组移除引用。分配组以相同输入执行 200 次 512 KiB 缓冲操作，复用组只建一次缓冲。Bitmap 对照向两种缓存依次放入 12 张 512×512 ARGB_8888 图片。

```bash
./gradlew :app:assembleDebug
labs/06-memory-evidence/run.sh
```

需要 JDK 17、Android SDK 36、ADB、Python 3、Platform-Tools 中的 `hprof-conv` 及已解锁的设备。也可用 `HPROF_CONV` 指定转换器。多个设备时设置 `ANDROID_SERIAL`。保留组与释放组在页面就绪后执行 `adb shell am dumpheap -g`，查询已打开页面的弱引用结果，再本地分析两份标准 HPROF 的目标类与静态引用。其他组记录 ART 统计和 Bitmap 实际分配字节。设备上的临时堆文件在拉取后移除。

`out/06-memory-evidence/` 保留完整堆快照和日志。版本库只保留提取的证据。实际业务堆可能包含用户数据，请在适当的实验环境采集和保存。若设备在同样场景中的 GC 次数不同，以实际计数为准。检查重点为对象持有路径、固定工作量下的累计分配与缓存所有权。

[文章](../../articles/06-memory-evidence.md) · [实测](results.md)
