const readButton = document.querySelector('#read-sample');
const previewButton = document.querySelector('#open-preview');
const statusMessage = document.querySelector('#status');
const sample = document.querySelector('#sample');

readButton.addEventListener('click', async () => {
  try {
    sample.textContent = await window.workbench.readSample();
    statusMessage.textContent = '已读取样例。';
  } catch (error) {
    console.error(error);
    statusMessage.textContent = '无法读取样例。';
  }
});

previewButton.addEventListener('click', async () => {
  try {
    await window.workbench.openPreview();
  } catch (error) {
    console.error(error);
    statusMessage.textContent = '无法打开文档预览。';
  }
});
