const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('files', {
  choose: () => ipcRenderer.invoke('file:choose'),
  onOpenRequested(callback) {
    const listener = () => callback();
    ipcRenderer.on('file:open-requested', listener);
    return () => ipcRenderer.removeListener('file:open-requested', listener);
  },
});
