const assert = require('node:assert/strict');
const { mkdir, readFile, rm, stat, writeFile } = require('node:fs/promises');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { exec, name, resources, sha256, workbench } = require('./release.cjs');

async function build() {
  const [platform = process.platform, arch = process.arch, input = workbench] = process.argv.slice(2);
  assert.ok(['darwin', 'win32', 'linux'].includes(platform), '平台应为 darwin、win32 或 linux。');
  assert.ok(['x64', 'arm64'].includes(arch), '架构应为 x64 或 arm64。');
  const source = path.resolve(input);
  const { version, devDependencies } = JSON.parse(await readFile(path.join(source, 'package.json'), 'utf8'));
  assert.match(version, /^\d+\.\d+\.\d+$/);
  const out = path.join(workbench, 'out', 'releases', version, platform + '-' + arch);
  await mkdir(out, { recursive: true });
  const artifactManifest = path.join(out, 'release.json');
  await rm(artifactManifest, { force: true });

  const modulePath = require.resolve('@electron/packager', { paths: [workbench] });
  const { packager } = await import(pathToFileURL(modulePath));
  const electronVersion = devDependencies.electron;
  const installedElectron = require(require.resolve('electron/package.json', { paths: [workbench] }));
  const download = installedElectron.version === electronVersion ? {
    checksums: require(require.resolve('electron/checksums.json', { paths: [workbench] })),
  } : undefined;
  const osx = platform === 'darwin' ? {
    extendInfo: path.resolve(__dirname, '../04-desktop-data/document-types.plist'),
    appBundleId: 'dev.learninglab.android-log-workbench',
    ...(process.platform === 'darwin' ? { osxSign: {
      identity: '-', identityValidation: false, preAutoEntitlements: false, continueOnError: false,
      optionsForFile: () => ({ hardenedRuntime: false, timestamp: 'none' }),
    } } : {}),
  } : {};
  const [directory] = await packager({
    dir: source, name, platform, arch, out, overwrite: true, asar: true,
    electronVersion, appVersion: version, download,
    ignore: /^\/out(?:\/|$)/,
    ...(platform === 'win32' ? { win32metadata: { CompanyName: 'Personal Learning Lab' } } : {}),
    ...osx,
  });
  assert.ok(directory, '未生成打包目录。');

  let signing = 'unsigned';
  if (platform === 'darwin' && process.platform === 'darwin') {
    const bundle = path.join(directory, name + '.app');
    await exec('codesign', ['--verify', '--deep', '--strict', bundle]);
    const { stderr } = await exec('codesign', ['-d', '--verbose=2', bundle]);
    assert.match(stderr, /Signature=adhoc/);
    signing = 'adhoc-verified';
  }

  const archive = ['workbench', version, platform, arch].join('-') + '.tar.gz';
  const file = path.join(out, archive);
  await exec('tar', ['-czf', file, '-C', directory, '.'], { env: { ...process.env, COPYFILE_DISABLE: '1' } });
  const manifest = {
    format: 1, version, electron: electronVersion, platform, arch, archive, signing,
    bytes: (await stat(file)).size, sha256: await sha256(file),
    asarSha256: await sha256(path.join(resources(directory, platform), 'app.asar')),
  };
  await writeFile(artifactManifest, JSON.stringify(manifest, null, 2) + '\n');
  console.log(JSON.stringify({ ...manifest, manifest: artifactManifest }));
}

build().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
