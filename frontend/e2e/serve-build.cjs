const http = require('node:http');
const { createReadStream, statSync } = require('node:fs');
const path = require('node:path');
const backendPort = Number(process.env.E2E_BACKEND_PORT || 18080);
const frontendPort = Number(process.env.E2E_FRONTEND_PORT || 13000);

const root = path.resolve(__dirname, '../build');
const types = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css',
  '.json': 'application/json', '.svg': 'image/svg+xml', '.png': 'image/png', '.ico': 'image/x-icon' };
http.createServer((req, res) => {
  if (req.url.startsWith('/api/') || req.url.startsWith('/__e2e/')) {
    const proxy = http.request({ hostname: '127.0.0.1', port: backendPort, method: req.method,
      path: req.url, headers: { ...req.headers, host: `127.0.0.1:${backendPort}` } }, (upstream) => {
      res.writeHead(upstream.statusCode, upstream.headers);
      upstream.pipe(res);
    });
    proxy.on('error', () => { res.writeHead(502); res.end('Backend unavailable'); });
    req.pipe(proxy);
    return;
  }
  let file;
  try {
    file = path.resolve(root, '.' + decodeURIComponent(new URL(req.url, 'http://localhost').pathname));
    if (file !== root && !file.startsWith(root + path.sep)) { res.writeHead(403); res.end(); return; }
    if (!statSync(file).isFile()) file = path.join(root, 'index.html');
  } catch { file = path.join(root, 'index.html'); }
  res.writeHead(200, { 'Content-Type': types[path.extname(file)] || 'application/octet-stream' });
  createReadStream(file).pipe(res);
}).listen(frontendPort, '127.0.0.1');
