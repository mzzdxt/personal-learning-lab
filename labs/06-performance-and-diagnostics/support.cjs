const assert = require('node:assert/strict');
const { cp, mkdir, mkdtemp, readFile, realpath, rm } = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');

const workbench = path.resolve(__dirname, '../../workbench');
const { _electron } = require(require.resolve('playwright-core', { paths: [workbench] }));
const electron = require(require.resolve('electron', { paths: [workbench] }));
const adb = path.join(__dirname, 'fixture', 'adb');

async function waitFor(read, description) {
  for (let attempt = 0; attempt < 150; attempt++) {
    const result = await read();
    if (result) return result;
    await delay(100);
  }
  assert.fail('等候超时：' + description);
}

async function readEvents(profile) {
  try {
    const text = await readFile(path.join(profile, 'diagnostics.jsonl'), 'utf8');
    return text.split('\n').slice(0, -1).map((line) => JSON.parse(line));
  } catch (error) {
    if (error.code === 'ENOENT') return [];
    throw error;
  }
}

async function withLabApp(prepare, verify) {
  const temporary = await mkdtemp(path.join(os.tmpdir(), 'electron-perf-'));
  let application;
  try {
    const root = await realpath(temporary);
    const source = path.join(root, 'source');
    const profile = path.join(root, 'profile');
    await mkdir(profile);
    await cp(workbench, source, {
      recursive: true,
      filter: (entry) => !['node_modules', 'out'].includes(path.relative(workbench, entry).split(path.sep)[0]),
    });
    const env = await prepare(source, profile);
    application = await _electron.launch({
      executablePath: electron, args: [source, '--user-data-dir=' + profile], env: { ...process.env, ...env },
    });
    const page = await application.firstWindow();
    page.setDefaultTimeout(15000);
    await waitFor(async () => (await readEvents(profile)).find((event) => event.event === 'window.ready'), '窗口可操作');
    await application.evaluate(({ dialog }, filePath) => {
      dialog.showOpenDialog = async () => ({ canceled: false, filePaths: [filePath] });
    }, adb);
    await page.locator('#choose-adb').click();
    await page.locator('#device').selectOption('benchmark-device');
    return await verify(application, page, profile);
  } finally {
    try { await application?.close(); }
    finally { await rm(temporary, { recursive: true, force: true }); }
  }
}

module.exports = { readEvents, waitFor, withLabApp };
