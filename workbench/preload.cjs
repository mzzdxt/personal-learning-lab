const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('workbench', {
  getDocument: () => ipcRenderer.invoke('document:initial'),
  open: () => ipcRenderer.invoke('document:open'),
  export: (snapshot) => ipcRenderer.invoke('document:export', snapshot),
  onCommand(callback) {
    const listener = (_event, command) => callback(command);
    ipcRenderer.on('document:command', listener);
    return () => ipcRenderer.removeListener('document:command', listener);
  },
});
