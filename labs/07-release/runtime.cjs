const assert = require('node:assert/strict');
const { readFile } = require('node:fs/promises');
const path = require('node:path');
const { executable, workbench } = require('./release.cjs');

const { _electron } = require(require.resolve('playwright-core', { paths: [workbench] }));
const sampleLog = path.resolve(__dirname, '../04-desktop-data/example.log');

async function withInstalledApp(directory, manifest, profile, verify, env = {}) {
  const app = await _electron.launch({
    executablePath: executable(directory, manifest.platform), cwd: profile,
    args: ['--user-data-dir=' + profile, sampleLog], env: { ...process.env, ...env },
  });
  try {
    const page = await app.firstWindow();
    page.setDefaultTimeout(20000);
    await page.waitForFunction(() => document.querySelector('#document-name')?.textContent === 'example.log');
    const identity = await app.evaluate(({ app }) => ({
      version: app.getVersion(), electron: process.versions.electron, platform: process.platform, arch: process.arch,
      packaged: app.isPackaged, path: app.getAppPath(), environmentPath: process.env.PATH,
    }));
    assert.equal(identity.version, manifest.version);
    assert.equal(identity.electron, manifest.electron);
    assert.equal(identity.platform, manifest.platform);
    assert.equal(identity.arch, manifest.arch);
    assert.equal(identity.packaged, true);
    assert.equal(path.basename(identity.path), 'app.asar');
    if (env.PATH) assert.equal(identity.environmentPath, env.PATH);
    await verify(app, page);
  } finally {
    await app.close();
  }
}

async function startCapture(app, page, serial, adbPath) {
  if (adbPath) {
    await app.evaluate(({ dialog }, file) => {
      dialog.showOpenDialog = async () => ({ canceled: false, filePaths: [file] });
    }, adbPath);
    await page.locator('#choose-adb').click();
  }
  await page.locator('#device').selectOption(serial);
  await page.locator('#start-capture').click();
  await page.waitForFunction(() => document.querySelector('#capture-status').textContent.includes('正在采集'));
}

async function exportSnapshot(app, page, file, button, preview) {
  await app.evaluate(({ dialog }, file) => {
    dialog.showSaveDialog = async (_window, options) => {
      globalThis.initialExportPath = options.defaultPath;
      return { canceled: false, filePath: file };
    };
  }, file);
  const snapshot = await page.evaluate(({ button, preview }) => {
    const text = document.querySelector(preview).textContent;
    document.querySelector(button).click();
    return text;
  }, { button, preview });
  assert.ok(snapshot.length > 0, '导出样例应有内容。');
  await page.waitForFunction(() => document.querySelector('#status').textContent === '已导出。');
  assert.equal(await readFile(file, 'utf8'), snapshot);
  return app.evaluate(() => globalThis.initialExportPath);
}

module.exports = { exportSnapshot, sampleLog, startCapture, withInstalledApp };
