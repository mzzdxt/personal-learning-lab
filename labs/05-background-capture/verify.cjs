const assert = require('node:assert/strict');
const { execFile } = require('node:child_process');
const { mkdtemp, readFile, rm } = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');
const { promisify } = require('node:util');

const workbench = path.resolve(__dirname, '../../workbench');
const { _electron } = require(require.resolve('playwright-core', { paths: [workbench] }));
const electron = require(require.resolve('electron', { paths: [workbench] }));
const [adbPath, serial, option] = process.argv.slice(2);
const checkReconnect = option === '--check-loopback-reconnect';
const exec = promisify(execFile);
const tag = 'ELab' + Date.now();

function adb(...args) {
  return exec(adbPath, args, { timeout: 10000 });
}

function log(level, message) {
  return adb('-s', serial, 'shell', 'log', '-p', level, '-t', tag, message);
}

function waitStatus(page, needle) {
  return page.waitForFunction((value) => document.querySelector('#capture-status').textContent.includes(value), needle);
}

function waitLine(page, marker) {
  return page.waitForFunction((value) => document.querySelector('#capture-preview').textContent.includes(value), marker);
}

async function verifyAttached(page, marker) {
  for (let attempt = 0; attempt < 4; attempt++) {
    await log('e', marker);
    await delay(160);
  }
  await waitLine(page, marker);
}

async function collect(page) {
  const target = page.locator('#device');
  await target.selectOption(serial);
  await page.locator('#start-capture').click();
  await waitStatus(page, '正在采集（ADB PID ');
  return Number(/ADB PID (\d+)/.exec(await page.locator('#capture-status').textContent())[1]);
}

async function waitExit(pid) {
  for (let i = 0; i < 60; i++) {
    try {
      process.kill(pid, 0);
    } catch (error) {
      if (error.code === 'ESRCH') return;
      throw error;
    }
    await delay(100);
  }
  assert.fail('ADB 子进程仍在运行：' + pid);
}

async function verifySnapshot(app, page, file) {
  await log('i', tag + '_INFO');
  await waitLine(page, tag + '_INFO');
  await page.locator('#minimum-level').selectOption('W');
  await log('e', tag + '_中文');
  await waitLine(page, tag + '_中文');
  await app.evaluate(({ dialog }) => {
    dialog.showSaveDialog = () => new Promise((resolve) => { globalThis.finishExport = resolve; });
  });
  const snapshot = await page.evaluate(() => {
    const text = document.querySelector('#capture-preview').textContent;
    document.querySelector('#export-capture').click();
    return text;
  });
  assert.match(snapshot, new RegExp(tag + '_中文'));
  assert.doesNotMatch(snapshot, new RegExp(tag + '_INFO'));
  await log('e', tag + '_LATE');
  await waitLine(page, tag + '_LATE');
  await app.evaluate((_electron, file) => globalThis.finishExport({ canceled: false, filePath: file }), file);
  await page.waitForFunction(() => document.querySelector('#status').textContent === '已导出。');
  assert.equal(await readFile(file, 'utf8'), snapshot);
  assert.doesNotMatch(snapshot, new RegExp(tag + '_LATE'));
}

async function verify() {
  assert.ok(adbPath && path.isAbsolute(adbPath) && serial, '提供 ADB 绝对路径和待测设备序列号。');
  if (checkReconnect) assert.match(serial, /^127\.0\.0\.1:\d+$/, '断线测试只接受专用模拟器的回环设备序列号。');
  const profile = await mkdtemp(path.join(os.tmpdir(), 'electron-capture-'));
  try {
    const app = await _electron.launch({ executablePath: electron, args: [workbench, '--user-data-dir=' + profile] });
    try {
      const page = await app.firstWindow();
      page.setDefaultTimeout(15000);
      await app.evaluate(({ dialog }, adbPath) => {
        dialog.showOpenDialog = async () => ({ canceled: false, filePaths: [adbPath] });
      }, adbPath);
      await page.locator('#choose-adb').click();
      await waitStatus(page, '请选择要采集的设备');
      const pids = [await collect(page)];
      await verifyAttached(page, tag + '_READY');
      await assert.rejects(page.evaluate((serial) => window.workbench.capture.start(serial), serial), /已有采集/);
      await verifySnapshot(app, page, path.join(profile, 'captured.log'));

      await page.reload();
      await waitExit(pids.at(-1));
      await waitStatus(page, '请选择要采集的设备');
      assert.equal(await page.locator('#capture-preview').textContent(), '');
      pids.push(await collect(page));

      if (checkReconnect) {
        await verifyAttached(page, tag + '_BEFORE_DISCONNECT');
        try {
          const { stdout } = await adb('disconnect', serial);
          assert.match(stdout, /disconnected/);
          await waitStatus(page, '采集中断');
          await waitExit(pids.at(-1));
        } finally {
          await adb('connect', serial);
        }
        await adb('-s', serial, 'wait-for-device');
        await page.locator('#refresh-devices').click();
        await waitStatus(page, '请选择要采集的设备');
        pids.push(await collect(page));
        await verifyAttached(page, tag + '_RECONNECTED');
      }

      await page.locator('#stop-capture').click();
      await waitStatus(page, '采集已停止');
      await waitExit(pids.at(-1));
      pids.push(await collect(page));
      await page.close();
      await waitExit(pids.at(-1));
      console.log(JSON.stringify({ serial, checkReconnect, pids, checkedExit: pids.length }));
      console.log('真实 Logcat、中文、级别过滤、保存期间继续接收、重复开始与进程退出均通过。');
    } finally {
      await app.close();
    }
  } finally {
    await rm(profile, { recursive: true, force: true });
  }
}

verify().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
