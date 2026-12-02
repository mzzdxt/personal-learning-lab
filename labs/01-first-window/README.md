# 实验 01 · 从空目录打开第一个 Electron 窗口

用同一份 HTML 分别在浏览器和 Electron 窗口里运行。完成后能说清谁开的窗口、谁跑的页面代码，以及改了某个文件后要重载页面还是重启应用。[对应文章](../../articles/01-what-is-electron.md)

## 1. 准备一个空项目

需要有图形桌面的电脑、一个浏览器和 Node.js 22.12 或更新版本。确认 `node --version` 和 `npm --version` 都有输出。首次运行没有缓存时，会下载 Electron 运行时。

```bash
mkdir electron-first-window
cd electron-first-window
npm init -y
npm pkg set main=main.cjs "scripts.start=electron ."
npm pkg set private=true --json
npm install --save-dev --save-exact electron@45.6.0
```

这几步写出 `package.json`，安装指定版本的 Electron，并在锁文件里记录依赖版本。想直接运行仓库里的完整示例，可以在本实验目录执行 `npm ci`，再从下一步开始观察。

## 2. 先在浏览器里运行这份 HTML

把本实验的 [index.html](index.html) 和 [renderer.js](renderer.js) 复制到项目目录。用浏览器的「打开文件」打开 `index.html`。应该看到「我的第一个窗口」和一个「加一」按钮。点两次，计数应为 2。重载页面后应回到 0。

`index.html` 声明按钮和计数值。`renderer.js` 在页面里监听点击，每次把新计数写回界面。

## 3. 让 Electron 加载同一份文件

把 [main.cjs](main.cjs) 复制到同一目录，然后运行：

```bash
npm start
```

应出现一个标题为「我的第一个窗口」的桌面窗口。再点两次「加一」，计数同样应为 2。

沿着 `package.json` 的 `main` 找到 `main.cjs`。`app.whenReady()` 等 Electron 就绪，`new BrowserWindow(...)` 创建原生窗口，`loadFile(...)` 加载本地 HTML。页面加载后，由其中的 `<script>` 执行 `renderer.js`。窗口配置中的隔离与沙箱会在安全阶段展开。

## 4. 对照窗口和页面由谁控制

1. 在 `index.html` 里改 `<h1>` 的文字。在 Electron 窗口用 `Cmd+R`（macOS）或 `Ctrl+R`（Windows/Linux）重载。页面新标题应出现，计数应归零。
2. 在 `main.cjs` 里把 `width` 从 `720` 改成 `860`。重载页面，观察宽度。用 `Cmd+Q`（macOS）或关闭应用（Windows/Linux）退出，再执行 `npm start`。比较重载和重启后的窗口宽度。
3. 口头复述启动顺序，从 npm 命令说到窗口加载，再指出「加一」是哪份代码处理的。

**验收结果。** 同一份 HTML 在两处都能计数。重载会重新执行页面代码和初始化计数。重启 Electron 才会用修改后的 `main.cjs` 创建窗口。[实测记录](results.md)
