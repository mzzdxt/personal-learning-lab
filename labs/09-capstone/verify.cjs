const assert = require('node:assert/strict');
const { mkdir, mkdtemp, readFile, realpath, rename, rm, symlink } = require('node:fs/promises');
const path = require('node:path');
const os = require('node:os');
const { setTimeout: delay } = require('node:timers/promises');
const { activate, exec, openManifest, prepareRelease } = require('../07-release/release.cjs');
const { exportSnapshot, startCapture, withInstalledApp } = require('../07-release/runtime.cjs');

async function mark(adb, serial, text) {
  await exec(adb, ['-s', serial, 'shell', 'log', '-p', 'e', '-t', 'WorkbenchRehearsal', text], { timeout: 10000 });
}

async function receiveMarker(page, adb, serial, marker) {
  for (let attempt = 0; attempt < 3; attempt++) {
    await mark(adb, serial, marker);
    await delay(120);
  }
  await page.waitForFunction((marker) => document.querySelector('#capture-preview').textContent.includes(marker), marker);
}

async function stop(page) {
  await page.locator('#stop-capture').click();
  await page.waitForFunction(() => document.querySelector('#capture-status').textContent === '采集已停止。');
}

async function failNextStart(page, adbLink) {
  const parked = adbLink + '.parked';
  await rename(adbLink, parked);
  try {
    await page.locator('#start-capture').click();
    await page.waitForFunction(() => document.querySelector('#capture-status').textContent.includes('所选 ADB 不存在或无法执行'));
    await page.waitForFunction(() => !document.querySelector('#start-capture').disabled);
    return page.locator('#capture-preview').textContent();
  } finally {
    await rename(parked, adbLink);
  }
}

async function verify() {
  assert.equal(process.platform, 'darwin', '综合演练使用已签名的 macOS 本地实验包。');
  const [adb, serial, oldManifest, nextManifest] = process.argv.slice(2);
  assert.ok(adb && path.isAbsolute(adb) && serial && oldManifest, '提供 ADB 绝对路径、设备序列号和旧版清单。');
  const old = await openManifest(oldManifest);
  assert.equal(old.version, '0.2.0');
  const next = nextManifest && await openManifest(nextManifest);
  if (next) assert.equal(next.version, '0.2.1');
  const temp = await mkdtemp(path.join(os.tmpdir(), 'electron-capstone-'));
  try {
    const root = await realpath(temp);
    const active = path.join(root, 'active');
    const rollback = path.join(root, 'rollback');
    const profile = path.join(root, 'profile');
    const adbLink = path.join(root, 'adb');
    const oldExport = path.join(root, 'baseline.log');
    const retainedExport = path.join(root, 'retained.log');
    const suffix = String(Date.now());
    const oldMarker = 'baseline_' + suffix + '_中文';
    const reusedMarker = 'repair_before_' + suffix + '_中文';
    const freshMarker = 'repair_after_' + suffix + '_中文';
    await mkdir(profile);
    await symlink(adb, adbLink);
    await activate(await prepareRelease(old, old.file, root), active);
    await withInstalledApp(active, old, profile, async (app, page) => {
      await startCapture(app, page, serial, adbLink);
      await receiveMarker(page, adb, serial, oldMarker);
      await stop(page);
      await exportSnapshot(app, page, oldExport, '#export-capture', '#capture-preview');
      const afterFailure = await failNextStart(page, adbLink);
      assert.equal(afterFailure, '');
      assert.ok((await readFile(oldExport, 'utf8')).includes(oldMarker));
    });
    console.log(JSON.stringify({ version: old.version, reproduced: true, previewClearedOnFailedStart: true, savedExportKept: true }));
    if (!next) return;

    const baselineBytes = await readFile(oldExport, 'utf8');
    await activate(await prepareRelease(next, next.file, root), active, rollback);
    let retained;
    await withInstalledApp(active, next, profile, async (app, page) => {
      await page.waitForFunction((adb) => document.querySelector('#adb-path').textContent === adb, adbLink);
      await startCapture(app, page, serial);
      await receiveMarker(page, adb, serial, reusedMarker);
      await stop(page);
      retained = await page.locator('#capture-preview').textContent();
      assert.ok(retained.includes(reusedMarker));
      assert.equal(await failNextStart(page, adbLink), retained);
      assert.match(await page.locator('#capture-stats').textContent(), /^上次采集/);
      await exportSnapshot(app, page, retainedExport, '#export-capture', '#capture-preview');

      // Logcat can replay its last buffered line. Write a boundary marker before the next stream starts.
      await mark(adb, serial, 'stream_boundary_' + suffix);
      await startCapture(app, page, serial);
      await receiveMarker(page, adb, serial, freshMarker);
      await stop(page);
      assert.ok(!(await page.locator('#capture-preview').textContent()).includes(reusedMarker));
      assert.doesNotMatch(await page.locator('#capture-stats').textContent(), /^上次采集/);
    });

    const diagnosticText = await readFile(path.join(profile, 'diagnostics.jsonl'), 'utf8');
    const events = diagnosticText.trimEnd().split('\n').map((line) => JSON.parse(line));
    for (const data of [adbLink, serial, oldMarker, reusedMarker, freshMarker]) assert.ok(!diagnosticText.includes(data));
    const starts = (version) => events.filter((event) => event.build.app === version && event.event === 'capture.started');
    assert.equal(starts(old.version).length, 1);
    assert.equal(starts(next.version).length, 2);

    const settings = path.join(profile, 'workbench-settings.json');
    const beforeRollback = await readFile(settings, 'utf8');
    assert.equal(JSON.parse(beforeRollback).schemaVersion, 3);
    await activate(rollback, active, path.join(root, 'patched'));
    await withInstalledApp(active, old, profile, async (app, page) => {
      const defaultPath = await exportSnapshot(app, page, path.join(root, 'rollback.log'), '#export-log', '#preview');
      assert.equal(defaultPath, path.join(root, 'export.log'));
    });
    assert.equal(await readFile(settings, 'utf8'), beforeRollback);
    assert.equal(await readFile(oldExport, 'utf8'), baselineBytes);
    assert.equal(await readFile(retainedExport, 'utf8'), retained);
    console.log(JSON.stringify({ version: next.version, realLogcat: true, failedStartKeptPreview: true,
      exportAfterFailure: true, nextBatchReplacedPreview: true, recordedStarts: starts(next.version).length,
      diagnosticsExcludeFixtureData: true, rollback: old.version, settingsAndExportsPreserved: true }));
  } finally {
    await rm(temp, { recursive: true, force: true });
  }
}

verify().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
