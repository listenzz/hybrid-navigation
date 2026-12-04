function escapeHtml(input) {
	return input
		.replace(/&/g, '&amp;')
		.replace(/</g, '&lt;')
		.replace(/>/g, '&gt;')
		.replace(/"/g, '&quot;');
}

function serializeForScript(value) {
	return JSON.stringify(value)
		.replace(/</g, '\\u003c')
		.replace(/>/g, '\\u003e')
		.replace(/&/g, '\\u0026')
		.replace(/\u2028/g, '\\u2028')
		.replace(/\u2029/g, '\\u2029');
}

function buildSnapshotHtml(snapshot, capturedAt) {
	const currentRoute = snapshot.currentRoute;
	const routeSummary = currentRoute
		? `${currentRoute.moduleName} (${currentRoute.mode})`
		: 'none';
	const payload = serializeForScript(snapshot);

	return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
<title>Navigation Snapshot · ${escapeHtml(capturedAt)}</title>
<style>
  :root {
    color-scheme: dark;
    --bg: #0b1220;
    --panel: #0f172a;
    --panel-soft: #162137;
    --border: rgba(148, 163, 184, 0.2);
    --text: #f8fafc;
    --muted: #94a3b8;
    --primary: #60a5fa;
    --key: #93c5fd;
    --string: #86efac;
    --number: #fdba74;
    --boolean: #c4b5fd;
    --null: #f87171;
    --punct: #94a3b8;
    --guide: rgba(148, 163, 184, 0.2);
    --hit: rgba(250, 204, 21, 0.24);
  }
  * { box-sizing: border-box; }
  html, body {
    margin: 0;
    padding: 0;
    background: var(--bg);
    color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    -webkit-font-smoothing: antialiased;
  }
  .page {
    max-width: 1100px;
    margin: 0 auto;
    padding: max(16px, env(safe-area-inset-top)) 16px max(24px, env(safe-area-inset-bottom));
  }
  .header {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    margin-bottom: 12px;
  }
  .title {
    margin: 0;
    font-size: 20px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }
  .subtitle {
    margin: 2px 0 0;
    font-size: 12px;
    color: var(--muted);
  }
  .chips {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    margin-bottom: 12px;
  }
  .chip {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 5px 10px;
    border-radius: 8px;
    background: var(--panel);
    border: 1px solid var(--border);
    font-size: 12px;
  }
  .chip-label { color: var(--muted); font-weight: 600; }
  .chip-value { color: var(--text); font-weight: 600; }
  .toolbar {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 8px;
    margin-bottom: 12px;
  }
  .search {
    flex: 1 1 200px;
    min-width: 0;
    height: 36px;
    padding: 0 12px;
    border-radius: 10px;
    border: 1px solid var(--border);
    background: var(--panel);
    color: var(--text);
    font-size: 13px;
    outline: none;
  }
  .search:focus { border-color: var(--primary); }
  .btn {
    height: 36px;
    padding: 0 12px;
    border-radius: 10px;
    border: 1px solid var(--border);
    background: var(--panel-soft);
    color: var(--text);
    font-size: 12.5px;
    font-weight: 600;
    cursor: pointer;
  }
  .btn:active { opacity: 0.78; }
  .btn-primary {
    border-color: rgba(96, 165, 250, 0.45);
    background: rgba(37, 99, 235, 0.25);
    color: #bfdbfe;
  }
  .tree-card {
    background: var(--panel);
    border: 1px solid var(--border);
    border-radius: 14px;
    padding: 12px;
    overflow-x: auto;
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    font-size: 13px;
    line-height: 1.6;
  }
  .row {
    display: flex;
    align-items: baseline;
    white-space: nowrap;
    border-radius: 6px;
    padding: 1px 4px;
  }
  .branch { cursor: pointer; user-select: none; }
  .branch:hover { background: rgba(148, 163, 184, 0.12); }
  .caret {
    display: inline-block;
    width: 16px;
    text-align: center;
    color: #cbd5e1;
    margin-right: 2px;
    flex-shrink: 0;
  }
  .spacer { display: inline-block; width: 18px; flex-shrink: 0; }
  .children {
    margin-left: 10px;
    padding-left: 12px;
    border-left: 1px solid var(--guide);
  }
  .k { color: var(--key); }
  .s { color: var(--string); }
  .n { color: var(--number); }
  .b { color: var(--boolean); }
  .u { color: var(--null); }
  .p { color: var(--punct); }
  .pill {
    display: inline-block;
    margin: 0 6px;
    padding: 0 6px;
    border-radius: 5px;
    background: rgba(148, 163, 184, 0.16);
    color: var(--muted);
    font-size: 11.5px;
  }
  .match { background: var(--hit); }
</style>
</head>
<body>
<div class="page">
  <div class="header">
    <div>
      <h1 class="title">Navigation Snapshot</h1>
      <p class="subtitle">Captured at ${escapeHtml(capturedAt)}</p>
    </div>
  </div>
  <div class="chips">
    <span class="chip"><span class="chip-label">Gen</span><span class="chip-value">${snapshot.rootGeneration}</span></span>
    <span class="chip"><span class="chip-label">Route</span><span class="chip-value">${escapeHtml(routeSummary)}</span></span>
    <span class="chip"><span class="chip-label">Layers</span><span class="chip-value">${snapshot.layers.length}</span></span>
  </div>
  <div class="toolbar">
    <input id="search" class="search" type="search" placeholder="Filter keys or values..." autocomplete="off" />
    <button id="expandAll" class="btn" type="button">Expand all</button>
    <button id="collapseAll" class="btn" type="button">Collapse all</button>
    <button id="copyBtn" class="btn btn-primary" type="button">Copy JSON</button>
    <button id="downloadBtn" class="btn" type="button">Download</button>
  </div>
  <div id="tree" class="tree-card"></div>
</div>
<script>
const SNAPSHOT = ${payload};
const collapsed = new Set();
let query = '';

function isObj(v) { return typeof v === 'object' && v !== null; }

function collectPaths(v, path = '$', depth = 0, out = []) {
  if (!isObj(v)) return out;
  if (depth > 0) out.push(path);
  if (Array.isArray(v)) {
    v.forEach((item, i) => collectPaths(item, path + '[' + i + ']', depth + 1, out));
  } else {
    Object.keys(v).forEach(k => collectPaths(v[k], path + '.' + k, depth + 1, out));
  }
  return out;
}

function el(tag, cls, text) {
  const node = document.createElement(tag);
  if (cls) node.className = cls;
  if (text !== undefined) node.textContent = text;
  return node;
}

function matchesText(key, value) {
  if (!query) return false;
  if (key !== undefined && String(key).toLowerCase().includes(query)) return true;
  if (!isObj(value) && String(value).toLowerCase().includes(query)) return true;
  return false;
}

function hasDescendantMatch(key, value) {
  if (!query) return false;
  if (matchesText(key, value)) return true;
  if (!isObj(value)) return false;
  if (Array.isArray(value)) return value.some(item => hasDescendantMatch(undefined, item));
  return Object.entries(value).some(([k, v]) => hasDescendantMatch(k, v));
}

function appendPrimitive(parent, value) {
  if (value === null) parent.appendChild(el('span', 'u', 'null'));
  else if (typeof value === 'string') parent.appendChild(el('span', 's', JSON.stringify(value)));
  else if (typeof value === 'number') parent.appendChild(el('span', 'n', String(value)));
  else if (typeof value === 'boolean') parent.appendChild(el('span', 'b', String(value)));
  else parent.appendChild(el('span', 'p', String(value)));
}

function renderNode(key, value, path, isLast) {
  const comma = isLast ? '' : ',';
  const wrap = document.createElement('div');

  if (!isObj(value)) {
    const row = el('div', 'row' + (matchesText(key, value) ? ' match' : ''));
    row.appendChild(el('span', 'spacer'));
    if (key !== undefined) {
      row.appendChild(el('span', 'k', JSON.stringify(key)));
      row.appendChild(el('span', 'p', ': '));
    }
    appendPrimitive(row, value);
    if (comma) row.appendChild(el('span', 'p', comma));
    wrap.appendChild(row);
    return wrap;
  }

  const isArr = Array.isArray(value);
  const entries = isArr
    ? value.map((item, i) => [undefined, item, path + '[' + i + ']'])
    : Object.entries(value).map(([k, v]) => [k, v, path + '.' + k]);
  const open = isArr ? '[' : '{';
  const close = isArr ? ']' : '}';

  if (entries.length === 0) {
    const row = el('div', 'row' + (matchesText(key, value) ? ' match' : ''));
    row.appendChild(el('span', 'spacer'));
    if (key !== undefined) {
      row.appendChild(el('span', 'k', JSON.stringify(key)));
      row.appendChild(el('span', 'p', ': '));
    }
    row.appendChild(el('span', 'p', open + close + comma));
    wrap.appendChild(row);
    return wrap;
  }

  const isCollapsed = collapsed.has(path) && !(query && hasDescendantMatch(key, value));
  const row = el('div', 'row branch' + (matchesText(key, value) ? ' match' : ''));
  row.appendChild(el('span', 'caret', isCollapsed ? '▸' : '▾'));
  if (key !== undefined) {
    row.appendChild(el('span', 'k', JSON.stringify(key)));
    row.appendChild(el('span', 'p', ': '));
  }
  row.appendChild(el('span', 'p', open));
  if (isCollapsed) {
    const unit = isArr ? (entries.length === 1 ? 'item' : 'items') : (entries.length === 1 ? 'key' : 'keys');
    row.appendChild(el('span', 'pill', entries.length + ' ' + unit));
    row.appendChild(el('span', 'p', close + comma));
  }
  row.addEventListener('click', () => {
    if (collapsed.has(path)) collapsed.delete(path);
    else collapsed.add(path);
    render();
  });
  wrap.appendChild(row);

  if (!isCollapsed) {
    const children = el('div', 'children');
    entries.forEach(([ck, cv, cp], idx) => {
      children.appendChild(renderNode(ck, cv, cp, idx === entries.length - 1));
    });
    wrap.appendChild(children);

    const endRow = el('div', 'row');
    endRow.appendChild(el('span', 'spacer'));
    endRow.appendChild(el('span', 'p', close + comma));
    wrap.appendChild(endRow);
  }
  return wrap;
}

function render() {
  const container = document.getElementById('tree');
  container.innerHTML = '';
  container.appendChild(renderNode(undefined, SNAPSHOT, '$', true));
}

document.getElementById('search').addEventListener('input', e => {
  query = e.target.value.trim().toLowerCase();
  render();
});
document.getElementById('expandAll').addEventListener('click', () => {
  collapsed.clear();
  render();
});
document.getElementById('collapseAll').addEventListener('click', () => {
  collapsed.clear();
  collectPaths(SNAPSHOT).forEach(p => collapsed.add(p));
  render();
});
document.getElementById('copyBtn').addEventListener('click', async e => {
  const text = JSON.stringify(SNAPSHOT, null, 2);
  try {
    await navigator.clipboard.writeText(text);
  } catch {
    const ta = document.createElement('textarea');
    ta.value = text;
    document.body.appendChild(ta);
    ta.select();
    document.execCommand('copy');
    ta.remove();
  }
  const btn = e.target;
  btn.textContent = 'Copied!';
  setTimeout(() => { btn.textContent = 'Copy JSON'; }, 1400);
});
document.getElementById('downloadBtn').addEventListener('click', () => {
  const blob = new Blob([JSON.stringify(SNAPSHOT, null, 2)], { type: 'application/json' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = 'navigation-snapshot.json';
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 1000);
});

render();
</script>
</body>
</html>`;
}

module.exports = { buildSnapshotHtml };
