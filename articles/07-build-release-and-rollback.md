# 打包后找不到 ADB，升级和回退怎么验？

开发时在终端输入 `adb` 能找到它。交付后，用户从文件管理器或桌面启动程序，继承的环境可能只有系统目录。应用代码、设定和外部可执行文件各自在哪儿，要按正在运行的打包产物来查。工作台的 v0.2.0 把用户选中的 ADB 绝对路径写入设置，下次先检查路径，再用它枚举设备。[发布实验](../labs/07-release/README.md)

写 Android 时，通常会区分编译、签名、交给应用商店的构建产物、装到设备上的程序以及设备中的用户数据。Electron 也要保留这些边界。桌面交付还要分别处理操作系统和 CPU 架构。先明确今天在核对的是目录打包、安装流程、升级策略，还是已签名的商店或官网发行物。[Android App Bundle](https://developer.android.com/guide/app-bundle) · [Electron 应用打包](https://www.electronjs.org/docs/latest/tutorial/tutorial-packaging)

## 让三类路径各有一个来源

| 路径 | 放什么 | 打包后怎么找到 |
| --- | --- | --- |
| 应用代码与资源 | 主进程、页面和样式 | 随运行时打进 `app.asar`，应用内部资源按 `app.getAppPath()` 或当前模块的位置定位。 |
| 包外资源或工具 | 单独发行的外部程序、需要访问普通文件路径的资源 | 随包发行时检查 `process.resourcesPath` 和解包策略。用户自行安装的 ADB 用用户选中的绝对路径。 |
| 用户数据 | 设置、诊断日志、迁移备份 | 放到 `app.getPath('userData')`，升级和替换包时保持同一个测试用户目录。 |

`asar` 可以承载应用加载的 JavaScript 和页面文件。原生模块要确认 Electron runtime 兼容性、操作系统和 CPU 架构。需要直接执行的独立二进制要有可执行的普通文件路径，必要时用 `asarUnpack`、额外资源或相应构建步骤。这个工作台沿用用户安装的 Platform-Tools，包里只携带应用和 Electron 运行时。检查安装后的 `app.isPackaged`、版本、Electron 版本和 `app.asar`，再在干净用户目录跑一遍采集和导出。[ASAR](https://www.electronjs.org/docs/latest/tutorial/asar-archives) · [Electron 原生模块](https://www.electronjs.org/docs/latest/tutorial/using-native-node-modules)

## 一份产物怎么证明能交付？

工作台按目标输出打包目录、实验归档和 `release.json`。清单写明应用版本、平台、架构、Electron 版本、归档大小、SHA-256 和 `app.asar` 的摘要。归档装进临时位置前检查前两项文件完整性，解包后再核对 ASAR。哈希的前提是这份清单已经可信。正式分发还要由平台签名和可信发布渠道确认发布者身份。[打包脚本](../labs/07-release/build.cjs) · [归档核验](../labs/07-release/release.cjs)

macOS 实验用 ad hoc 签名，并对子程序和资源做严格校验。实测中，启用了 Hardened Runtime 的 ad hoc 包可以通过 `codesign --verify --deep --strict`，随后在启动时遇到 `dyld` 的 Team ID 检查，无法加载 Electron Framework。于是实验对本地 ad hoc 构建关闭 Hardened Runtime。正式站外发行用自己的 Developer ID 身份签名并启用 Hardened Runtime，向 Apple 提交公证，再按发行形式附加票据并用 Gatekeeper 检查实际交付件。Windows 要按选定分发方式验证应用及安装器的 Authenticode 签名和时间戳。Linux 的软件包、仓库签名和更新规则取决于交付渠道。`.app` 和解压后的可运行目录是打包产物，安装器和软件包还会处理系统集成、安装位置、升级及卸载。[Electron 签名](https://www.electronjs.org/docs/latest/tutorial/code-signing) · [Apple 公证](https://developer.apple.com/documentation/security/notarizing-macos-software-before-distribution)

## 放量之前，练一遍中断和回退

把发布拉成几个可检查点。用户先获得对应平台和架构的候选清单，完整下载并核验，暂存新目录，应用退出后切换生效。再启动一次，用旧用户数据跑关键流程。试点分组可以按安装 ID 和候选版本做稳定哈希，先扩大同一版本的比例，再观察启动失败、迁移异常和关键路径是否退化。调整比例不会让已经进入试点的客户端在同一候选版本中来回切换。[放量与切换核验](../labs/07-release/verify-upgrade.cjs)

双版本演练使用第 6 篇的 v0.1.0 和本篇的 v0.2.0。第一次用 v0.1.0 真正导出一份日志，得到旧版 v2 设置。实验先交给安装演练一个只下载了前 8 KiB 的候选包，再模拟目录切换中断，两次都要能重启旧程序。正常升级后，工作台把 v2 原文备份，迁移到包含 `adbPath` 的 v3。重启 v0.2.0 后，用精简的 `PATH` 恢复 ADB 路径，通过 API 34 模拟器抓一行日志并导出。最后同时回退程序和设置，保留升级后的设置副本，并校验两个版本导出的文件。[设置迁移](../workbench/settings.cjs) · [实测记录](../labs/07-release/results.md)

实验中的 SHA-256 核对与目录切换用于本地演练。正式接入 Electron 的更新器时，要按平台实现发布渠道。macOS 和 Windows 的元数据及安装形式有差异，Linux 可交给软件包管理器。更新检查、下载完成和重启应用是不同事件，界面要把决定重启的时机交给用户。发布端先上传并核验所有产物，再更新对外可见的元数据。程序回退前也要确认旧版本能读什么数据，决定保留当前快照、恢复迁移备份，还是发一个带修复的新版。[Electron 更新指南](https://www.electronjs.org/docs/latest/tutorial/updates) · [autoUpdater API](https://www.electronjs.org/docs/latest/api/auto-updater)

## 把升级 Electron 变成可重复检查

改 Electron 版本与锁文件后，用同一套矩阵重跑捕获、诊断和迁移测试，再在对应平台安装这次打包结果并启动、采集和导出。每个产物都有自己的平台和架构证据。单元测试通过、交叉构建成功和在目标系统实际运行三项分别记录。涉及原生模块时，升级 Electron 前核对模块兼容性，重新打包运行测试来覆盖加载过程。[工作台 CI](../.github/workflows/electron-workbench.yml) · [GitHub 托管运行器](https://docs.github.com/en/actions/reference/runners/github-hosted-runners)

到这里，可以对一份发布产物说明它从何构建、在哪些环境通过了实测、数据怎样迁移，以及遇到中断怎么恢复。下一篇把这些证据带回技术选型，比较 Electron、系统 WebView 方案和原生桌面应用的成本。
