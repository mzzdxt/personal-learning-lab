const { contextBridge, ipcRenderer } = require('electron');

function subscribe(channel, callback) {
  const listener = (_event, value) => callback(value);
  ipcRenderer.on(channel, listener);
  return () => ipcRenderer.removeListener(channel, listener);
}

contextBridge.exposeInMainWorld('workbench', {
  getDocument: () => ipcRenderer.invoke('document:initial'),
  ready: () => ipcRenderer.invoke('workspace:ready'),
  open: () => ipcRenderer.invoke('document:open'),
  export: (snapshot) => ipcRenderer.invoke('document:export', snapshot),
  onCommand: (callback) => subscribe('document:command', callback),
  capture: {
    configuration: () => ipcRenderer.invoke('capture:configuration'),
    chooseAdb: () => ipcRenderer.invoke('capture:choose-adb'),
    devices: () => ipcRenderer.invoke('capture:devices'),
    start: (serial) => ipcRenderer.invoke('capture:start', serial),
    stop: () => ipcRenderer.invoke('capture:stop'),
    ack: (id) => ipcRenderer.invoke('capture:ack', id),
    onBatch: (callback) => subscribe('capture:batch', callback),
    onEnded: (callback) => subscribe('capture:ended', callback),
  },
});
