# 11 · 从现场报表定位一个设备分层

用 Python 3.8 或更高版本生成并运行确定性的合成埋点数据。字段为临时事件 ID、版本、设备组、场景、是否符合口径、内容就绪耗时。数据内含重投、未结束、低样本与不符合条件事件。相同事件 ID 的重复行去重，有冲突时停止聚合。

```bash
mkdir -p out/11-observe-field-data
python3 labs/11-observe-field-data/fixture.py > out/11-observe-field-data/events.tsv
python3 labs/11-observe-field-data/report.py out/11-observe-field-data/events.tsv > out/11-observe-field-data/report.tsv
python3 labs/11-observe-field-data/check.py out/11-observe-field-data/report.tsv
```

报告按版本、设备与场景分组，设备 `*` 汇总该场景的事件。分位数采用 nearest-rank，默认至少有 30 个有效事件且覆盖率不低于 90% 才报分位数。这两个阈值用于练习，调整后需要复查尾部估计的稳定性。空耗时保留在合格尝试分母内。某组未达到阈值时，不对外推断该组的 P95。

先构成全量结论，再比较各设备层的 cold 和 warm 启动。记录哪一个切片需要线下复现、该层在整体中的占比、是否存在缺数。若有 Play Console 数据权限，可对同版本、同期和相近分层核对 TTID 或 ANR 走势，并保留导出条件与各自分母。本练习不调用线上接口。

[实验结果](results.md) · [对应文章](../../articles/11-observe-field-data.md)
