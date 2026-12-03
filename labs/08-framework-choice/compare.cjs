const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const { once } = require('node:events');
const { cp, mkdir, mkdtemp, readFile, rm, stat, writeFile } = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { createInterface } = require('node:readline');
const { exec, executable, openManifest, workbench } = require('../07-release/release.cjs');

const fixture = path.resolve(__dirname, '../04-desktop-data/example.log');
const expected = 'W/LearningLab: 等待设备响应\nE/LearningLab: 采集任务超时';
const out = path.join(__dirname, 'out');

async function buildElectron() {
  const source = await mkdtemp(path.join(os.tmpdir(), 'electron-choice-'));
  try {
    await cp(path.join(__dirname, 'electron'), source, { recursive: true });
    await cp(path.join(__dirname, 'web'), path.join(source, 'web'), { recursive: true });
    const probe = JSON.parse(await readFile(path.join(source, 'package.json'), 'utf8'));
    const builder = path.resolve(__dirname, '../07-release/build.cjs');
    const { stdout } = await exec(process.execPath, [builder, process.platform, process.arch, source]);
    console.error(stdout.trimEnd());
    return probe.version;
  } finally {
    await rm(source, { recursive: true, force: true });
  }
}

async function buildSwift(name, web) {
  const root = path.join(out, name);
  const bundle = path.join(root, name + '.app');
  const contents = path.join(bundle, 'Contents');
  const command = path.join(contents, 'MacOS', name);
  await mkdir(path.dirname(command), { recursive: true });
  const info = {
    CFBundleExecutable: name, CFBundleName: name, CFBundleIdentifier: 'dev.learninglab.' + name.toLowerCase(),
    CFBundlePackageType: 'APPL', CFBundleVersion: '1', CFBundleShortVersionString: '1.0',
    NSHighResolutionCapable: true,
  };
  const plist = path.join(contents, 'Info.plist');
  await writeFile(plist, JSON.stringify(info));
  await exec('plutil', ['-convert', 'xml1', plist]);
  if (web) await cp(path.join(__dirname, 'web'), path.join(contents, 'Resources'), { recursive: true });
  const swiftArch = process.arch === 'x64' ? 'x86_64' : process.arch;
  await exec('xcrun', ['swiftc', '-parse-as-library', '-module-name', 'LogFilterProbe', '-O',
    '-target', swiftArch + '-apple-macos12.0', ...(web ? ['-D', 'WEB_VIEW'] : []),
    path.join(__dirname, 'LogFilter.swift'), '-o', command]);
  await exec('codesign', ['--force', '--sign', '-', bundle]);
  await exec('codesign', ['--verify', '--deep', '--strict', bundle]);
  const archive = path.join(out, name + '.tar.gz');
  await exec('tar', ['-czf', archive, '-C', root, '.'], { env: { ...process.env, COPYFILE_DISABLE: '1' } });
  return { name, command, bytes: (await stat(archive)).size };
}

async function sample(candidate, profileRoot) {
  const profile = await mkdtemp(path.join(profileRoot, 'profile-'));
  const started = process.hrtime.bigint();
  const app = spawn(candidate.command, [...(candidate.name === 'Electron' ? ['--user-data-dir=' + profile] : []), fixture],
    { stdio: ['ignore', 'pipe', 'pipe'] });
  const closed = once(app, 'close');
  let stderr = '';
  app.stderr.setEncoding('utf8').on('data', (chunk) => { stderr = (stderr + chunk).slice(-4000); });
  const stdout = createInterface({ input: app.stdout });
  let timeout;
  try {
    const result = await Promise.race([
      (async () => {
        for await (const line of stdout) {
          if (line.startsWith('PROBE ')) {
            return { ms: Number(process.hrtime.bigint() - started) / 1e6, text: JSON.parse(line.slice(6)) };
          }
        }
        throw new Error(candidate.name + ' 在回报前退出。\n' + stderr);
      })(),
      new Promise((_, reject) => {
        timeout = setTimeout(() => reject(new Error(candidate.name + ' 等待页面回报超时。\n' + stderr)), 15000);
      }),
      closed.then(([code]) => { throw new Error(candidate.name + ' 退出，状态为 ' + code + '。\n' + stderr); }),
    ]);
    assert.equal(result.text, expected, candidate.name + ' 的筛选输出有差异。');
    return Math.round(result.ms);
  } finally {
    clearTimeout(timeout);
    stdout.close();
    app.kill();
    await closed;
  }
}

async function compare() {
  assert.equal(process.platform, 'darwin', '本实验需要 macOS 桌面会话和 Swift 工具链。');
  const electronVersion = await buildElectron();
  const target = process.platform + '-' + process.arch;
  const release = path.join(workbench, 'out', 'releases', electronVersion, target);
  const manifest = await openManifest(path.join(release, 'release.json'));
  const candidates = [
    { name: 'Electron', bytes: manifest.bytes,
      command: executable(path.join(release, 'Android Log Workbench-' + target), process.platform) },
    await buildSwift('WKWebView', true),
    await buildSwift('AppKit', false),
  ];
  const profiles = await mkdtemp(path.join(os.tmpdir(), 'log-filter-'));
  try {
    const results = new Map(candidates.map(({ name }) => [name, []]));
    const warmup = {};
    for (const candidate of candidates) warmup[candidate.name] = await sample(candidate, profiles);
    for (let round = 0; round < 9; round++) {
      for (let offset = 0; offset < candidates.length; offset++) {
        const candidate = candidates[(round + offset) % candidates.length];
        results.get(candidate.name).push(await sample(candidate, profiles));
      }
    }
    console.log(JSON.stringify({ target, expected, warmup,
      samples: candidates.map(({ name, bytes }) => ({ name, bytes, ms: results.get(name) })) }, null, 2));
  } finally {
    await rm(profiles, { recursive: true, force: true });
  }
}

compare().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
