const assert = require('node:assert/strict');
const { execFile } = require('node:child_process');
const { mkdir, mkdtemp, readFile, readdir, realpath, rm, writeFile } = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { promisify } = require('node:util');

const workbench = path.resolve(__dirname, '../../workbench');
const { _electron } = require(require.resolve('playwright-core', { paths: [workbench] }));
const bundle = process.argv[2] && path.resolve(process.argv[2]);
const binary = bundle
  ? path.join(bundle, 'Contents', 'MacOS', 'Android Log Workbench')
  : require(require.resolve('electron', { paths: [workbench] }));
const run = promisify(execFile);

function args(profile, file) {
  return [...(bundle ? [] : [workbench]), '--user-data-dir=' + profile, ...(file ? [file] : [])];
}

async function withWorkbench(profile, launchFile, verify) {
  const app = await _electron.launch({ executablePath: binary, args: args(profile, launchFile) });
  try {
    const page = await app.firstWindow();
    page.setDefaultTimeout(10000);
    await page.waitForFunction(() => document.querySelector('#document-name')?.textContent);
    assert.equal(await app.evaluate(({ app }) => app.isPackaged), Boolean(bundle));
    await verify(app, page);
  } finally {
    await app.close();
  }
}

function waitStatus(page, text) {
  return page.waitForFunction((text) => document.querySelector('#status').textContent === text, text);
}

async function verifyAccessibleNames(page) {
  const session = await page.context().newCDPSession(page);
  try {
    const { nodes } = await session.send('Accessibility.getFullAXTree');
    for (const [role, name] of [['textbox', '日志文本'], ['combobox', '最低级别'], ['button', '导出筛选结果…']]) {
      assert.ok(nodes.some((node) => node.role?.value === role && node.name?.value === name), role + ' ' + name);
    }
    assert.ok(nodes.some((node) => node.role?.value === 'status'));
  } finally {
    await session.detach();
  }
}

async function verifyDesktop(app, primary, fixture) {
  const { profile, settingsFile, legacyDir, exportDir, firstLog, secondLog, laterLog, target, blockedPath } = fixture;
  const original = await readFile(firstLog, 'utf8');
  const secondText = await readFile(secondLog, 'utf8');
  const editor = primary.getByRole('textbox', { name: '日志文本' });
  assert.equal(await editor.inputValue(), original);
  assert.deepEqual(JSON.parse(await readFile(settingsFile, 'utf8')), {
    schemaVersion: 3, lastExportDirectory: legacyDir, adbPath: null,
  });
  await verifyAccessibleNames(primary);

  await app.evaluate(({ dialog }, file) => {
    dialog.showOpenDialog = async () => ({ canceled: false, filePaths: [file] });
  }, secondLog);
  const openButton = primary.getByRole('button', { name: '打开日志…' });
  await primary.keyboard.press('Tab');
  assert.equal(await openButton.evaluate((element) => element === document.activeElement), true);
  const [second] = await Promise.all([app.waitForEvent('window'), primary.keyboard.press('Enter')]);
  await second.waitForFunction(() => document.querySelector('#document-name')?.textContent);
  assert.equal(await second.getByRole('textbox', { name: '日志文本' }).inputValue(), secondText);

  await app.evaluate(({ dialog }) => {
    dialog.showOpenDialog = async () => ({ canceled: true, filePaths: [] });
  });
  await openButton.press('Enter');
  await waitStatus(primary, '已取消打开。');
  assert.equal(app.windows().length, 2);

  const typedLine = 'E/Keyboard: 已编辑\n';
  await editor.press(process.platform === 'darwin' ? 'Meta+ArrowDown' : 'Control+End');
  await primary.keyboard.insertText(typedLine);
  const edited = await editor.inputValue();
  assert.equal(edited, original + typedLine);
  assert.equal(await second.locator('#editor').inputValue(), secondText);

  await primary.getByRole('combobox', { name: '最低级别' }).selectOption('W');
  const snapshot = await primary.locator('#preview').textContent();
  assert.equal(snapshot, original.split('\n').slice(1).join('\n') + typedLine);

  await app.evaluate(({ dialog }) => {
    globalThis.requestedSavePath = new Promise((observe) => {
      dialog.showSaveDialog = (_window, options) => new Promise((resolve) => {
        globalThis.finishSave = resolve;
        observe(options.defaultPath);
      });
    });
  });
  const exportButton = primary.getByRole('button', { name: '导出筛选结果…' });
  await exportButton.press('Enter');
  assert.equal(await app.evaluate(() => globalThis.requestedSavePath), path.join(legacyDir, 'export.log'));
  await editor.fill(edited + 'E/Late: 保存期间到达\n');
  assert.match(await primary.locator('#preview').textContent(), /保存期间到达/);
  await app.evaluate((_electron, file) => globalThis.finishSave({ canceled: false, filePath: file }), target);
  await waitStatus(primary, '已导出。');
  assert.equal(await readFile(target, 'utf8'), snapshot);
  assert.equal(await readFile(firstLog, 'utf8'), original);
  const savedSettings = await readFile(settingsFile, 'utf8');
  assert.deepEqual(JSON.parse(savedSettings), { schemaVersion: 3, lastExportDirectory: exportDir, adbPath: null });

  await app.evaluate(({ dialog }) => { dialog.showSaveDialog = async () => ({ canceled: true }); });
  await exportButton.press('Enter');
  await waitStatus(primary, '已取消导出。');
  assert.equal(await readFile(target, 'utf8'), snapshot);

  await app.evaluate(({ dialog }, file) => {
    dialog.showSaveDialog = async () => ({ canceled: false, filePath: file });
  }, blockedPath);
  await exportButton.press('Enter');
  await waitStatus(primary, '无法导出。请检查目标文件与目录。');
  assert.equal(await exportButton.isEnabled(), true);
  assert.equal(await editor.inputValue(), edited + 'E/Late: 保存期间到达\n');
  assert.equal(await readFile(path.join(blockedPath, 'marker.txt'), 'utf8'), 'preserved\n');
  assert.equal(await readFile(settingsFile, 'utf8'), savedSettings);
  assert.equal((await readdir(exportDir)).some((entry) => entry.startsWith('.workbench-')), false);

  await app.evaluate(({ BrowserWindow, dialog, Menu }, title) => {
    const window = BrowserWindow.getAllWindows().find((window) => window.getTitle() === title);
    if (!window) throw new Error('找不到菜单目标窗口。');
    dialog.showSaveDialog = async () => ({ canceled: true });
    const getFocusedWindow = BrowserWindow.getFocusedWindow;
    BrowserWindow.getFocusedWindow = () => window;
    try {
      Menu.getApplicationMenu().getMenuItemById('export-log').click();
    } finally {
      BrowserWindow.getFocusedWindow = getFocusedWindow;
    }
  }, await primary.title());
  await waitStatus(primary, '已取消导出。');

  const pid = await app.evaluate(() => process.pid);
  const opener = bundle ? run('open', ['-a', bundle, laterLog]) : run(binary, args(profile, laterLog));
  const [later] = await Promise.all([app.waitForEvent('window', { timeout: 10000 }), opener]);
  await later.waitForFunction(() => document.querySelector('#document-name')?.textContent);
  assert.equal(await later.locator('#document-name').textContent(), path.basename(laterLog));
  assert.equal(await later.locator('#editor').inputValue(), await readFile(laterLog, 'utf8'));
  assert.equal(await app.evaluate(() => process.pid), pid);
  assert.equal(await app.evaluate(({ app }) => app.hasSingleInstanceLock()), true);
  console.log('多窗口、键盘控件、导出快照、取消、写入失败、v1 迁移通过。');
  console.log(bundle ? 'Launch Services 打开文件进入已有应用进程。' : '第二次命令行启动将文件交给已有应用进程。');
}

