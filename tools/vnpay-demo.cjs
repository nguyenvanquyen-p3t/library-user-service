const http = require('node:http');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');

const home = readFileSync(join(__dirname, 'libhub.html'));
const ipn = '/api/v1/payments/vnpay/ipn';

http.createServer((req, res) => {
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('X-Content-Type-Options', 'nosniff');
    const path = req.url.split('?', 1)[0];
    if (req.method === 'GET' && path === '/') {
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
        return res.end(home);
    }
    if (req.method !== 'GET' || path !== ipn) {
        return res.writeHead(404).end();
    }

    // Giữ nguyên query có chữ ký. Không chuyển tiếp header, cookie hoặc body từ Internet.
    const upstream = http.get({ host: '127.0.0.1', port: 5001, path: req.url }, response => {
        if (response.statusCode !== 200 || !response.headers['content-type']?.startsWith('application/json')) {
            response.resume();
            return res.writeHead(502).end();
        }
        res.writeHead(200, { 'Content-Type': 'application/json' });
        response.on('error', () => res.destroy());
        response.pipe(res);
    });
    upstream.setTimeout(10000, () => upstream.destroy());
    upstream.on('error', () => {
        if (!res.headersSent) res.writeHead(502).end();
        else res.destroy();
    });
}).listen(8080, '127.0.0.1', () => {
    console.log('LibHub demo http://127.0.0.1:8080');
});
