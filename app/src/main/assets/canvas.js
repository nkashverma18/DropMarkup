const page = document.getElementById('page');
let doc, pi = 0, sel = null, preview = false, zoom = 1;
const fit = () => { zoom = (innerWidth || 360) / 360; page.style.zoom = zoom; };
addEventListener('resize', fit); fit();
const P = () => doc.pages[pi], S = () => P().els.find(e => e.id === sel);
const node = (tag, cls, text) => Object.assign(document.createElement(tag), { className: cls || '', textContent: text || '' });

function load(json) {
  doc = json ? JSON.parse(json) : { pages: [{ name: 'Home', els: [] }], fonts: [] };
  doc.fonts.forEach(face); render();
}
function face(f) { document.head.append(node('style', '', `@font-face{font-family:"${f.name}";src:url(${f.src})}`)); }
function pick(id) { sel = id; Android.selected(S() ? S().type : ''); render(); }
function commit() { Android.save(JSON.stringify(doc)); render(); }

function render() {
  page.textContent = '';
  P().els.forEach(e => {
    const d = node('div', 'el' + (e.id === sel && !preview ? ' sel' : ''), e.type === 'image' ? '' : e.text);
    Object.assign(d.style, { left: e.x + 'px', top: e.y + 'px', width: e.w + 'px', height: e.h + 'px',
      fontSize: e.size + 'px', fontFamily: e.font || 'sans-serif',
      color: e.type === 'button' ? '#fff' : e.color,
      background: e.type === 'shape' || e.type === 'button' ? e.color : 'none',
      borderRadius: e.shape === 'circle' ? '50%' : e.type === 'button' || e.shape === 'round' ? '16px' : '0' });
    if (e.type === 'image') { const i = node('img'); i.src = e.src; d.append(i); }
    if (preview) d.onclick = () => run(e);
    else {
      d.onpointerdown = ev => drag(ev, e, d, false);
      if (e.id === sel) { const g = node('div', 'grip'); g.onpointerdown = ev => drag(ev, e, d, true); d.append(g); }
    }
    page.append(d);
  });
}
function drag(ev, e, d, resize) {
  ev.preventDefault(); ev.stopPropagation();
  const sx = ev.clientX, sy = ev.clientY, o = { ...e }, t = ev.currentTarget;
  t.setPointerCapture(ev.pointerId);
  t.onpointermove = m => {
    const dx = (m.clientX - sx) / zoom, dy = (m.clientY - sy) / zoom;
    if (resize) { e.w = Math.max(30, o.w + dx); e.h = Math.max(24, o.h + dy); }
    else { e.x = o.x + dx; e.y = o.y + dy; }
    Object.assign(d.style, { left: e.x + 'px', top: e.y + 'px', width: e.w + 'px', height: e.h + 'px' });
  };
  t.onpointerup = () => { sel = e.id; Android.selected(e.type); commit(); };
}
page.onpointerdown = ev => { if (ev.target === page && !preview) pick(null); };

function sheet(title, options, value) {
  return new Promise(done => {
    const veil = node('div', 'veil'), box = node('div', 'box'), close = v => { veil.remove(); done(v); };
    box.append(node('b', '', title));
    const add = (label, v) => { const b = node('button', '', label); b.onclick = () => close(typeof v === 'function' ? v() : v); box.append(b); };
    if (options) options.forEach(o => add(o[0], o[1]));
    else if (value !== null) { const t = node('textarea'); t.value = value; box.append(t); add('Done', () => t.value); }
    add(options || value !== null ? 'Cancel' : 'Close', null);
    veil.append(box); document.body.append(veil);
  });
}
function add(type, extra) {
  const e = { id: Date.now(), type, x: 90, y: scrollY / zoom + 120, w: 180, h: 56, size: 22, color: '#111111', text: '', ...extra };
  P().els.push(e); sel = e.id; Android.selected(type); commit();
}
async function run(e) {
  if (e.type !== 'button') return;
  if (e.action === 'page') { const i = doc.pages.findIndex(p => p.name === e.target); if (i >= 0) { pi = i; scrollTo(0, 0); render(); } }
  if (e.action === 'link') location.href = e.target;
  if (e.action === 'popup') sheet(e.target, null, null);
  if (e.action === 'scroll') { const t = P().els.find(x => x.id === e.target); if (t) scrollTo({ top: t.y * zoom, behavior: 'smooth' }); }
}
const ed = {
  text: () => add('text', { text: 'Your text' }),
  button: () => add('button', { text: 'Button', color: '#ff5b2e', size: 17 }),
  image: src => add('image', { src, h: 180 }),
  async shape() { const s = await sheet('Shape', [['Square', 'square'], ['Rounded', 'round'], ['Circle', 'circle']]); if (s) add('shape', { shape: s, w: 140, h: 140, color: '#ff5b2e' }); },
  font(name, src) { const f = { name, src }; doc.fonts.push(f); face(f); if (S()) S().font = name; commit(); },
  color(c) { if (S()) { S().color = c; commit(); } },
  size(k) { if (S()) { S().size = Math.max(8, S().size + k); commit(); } },
  front() { const e = S(); if (e) { P().els = P().els.filter(x => x !== e).concat(e); commit(); } },
  remove() { P().els = P().els.filter(e => e.id !== sel); sel = null; Android.selected(''); commit(); },
  async edit() { const t = await sheet('Text', null, S().text); if (t !== null) { S().text = t; commit(); } },
  async action() {
    const e = S(), kind = await sheet('On tap', [['Open a page', 'page'], ['Open a link', 'link'], ['Show a popup', 'popup'], ['Scroll to an item', 'scroll'], ['Nothing', 'none']]);
    if (!kind) return;
    let target = '';
    if (kind === 'page') target = await sheet('Which page', doc.pages.map(p => [p.name, p.name]));
    if (kind === 'link') { target = await sheet('Link address', null, 'https://'); if (target && !/^https?:\/\//.test(target)) target = 'https://' + target; }
    if (kind === 'popup') target = await sheet('Popup message', null, '');
    if (kind === 'scroll') target = await sheet('Scroll to', P().els.filter(x => x !== e).map((x, i) => [x.text || x.type + ' ' + (i + 1), x.id]));
    if (target !== null) { e.action = kind; e.target = target; commit(); }
  },
  async pages() {
    const i = await sheet('Pages', doc.pages.map((p, i) => [p.name, i]).concat([['New page', -1]]));
    if (i === null) return;
    if (i < 0) { const n = await sheet('Page name', null, 'Page ' + (doc.pages.length + 1)); if (!n || doc.pages.some(p => p.name === n)) return; doc.pages.push({ name: n, els: [] }); pi = doc.pages.length - 1; } else pi = i;
    sel = null; Android.selected(''); commit();
  },
  preview(on) { preview = on; sel = null; document.body.className = on ? 'preview' : ''; Android.selected(''); render(); }
};
