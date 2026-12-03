const assert = require('node:assert/strict');
const { copyFile, mkdir, mkdtemp, open, readFile, realpath, rename, rm, writeFile } = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');
const { activate, eligible, exec, openManifest, prepareRelease, recoverMissingActive } = require('./release.cjs');
const { exportSnapshot, startCapture, withInstalledApp } = require('./runtime.cjs');

const systemPath = { PATH: '/usr/bin:/bin:/usr/sbin:/sbin' };

async function writeDownloadPrefix(file, target) {
  const input = await open(file, 'r');
  try {
    const buffer = Buffer.alloc(8192);
    const { bytesRead } = await input.read(buffer);
    await writeFile(target, buffer.subarray(0, bytesRead));
  } finally {
    await input.close();
  }
}

async function verify() {
  const [previousManifest, nextManifest, adb, serial] = process.argv.slice(2);
  assert.equal(process.platform, 'darwin', '双版本和系统 PATH 演练使用 macOS。');
  assert.ok(previousManifest && nextManifest && adb && path.isAbsolute(adb) && serial,
    '提供两份 release.json、ADB 绝对路径和设备序列号。');
  const old = await openManifest(previousManifest);
  const next = await openManifest(nextManifest);
  assert.equal(old.version, '0.1.0');
  assert.equal(next.version, '0.2.0');
  const installationIds = Array.from({ length: 100 }, (_, index) => 'installation-' + index);
  const included = installationIds.filter((id) => eligible(id, next.version, 10));
  assert.ok(included.length > 0 && included.length < installationIds.length);
  assert.ok(included.every((id) => eligible(id, next.version, 20)));

  const temporary = await mkdtemp(path.join(os.tmpdir(), 'electron-upgrade-'));
  try {
    const root = await realpath(temporary);
    const active = path.join(root, 'active');
    const rollback = path.join(root, 'rollback');
    const rejected = path.join(root, 'updated-copy');
    const profile = path.join(root, 'profile');
    const exports = path.join(root, 'exports');
    const settings = path.join(profile, 'workbench-settings.json');
    await Promise.all([mkdir(profile), mkdir(exports)]);
    await activate(await prepareRelease(old, old.file, root), active);

    const before = path.join(exports, 'before.log');
    await withInstalledApp(active, old, profile, (app, page) =>
      exportSnapshot(app, page, before, '#export-log', '#preview'), systemPath);
    const oldSettings = await readFile(settings, 'utf8');
    assert.deepEqual(JSON.parse(oldSettings), { schemaVersion: 2, lastExportDirectory: exports });
    const oldExport = await readFile(before, 'utf8');

    const interrupted = path.join(root, 'interrupted.tar.gz');
    await writeDownloadPrefix(next.file, interrupted);
    await assert.rejects(prepareRelease(next, interrupted, root), /下载文件大小不匹配/);
    assert.equal(await readFile(settings, 'utf8'), oldSettings);
    await withInstalledApp(active, old, profile, async () => {}, systemPath);

    // Represent a process interrupted after moving the old directory, before activating the new one.
    await rename(active, rollback);
    assert.equal(await recoverMissingActive(active, rollback), true);
    assert.equal(await recoverMissingActive(active, rollback), false);
    await withInstalledApp(active, old, profile, async () => {}, systemPath);

    await activate(await prepareRelease(next, next.file, root), active, rollback);
    await withInstalledApp(active, next, profile, async (app, page) => {
      assert.equal(await readFile(settings + '.before-v3', 'utf8'), oldSettings);
      assert.deepEqual(JSON.parse(await readFile(settings, 'utf8')), {
        schemaVersion: 3, lastExportDirectory: exports, adbPath: null,
      });
      await app.evaluate(({ dialog }, adb) => {
        dialog.showOpenDialog = async () => ({ canceled: false, filePaths: [adb] });
      }, adb);
      await page.locator('#choose-adb').click();
      await page.waitForFunction((adb) => document.querySelector('#adb-path').textContent === adb, adb);
      await page.locator('#device').selectOption(serial);
    }, systemPath);
    assert.equal(JSON.parse(await readFile(settings, 'utf8')).adbPath, adb);

    let newExport;
    const capturedLog = path.join(exports, 'after.log');
    await withInstalledApp(active, next, profile, async (app, page) => {
      await page.waitForFunction((adb) => document.querySelector('#adb-path').textContent === adb, adb);
      await startCapture(app, page, serial);
      const marker = 'ReleaseLab_' + Date.now() + '_中文';
      for (let attempt = 0; attempt < 4; attempt++) {
        await exec(adb, ['-s', serial, 'shell', 'log', '-p', 'e', '-t', 'ReleaseLab', marker], { timeout: 10000 });
        await delay(160);
      }
      await page.waitForFunction((marker) => document.querySelector('#capture-preview').textContent.includes(marker), marker);
      const defaultPath = await exportSnapshot(app, page, capturedLog, '#export-capture', '#capture-preview');
      assert.equal(defaultPath, path.join(exports, 'export.log'));
      newExport = await readFile(capturedLog, 'utf8');
      assert.ok(newExport.includes(marker));
      await page.locator('#stop-capture').click();
      await page.waitForFunction(() => document.querySelector('#capture-status').textContent === '采集已停止。');
    }, systemPath);

    const upgraded = await readFile(settings, 'utf8');
    await copyFile(settings, settings + '.v3-kept');
    const restored = settings + '.restore';
    await copyFile(settings + '.before-v3', restored);
    await activate(rollback, active, rejected);
    await rename(restored, settings);
    await withInstalledApp(active, old, profile, async (app, page) => {
      const defaultPath = await exportSnapshot(app, page, path.join(exports, 'rollback.log'), '#export-log', '#preview');
      assert.equal(defaultPath, path.join(exports, 'export.log'));
    }, systemPath);
    assert.equal(await readFile(settings, 'utf8'), oldSettings);
    assert.equal(await readFile(settings + '.v3-kept', 'utf8'), upgraded);
    assert.equal(await readFile(before, 'utf8'), oldExport);
    assert.equal(await readFile(capturedLog, 'utf8'), newExport);
    console.log(JSON.stringify({ versionBefore: old.version, versionAfter: next.version, rollout10of100: included.length,
      interruptedDownloadKeptOld: true, interruptedSwitchRecoveredOld: true,
      migration: 'v2 → v3', restoredAdbFromSettings: true, liveCaptureAndExport: true,
      rollback: 'v3 保留副本并恢复 v2', previousExportsPreserved: true, systemPath: systemPath.PATH }));
  } finally {
    await rm(temporary, { recursive: true, force: true });
  }
}

verify().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
