const assert = require('node:assert/strict');
const { mkdtemp, readFile, rm, writeFile } = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { test } = require('node:test');
const { createDiagnostics } = require('../../workbench/diagnostics.cjs');

test('诊断记录按顺序写入，移除路径、日志内容与无效状态', async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), 'diagnostics-unit-'));
  try {
    const file = path.join(directory, 'diagnostics.jsonl');
    const diagnostics = createDiagnostics(file, { app: '0.1.0' });
    const previous = 'x'.repeat(128 * 1024);
    await writeFile(file, previous);
    await Promise.all([
      diagnostics.record('capture.started', { windowId: 1, adbPid: 5, path: '/private/log', line: 'secret' }),
      diagnostics.record('renderer.gone', { windowId: 1, exitCode: 2, reason: '/private/unexpected' }),
      diagnostics.record('capture.ended', { windowId: 1, code: null, signal: 'SIGTERM', stopped: true, detail: 'hidden' }),
    ]);
    assert.equal(await readFile(file + '.1', 'utf8'), previous);
    const text = await readFile(file, 'utf8');
    const rows = text.trimEnd().split('\n').map(JSON.parse);
    assert.deepEqual(rows.map(({ event }) => event), ['capture.started', 'renderer.gone', 'capture.ended']);
    assert.equal(rows[1].reason, 'unknown');
    assert.equal(rows[2].signal, 'SIGTERM');
    assert.doesNotMatch(text, /private|secret|hidden/);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
