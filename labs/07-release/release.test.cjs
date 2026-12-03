const assert = require('node:assert/strict');
const { mkdir, mkdtemp, readFile, rm, writeFile } = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { test } = require('node:test');
const { activate, eligible, prepareRelease } = require('./release.cjs');
const { openSettings } = require('../../workbench/settings.cjs');

async function temporary(run) {
  const directory = await mkdtemp(path.join(os.tmpdir(), 'electron-release-unit-'));
  try { await run(directory); }
  finally { await rm(directory, { recursive: true, force: true }); }
}

test('同一版本的试点组在扩大放量时保留', () => {
  const version = '0.2.0';
  const ids = Array.from({ length: 100 }, (_, i) => 'installation-' + i);
  const early = ids.filter((id) => eligible(id, version, 10));
  assert.ok(early.length > 0 && early.length < ids.length);
  assert.deepEqual(early, ids.filter((id) => eligible(id, version, 10)));
  assert.ok(early.every((id) => eligible(id, version, 20)));
  assert.ok(ids.every((id) => !eligible(id, version, 0) && eligible(id, version, 100)));
});

test('大小相同的坏包在解包前拒绝，切换失败恢复现行目录', () => temporary(async (root) => {
  const current = path.join(root, 'current');
  const previous = path.join(root, 'previous');
  await mkdir(current);
  await writeFile(path.join(current, 'release'), 'old');
  const archive = path.join(root, 'candidate.tar.gz');
  await writeFile(archive, 'bad');
  await assert.rejects(prepareRelease({ platform: process.platform, arch: process.arch, bytes: 3, sha256: '0'.repeat(64) },
    archive, root), /SHA-256/);
  await assert.rejects(activate(path.join(root, 'missing'), current, previous), { code: 'ENOENT' });
  assert.equal(await readFile(path.join(current, 'release'), 'utf8'), 'old');
}));

test('旧设置原文有备份，两个并发保存各保留自己的字段', () => temporary(async (root) => {
  const file = path.join(root, 'settings.json');
  const previous = JSON.stringify({ schemaVersion: 2, lastExportDirectory: root }) + '\n';
  await writeFile(file, previous);
  const settings = await openSettings(file);
  const directory = path.join(root, 'export');
  const adb = path.join(root, 'adb');
  await Promise.all([settings.rememberAdb(adb), settings.rememberExportDirectory(directory)]);
  assert.equal(await readFile(file + '.before-v3', 'utf8'), previous);
  assert.deepEqual(JSON.parse(await readFile(file, 'utf8')), {
    schemaVersion: 3, lastExportDirectory: directory, adbPath: adb,
  });
}));
