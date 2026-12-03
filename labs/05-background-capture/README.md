# 实验 05 · 验证真实 Logcat 和采集收尾

让工作台从真实 Android 设备或模拟器读取日志，再验证逐字节解码、延迟确认的队列上限，以及子进程随重载和关窗退出。[对应文章](../../articles/05-background-capture.md)

## 1. 手动采集和导出

安装 Android SDK Platform-Tools，准备已授权 USB 调试的 Android 设备或模拟器。先在终端用 `adb devices -l` 找出目标序列号。工作台在仓库的 `workbench` 目录，使用 Node.js 22.12 或更新版本启动：

```bash
cd workbench
npm ci
npm start
```

1. 在「实时 Logcat」区点「选择 ADB…」，选择 SDK Platform-Tools 目录中的 `adb` 或 `adb.exe`，再显式选择一台可用设备。
2. 点「开始采集」，观察状态中的 ADB PID。写入一条 Info 和一条 Error 测试日志。把 `SERIAL` 换成刚选中的目标。

   ```bash
   adb -s SERIAL shell log -p i -t ElectronLab info_marker
   adb -s SERIAL shell log -p e -t ElectronLab error_中文
   ```

3. 预览应出现日志。把最低级别设为 Warn 后，Info 行从预览过滤，Error 行仍在。点「导出实时筛选结果…」，核对文件与点击时的预览。可以继续让设备发送日志。
4. 分别停止、重载页面和关闭窗口，检查相应 PID 已退出。页面重载保留当前窗口选择的 ADB 路径。第 7 篇后的版本会把确认选择写入设置，新窗口和应用重启时会恢复设置中的路径。[发布构建与路径](../../articles/07-build-release-and-rollback.md)

## 2. 核对固定输入和真实进程

从工作台目录运行：

```bash
npm run test:capture
npm run verify:capture -- /absolute/path/to/adb SERIAL
```

[固定输入测试](capture.test.cjs) 逐字节检查中文、表情、换行和末尾半行。它还暂缓首批确认，输入 2,800 行，核对交付的 2,200 行与丢弃的 600 行。启动取消测试让设备列表延迟返回，验证取消后不会再创建 Logcat 子进程。

[进程核验](verify.cjs) 使用临时 Electron 配置和真实设备。脚本提供文件选择器和保存对话框的结果，向设备写入唯一标记。它核对级别过滤、中文、保存期间继续接收、重复开始、重载、主动停止和关窗，并逐个检查子进程退出。

## 3. 在专用模拟器验证断线重连

有独立测试模拟器时，可以为它建立回环 TCP 连接。下面以控制台端口 `5574`、ADB 端口 `5575` 的本机模拟器为例。从工作台目录运行：

```bash
adb connect 127.0.0.1:5575
npm run verify:capture -- /absolute/path/to/adb 127.0.0.1:5575 --check-loopback-reconnect
```

脚本断开指定回环连接并核对采集中断和进程退出，随后恢复该连接，刷新设备后再开始一轮。以输出的 PID 和验证记录为准。[实测记录](results.md)
