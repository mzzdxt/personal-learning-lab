const path = require('node:path');
const { readFile } = require('node:fs/promises');
const { replaceFile } = require('./local-files.cjs');

async function openSettings(filePath) {
  let data = { schemaVersion: 3, lastExportDirectory: null, adbPath: null };
  let writable = true;
  let pending = Promise.resolve();

  async function save(next) {
    await replaceFile(filePath, JSON.stringify(next, null, 2) + '\n');
    data = next;
  }

  try {
    const original = await readFile(filePath, 'utf8').catch((error) => {
      if (error.code === 'ENOENT') return null;
      throw error;
    });
    if (original !== null) {
      const previous = JSON.parse(original);
      if (![1, 2, 3].includes(previous?.schemaVersion)) throw new Error('设置版本未知。');
      const next = {
        schemaVersion: 3,
        lastExportDirectory: previous.schemaVersion === 1 ? previous.exportDirectory : previous.lastExportDirectory,
        adbPath: previous.schemaVersion === 3 ? previous.adbPath : null,
      };
      for (const value of [next.lastExportDirectory, next.adbPath]) {
        if (value !== null && (typeof value !== 'string' || !path.isAbsolute(value))) throw new Error('设置路径无效。');
      }
      if (previous.schemaVersion < 3) {
        await replaceFile(filePath + '.before-v3', original);
        await save(next);
      } else data = next;
    }
  } catch (error) {
    writable = false;
    console.error('设置文件已保留，当前会话使用默认目录。', error);
  }

  function update(change) {
    if (!writable) return Promise.reject(new Error('设置文件需要修复。'));
    const written = pending.then(() => save({ ...data, ...change }));
    pending = written.catch(() => {});
    return written;
  }

  return {
    get lastExportDirectory() { return data.lastExportDirectory; },
    get adbPath() { return data.adbPath; },
    rememberExportDirectory: (lastExportDirectory) => update({ lastExportDirectory }),
    rememberAdb: (adbPath) => update({ adbPath }),
  };
}

module.exports = { openSettings };
