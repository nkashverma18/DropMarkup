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
  timers.forEach(clearInterval); timers = [];
  page.textContent = ''; page.style.background = backdrop(P());
  P().els.forEach(e => {
    const d = node('div', 'el' + (e.id === sel && !preview ? ' sel' : ''), e.type === 'image' ? '' : e.text);
    Object.assign(d.style, { left: e.x + 'px', top: e.y + 'px', width: e.w + 'px', height: e.h + 'px',
      fontSize: e.size + 'px', fontFamily: e.font || 'sans-serif',
      color: e.type === 'button' ? '#fff' : e.color,
      background: e.type === 'shape' || e.type === 'button' ? e.color : 'none',
      borderRadius: e.shape === 'circle' ? '50%' : e.type === 'button' || e.shape === 'round' ? '16px' : '0' });
    if (e.type === 'image') { const i = node('img'); i.src = e.src; d.append(i); }
    decorate(e, d);
    if (preview) d.onclick = () => { press(e, d); run(e); };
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
  carousel: async imgs => { const kind = await sheet('Carousel style', Object.keys(CAR).map(k => [k, k])); if (kind) add('carousel', { imgs, kind, x: 20, w: 320, h: 220 }); },
  async animate() { const e = S(), a = await chips('Animations (pick any)', Object.keys(FX).concat(PRESS), e.anims || [], 99); if (a) { e.anims = a; commit(); } },
  async textGradient() {
    const e = S(), c = await chips('Text colors (up to 4)', HUES, e.tg || [], 4); if (!c) return;
    const part = await sheet('Which words? Leave empty for all', null, e.part || ''); if (part === null) return;
    const move = await sheet('Motion', [['Still', 0], ['Moving', 1]]); Object.assign(e, { tg: c, part, move }); commit();
  },
  async backdrop() {
    const base = await sheet('Base', [['White', '#ffffff'], ['Black', '#000000']]); if (!base) return;
    const grad = await chips('Gradient (up to 4, none for plain)', HUES, P().grad || [], 4); if (!grad) return;
    const light = await chips('Source light color', HUES, P().light ? [P().light] : [], 1); if (!light) return;
    Object.assign(P(), { base, grad, light: light[0] || '' }); commit();
  },
  preview(on) { preview = on; sel = null; document.body.className = on ? 'preview' : ''; Android.selected(''); render(); }
};

let timers = [];
const HUES = ['#ff5b2e', '#ffb627', '#ffe66d', '#19a463', '#00b8a9', '#1677ff', '#e5383b', '#ff7aa2', '#111111', '#ffffff', '#8a8a8a', '#c9f135'];
const t = (a, b = 'none') => [{ transform: a }, { transform: b }];
const enter = k => [k, { duration: 800, easing: 'cubic-bezier(.2,.9,.3,1.2)', fill: 'backwards' }];
const loop = (k, ms = 2000) => [k, { duration: ms, iterations: Infinity, direction: 'alternate', easing: 'ease-in-out' }];
const fade = a => enter([{ opacity: 0, transform: a }, { opacity: 1, transform: 'none' }]);
const clip = a => enter([{ clipPath: a }, { clipPath: 'inset(0)' }]);
const FX = {
  fadeIn: fade('none'), fadeInUp: fade('translateY(40px)'), fadeInDown: fade('translateY(-40px)'), fadeInLeft: fade('translateX(-60px)'), fadeInRight: fade('translateX(60px)'),
  blurIn: enter([{ filter: 'blur(14px)', opacity: 0 }, { filter: 'blur(0)', opacity: 1 }]),
  typewriter: [[{ clipPath: 'inset(0 100% 0 0)' }, { clipPath: 'inset(0)' }], { duration: 1600, easing: 'steps(20)', fill: 'backwards' }],
  textReveal: clip('inset(100% 0 0 0)'), clipReveal: clip('inset(0 50%)'), wipeRight: clip('inset(0 100% 0 0)'), revealMask: enter([{ clipPath: 'circle(0%)' }, { clipPath: 'circle(100%)' }]),
  scaleUp: fade('scale(.5)'), bounceIn: enter([{ transform: 'scale(.3)' }, { transform: 'scale(1.12)' }, { transform: 'scale(.94)' }, { transform: 'none' }]),
  zoomIn: enter(t('scale(1.3)')), zoomOut: enter(t('scale(.7)')), flipIn: enter(t('perspective(600px) rotateY(90deg)')),
  grayscaleToColor: enter([{ filter: 'grayscale(1)' }, { filter: 'grayscale(0)' }]),
  wave: loop(t('rotate(-5deg)', 'rotate(5deg)'), 600), shimmer: loop([{ filter: 'brightness(1)' }, { filter: 'brightness(1.7)' }], 900),
  float: loop(t('translateY(0)', 'translateY(-10px)')), levitate: loop(t('translateY(0) scale(1)', 'translateY(-16px) scale(1.03)'), 2600),
  tilt3D: loop(t('perspective(600px) rotateY(-18deg)', 'perspective(600px) rotateY(18deg)')), kenBurns: loop(t('scale(1)', 'scale(1.18) translate(3%,2%)'), 6000),
  panLeft: loop(t('translateX(16px)', 'translateX(-16px)'), 4000), panRight: loop(t('translateX(-16px)', 'translateX(16px)'), 4000),
  pulse: loop(t('scale(1)', 'scale(1.07)'), 800), heartbeat: loop([{ transform: 'scale(1)' }, { transform: 'scale(1.14)' }, { transform: 'scale(1)' }, { transform: 'scale(1.14)' }, { transform: 'scale(1)' }], 1100),
  jiggle: loop(t('translateX(-3px)', 'translateX(3px)'), 120), wobble: loop(t('rotate(-3deg) translateX(-6px)', 'rotate(3deg) translateX(6px)'), 500),
  borderGlow: loop([{ boxShadow: '0 0 0 #ffb627' }, { boxShadow: '0 0 22px #ffb627' }], 1000), morphRadius: loop([{ borderRadius: '6px' }, { borderRadius: '50px' }])
};
const PRESS = ['pressDown', 'ripple', 'slideFill'];
function press(e, d) {
  const has = n => (e.anims || []).includes(n);
  if (has('pressDown')) d.animate(t('scale(.9)'), 200);
  if (has('ripple')) d.animate([{ boxShadow: '0 0 0 0 #ff5b2e99' }, { boxShadow: '0 0 0 24px #ff5b2e00' }], 500);
  if (has('slideFill')) d.animate([{ backgroundImage: 'linear-gradient(90deg,#fff6,#fff6)', backgroundRepeat: 'no-repeat', backgroundSize: '0% 100%' }, { backgroundImage: 'linear-gradient(90deg,#fff6,#fff6)', backgroundRepeat: 'no-repeat', backgroundSize: '100% 100%' }], 400);
}
function backdrop(p) {
  const g = p.grad || [], base = p.base || '#ffffff';
  const layers = [];
  if (p.light) layers.push(`radial-gradient(circle at 50% 0, ${p.light}cc, ${p.light}00 420px)`);
  if (g.length) layers.push(`linear-gradient(160deg, ${g.concat(g.length < 2 ? g : []).join()})`);
  return layers.concat(base).join();
}
// position of a slide d steps from the active one
const CAR = {
  Coverflow: d => `translateX(${d * 55}%) rotateY(${-d * 45}deg) scale(${1 - Math.abs(d) * .15})`,
  Focus: d => `translateX(${d * 75}%) scale(${d ? .7 : 1})`,
  Parallax: d => `translateX(${d * 100}%) scale(${d ? 1.3 : 1})`,
  Momentum: d => `translateX(${d * 104}%)`, Marquee: d => `translateX(${d * 102}%)`, Vertical: d => `translateY(${d * 102}%)`,
  'Card stack': d => d < 0 ? 'translateX(-130%) rotate(-20deg)' : `translateY(${d * 10}px) rotate(${d * 4}deg)`,
  Overlap: d => `translateX(${d * 30}%) scale(${1 - Math.abs(d) * .2})`,
  Cube: d => `perspective(700px) translateZ(-160px) rotateY(${d * 90}deg) translateZ(160px)`,
  Flip: d => `perspective(700px) rotateY(${d * 180}deg)`,
  'Ken Burns': d => `scale(${d ? 1 : 1.15})`, Curtain: () => 'none'
};
function decorate(e, d) {
  if (e.tg && e.tg.length && e.type === 'text') {
    const at = e.part ? e.text.indexOf(e.part) : 0, len = e.part ? e.part.length : e.text.length;
    if (at >= 0) {
      const all = node('span'), mid = node('span', '', e.text.substr(at, len)), c = e.tg.concat(e.tg[0]);
      Object.assign(mid.style, { backgroundImage: `linear-gradient(90deg,${c.join()})`, backgroundSize: '200% 100%', webkitBackgroundClip: 'text', color: 'transparent' });
      all.append(e.text.slice(0, at), mid, e.text.slice(at + len));
      d.firstChild && d.firstChild.nodeType === 3 ? d.replaceChild(all, d.firstChild) : d.prepend(all);
      if (e.move) mid.animate([{ backgroundPosition: '0% 0' }, { backgroundPosition: '200% 0' }], { duration: 3000, iterations: Infinity });
    }
  }
  if (e.type === 'carousel') {
    const view = node('div');
    view.style.cssText = 'position:absolute;inset:0;overflow:hidden;transform-style:preserve-3d;perspective:800px';
    const imgs = e.imgs.map(src => Object.assign(node('img'), { src }));
    let at = 0, n = imgs.length;
    const show = () => imgs.forEach((img, i) => {
      let off = ((i - at) % n + n) % n; if (off > n / 2) off -= n;
      img.style.position = 'absolute'; img.style.inset = 0; img.style.borderRadius = '18px'; img.style.backfaceVisibility = 'hidden';
      img.style.transition = e.kind === 'Marquee' ? 'all 2s linear' : 'all .8s cubic-bezier(.2,.8,.2,1)';
      img.style.transform = CAR[e.kind](off); img.style.zIndex = 20 - Math.abs(off);
      if (e.kind === 'Ken Burns') img.style.opacity = off ? 0 : 1;
      if (e.kind === 'Curtain') img.style.clipPath = off ? 'inset(0 50%)' : 'inset(0)';
    });
    imgs.forEach(i => view.append(i)); d.prepend(view); show();
    timers.push(setInterval(() => { at = (at + 1) % n; show(); }, e.kind === 'Marquee' ? 2000 : 2800));
  }
  if (preview || e.id === sel) (e.anims || []).forEach(a => { const f = FX[a]; if (f) d.animate(f[0], { ...f[1], composite: 'transform' in f[0][0] ? 'add' : 'replace' }); });
}
function chips(title, list, on, max) {
  return new Promise(done => {
    const veil = node('div', 'veil'), box = node('div', 'box'), wrap = node('div', 'chips');
    let picked = [...on];
    const paint = () => [...wrap.children].forEach(b => b.classList.toggle('on', picked.includes(b.dataset.v)));
    list.forEach(v => {
      const b = node('button', '', v[0] === '#' ? '' : v); b.dataset.v = v;
      if (v[0] === '#') b.style.background = v;
      b.onclick = () => { picked = picked.includes(v) ? picked.filter(x => x !== v) : picked.concat(v).slice(-max); paint(); };
      wrap.append(b);
    });
    const close = v => { veil.remove(); done(v); };
    const ok = node('button', '', 'Done'), no = node('button', '', 'Cancel');
    ok.onclick = () => close(picked); no.onclick = () => close(null);
    box.append(node('b', '', title), wrap, ok, no); paint(); veil.append(box); document.body.append(veil);
  });
}
