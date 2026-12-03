const assert = require('node:assert/strict');
const { execFile } = require('node:child_process');
const { createHash } = require('node:crypto');
const { createReadStream } = require('node:fs');
const { access, mkdir, mkdtemp, readFile, rename, rm, stat } = require('node:fs/promises');
const path = require('node:path');
const { promisify } = require('node:util');

const exec = promisify(execFile);
const name = 'Android Log Workbench';
const workbench = path.resolve(__dirname, '../../workbench');

function executable(directory, platform) {
  if (platform === 'darwin') return path.join(directory, name + '.app', 'Contents', 'MacOS', name);
  return path.join(directory, name + (platform === 'win32' ? '.exe' : ''));
}

function resources(directory, platform) {
  return platform === 'darwin' ? path.join(directory, name + '.app', 'Contents', 'Resources') : path.join(directory, 'resources');
}

async function sha256(file) {
  const hash = createHash('sha256');
  for await (const bytes of createReadStream(file)) hash.update(bytes);
  return hash.digest('hex');
}

async function openManifest(filePath) {
  const manifest = JSON.parse(await readFile(filePath, 'utf8'));
  assert.equal(manifest.format, 1);
  assert.match(manifest.version, /^\d+\.\d+\.\d+$/);
  assert.ok(['darwin', 'win32', 'linux'].includes(manifest.platform));
  assert.ok(['x64', 'arm64'].includes(manifest.arch));
  assert.equal(manifest.archive, ['workbench', manifest.version, manifest.platform, manifest.arch].join('-') + '.tar.gz');
  assert.ok(Number.isSafeInteger(manifest.bytes) && manifest.bytes > 0);
  assert.match(manifest.sha256, /^[a-f0-9]{64}$/);
  assert.match(manifest.asarSha256, /^[a-f0-9]{64}$/);
  return { ...manifest, file: path.join(path.dirname(path.resolve(filePath)), manifest.archive) };
}

function eligible(installationId, version, percent) {
  assert.ok(Number.isFinite(percent) && percent >= 0 && percent <= 100, '放量比例必须在 0 到 100 之间。');
  const hash = createHash('sha256').update(JSON.stringify([version, installationId])).digest();
  return hash.readUInt32BE(0) / 0x100000000 < percent / 100;
}

async function prepareRelease(manifest, archive, root) {
  assert.equal(manifest.platform, process.platform, '产物操作系统不匹配。');
  assert.equal(manifest.arch, process.arch, '产物架构不匹配。');
  assert.equal((await stat(archive)).size, manifest.bytes, '下载文件大小不匹配。');
  assert.equal(await sha256(archive), manifest.sha256, '下载文件 SHA-256 不匹配。');
  await mkdir(root, { recursive: true });
  const stage = await mkdtemp(path.join(root, 'staged-'));
  try {
    await exec('tar', ['-xzf', archive, '-C', stage]);
    await access(executable(stage, manifest.platform));
    assert.equal(await sha256(path.join(resources(stage, manifest.platform), 'app.asar')), manifest.asarSha256);
    if (manifest.platform === 'darwin') {
      await exec('codesign', ['--verify', '--deep', '--strict', path.join(stage, name + '.app')]);
    }
    return stage;
  } catch (error) {
    await rm(stage, { recursive: true, force: true });
    throw error;
  }
}

async function activate(staged, current, previous) {
  let moved = false;
  if (previous) {
    await rename(current, previous);
    moved = true;
  }
  try {
    await rename(staged, current);
  } catch (error) {
    if (moved) {
      try { await rename(previous, current); }
      catch (restoreError) { throw new AggregateError([error, restoreError], '切换和恢复均失败。'); }
    }
    throw error;
  }
}

async function recoverMissingActive(current, previous) {
  try {
    await access(current);
    return false;
  } catch (error) {
    if (error.code !== 'ENOENT') throw error;
  }
  await rename(previous, current);
  return true;
}

module.exports = { activate, eligible, executable, exec, name, openManifest, prepareRelease, recoverMissingActive, resources, sha256, workbench };
