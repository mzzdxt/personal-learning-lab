const path = require('node:path');
const { execFile } = require('node:child_process');
const { constants } = require('node:fs');
const { access, stat } = require('node:fs/promises');
const { promisify } = require('node:util');

const exec = promisify(execFile);
const binaryName = process.platform === 'win32' ? 'adb.exe' : 'adb';

async function validateAdb(filePath) {
  if (typeof filePath !== 'string' || !path.isAbsolute(filePath) || path.basename(filePath).toLowerCase() !== binaryName) {
    throw new Error('请选择 Android SDK Platform-Tools 中的 ' + binaryName + '。');
  }
  try {
    if (!(await stat(filePath)).isFile()) throw new Error('文件无效');
    await access(filePath, constants.X_OK);
  } catch {
    throw new Error('所选 ADB 不存在或无法执行。');
  }
  return filePath;
}

function parseDevices(output) {
  const lines = output.split(/\r?\n/);
  const header = lines.findIndex((line) => line.trim() === 'List of devices attached');
  if (header === -1) throw new Error('ADB 没有返回可识别的设备列表。');
  return lines.slice(header + 1).flatMap((line) => {
    const match = /^(\S+)\s+(no permissions|\S+)(?:\s+(.*))?$/.exec(line.trim());
    if (!match) return [];
    const [, serial, state, details = ''] = match;
    return [{ serial, state, model: /(?:^|\s)model:(\S+)/.exec(details)?.[1] ?? '' }];
  });
}

async function listDevices(adbPath, signal) {
  if (!adbPath) throw new Error('请先选择 ADB。');
  await validateAdb(adbPath);
  let stdout;
  try {
    ({ stdout } = await exec(adbPath, ['devices', '-l'], {
      signal, timeout: 8000, maxBuffer: 1024 * 1024, killSignal: 'SIGKILL', windowsHide: true,
    }));
  } catch (error) {
    if (signal?.aborted) throw new Error('已取消启动采集。');
    if (error.code === 'ENOENT' || error.code === 'EACCES') throw new Error('ADB 无法执行，请重新选择可执行文件。');
    if (error.killed) throw new Error('ADB 列表请求超时，请检查设备连接。');
    throw new Error('ADB 列表请求失败，请检查终端中的 adb devices -l。', { cause: error });
  }
  return parseDevices(stdout);
}

module.exports = { listDevices, parseDevices, validateAdb };
