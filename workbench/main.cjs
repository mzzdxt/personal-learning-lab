const path = require('node:path');
const { mkdir, readFile } = require('node:fs/promises');
const { app, BrowserWindow, dialog, Menu, protocol, session } = require('electron');
const { bindCapture } = require('./capture-ipc.cjs');
const { isLogPath, maxLogBytes, readLog, replaceFile } = require('./local-files.cjs');
const { openSettings } = require('./settings.cjs');

const workspaceUrl = 'workbench://workspace/index.html';
const assets = new Map([
  [workspaceUrl, ['index.html', 'text/html']],
  ['workbench://workspace/renderer.js', ['renderer.js', 'text/javascript']],
  ['workbench://workspace/capture-ui.js', ['capture-ui.js', 'text/javascript']],
  ['workbench://workspace/style.css', ['style.css', 'text/css']],
]);
const contentPolicy = "default-src 'none'; script-src 'self'; style-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'";
const logFilters = [{ name: '日志和文本', extensions: ['log', 'txt'] }];
const isMac = process.platform === 'darwin';
const emptyDocument = { name: '未打开文件', text: '' };

protocol.registerSchemesAsPrivileged([{ scheme: 'workbench', privileges: { standard: true, secure: true } }]);

function configureSession(workspaceSession) {
  workspaceSession.setPermissionCheckHandler(() => false);
  workspaceSession.setPermissionRequestHandler((_contents, _permission, respond) => respond(false));
  workspaceSession.protocol.handle('workbench', async (request) => {
    const asset = assets.get(request.url);
    if (request.method !== 'GET' || !asset) return new Response('资源未找到', { status: 404 });
    const [file, type] = asset;
    const body = await readFile(path.join(__dirname, file));
    return new Response(body, { headers: {
      'Content-Type': type + '; charset=utf-8',
      'Content-Security-Policy': contentPolicy,
      'X-Content-Type-Options': 'nosniff',
    } });
  });
}

function register(contents, channel, validate, handle) {
  contents.ipc.handle(channel, (event, ...args) => {
    const frame = event.senderFrame;
    if (!frame || frame !== contents.mainFrame || frame.url !== workspaceUrl || !validate(args)) {
      throw new Error('工作区请求无效。');
    }
    return handle(...args);
  });
}

function createWindowManager(workspaceSession, settings) {
  async function createWindow(document = emptyDocument) {
    const window = new BrowserWindow({
      width: 850,
      height: 730,
      minWidth: 420,
      webPreferences: {
        session: workspaceSession,
        preload: path.join(__dirname, 'preload.cjs'),
        sandbox: true,
        contextIsolation: true,
        nodeIntegration: false,
      },
    });
    const contents = window.webContents;
    contents.on('will-frame-navigate', (event) => event.preventDefault());
    contents.on('will-redirect', (event) => event.preventDefault());
    contents.setWindowOpenHandler(() => ({ action: 'deny' }));

    let dialogOpen = false;
    const withDialog = (action) => async (...args) => {
      if (dialogOpen) return { status: 'busy' };
      dialogOpen = true;
      try {
        return await action(...args);
      } finally {
        dialogOpen = false;
      }
    };
    const noArgs = (args) => args.length === 0;
    bindCapture(window, (channel, validate, handle) => register(contents, channel, validate, handle), withDialog);
    register(contents, 'document:initial', noArgs, () => document);
    register(contents, 'document:open', noArgs, withDialog(async () => {
      const result = await dialog.showOpenDialog(window, {
        title: '打开日志', filters: logFilters, properties: ['openFile'],
      });
      if (result.canceled) return { status: 'canceled' };
      await openDocument(result.filePaths[0]);
      return { status: 'opened' };
    }));
    register(contents, 'document:export', validExport, withDialog(async (snapshot) => {
      const directory = settings.lastExportDirectory ?? app.getPath('documents');
      const result = await dialog.showSaveDialog(window, {
        title: '导出筛选结果', defaultPath: path.join(directory, 'export.log'), filters: logFilters,
      });
      if (result.canceled) return { status: 'canceled' };
      if (!isLogPath(result.filePath)) throw new Error('请选择 .log 或 .txt 文件名。');
      await replaceFile(result.filePath, snapshot);
      try {
        await settings.rememberExportDirectory(path.dirname(result.filePath));
        return { status: 'saved' };
      } catch (error) {
        console.error('导出目录未写入设置。', error);
        return { status: 'saved-without-settings' };
      }
    }));

    try {
      await window.loadURL(workspaceUrl);
    } catch (error) {
      if (!window.isDestroyed()) window.destroy();
      throw error;
    }
  }

  async function openDocument(filePath) {
    await createWindow(await readLog(filePath));
  }

  return { createWindow, openDocument };
}

