const path = require('node:path');
const { once } = require('node:events');
const { createServer } = require('node:http');
const { readFile } = require('node:fs/promises');

async function startPreviewServer() {
  const page = await readFile(path.join(__dirname, 'preview.html'));
  const script = await readFile(path.join(__dirname, 'preview.js'));
  const server = createServer((request, response) => {
    response.setHeader('Content-Security-Policy', "default-src 'none'; script-src 'self'; base-uri 'none'; form-action 'none'");
    if (request.method === 'GET' && request.url === '/preview.html') {
      response.setHeader('Content-Type', 'text/html; charset=utf-8');
      response.end(page);
      return;
    }
    if (request.method === 'GET' && request.url === '/preview.js') {
      response.setHeader('Content-Type', 'text/javascript; charset=utf-8');
      response.end(script);
      return;
    }
    response.writeHead(404).end();
  });

  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  return { server, url: `http://127.0.0.1:${server.address().port}/preview.html` };
}

module.exports = { startPreviewServer };
