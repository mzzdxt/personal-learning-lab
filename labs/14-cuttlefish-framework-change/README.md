# 14 · 构建两份 Cuttlefish 镜像验证 Framework 插入点

使用 64 位 Linux、可供当前账号使用的 KVM、JDK 17 与 Android SDK 36。JDK 和 SDK 用于构建实验 APK，AOSP 使用项目自身提供的工具链。准备 Android 16 AOSP checkout 以及 Cuttlefish host 包。构建需要充足的磁盘和内存，官方文档给出参考配置。以下操作在专用 Cuttlefish 主机和测试实例上执行。 [AOSP 主机要求](https://source.android.com/docs/setup/start/requirements) · [Cuttlefish 主机配置](https://source.android.com/docs/devices/cuttlefish/get-started)

## 准备固定输入

在学习仓库构建一次 `./gradlew :app:assembleDebug`。记下仓库、APK 和输出目录的绝对路径，依次填入 `LAB_REPO`、`APK`、`RESULTS`。在 AOSP 工作目录运行：

```bash
"$LAB_REPO/labs/14-cuttlefish-framework-change/preflight.sh"
repo init --partial-clone --no-use-superproject -u https://android.googlesource.com/platform/manifest -b android-16.0.0_r1
repo sync -c -j8
mkdir -p "$RESULTS"
repo manifest -r > "$RESULTS/aosp-manifest.xml"
python3 "$LAB_REPO/labs/14-cuttlefish-framework-change/mark_resume.py" "$PWD"
source build/envsetup.sh
lunch aosp_cf_x86_64_only_phone-aosp_current-userdebug
```

`mark_resume.py` 核对 `frameworks/base` 为指定 tag，目标文件无本地改动，且插入点位于预期方法内。省略 `--apply` 时只检查。保持两个构建的 product、配置和构建变体相同。

## 构建、启动、取样

在专用测试实例先构建基线。等待 `sys.boot_completed=1` 后，通过 `adb devices -l` 核对实例序列号并设定 `ANDROID_SERIAL`。 `ANDROID_PRODUCT_OUT` 来自同一构建 shell。

```bash
m
sha256sum "$ANDROID_PRODUCT_OUT/system.img" | awk '{print $1}' > "$RESULTS/baseline.system.sha256"
launch_cvd --daemon

EXPECTED_FRAMEWORK_JAR="$ANDROID_PRODUCT_OUT/system/framework/framework.jar" \
  "$LAB_REPO/labs/14-cuttlefish-framework-change/run.sh" baseline "$APK" "$RESULTS"
stop_cvd
```

在该 AOSP checkout 应用改动。重新构建后按设备启动方式确保使用新产物及专用实例。若实例管理设置复用了旧磁盘，应从新构建产物组装一份干净的测试实例。 [Cuttlefish 启停与磁盘状态](https://source.android.com/docs/devices/cuttlefish/restart)

```bash
python3 "$LAB_REPO/labs/14-cuttlefish-framework-change/mark_resume.py" "$PWD" --apply
git -C frameworks/base diff --check
git -C frameworks/base diff -- core/java/android/app/ActivityThread.java > "$RESULTS/framework-change.diff"
m
sha256sum "$ANDROID_PRODUCT_OUT/system.img" | awk '{print $1}' > "$RESULTS/patched.system.sha256"
launch_cvd --daemon

EXPECTED_FRAMEWORK_JAR="$ANDROID_PRODUCT_OUT/system/framework/framework.jar" \
  "$LAB_REPO/labs/14-cuttlefish-framework-change/run.sh" patched "$APK" "$RESULTS"
python3 - "$RESULTS" <<'PYCOMPARE'
from pathlib import Path
import sys

results = Path(sys.argv[1])
for field, same in (("installed-apk.sha256", True), ("boot-id.txt", False), ("system.sha256", False)):
    baseline = (results / f"baseline.{field}").read_text().strip()
    patched = (results / f"patched.{field}").read_text().strip()
    if not baseline or not patched or (baseline == patched) != same:
        raise SystemExit(f"Unexpected baseline/patched comparison: {field}")
print("Matched installed APK; distinct Android boots and system images.")
PYCOMPARE
```

第二次开机后同样等待启动完成，并核对 ADB 序列号。采样前，脚本确认已开机完成，记录 Android kernel boot ID，并校验实际安装的 APK。示例通过 `EXPECTED_FRAMEWORK_JAR` 指定对应构建的暂存 JAR，脚本逐组校验 Android 系统挂载的 JAR 内容。单独执行采样时也可省略该变量，仅保留设备 JAR 哈希。两组最后核对相同的已安装 APK、不同的 boot ID 和不同的系统镜像哈希。运行 fingerprint 和 incremental 作为补充证据。原版的三次冷启动均没有新增标记，修改版每次在应用主线程出现一次，且位于应用恢复标记之后。

[当前验证记录](results.md) · [对应文章](../../articles/14-cuttlefish-framework-change.md)
