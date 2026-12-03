# 实验 07 · 打包、安装和双版本恢复演练

在临时目录安装真实打包产物，核对更新中断、用户数据迁移和回退。在目标平台的打包版本上做一次采集和导出。[对应文章](../../articles/07-build-release-and-rollback.md)

## 1. 构建并检查产物

从仓库根目录进入 `workbench`，使用 Node.js 22.12 或更新版本。构建需要下载目标 Electron 运行时，首次执行时用时和大小随平台而变。

```bash
cd workbench
npm ci
npm run test:release
npm run build:release
```

默认构建本机平台和架构。也可以显式运行 `npm run build:release -- linux x64` 等命令。每项产物出现在 `out/releases/<版本>/<平台>-<架构>/`，包含打包目录、实验归档和 `release.json`。macOS 在本机完成 ad hoc 签名并做严格校验。构建产物用于本实验的安装流程。[Electron Packager](https://electron.github.io/packager/main/)

在产物对应的系统与架构上运行以下命令。例子是 Intel macOS，可按上一步实际目录替换路径。

```bash
version=$(node -p 'require("./package.json").version')
npm run verify:package -- "out/releases/$version/darwin-x64/release.json"
```

这个核验会先验证归档、解包并安装到临时目录，再用一个干净用户配置启动它。它检查 `isPackaged`、版本、架构和 ASAR，并用固定日志程序跑通采集与导出。Linux 在无桌面会话时通过 `xvfb-run -a` 启动核验。Windows 用 PowerShell 5.1 将[测试 ADB 源码](fixture/Adb.cs)编成 `adb.exe`，然后把绝对路径作为 `verify:package` 的第二个参数。[矩阵流程](../../.github/workflows/electron-workbench.yml)

## 2. 生成演练使用的两个版本

Intel Mac 的例子如下。在 `workbench` 目录运行。`14e71f2` 是第 6 篇完成时的提交，对应工作台 `0.1.0`。`092c804` 是第 7 篇交付时的提交，对应工作台 `0.2.0`。用这两份快照来复跑历史迁移，提取目录可供重复构建使用。

```bash
baseline=$(mktemp -d)
candidate=$(mktemp -d)
git -C .. archive 14e71f2 workbench | tar -xf - -C "$baseline"
git -C .. archive 092c804 workbench | tar -xf - -C "$candidate"
npm run build:release -- darwin x64 "$baseline/workbench"
npm run build:release -- darwin x64 "$candidate/workbench"
```

Apple Silicon 可以把本节两个 `x64` 目标换成 `arm64`，对应的清单路径也要使用 `darwin-arm64`。

## 3. 验证中断、升级和回退

启动一台 Android 模拟器或连接已授权调试设备，用 `adb devices -l` 获取序列号。以实际绝对路径和设备序列号替换最后两个参数：

```bash
npm run verify:upgrade -- \
  out/releases/0.1.0/darwin-x64/release.json \
  out/releases/0.2.0/darwin-x64/release.json \
  /absolute/path/to/adb SERIAL
```

1. 运行旧版并导出样例，生成真正的 v2 用户设置。
2. 用不完整归档演练下载中断，再在移动旧目录后演练切换中断。检查旧版均能运行。
3. 切换到新版，确认旧配置备份、v3 迁移和 ADB 路径持久化。用只有系统目录的 `PATH` 重启已安装的应用，再次采集和导出。
4. 保留 v3 设置副本，恢复旧程序和原 v2 设置，验证旧版能继续导出，已有导出文件与迁移前后各自的内容一致。

脚本使用真实应用包、真实 Android 日志和临时用户数据，测试流程注入文件选择器的决定。本地演练使用归档与目录切换，线上更新器、正式证书及公证按目标平台的发布管线验收。[实测记录](results.md)