function validExport(args) {
  return args.length === 1 && typeof args[0] === 'string' && Buffer.byteLength(args[0], 'utf8') <= maxLogBytes;
}

function installMenu(manager) {
  const sendCommand = (command) => BrowserWindow.getFocusedWindow()?.webContents.send('document:command', command);
  Menu.setApplicationMenu(Menu.buildFromTemplate([
    ...(isMac ? [{ role: 'appMenu' }] : []),
    { label: '文件', submenu: [
      { label: '新窗口', accelerator: 'CmdOrCtrl+N', click: () => manager.createWindow().catch(reportOpenError) },
      { id: 'open-log', label: '打开日志…', accelerator: 'CmdOrCtrl+O', click: () => sendCommand('open') },
      { id: 'export-log', label: '导出筛选结果…', accelerator: 'CmdOrCtrl+Shift+S', click: () => sendCommand('export') },
      { type: 'separator' },
      { role: 'close' },
      ...(!isMac ? [{ role: 'quit' }] : []),
    ] },
    { role: 'editMenu' }, { role: 'viewMenu' }, { role: 'windowMenu' },
  ]));
}

function filesFromArguments() {
  // The executable and, in development, the project directory precede app arguments.
  return process.argv.slice(app.isPackaged ? 1 : 2)
    .filter((argument) => !argument.startsWith('-'))
    .map((argument) => path.resolve(argument))
    .filter(isLogPath);
}

function reportOpenError(error) {
  dialog.showErrorBox('无法打开日志', error.message);
}

const startupFiles = filesFromArguments();
if (!app.requestSingleInstanceLock({ files: startupFiles })) {
  app.quit();
} else {
  let manager;
  const pendingFiles = [...startupFiles];
  function acceptFile(filePath) {
    if (!isLogPath(filePath)) return;
    if (manager) manager.openDocument(filePath).catch(reportOpenError);
    else pendingFiles.push(filePath);
  }

  app.on('open-file', (event, filePath) => {
    event.preventDefault();
    acceptFile(filePath);
  });
  app.on('second-instance', (_event, _commandLine, _directory, data) => {
    const files = Array.isArray(data?.files) ? data.files.filter(isLogPath) : [];
    if (files.length > 0) files.forEach(acceptFile);
    else if (manager) focusOrCreateWindow(manager);
  });

  app.whenReady().then(async () => {
    const userData = app.getPath('userData');
    await mkdir(userData, { recursive: true });
    const settings = await openSettings(path.join(userData, 'workbench-settings.json'));
    const workspaceSession = session.fromPartition('log-workbench');
    configureSession(workspaceSession);
    manager = createWindowManager(workspaceSession, settings);
    installMenu(manager);
    if (pendingFiles.length) {
      for (const file of pendingFiles.splice(0)) await manager.openDocument(file).catch(reportOpenError);
    }
    if (BrowserWindow.getAllWindows().length === 0) await manager.createWindow();
    app.on('activate', () => focusOrCreateWindow(manager));
  }).catch((error) => {
    reportOpenError(error);
    app.exit(1);
  });

  app.on('window-all-closed', () => {
    if (!isMac) app.quit();
  });
}

function focusOrCreateWindow(manager) {
  const window = BrowserWindow.getAllWindows()[0];
  if (!window) manager.createWindow().catch(reportOpenError);
  else {
    if (window.isMinimized()) window.restore();
    window.focus();
  }
}
