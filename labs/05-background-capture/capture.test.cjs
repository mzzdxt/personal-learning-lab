const assert = require('node:assert/strict');
const { EventEmitter, once } = require('node:events');
const { setTimeout: delay } = require('node:timers/promises');
const { test } = require('node:test');
const { parseDevices } = require('../../workbench/adb.cjs');
const { createLineDecoder } = require('../../workbench/logcat.cjs');
const { createLogDelivery } = require('../../workbench/log-delivery.cjs');
const { createCapture } = require('../../workbench/capture.cjs');

test('识别 ADB 设备列表中的常见状态', () => {
  const parsed = parseDevices('List of devices attached\r\nalpha device model:Pixel_2\r\n'
    + 'beta unauthorized usb:8\r\ngamma offline transport_id:3\r\ndelta no permissions (missing udev rules)\r\n');
  assert.deepEqual(parsed.map(({ serial, state, model }) => [serial, state, model]), [
    ['alpha', 'device', 'Pixel_2'], ['beta', 'unauthorized', ''], ['gamma', 'offline', ''], ['delta', 'no permissions', ''],
  ]);
  assert.throws(() => parseDevices('unexpected output'), /设备列表/);
});

test('逐字节解码 UTF-8、CRLF、空行和流结束时的半行', () => {
  const received = [];
  const decoder = createLineDecoder((line) => received.push(line));
  for (const byte of Buffer.from('中文🙂\r\n\n下一行\n末尾')) decoder.write(Buffer.from([byte]));
  decoder.end();
  assert.deepEqual(received, ['中文🙂', '', '下一行', '末尾']);
});

test('过长行截断时保留码点边界，下一行仍完整', () => {
  const received = [];
  const decoder = createLineDecoder((line) => received.push(line), 3);
  decoder.write(Buffer.from('ab🙂later\n后续\n'));
  decoder.end();
  assert.deepEqual(received, ['ab…', '后续']);
});

test('延迟 ACK 时最多保留 2000 条等待行，尾部状态等待最后一批确认', async () => {
  const events = new EventEmitter();
  const delivery = createLogDelivery((batch) => events.emit('batch', batch), (result) => events.emit('ended', result), { interval: 0 });
  const first = once(events, 'batch');
  for (let i = 0; i < 200; i++) delivery.push(String(i));
  let [batch] = await first;
  const received = [...batch.lines];
  let dropped = batch.dropped;

  let emitted = 0;
  events.on('batch', () => { emitted += 1; });
  for (let i = 200; i < 2800; i++) delivery.push(String(i));
  delivery.finish({ stopped: true });
  delivery.acknowledge(0);
  await delay(10);
  assert.equal(emitted, 0);
  assert.equal(delivery.isFinishing(), true);
  for (let i = 0; i < 10; i++) {
    const next = once(events, 'batch');
    delivery.acknowledge(batch.id);
    [batch] = await next;
    received.push(...batch.lines);
    dropped += batch.dropped;
  }
  const end = once(events, 'ended');
  delivery.acknowledge(batch.id);
  assert.deepEqual(await end, [{ stopped: true }]);
  assert.equal(delivery.isFinishing(), false);
  assert.deepEqual(received, Array.from({ length: 2200 }, (_, i) => String(i < 200 ? i : i + 600)));
  assert.equal(dropped, 600);
});

test('设备检查尚未返回时拦截重复开始，窗口清理会取消本次启动', async () => {
  let release;
  let observedSignal;
  const delivery = { isFinishing: () => false, reset() {} };
  const capture = createCapture(delivery, {
    list: (_path, signal) => {
      observedSignal = signal;
      return new Promise((resolve) => { release = resolve; });
    },
    connect: () => assert.fail('取消后的检查不能启动 ADB'),
  });
  const first = assert.rejects(capture.start('/adb', 'device-1'), /已取消启动/);
  await assert.rejects(capture.start('/adb', 'device-1'), /已有采集/);
  capture.dispose();
  assert.equal(observedSignal.aborted, true);
  assert.equal(capture.isBusy(), true);
  release([{ serial: 'device-1', state: 'device' }]);
  await first;
  assert.equal(capture.isBusy(), false);
});
