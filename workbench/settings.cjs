const path = require('node:path');
const { readFile } = require('node:fs/promises');
const { replaceFile } = require('./local-files.cjs');

async function openSettings(filePath) {
  let lastExportDirectory = null;
  let writable = true;
  let pending = Promise.resolve();

  async function save(directory) {
    const data = { schemaVersion: 2, lastExportDirectory: directory };
    await replaceFile(filePath, JSON.stringify(data, null, 2) + '\n');
    lastExportDirectory = directory;
  }

  try {
    const data = JSON.parse(await readFile(filePath, 'utf8'));
    if (data?.schemaVersion !== 1 && data?.schemaVersion !== 2) throw new Error('设置版本未知。');
    const directory = data.schemaVersion === 1 ? data.exportDirectory : data.lastExportDirectory;
    if (directory !== null && (typeof directory !== 'string' || !path.isAbsolute(directory))) {
      throw new Error('导出目录无效。');
    }
    if (data.schemaVersion === 1) await save(directory);
    else lastExportDirectory = directory;
  } catch (error) {
    if (error.code !== 'ENOENT') {
      writable = false;
      console.error('设置文件已保留，当前会话使用默认目录。', error);
    }
  }

  return {
    get lastExportDirectory() { return lastExportDirectory; },
    rememberExportDirectory(directory) {
      if (!writable) return Promise.reject(new Error('设置文件需要修复。'));
      const update = pending.then(() => save(directory));
      pending = update.catch(() => {});
      return update;
    },
  };
}

module.exports = { openSettings };
