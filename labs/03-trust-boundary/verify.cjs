const assert = require('node:assert/strict');
const { cp, mkdtemp, appendFile, rm } = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { _electron } = require('playwright-core');

const workspaceUrl = 'workbench://workspace/index.html';
const packagedBinary = process.argv[2];

async function withApp(directory, verify, binary) {
  const profile = await mkdtemp(path.join(os.tmpdir(), 'electron-boundary-profile-'));
  let application;
  try {
    application = await _electron.launch({
      executablePath: binary ? path.resolve(binary) : require('electron'),
      args: [...(binary ? [] : [directory]), '--user-data-dir=' + profile],
    });
    await verify(application);
  } finally {
    await application?.close();
    await rm(profile, { recursive: true, force: true });
  }
}

async function openPreview(application, workspace) {
  const [preview] = await Promise.all([
    application.waitForEvent('window'),
    workspace.locator('#open-preview').click(),
  ]);
  await preview.locator('#bridge').waitFor();
  await preview.waitForFunction(() => document.querySelector('#bridge').textContent !== '');
  return preview;
}

async function verifyWindows(application) {
  const workspace = await application.firstWindow();
  await workspace.waitForURL(workspaceUrl);
  await workspace.locator('#read-sample').click();
  await workspace.waitForFunction(() => document.querySelector('#status').textContent === '已读取样例。');
  assert.match(await workspace.locator('#sample').textContent(), /工作区已读取一行样例日志/);
  const preview = await openPreview(application, workspace);
  const previewUrl = preview.url();
  assert.equal(await preview.locator('#bridge').textContent(), '桌面接口未开放。');
  assert.equal(await preview.evaluate(() => typeof require), 'undefined');
  assert.equal(await workspace.evaluate(() => typeof require), 'undefined');
  assert.deepEqual(await workspace.evaluate(() => Object.keys(window.workbench).sort()), ['openPreview', 'readSample']);

  const configuration = await application.evaluate(async ({ app, BrowserWindow }, url) => {
    const windows = BrowserWindow.getAllWindows();
    const workspace = windows.find((window) => window.webContents.getURL() === url);
    const preview = windows.find((window) => window !== workspace);
    const preferences = (window) => {
      const { contextIsolation, sandbox, nodeIntegration, webSecurity } = window.webContents.getLastWebPreferences();
      return { contextIsolation, sandbox, nodeIntegration, webSecurity };
    };
    return {
      packaged: app.isPackaged,
      separateSessions: workspace.webContents.session !== preview.webContents.session,
      workspace: preferences(workspace),
      preview: preferences(preview),
      workspaceProtocol: await workspace.webContents.session.protocol.isProtocolHandled('workbench'),
      previewProtocol: await preview.webContents.session.protocol.isProtocolHandled('workbench'),
    };
  }, workspaceUrl);
  const expectedPreferences = { contextIsolation: true, sandbox: true, nodeIntegration: false, webSecurity: true };
  assert.deepEqual(configuration, {
    packaged: Boolean(packagedBinary),
    separateSessions: true,
    workspace: expectedPreferences,
    preview: expectedPreferences,
    workspaceProtocol: true,
    previewProtocol: false,
  });

  await workspace.evaluate(() => {
    document.addEventListener('securitypolicyviolation', (event) => {
      document.body.dataset.directive = event.effectiveDirective;
    }, { once: true });
    const probe = document.createElement('script');
    probe.textContent = 'document.body.dataset.inlineScriptRan = "true"';
    document.head.append(probe);
  });
  await workspace.waitForFunction(() => document.body.dataset.directive === 'script-src-elem');
  assert.equal(await workspace.locator('body').getAttribute('data-inline-script-ran'), null);

  assert.equal(await preview.evaluate(() => window.open('/another-document', '_blank') === null), true);
  assert.equal(application.windows().length, 2);
  await preview.locator('#request-location').click();
  await preview.waitForFunction(() => document.querySelector('#permission').textContent === '定位权限被拒绝。');

  const navigation = await application.evaluateHandle(({ BrowserWindow }, url) => {
    const window = BrowserWindow.getAllWindows().find((candidate) => candidate.webContents.getURL() === url);
    const result = new Promise((resolve) => {
      const timeout = setTimeout(() => resolve(null), 5000);
      window.webContents.once('will-frame-navigate', (event) => {
        clearTimeout(timeout);
        resolve({ url: event.url, prevented: event.defaultPrevented });
      });
    });
    return { result };
  }, previewUrl);
  await preview.locator('#navigate').click({ noWaitAfter: true });
  assert.deepEqual(await navigation.evaluate(({ result }) => result), {
    url: new URL('/another-document', previewUrl).href,
    prevented: true,
  });
  await navigation.dispose();
  assert.equal(preview.url(), previewUrl);
  console.log('工作区读取通过，预览会话与接口隔离，内联脚本、导航、新窗口、定位均被阻止。');
  console.log(JSON.stringify(configuration));
}

async function verifyRequestRejections() {
  const directory = await mkdtemp(path.join(os.tmpdir(), 'electron-boundary-fixture-'));
  try {
    const files = ['main.cjs', 'package.json', 'preload.cjs', 'preview-server.cjs', 'preview.html', 'preview.js', 'workspace.html', 'workspace.js', 'sample.txt'];
    await Promise.all(files.map((file) => cp(path.join(__dirname, file), path.join(directory, file))));
    await appendFile(path.join(directory, 'preload.cjs'), `
contextBridge.exposeInMainWorld('labChecks', {
  wrongArity: () => ipcRenderer.invoke('workspace:read-sample', 'unexpected'),
});
`);
    await withApp(directory, async (application) => {
      const workspace = await application.firstWindow();
      await workspace.waitForURL(workspaceUrl);
      await assert.rejects(workspace.evaluate(() => window.labChecks.wrongArity()), /工作区请求无效/);

      const preview = await openPreview(application, workspace);
      await application.evaluate(async ({ BrowserWindow }, { source, target }) => {
        const window = BrowserWindow.getAllWindows().find((window) => window.webContents.getURL() === source);
        await window.loadURL(target);
      }, { source: workspaceUrl, target: preview.url() });
      assert.equal(await workspace.evaluate(() => typeof window.workbench.readSample), 'function');
      await assert.rejects(workspace.evaluate(() => window.workbench.readSample()), /工作区请求无效/);
      console.log('临时副本中的错误参数和非工作区文档请求均被主进程拒绝。');
    });
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
}

async function run() {
  await withApp(__dirname, verifyWindows, packagedBinary);
  if (!packagedBinary) await verifyRequestRejections();
}

run().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
