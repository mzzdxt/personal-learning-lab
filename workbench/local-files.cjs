const path = require('node:path');
const { createReadStream } = require('node:fs');
const { mkdtemp, rename, rm, stat, writeFile } = require('node:fs/promises');

const logExtensions = ['.log', '.txt'];
const maxLogBytes = 2 * 1024 * 1024;

function isLogPath(filePath) {
  return typeof filePath === 'string' && path.isAbsolute(filePath)
    && logExtensions.includes(path.extname(filePath).toLowerCase());
}

async function readLog(filePath) {
  if (!isLogPath(filePath)) throw new Error('请选择 .log 或 .txt 文件。');
  const info = await stat(filePath);
  if (!info.isFile() || info.size > maxLogBytes) throw new Error('请选择不超过 2 MiB 的日志文件。');
  const chunks = [];
  for await (const chunk of createReadStream(filePath, { end: maxLogBytes })) chunks.push(chunk);
  const bytes = Buffer.concat(chunks);
  if (bytes.length > maxLogBytes) throw new Error('日志文件超过 2 MiB。');
  const text = new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  return { name: path.basename(filePath), text };
}

async function replaceFile(filePath, text) {
  const temporary = await mkdtemp(path.join(path.dirname(filePath), '.workbench-'));
  try {
    const draft = path.join(temporary, 'draft');
    await writeFile(draft, text, { encoding: 'utf8', mode: 0o600 });
    await rename(draft, filePath);
  } finally {
    await rm(temporary, { recursive: true, force: true }).catch((error) => {
      console.error('无法清理导出临时目录。', error);
    });
  }
}

module.exports = { isLogPath, maxLogBytes, readLog, replaceFile };
