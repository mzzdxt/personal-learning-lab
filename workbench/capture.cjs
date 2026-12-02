const { once } = require('node:events');
const { listDevices } = require('./adb.cjs');
const { connectLogcat } = require('./logcat.cjs');

function createCapture(delivery, { list = listDevices, connect = connectLogcat } = {}) {
  let current = null;

  async function start(adbPath, serial) {
    if (current || delivery.isFinishing()) throw new Error('已有采集正在运行或收尾。');
    const capture = { controller: new AbortController(), child: null, timer: null, reason: null };
    current = capture;
    try {
      const devices = await list(adbPath, capture.controller.signal);
      if (capture.reason) throw new Error('已取消启动采集。');
      if (!devices.some((device) => device.serial === serial && device.state === 'device')) {
        throw new Error('设备当前不可用，请刷新列表。');
      }
      capture.child = connect(adbPath, serial, (line) => {
        if (capture.reason !== 'disposed') delivery.push(line);
      }, (result) => {
        clearTimeout(capture.timer);
        current = null;
        if (capture.reason !== 'disposed') {
          delivery.finish({ ...result, stopped: capture.reason === 'user' });
        }
      });
      await once(capture.child, 'spawn');
      if (capture.reason) throw new Error('已取消启动采集。');
      return { pid: capture.child.pid };
    } catch (error) {
      if (current === capture && !capture.child) current = null;
      throw error;
    }
  }

  function stop() {
    const capture = current;
    if (!capture || capture.reason) return;
    capture.reason = 'user';
    if (!capture.child) {
      capture.controller.abort();
      return;
    }
    capture.child.kill('SIGTERM');
    capture.timer = setTimeout(() => capture.child.kill('SIGKILL'), 1200);
    capture.timer.unref();
  }

  function dispose() {
    delivery.reset();
    if (!current || current.reason === 'disposed') return;
    current.reason = 'disposed';
    clearTimeout(current.timer);
    current.controller.abort();
    current.child?.kill('SIGKILL');
  }

  return { start, stop, dispose, isBusy: () => current !== null || delivery.isFinishing() };
}

module.exports = { createCapture };
