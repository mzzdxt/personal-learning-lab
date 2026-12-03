const assert = require('node:assert/strict');
const { mkdir, mkdtemp, readFile, realpath, rm } = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { activate, openManifest, prepareRelease } = require('./release.cjs');
const { exportSnapshot, startCapture, withInstalledApp } = require('./runtime.cjs');

async function verify() {
  const [manifestPath, fixture = path.resolve(__dirname, '../06-performance-and-diagnostics/fixture/adb')] = process.argv.slice(2);
  assert.ok(manifestPath, '提供 release.json 的路径。');
  const manifest = await openManifest(manifestPath);
  const temporary = await mkdtemp(path.join(os.tmpdir(), 'electron-package-'));
  try {
    const root = await realpath(temporary);
    const profile = path.join(root, 'profile');
    const active = path.join(root, 'active');
    await mkdir(profile);
    await activate(await prepareRelease(manifest, manifest.file, root), active);
    const adb = path.resolve(fixture);
    await withInstalledApp(active, manifest, profile, async (app, page) => {
      await startCapture(app, page, 'benchmark-device', adb);
      await page.waitForFunction(() => document.querySelector('#capture-status').textContent === '采集已结束。');
      assert.match(await page.locator('#capture-preview').textContent(), /line_1199/);
      await exportSnapshot(app, page, path.join(root, 'captured.log'), '#export-capture', '#capture-preview');
      const settings = JSON.parse(await readFile(path.join(profile, 'workbench-settings.json'), 'utf8'));
      assert.equal(settings.schemaVersion, 3);
      assert.equal(settings.adbPath, adb);
      assert.equal(settings.lastExportDirectory, root);
    }, { ELAB_CAPTURE_LIVE: '0' });
    console.log(JSON.stringify({ version: manifest.version, platform: manifest.platform, arch: manifest.arch,
      installed: true, packaged: true, fixtureCapture: true, exportVerified: true }));
  } finally {
    await rm(temporary, { recursive: true, force: true });
  }
}

verify().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
