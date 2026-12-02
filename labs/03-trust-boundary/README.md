# 实验 03 · 隔离日志工作区与文档预览

验证应用界面可以通过明确的接口读取一个本地样例，文档预览使用独立的会话，来源或参数不符合约定的请求会被拒绝。预览的 HTTP 服务器只监听本机回环地址，提供固定测试页面和脚本。[对应文章](../../articles/03-trust-boundary.md)

## 1. 观察两个窗口

在本目录使用 Node.js 22.12 或更新版本运行：

```bash
npm ci
npm start
```

1. 在工作区点「读取样例日志」。页面应显示 `sample.txt` 的文本。打开页面 DevTools，执行 `Object.keys(window.workbench)`，应看到 `readSample` 和 `openPreview` 两个方法。
2. 点「打开文档预览」。新窗口应显示「桌面接口未开放」，其 DevTools 中 `typeof window.workbench` 应为 `undefined`。
3. 在预览中点「尝试切换文档」和「尝试新开窗口」。当前文档保留，窗口数不变。点「检查定位权限」，应看到「定位权限被拒绝」。

从 [main.cjs](main.cjs) 找出每个窗口使用的会话、导航限制和权限处理。再看 [preload.cjs](preload.cjs) 里为什么只有两个固定方法。`readSample` 要读取的文件由主进程指定。

## 2. 核对允许与拒绝路径

```bash
npm run verify
```

[核验脚本](verify.cjs) 启动真实 Electron 窗口。它验证工作区能读样例，检查两个窗口的会话和运行时设置，并观察 CSP、导航、弹窗和定位权限。脚本另外创建一次性副本，由应用自己向主进程发出错误参数以及来源不符的测试请求，两者都应以「工作区请求无效」拒绝。当前工作目录里的示例会保留其正常配置。

## 3. 复查打包后的应用

macOS 上从实验目录运行以下命令。首次执行需要下载打包工具或对应架构的运行时。

```bash
npx --yes --package @electron/packager@20.3.1 -- electron-packager . "Electron Trust Boundary" \
  --asar --out=out --app-bundle-id=dev.learninglab.electron-trust-boundary \
  --ignore='^/(README\.md|results\.md|verify\.cjs)$'

arch=$(node -p 'process.arch')
npm run verify -- "out/Electron Trust Boundary-darwin-$arch/Electron Trust Boundary.app/Contents/MacOS/Electron Trust Boundary"
```

观察输出中的 `packaged: true`，以及两个窗口的 `sandbox`、`contextIsolation`、`nodeIntegration` 和 `webSecurity`。在这个产物上再核对工作区自定义协议、预览会话、CSP、导航和权限。平台签名与更新在交付章节处理。[实测记录](results.md)
