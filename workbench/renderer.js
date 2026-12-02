const openButton = document.querySelector('#open-log');
const exportButton = document.querySelector('#export-log');
const captureExportButton = document.querySelector('#export-capture');
const editor = document.querySelector('#editor');
const minimumLevel = document.querySelector('#minimum-level');
const preview = document.querySelector('#preview');
const statusMessage = document.querySelector('#status');
const levelOrder = 'VDIWEF';
const api = window.workbench;

function filterLogs(text) {
  const minimum = minimumLevel.value;
  if (!minimum) return text;
  const threshold = levelOrder.indexOf(minimum);
  const lines = text.split('\n').filter((line) => {
    const match = /^([VDIWEF])\//.exec(line);
    return match && levelOrder.indexOf(match[1]) >= threshold;
  });
  return lines.length ? lines.join('\n') + '\n' : '';
}

function updatePreview() {
  preview.textContent = filterLogs(editor.value);
}

async function runCommand(action, messages, failure) {
  if (openButton.disabled) return;
  openButton.disabled = true;
  exportButton.disabled = true;
  captureExportButton.disabled = true;
  statusMessage.textContent = '';
  try {
    const result = await action();
    statusMessage.textContent = messages[result.status];
  } catch (error) {
    console.error(error);
    statusMessage.textContent = failure;
  } finally {
    openButton.disabled = false;
    exportButton.disabled = false;
    captureExportButton.disabled = false;
  }
}

function openLog() {
  return runCommand(api.open, {
    opened: '已在新窗口打开日志。', canceled: '已取消打开。', busy: '请先关闭当前对话框。',
  }, '无法打开日志。请检查格式或文件大小。');
}

function exportLog() {
  return exportSnapshot(preview.textContent);
}

function exportSnapshot(snapshot) {
  return runCommand(() => api.export(snapshot), {
    saved: '已导出。', canceled: '已取消导出。', busy: '请先关闭当前对话框。',
    'saved-without-settings': '已导出。导出目录未写入设置。',
  }, '无法导出。请检查目标文件与目录。');
}

async function initialize() {
  const documentData = await api.getDocument();
  editor.value = documentData.text;
  document.querySelector('#document-name').textContent = documentData.name;
  document.title = documentData.name + ' · Android 日志工作台';
  updatePreview();
  openButton.addEventListener('click', openLog);
  exportButton.addEventListener('click', exportLog);
  editor.addEventListener('input', updatePreview);
  minimumLevel.addEventListener('change', updatePreview);
  const unsubscribe = api.onCommand((command) => {
    if (command === 'open') openLog();
    if (command === 'export') exportLog();
  });
  window.addEventListener('pagehide', unsubscribe, { once: true });
  attachCapture(api.capture, minimumLevel, filterLogs, exportSnapshot);
  await api.ready();
}

initialize().catch((error) => {
  console.error(error);
  statusMessage.textContent = '无法载入工作区。';
  openButton.disabled = true;
  exportButton.disabled = true;
});
