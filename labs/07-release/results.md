# 实验 07 实测记录

在 Intel Mac（macOS 26.7.3、Node.js 22.15.0）上构建工作台 `0.1.0` 和 `0.2.0`。两版随 Electron `45.6.0` 打包。旧版源码来自 `14e71f2`。升级演练使用 Android API 34 x86_64 模拟器和 Platform-Tools `35.0.2`。[复现步骤](README.md)

## 构建和安装

以下是 v0.2.0 的实验归档，大小为字节，摘要前缀来自各自 `release.json`。

| 目标 | 主可执行文件 | 归档大小 | SHA-256 前十二位 | 启动、采集、导出 |
| --- | --- | ---: | --- | --- |
| macOS x64 | Mach-O x86_64 | 126,996,722 | `8586b828146f` | 通过，使用固定 1,200 行日志 |
| macOS arm64 | Mach-O arm64 | 119,396,860 | `c7bb684ffff0` | 待目标机器验证 |
| Windows x64 | PE32+ x86-64 | 158,300,485 | `d189c192622d` | 待目标机器验证 |
| Linux x64 | ELF x86-64 | 124,157,753 | `684fd7105f43` | 待目标机器验证 |

四份包的 `app.asar` 摘要一致，前十二位是 `2b669b0832c1`。重新构建时，归档的时间戳和签名等内容可能变化，核验以该次构建的清单为准。Intel 包是从归档安装到临时目录再运行的，核验器读取了 `app.isPackaged`、版本、架构和 ASAR 路径，也比较了打包应用的日志预览与写入文件。另用同一 v0.2.0 应用包验证了 macOS Launch Services 把文件打开请求送到已有的应用进程。[构建脚本](build.cjs) · [安装后核验](verify-package.cjs)

首次构建的 ad hoc 包开启了 Hardened Runtime。`codesign --verify --deep --strict` 通过，实际启动时 `dyld` 却因不同 Team ID 拒绝加载 Electron Framework。关闭实验签名的 Hardened Runtime 后，重新构建的两个 Intel 版本都能启动。两种架构的最终 macOS 包均通过 ad hoc 签名的严格完整性核验。Developer ID、公证、Gatekeeper 发行验收和线上更新通道未在本实验执行。[打包与签名](../../articles/07-build-release-and-rollback.md#一份产物怎么证明能交付)

## 双版本升级与回退

| 核验项 | 结果 |
| --- | --- |
| 同一候选版本扩大试点 | 固定的 100 个安装 ID 中有 10 个进入 10% 组，扩大到 20% 时这 10 个全部保留。 |
| 下载中断 | 只有 8 KiB 的新版候选包被拒，v0.1.0 和之前写入的 v2 设置仍可使用。单元测试也拒绝了长度相同、摘要不符的包。 |
| 切换中断 | 将旧版目录移走后，恢复流程补回活动目录，v0.1.0 重新启动。 |
| 正常升级 | 旧 v2 设置逐字节备份，再迁移至 v3，原导出目录保留。 |
| 重启并采集 | v0.2.0 在 `PATH=/usr/bin:/bin:/usr/sbin:/sbin` 下重启，恢复用户选择的 ADB 绝对路径。API 34 模拟器写入的含中文标记经过 Logcat 到达预览并保存到导出文件。 |
| 版本回退 | 保留 v3 副本并恢复原 v2 设置，v0.1.0 重启后继续导出，两个既有导出文件内容未变。 |

工作台的采集、诊断和发布单元测试，以及桌面操作和渲染崩溃恢复核验均通过。CI 的 YAML 与 Bash 脚本已做本地语法检查，Windows、Linux 和 Apple Silicon 的原生运行器执行仍待验证。[CI 矩阵](../../.github/workflows/electron-workbench.yml) · [双版本核验脚本](verify-upgrade.cjs)
