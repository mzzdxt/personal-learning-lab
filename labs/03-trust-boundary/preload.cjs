const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('workbench', {
  readSample: () => ipcRenderer.invoke('workspace:read-sample'),
  openPreview: () => ipcRenderer.invoke('workspace:open-preview'),
});
