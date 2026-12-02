const path = require('node:path');
const { readFile } = require('node:fs/promises');
const { app, BrowserWindow, protocol, session } = require('electron');
const { startPreviewServer } = require('./preview-server.cjs');

const workspaceUrl = 'workbench://workspace/index.html';
const workspaceFiles = new Map([
  [workspaceUrl, ['workspace.html', 'text/html; charset=utf-8']],
  ['workbench://workspace/workspace.js', ['workspace.js', 'text/javascript; charset=utf-8']],
]);
const contentPolicy = "default-src 'none'; script-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'";

protocol.registerSchemesAsPrivileged([
  { scheme: 'workbench', privileges: { standard: true, secure: true } },
]);

function configureSession(browserSession) {
  browserSession.setPermissionCheckHandler(() => false);
  browserSession.setPermissionRequestHandler((_contents, _permission, callback) => callback(false));
}

function configureWindow(contents) {
  contents.on('will-frame-navigate', (event) => event.preventDefault());
  contents.on('will-redirect', (event) => event.preventDefault());
  contents.setWindowOpenHandler(() => ({ action: 'deny' }));
}

function registerWorkspaceAssets(workspaceSession) {
  workspaceSession.protocol.handle('workbench', async (request) => {
    const asset = workspaceFiles.get(request.url);
    if (request.method !== 'GET' || !asset) return new Response('资源未找到', { status: 404 });

    const [file, contentType] = asset;
    const body = await readFile(path.join(__dirname, file));
    return new Response(body, { headers: {
      'Content-Type': contentType,
      'Content-Security-Policy': contentPolicy,
      'X-Content-Type-Options': 'nosniff',
    } });
  });
}

function bindWorkspaceAction(contents, channel, action) {
  contents.ipc.handle(channel, (event, ...args) => {
    const frame = event.senderFrame;
    if (!frame || frame !== contents.mainFrame || frame.url !== workspaceUrl || args.length !== 0) {
      throw new Error('工作区请求无效');
    }
    return action();
  });
}

function createWindow(browserSession, preload) {
  const window = new BrowserWindow({
    width: 720,
    height: 460,
    webPreferences: {
      session: browserSession,
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      preload,
    },
  });
  configureWindow(window.webContents);
  return window;
}

function createWorkspace(workspaceSession, previewSession, previewUrl) {
  const window = createWindow(workspaceSession, path.join(__dirname, 'preload.cjs'));
  const contents = window.webContents;
  let preview;

  bindWorkspaceAction(contents, 'workspace:read-sample', () =>
    readFile(path.join(__dirname, 'sample.txt'), 'utf8'));

  bindWorkspaceAction(contents, 'workspace:open-preview', async () => {
    if (preview) {
      preview.focus();
      return;
    }

    const opened = createWindow(previewSession);
    preview = opened;
    opened.once('closed', () => { preview = undefined; });
    try {
      await opened.loadURL(previewUrl);
    } catch (error) {
      if (!opened.isDestroyed()) opened.destroy();
      throw error;
    }
  });

  window.on('closed', () => preview?.destroy());
  return window.loadURL(workspaceUrl);
}

app.whenReady().then(async () => {
  const previewServer = await startPreviewServer();
  app.once('will-quit', () => previewServer.server.close());

  const workspaceSession = session.fromPartition('workspace');
  const previewSession = session.fromPartition('document-preview');
  configureSession(workspaceSession);
  configureSession(previewSession);
  registerWorkspaceAssets(workspaceSession);

  const openWorkspace = () => createWorkspace(workspaceSession, previewSession, previewServer.url);
  await openWorkspace();
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) openWorkspace().catch(reportStartupError);
  });
}).catch(reportStartupError);

function reportStartupError(error) {
  console.error('无法打开工作区', error);
  app.exit(1);
}

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
