const assert = require('node:assert/strict');
const { readFile, writeFile } = require('node:fs/promises');
const path = require('node:path');
const { performance } = require('node:perf_hooks');
const { readEvents, withLabApp } = require('./support.cjs');

async function setDeliveryVariant(source, variant) {
  if (variant === 'batch') return;
  const file = path.join(source, 'log-delivery.cjs');
  const text = await readFile(file, 'utf8');
  const original = 'interval = 24, maxQueue = 2000, batchSize = 200';
  assert.ok(text.includes(original), '对照实验的默认队列配置已变化。');
  await writeFile(file, text.replace(original, 'interval = 0, maxQueue = 2000, batchSize = 1'));
}

async function measure(variant) {
  return withLabApp((source) => setDeliveryVariant(source, variant), async (app, page, profile) => {
    await app.evaluate(({ app, BrowserWindow }) => {
      const { monitorEventLoopDelay } = process.mainModule.require('node:perf_hooks');
      const contents = BrowserWindow.getAllWindows()[0].webContents;
      const rendererPid = contents.getOSProcessId();
      const memory = () => app.getAppMetrics().find((metric) => metric.pid === rendererPid).memory.workingSetSize;
      const monitor = monitorEventLoopDelay({ resolution: 10 });
      const counters = { sent: 0, ipcBatches: 0, dropped: 0, rendererBeforeKiB: memory() };
      const send = contents.send;
      contents.send = function (channel, ...args) {
        if (channel === 'capture:batch') {
          counters.ipcBatches += 1;
          counters.sent += args[0].lines.length;
          counters.dropped += args[0].dropped;
        }
        return send.call(this, channel, ...args);
      };
      monitor.enable();
      globalThis.finishMainMeasurement = () => {
        monitor.disable();
        contents.send = send;
        return { ...counters, mainTimerP95Ms: monitor.percentile(95) / 1e6, rendererAfterKiB: memory() };
      };
    });

    await page.evaluate(() => {
      const preview = document.querySelector('#capture-preview');
      let writes = 0;
      const observer = new MutationObserver(() => { if (preview.textContent) writes += 1; });
      observer.observe(preview, { childList: true });
      let previous = performance.now();
      const delays = [];
      const timer = setInterval(() => {
        const now = performance.now();
        delays.push(Math.max(0, now - previous - 16));
        previous = now;
      }, 16);
      globalThis.finishRendererMeasurement = () => {
        clearInterval(timer);
        observer.disconnect();
        delays.sort((a, b) => a - b);
        return {
          writes, rendererTimerP95Ms: delays[Math.ceil(delays.length * 0.95) - 1], samples: delays.length,
          retained: preview.textContent.trimEnd().split('\n'), stats: document.querySelector('#capture-stats').textContent,
        };
      };
    });

    const start = performance.now();
    await page.locator('#start-capture').click();
    try {
      await page.waitForFunction(() => document.querySelector('#capture-status').textContent === '采集已结束。', null, { timeout: 90000 });
    } catch (error) {
      const status = await page.locator('#capture-status').textContent();
      const stats = await page.locator('#capture-stats').textContent();
      throw new Error(variant + '：' + status + ' ' + stats, { cause: error });
    }
    const durationMs = performance.now() - start;
    const renderer = await page.evaluate(() => globalThis.finishRendererMeasurement());
    const main = await app.evaluate(() => globalThis.finishMainMeasurement());
    const windowReady = (await readEvents(profile)).find((event) => event.event === 'window.ready');

    assert.ok(renderer.samples > 10);
    assert.equal(main.sent + main.dropped, 1200);
    assert.equal(main.sent, 1200);
    assert.equal(renderer.retained.length, 1000);
    assert.match(renderer.retained[0], /line_0200 /);
    assert.match(renderer.retained.at(-1), /line_1199 /);
    assert.match(renderer.stats, /已接收 1200 行 · 交付前丢弃 0 行 · 界面淘汰 200 行/);
    assert.equal(renderer.writes, main.ipcBatches);
    if (variant === 'single') assert.equal(main.ipcBatches, 1200);
    else assert.ok(main.ipcBatches < 120);
    return {
      variant, durationMs, ...main, previewWrites: renderer.writes, rendererTimerP95Ms: renderer.rendererTimerP95Ms,
      frontendReadyMs: windowReady.mainMs, pageReadyMs: windowReady.pageMs,
    };
  });
}

async function run() {
  for (const variant of ['single', 'batch', 'batch', 'single', 'single', 'batch']) {
    console.log(JSON.stringify(await measure(variant)));
  }
}

run().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
