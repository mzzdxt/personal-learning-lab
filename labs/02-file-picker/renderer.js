const openButton = document.querySelector('#open-file');
const statusMessage = document.querySelector('#status');
const selectedFile = document.querySelector('#selected-file');
const filePicker = window.files;

async function chooseFile() {
  if (openButton.disabled) return;
  if (!filePicker) {
    statusMessage.textContent = '文件选择接口未加载。';
    return;
  }

  openButton.disabled = true;
  statusMessage.textContent = '正在选择文件…';
  try {
    const result = await filePicker.choose();
    if (result.status === 'selected') {
      selectedFile.textContent = result.filePath;
      statusMessage.textContent = '已选择文件。';
    } else if (result.status === 'canceled') {
      statusMessage.textContent = '已取消选择。';
    } else {
      statusMessage.textContent = '已有一个文件选择窗口。';
    }
  } catch (error) {
    console.error('文件选择请求失败', error);
    statusMessage.textContent = '文件选择失败，请重试。';
  } finally {
    openButton.disabled = false;
  }
}

openButton.addEventListener('click', chooseFile);
if (filePicker) {
  const unsubscribe = filePicker.onOpenRequested(chooseFile);
  window.addEventListener('pagehide', unsubscribe, { once: true });
}