async function verifySettingsRecovery(fixture) {
  const { profile, settingsFile, target, exportDir } = fixture;
  await withWorkbench(profile, undefined, async (app, page) => {
    await app.evaluate(({ dialog }) => {
      dialog.showSaveDialog = async (_window, options) => {
        globalThis.defaultExportPath = options.defaultPath;
        return { canceled: true };
      };
    });
    await page.getByRole('button', { name: '导出筛选结果…' }).press('Enter');
    await waitStatus(page, '已取消导出。');
    assert.equal(await app.evaluate(() => globalThis.defaultExportPath), path.join(exportDir, 'export.log'));
  });

  const futureSettings = '{"schemaVersion":99,"lastExportDirectory":"/future"}\n';
  await writeFile(settingsFile, futureSettings);
  await withWorkbench(profile, undefined, async (app, page) => {
    await app.evaluate(({ dialog }, file) => {
      dialog.showSaveDialog = async (_window, options) => {
        globalThis.defaultExportPath = options.defaultPath;
        return { canceled: false, filePath: file };
      };
    }, target);
    await page.locator('#editor').fill('E/Recovery: 文档仍可导出\n');
    await page.getByRole('button', { name: '导出筛选结果…' }).press('Enter');
    await waitStatus(page, '已导出。导出目录未写入设置。');
    assert.equal(await readFile(target, 'utf8'), 'E/Recovery: 文档仍可导出\n');
    assert.equal(await readFile(settingsFile, 'utf8'), futureSettings);
    assert.equal(await app.evaluate(() => globalThis.defaultExportPath),
      path.join(await app.evaluate(({ app }) => app.getPath('documents')), 'export.log'));
  });
  console.log('重启恢复导出目录；未来设置版本保留原文件，文档仍可导出。');
}

async function verify() {
  const root = await mkdtemp(path.join(os.tmpdir(), 'electron-desktop-data-'));
  try {
    // Use canonical paths so Launch Services and Electron see the same profile.
    const absolute = await realpath(root);
    const profile = path.join(absolute, 'profile');
    const settingsFile = path.join(profile, 'workbench-settings.json');
    const legacyDir = path.join(absolute, 'old folder');
    const exportDir = path.join(absolute, 'new folder');
    const blockedPath = path.join(exportDir, 'blocked.log');
    const firstLog = path.join(absolute, 'first.log');
    const secondLog = path.join(absolute, 'another log.log');
    const laterLog = path.join(absolute, '开自系统.log');
    const target = path.join(exportDir, 'export.log');
    await Promise.all([mkdir(profile), mkdir(legacyDir), mkdir(blockedPath, { recursive: true })]);
    await Promise.all([
      writeFile(firstLog, await readFile(path.join(__dirname, 'example.log'))),
      writeFile(secondLog, 'I/Second: 第二窗口\n'),
      writeFile(laterLog, 'I/Launch: 新请求\n'),
      writeFile(settingsFile, JSON.stringify({ schemaVersion: 1, exportDirectory: legacyDir })),
      writeFile(path.join(blockedPath, 'marker.txt'), 'preserved\n'),
    ]);
    const fixture = { profile, settingsFile, legacyDir, exportDir, blockedPath, firstLog, secondLog, laterLog, target };
    await withWorkbench(profile, firstLog, (app, page) => verifyDesktop(app, page, fixture));
    await verifySettingsRecovery(fixture);
  } finally {
    await rm(root, { recursive: true, force: true });
  }
}

verify().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
