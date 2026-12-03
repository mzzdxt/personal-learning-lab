# 12 · 以同版本波动校准发布门槛

使用 JDK 17、SDK 36、ADB、Python 3 和 API 36 Android 设备。本实验需要可执行 shell dexopt 并查询实际过滤器。三个 benchmark APK 使用同一个 package name 与签名，会依次覆盖测试设备上的实验 APK。无需变更全局动画或系统策略。

```bash
./labs/12-regression-gate/build.sh
./labs/12-regression-gate/run.sh
```

构建输出到 `out/12-regression-gate/apks/`。默认开启相同 APK 的三轮校准和一轮控制，再跑回归版与修复版，每轮五次冷启动，统一核对 ART `verify`。原始日志、样本与门槛判定 JSON 写到输出目录。路线中已知回归重复解析同一 JSON，修复版从同一份解析结果构建索引。三份 APK 的 240 行内容与顺序通过校验值核对。

```bash
python3 labs/12-regression-gate/gate.py \
  --reference out/12-regression-gate/base-1.tsv out/12-regression-gate/base-2.tsv out/12-regression-gate/base-3.tsv \
  --candidate out/12-regression-gate/fixed.tsv
```

退出码 0 表示通过，1 表示超出门槛，2 表示数据不可判定。脚本验证已知回归能触发门槛、同 APK 的独立对照能通过，并始终输出修复版实测的通过或超限状态。若出现噪声漂移或已知回归未被拦截，保留实际报告，修正设备和采样设计后重新校准。实验参数默认最小变化 150 ms，应用于上线前应在目标真机独立设定和复测。

[实测记录](results.md) · [对应文章](../../articles/12-regression-gate.md)
