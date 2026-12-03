globalThis.renderLog = async function renderLog(text) {
  const preview = document.querySelector('#preview');
  preview.textContent = text.split('\n').filter((line) => /^[WE]\//.test(line)).join('\n');
  await new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve)));
  return preview.textContent;
};

if (globalThis.probe) {
  globalThis.probe.readLog().then(globalThis.renderLog).then(globalThis.probe.report);
}
