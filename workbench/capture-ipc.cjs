const { dialog } = require('electron');
const { listDevices, validateAdb } = require('./adb.cjs');
const { createCapture } = require('./capture.cjs');
const { createLogDelivery } = require('./log-delivery.cjs');

function bindCapture(window, register, withDialog) {
  const contents = window.webContents;
  let adbPath = null;
  const delivery = createLogDelivery(
    (batch) => { if (!contents.isDestroyed()) contents.send('capture:batch', batch); },
    (result) => { if (!contents.isDestroyed()) contents.send('capture:ended', result); },
  );
  const capture = createCapture(delivery);
  const noArgs = (args) => args.length === 0;

  register('capture:configuration', noArgs, () => adbPath);
  register('capture:choose-adb', noArgs, withDialog(async () => {
    if (capture.isBusy()) throw new Error('请先停止采集。');
    const result = await dialog.showOpenDialog(window, {
      title: '选择 Android SDK Platform-Tools 中的 ADB',
      properties: ['openFile'],
      defaultPath: adbPath ?? undefined,
    });
    if (result.canceled) return { status: 'canceled' };
    adbPath = await validateAdb(result.filePaths[0]);
    return { status: 'selected', adbPath };
  }));
  register('capture:devices', noArgs, () => listDevices(adbPath));
  register('capture:start', (args) => args.length === 1 && typeof args[0] === 'string'
    && args[0].length > 0 && args[0].length <= 256, withDialog((serial) => capture.start(adbPath, serial)));
  register('capture:stop', noArgs, () => capture.stop());
  register('capture:ack', (args) => args.length === 1 && Number.isSafeInteger(args[0]),
    (id) => delivery.acknowledge(id));

  contents.on('did-start-navigation', (event) => {
    if (event.isMainFrame && !event.isSameDocument) capture.dispose();
  });
  contents.on('render-process-gone', capture.dispose);
  contents.once('destroyed', capture.dispose);
  window.once('closed', capture.dispose);
}

module.exports = { bindCapture };
