const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { app, BrowserWindow, dialog, Menu } = require('electron');

const pagePath = path.join(__dirname, 'index.html');
const pageUrl = pathToFileURL(pagePath).href;

function createWindow() {
  const window = new BrowserWindow({
    width: 720,
    height: 460,
    webPreferences: {
      preload: path.join(__dirname, 'preload.cjs'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  const contents = window.webContents;
  let dialogOpen = false;

  contents.on('will-navigate', (event) => event.preventDefault());
  contents.setWindowOpenHandler(() => ({ action: 'deny' }));

  contents.ipc.handle('file:choose', async (event, ...args) => {
    const frame = event.senderFrame;
    if (!frame || frame !== contents.mainFrame || frame.url !== pageUrl || args.length !== 0) {
      throw new Error('文件选择请求无效');
    }

    if (dialogOpen) return { status: 'busy' };
    dialogOpen = true;
    try {
      const result = await dialog.showOpenDialog(window, {
        title: '打开文件',
        properties: ['openFile'],
      });
      if (result.canceled) return { status: 'canceled' };
      return { status: 'selected', filePath: result.filePaths[0] };
    } finally {
      dialogOpen = false;
    }
  });

  window.loadFile(pagePath).catch((error) => {
    console.error('无法加载 index.html', error);
    app.exit(1);
  });
}

function installMenu() {
  const isMac = process.platform === 'darwin';
  const menu = Menu.buildFromTemplate([
    ...(isMac ? [{ role: 'appMenu' }] : []),
    {
      label: '文件',
      submenu: [
        {
          id: 'file-open',
          label: '打开文件…',
          accelerator: 'CmdOrCtrl+O',
          click: () => BrowserWindow.getFocusedWindow()?.webContents.send('file:open-requested'),
        },
        { role: isMac ? 'close' : 'quit' },
      ],
    },
    { role: 'editMenu' },
    { role: 'viewMenu' },
    { role: 'windowMenu' },
  ]);
  Menu.setApplicationMenu(menu);
}

app.whenReady().then(() => {
  installMenu();
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
