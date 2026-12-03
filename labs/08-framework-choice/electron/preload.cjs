const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('probe', {
  readLog: () => ipcRenderer.invoke('probe:read'),
  report: (text) => ipcRenderer.send('probe:report', text),
});
