const { spawn } = require('node:child_process');
const { StringDecoder } = require('node:string_decoder');

function createLineDecoder(onLine, limit = 4096) {
  const decoder = new StringDecoder('utf8');
  let partial = '';
  let truncated = false;

  function consume(text) {
    const parts = text.split('\n');
    for (const [index, part] of parts.entries()) {
      if (index > 0) emit();
      const room = limit - partial.length;
      partial += part.slice(0, room);
      truncated ||= part.length > room;
    }
  }

  function emit() {
    onLine(truncated ? partial.replace(/[\uD800-\uDBFF]$/, '') + '…' : partial.replace(/\r$/, ''));
    partial = '';
    truncated = false;
  }

  return {
    write: (chunk) => consume(decoder.write(chunk)),
    end() {
      consume(decoder.end());
      if (partial.length || truncated) emit();
    },
  };
}

function connectLogcat(adbPath, serial, onLine, onClose) {
  const child = spawn(adbPath, ['-s', serial, 'logcat', '-v', 'brief', '-T', '1'], {
    stdio: ['ignore', 'pipe', 'pipe'], windowsHide: true,
  });
  const lines = createLineDecoder(onLine);
  let detail = '';
  child.stdout.on('data', lines.write);
  child.stderr.setEncoding('utf8').on('data', (text) => { detail = (detail + text).slice(-2048); });
  child.on('error', (error) => { detail = error.message; });
  child.once('close', (code, signal) => {
    lines.end();
    onClose({ code, signal, detail: detail.trim() });
  });
  return child;
}

module.exports = { connectLogcat, createLineDecoder };
