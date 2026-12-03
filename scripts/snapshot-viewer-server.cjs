#!/usr/bin/env node
'use strict';

const http = require('http');
const { buildSnapshotHtml } = require('../src/snapshotHtml.js');
const { spawn } = require('child_process');

const DEFAULT_PORT = Number(process.env.SNAPSHOT_VIEWER_PORT || 19840);
const PATH_PREFIX = '/__snapshot-viewer';
const MAX_ENTRIES = 20;

const snapshots = new Map();
let nextId = 1;

function storeHtml(html) {
	const id = String(nextId++);
	snapshots.set(id, html);
	if (snapshots.size > MAX_ENTRIES) {
		const oldestKey = snapshots.keys().next().value;
		if (oldestKey !== undefined) {
			snapshots.delete(oldestKey);
		}
	}
	return id;
}

function openDesktopBrowser(url) {
	if (process.platform === 'darwin') {
		const child = spawn('open', ['-a', 'Google Chrome', url], {
			stdio: 'ignore',
			detached: true,
		});
		child.on('exit', code => {
			if (code !== 0) {
				const fallback = spawn('open', [url], { stdio: 'ignore', detached: true });
				fallback.unref();
			}
		});
		child.on('error', () => {
			const fallback = spawn('open', [url], { stdio: 'ignore', detached: true });
			fallback.unref();
		});
		child.unref();
		return;
	}

	if (process.platform === 'win32') {
		const child = spawn('cmd', ['/c', 'start', '', url], { stdio: 'ignore', detached: true });
		child.unref();
		return;
	}

	const child = spawn('xdg-open', [url], { stdio: 'ignore', detached: true });
	child.unref();
}

function readRequestBody(req, maxBytes = 4 * 1024 * 1024) {
	return new Promise((resolve, reject) => {
		const chunks = [];
		let total = 0;
		req.on('data', chunk => {
			total += chunk.length;
			if (total > maxBytes) {
				reject(new Error('Payload too large'));
				req.destroy();
				return;
			}
			chunks.push(chunk);
		});
		req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
		req.on('error', reject);
	});
}

function handleSnapshotRequest(req, res, fallbackPort = DEFAULT_PORT) {
	const rawUrl = req.url || '';
	const pathname = rawUrl.split('?')[0];

	if (!pathname.startsWith(PATH_PREFIX)) {
		return false;
	}

	if (!['127.0.0.1', '::1', '::ffff:127.0.0.1'].includes(req.socket.remoteAddress)) {
		res.writeHead(403);
		res.end();
		return true;
	}

	if (req.method === 'GET' && pathname === `${PATH_PREFIX}/health`) {
		res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
		res.end(JSON.stringify({ ok: true }));
		return true;
	}

	if (req.method === 'POST' && pathname === `${PATH_PREFIX}/open`) {
		if (req.headers.origin || req.headers['content-type']?.split(';')[0] !== 'application/json') {
			res.writeHead(403);
			res.end();
			return true;
		}
		readRequestBody(req)
			.then(body => {
				const { snapshot, capturedAt } = JSON.parse(body);
				if (!snapshot || !Number.isSafeInteger(snapshot.rootGeneration) || !Array.isArray(snapshot.layers) || typeof capturedAt !== 'string') {
					res.writeHead(400, { 'Content-Type': 'application/json; charset=utf-8' });
					res.end(JSON.stringify({ ok: false, error: 'Invalid snapshot' }));
					return;
				}
				const html = buildSnapshotHtml(snapshot, capturedAt);
				const id = storeHtml(html);
				const port = req.socket.localPort || fallbackPort;
				const viewUrl = `http://127.0.0.1:${port}${PATH_PREFIX}/view/${id}`;
				console.log(`[snapshot-viewer] received ${html.length} bytes -> opening ${viewUrl}`);
				openDesktopBrowser(viewUrl);
				res.writeHead(200, {
					'Content-Type': 'application/json; charset=utf-8',
				});
				res.end(JSON.stringify({ ok: true, url: viewUrl }));
			})
			.catch(err => {
				res.writeHead(500, { 'Content-Type': 'application/json; charset=utf-8' });
				res.end(JSON.stringify({ ok: false, error: err.message }));
			});
		return true;
	}

	const viewPrefix = `${PATH_PREFIX}/view/`;
	if (req.method === 'GET' && pathname.startsWith(viewPrefix)) {
		const id = pathname.slice(viewPrefix.length);
		const html = snapshots.get(id);
		if (!html) {
			res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
			res.end('Snapshot expired or not found.');
			return true;
		}
		res.writeHead(200, {
			'Content-Type': 'text/html; charset=utf-8',
			'Cache-Control': 'no-store',
		});
		res.end(html);
		return true;
	}

	return false;
}

function createSnapshotViewerMiddleware() {
	return middleware => (req, res, next) => {
		if (handleSnapshotRequest(req, res)) {
			return;
		}
		return middleware(req, res, next);
	};
}

if (require.main === module) {
	const host = process.env.SNAPSHOT_VIEWER_HOST || '127.0.0.1';
	const server = http.createServer((req, res) => {
		if (!handleSnapshotRequest(req, res, DEFAULT_PORT)) {
			res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
			res.end('Not Found');
		}
	});
	server.listen(DEFAULT_PORT, host, () => {
		console.log(`[snapshot-viewer] listening on http://${host}:${DEFAULT_PORT}${PATH_PREFIX}/open`);
	});
}

module.exports = {
	DEFAULT_PORT,
	PATH_PREFIX,
	createSnapshotViewerMiddleware,
	handleSnapshotRequest,
};
