const assert = require('node:assert/strict');
const { mkdir, readFile, readdir, writeFile } = require('node:fs/promises');
const path = require('node:path');
const { readEvents, waitFor, withLabApp } = require('./support.cjs');

async function prepare(source, profile) {
  const dumpDir = path.join(profile, 'dumps');
  await mkdir(dumpDir);
  const manifest = path.join(source, 'package.json');
  const config = JSON.parse(await readFile(manifest, 'utf8'));
  config.main = 'crash-entry.cjs';
  await writeFile(manifest, JSON.stringify(config));
  await writeFile(path.join(source, 'crash-entry.cjs'), `
const { app, crashReporter } = require('electron');
app.setPath('crashDumps', process.env.ELAB_DUMP_DIR);
crashReporter.start({ uploadToServer: false });
require('./main.cjs');
`);
  return { ELAB_CAPTURE_LIVE: '1', ELAB_DUMP_DIR: dumpDir };
}

function hasExited(pid) {
  try {
    process.kill(pid, 0);
    return false;
  } catch (error) {
    if (error.code === 'ESRCH') return true;
    throw error;
  }
}

async function verify(app, page, profile) {
  assert.equal(await app.evaluate(({ crashReporter }) => crashReporter.getUploadToServer()), false);
  await page.locator('#editor').fill('E/Private: fixture-secret');
  await page.locator('#start-capture').click();
  await page.waitForFunction(() => document.querySelector('#capture-preview').textContent.includes('line_0000'));
  const eventsBefore = await readEvents(profile);
  const firstReady = eventsBefore.find((event) => event.event === 'window.ready');
  const capture = await waitFor(async () => (await readEvents(profile)).find((event) => event.event === 'capture.started'), '采集启动记录');

  await app.evaluate(({ BrowserWindow, dialog }) => {
    dialog.showMessageBox = async (_window, options) => {
      if (options.message !== '工作区页面已退出。') throw new Error('收到意外的对话框');
      return { response: 0 };
    };
    const contents = BrowserWindow.getAllWindows()[0].webContents;
    setImmediate(() => contents.forcefullyCrashRenderer());
  });

  const gone = await waitFor(async () => (await readEvents(profile)).find((event) => event.event === 'renderer.gone'), '渲染进程退出记录');
  assert.notEqual(gone.reason, 'clean-exit');
  await waitFor(() => hasExited(capture.adbPid), '采集子进程退出');

  const recovered = await waitFor(async () => (await readEvents(profile)).find((event) =>
    event.event === 'window.ready' && event.rendererPid !== firstReady.rendererPid), '同一个窗口重新加载');
  assert.equal(recovered.pid, firstReady.pid);
  assert.equal(recovered.windowId, firstReady.windowId);
  assert.equal(gone.windowId, recovered.windowId);
  const render = (source) => app.evaluate(({ BrowserWindow }, source) =>
    BrowserWindow.getAllWindows()[0].webContents.executeJavaScript(source), source);
  const state = await render(`
    ({ editor: document.querySelector('#editor').value, preview: document.querySelector('#capture-preview').textContent })
  `);
  assert.deepEqual(state, { editor: '', preview: '' });
  await waitFor(() => render('!document.querySelector("#device").disabled'), '恢复后的设备列表');
  await render(`
    const select = document.querySelector('#device');
    select.value = 'benchmark-device';
    select.dispatchEvent(new Event('change'));
    document.querySelector('#start-capture').click();
  `);
  const restarted = await waitFor(async () => (await readEvents(profile)).filter((event) =>
    event.event === 'capture.started').at(1), '恢复后重新采集');
  assert.notEqual(restarted.adbPid, capture.adbPid);
  await waitFor(() => render('document.querySelector("#capture-preview").textContent.includes("line_0000")'), '恢复后的日志');
  await render('document.querySelector("#stop-capture").click()');
  await waitFor(() => hasExited(restarted.adbPid), '重开的采集子进程退出');

  const dumpDir = path.join(profile, 'dumps');
  const dump = await waitFor(async () => (await readdir(dumpDir, { recursive: true })).find((file) => file.endsWith('.dmp')), '本地 minidump');
  const bytes = await readFile(path.join(dumpDir, dump));
  assert.equal(bytes.subarray(0, 4).toString(), 'MDMP');
  const log = await readFile(path.join(profile, 'diagnostics.jsonl'), 'utf8');
  for (const text of ['fixture-secret', 'line_0000', 'benchmark-device', profile]) assert.ok(!log.includes(text));
  console.log(JSON.stringify({ build: gone.build, reason: gone.reason, exitCode: gone.exitCode, mainPid: gone.pid,
    beforeRenderer: firstReady.rendererPid, afterRenderer: recovered.rendererPid,
    adbPid: capture.adbPid, restartedAdbPid: restarted.adbPid, dumpBytes: bytes.length }));
}

withLabApp(prepare, verify).catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
