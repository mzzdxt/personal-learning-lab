# 实验 01 验证记录

2026 年 12 月 3 日，在 Intel Mac（x86_64，macOS 26.7.3）验证。Node.js 22.15.0、npm 10.9.2、Electron 45.6.0、Chrome 158.0.8127.88。在临时空目录按实验步骤初始化项目和安装依赖。自动核验通过 DevTools 协议读取页面状态并触发按钮和重载，Chrome 用无头模式打开本地 HTML，Electron 用 `npm start` 打开桌面窗口。

| 场景 | 观察结果 |
| --- | --- |
| Chrome 打开本地 HTML | 初始为 0，触发两次点击后为 2，重载后回到 0。 |
| Electron 加载同一份 HTML | 标题为「我的第一个窗口」，初始为 0，触发两次点击后为 2。 |
| 修改页面标题和 `main.cjs` 的窗口宽度，然后重载页面 | 新页面标题出现，计数回到 0，`outerWidth` 仍为 720。 |
| 退出并重新执行 `npm start` | 页面保留新标题，`outerWidth` 变为 860。 |

同一份页面脚本能在两处处理点击。重载重新读取页面文件，窗口宽度由 Electron 应用入口创建窗口时设置。以上宽度是这台机器从页面读到的值。Windows、Linux 和 Apple Silicon 待验证。
