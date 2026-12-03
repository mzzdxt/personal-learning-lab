function attachCapture(api, level, filterLogs, exportSnapshot) {
  const choose = document.querySelector('#choose-adb');
  const refresh = document.querySelector('#refresh-devices');
  const device = document.querySelector('#device');
  const start = document.querySelector('#start-capture');
  const stop = document.querySelector('#stop-capture');
  const pathLabel = document.querySelector('#adb-path');
  const status = document.querySelector('#capture-status');
  const stats = document.querySelector('#capture-stats');
  const preview = document.querySelector('#capture-preview');

  const history = [];
  let chars = 0;
  let received = 0;
  let dropped = 0;
  let removed = 0;
  let adbPath = null;
  let loading = true;
  let state = 'idle';
  let replaceOnBatch = false;

  function syncControls() {
    choose.disabled = loading || state !== 'idle';
    refresh.disabled = loading || state !== 'idle' || !adbPath;
    device.disabled = refresh.disabled;
    start.disabled = device.disabled || !device.value;
    stop.disabled = state !== 'starting' && state !== 'running';
  }

  async function loadDevices() {
    const selected = device.value;
    const devices = await api.devices();
    device.replaceChildren(new Option('请选择设备', ''));
    for (const item of devices) {
      const labels = { device: '可用', offline: '离线', unauthorized: '未授权', 'no permissions': '无权限' };
      const option = new Option([item.serial, item.model, labels[item.state] ?? item.state].filter(Boolean).join(' · '), item.serial);
      option.disabled = item.state !== 'device';
      device.add(option);
      if (!option.disabled && item.serial === selected) device.value = selected;
    }
    status.textContent = devices.length ? '请选择要采集的设备。' : '没有已连接的设备。';
  }

  function updatePath(value) {
    adbPath = value;
    pathLabel.textContent = value ?? '尚未选择 ADB。';
  }

  async function whileLoading(action) {
    loading = true;
    syncControls();
    try {
      await action();
    } catch (error) {
      status.textContent = error.message;
    } finally {
      loading = false;
      syncControls();
    }
  }

  function displayLines() {
    preview.textContent = filterLogs(history.length ? history.join('\n') + '\n' : '');
    const previous = replaceOnBatch && history.length > 0 ? '上次采集 · ' : '';
    stats.textContent = previous + '已接收 ' + received + ' 行 · 交付前丢弃 ' + dropped + ' 行 · 界面淘汰 ' + removed + ' 行';
  }

  const unsubscribeBatch = api.onBatch(({ id, lines, dropped: lost }) => {
    if (replaceOnBatch) {
      replaceOnBatch = false;
      history.length = 0;
      chars = received = dropped = removed = 0;
    }
    received += lines.length;
    dropped += lost;
    for (const line of lines) {
      history.push(line);
      chars += line.length + 1;
    }
    while (history.length > 1000 || chars > 500000) {
      chars -= history.shift().length + 1;
      removed += 1;
    }
    displayLines();
    api.ack(id).catch(console.error);
  });
  const unsubscribeEnded = api.onEnded(({ stopped, code, signal, detail }) => {
    state = 'idle';
    const cause = signal ? '信号 ' + signal : '退出码 ' + code;
    if (stopped) status.textContent = '采集已停止。';
    else if (code === 0) status.textContent = '采集已结束。';
    else status.textContent = '采集中断（' + cause + '）。请检查连接并刷新设备。';
    if (!stopped && detail) status.textContent += ' ' + detail;
    syncControls();
  });

  choose.addEventListener('click', () => whileLoading(async () => {
    const result = await api.chooseAdb();
    if (result.status === 'selected') {
      updatePath(result.adbPath);
      await loadDevices();
      if (!result.persisted) status.textContent += ' ADB 路径仅在当前窗口可用。';
    } else {
      status.textContent = result.status === 'canceled' ? '已取消选择 ADB。' : '请先完成当前对话框。';
    }
  }));
  refresh.addEventListener('click', () => whileLoading(loadDevices));
  device.addEventListener('change', syncControls);
  start.addEventListener('click', async () => {
    state = 'starting';
    replaceOnBatch = true;
    displayLines();
    syncControls();
    status.textContent = '正在启动采集…';
    try {
      const result = await api.start(device.value);
      if (result.status === 'busy') throw new Error('请先完成当前对话框。');
      if (state === 'starting') {
        state = 'running';
        status.textContent = '正在采集（ADB PID ' + result.pid + '）。';
      }
    } catch (error) {
      status.textContent = state === 'stopping' ? '采集已停止。' : error.message;
      state = 'idle';
    }
    syncControls();
  });
  stop.addEventListener('click', () => {
    state = 'stopping';
    status.textContent = '正在收尾…';
    syncControls();
    api.stop().catch((error) => { status.textContent = error.message; });
  });
  document.querySelector('#export-capture').addEventListener('click', () => exportSnapshot(preview.textContent));
  level.addEventListener('change', displayLines);
  window.addEventListener('pagehide', () => {
    unsubscribeBatch();
    unsubscribeEnded();
  }, { once: true });

  syncControls();
  whileLoading(async () => {
    updatePath(await api.configuration());
    if (adbPath) await loadDevices();
  });
}
