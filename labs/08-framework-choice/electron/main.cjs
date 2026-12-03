const { app, BrowserWindow, ipcMain } = require('electron');
const { readFile } = require('node:fs/promises');
const path = require('node:path');
const { pathToFileURL } = require('node:url');

app.on('window-all-closed', () => app.quit());
app.whenReady().then(async () => {
  const fixture = process.argv.at(-1);
  if (!path.isAbsolute(fixture)) throw new Error('需要日志的绝对路径。');
  const text = await readFile(fixture, 'utf8');
  const page = path.join(__dirname, 'web', 'index.html');
  const pageURL = pathToFileURL(page).href;
  const window = new BrowserWindow({
    title: '日志筛选实验 · Electron', width: 640, height: 400,
    webPreferences: { preload: path.join(__dirname, 'preload.cjs'), sandbox: true, contextIsolation: true, nodeIntegration: false },
  });
  const trusted = (event) => event.sender === window.webContents
    && event.senderFrame === window.webContents.mainFrame && event.senderFrame.url === pageURL;
  window.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  window.webContents.on('will-navigate', (event) => event.preventDefault());
  ipcMain.handle('probe:read', (event) => {
    if (!trusted(event)) throw new Error('页面来源无效。');
    return text;
  });
  ipcMain.on('probe:report', (event, result) => {
    if (trusted(event) && typeof result === 'string') console.log('PROBE ' + JSON.stringify(result));
  });
  await window.loadFile(page);
}).catch((error) => {
  console.error(error);
  app.exit(1);
});
