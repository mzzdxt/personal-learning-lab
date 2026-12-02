const { appendFile, rename, stat } = require('node:fs/promises');

const eventFields = {
  'app.ready': ['mainMs'],
  'window.ready': ['windowId', 'rendererPid', 'mainMs', 'pageMs'],
  'renderer.gone': ['windowId', 'reason', 'exitCode'],
  'capture.started': ['windowId', 'adbPid'],
  'capture.ended': ['windowId', 'code', 'signal', 'stopped'],
};
const rendererReasons = new Set(['clean-exit', 'abnormal-exit', 'killed', 'crashed', 'oom', 'launch-failed', 'integrity-failure']);
const maxBytes = 128 * 1024;

function createDiagnostics(filePath, build) {
  let pending = Promise.resolve();

  async function append(text) {
    const size = await stat(filePath).then((info) => info.size, (error) => {
      if (error.code === 'ENOENT') return 0;
      throw error;
    });
    if (size + Buffer.byteLength(text) > maxBytes) await rename(filePath, filePath + '.1');
    await appendFile(filePath, text, { encoding: 'utf8', mode: 0o600 });
  }

  function record(event, values) {
    if (!Object.hasOwn(eventFields, event)) return pending;
    const data = {};
    for (const field of eventFields[event]) {
      const value = values[field];
      if (field === 'reason') data.reason = rendererReasons.has(value) ? value : 'unknown';
      else if (field === 'signal') data.signal = typeof value === 'string' && /^SIG[A-Z0-9]+$/.test(value) ? value : null;
      else if (value === null || typeof value === 'boolean' || Number.isFinite(value)) data[field] = value;
    }

    const text = JSON.stringify({ at: new Date().toISOString(), build, pid: process.pid, event, ...data }) + '\n';
    pending = pending.then(() => append(text)).catch((error) => {
      console.error('无法写入本地诊断记录。', error.code ?? 'unknown');
    });
    return pending;
  }

  return { record };
}

module.exports = { createDiagnostics };
