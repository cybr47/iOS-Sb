#!/usr/bin/env node
// Extracts the iOS 16 status bar vectors from Joey Banks' "iOS 16 UI Kit for Figma (Community)"
// .fig file and writes SVGs, PNG previews, contact sheets and a manifest for review.
//
//   node extract.js <kit.fig> <outDir>
//
// Every path comes from geometry Figma cached in the file (fillGeometry/strokeGeometry blobs,
// boolean-operation results, shaped SF glyph outlines). Nothing is traced or redrawn.
'use strict';
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { Resvg } = require('@resvg/resvg-js');
const { load } = require('./fig.js');
const current = require('./current.js');

const [figPath, outDir] = process.argv.slice(2);
if (!figPath || !outDir) { console.error('usage: node extract.js <kit.fig> <outDir>'); process.exit(2); }

const fig = load(figPath);
const R = require('./render.js')(fig);
const { N, kids, id } = fig;

// ---------------------------------------------------------------------------------------------
// Curated from a full-document survey (every SF private-use glyph and every vector/boolean node
// up to 34 pt, deduplicated by geometry). role:
//   status-bar   - a layer of the kit's StatusBar / StatusBar-* components
//   outside      - a genuine SF Symbol found elsewhere in the kit, a candidate for a status icon
// origin:
//   kit-drawn    - vector drawn by the kit author (signal, Wi-Fi, battery shapes)
//   sf-symbol    - outline of an Apple SF Symbol (layer named "SF Symbol / ..." or a PUA glyph)
//   composite    - component mixing both (e.g. battery + bolt, time pill + SF Pro digits)
const ASSETS = [
  // Cellular / Wi-Fi
  { key: 'cellular-signal-4', cat: 'signal', role: 'status-bar', origin: 'kit-drawn', node: '839:7150', darkIn: '839:7248', title: 'Icon / Mobile Signal (4 bars)' },
  { key: 'wifi-3', cat: 'wifi', role: 'status-bar', origin: 'kit-drawn', node: '839:7146', darkIn: '839:7248', title: 'Wifi (boolean XOR result)' },
  { key: 'wifi-arc-outer', cat: 'wifi', role: 'status-bar', origin: 'kit-drawn', node: '839:7147', title: 'Wifi-path (outer arc)' },
  { key: 'wifi-arc-middle', cat: 'wifi', role: 'status-bar', origin: 'kit-drawn', node: '839:7148', title: 'Wifi-path (middle arc)' },
  { key: 'wifi-arc-dot', cat: 'wifi', role: 'status-bar', origin: 'kit-drawn', node: '839:7149', title: 'Wifi-path (base)' },
  // Battery components
  { key: 'battery-100', cat: 'battery', role: 'status-bar', origin: 'kit-drawn', node: '1015:6210', dark: '1015:6219' },
  { key: 'battery-70', cat: 'battery', role: 'status-bar', origin: 'kit-drawn', node: '1016:5794', dark: '1092:5685' },
  { key: 'battery-percentage', cat: 'battery', role: 'status-bar', origin: 'composite', node: '1408:15962', dark: '1408:15967' },
  { key: 'battery-70-charging', keepColor: true, cat: 'battery', role: 'status-bar', origin: 'composite', node: '1092:5700', dark: '1093:5677' },
  { key: 'battery-percentage-charging', keepColor: true, cat: 'battery', role: 'status-bar', origin: 'composite', node: '1408:15978', dark: '1408:15989' },
  // Battery parts
  { key: 'battery-outline', cat: 'battery-part', role: 'status-bar', origin: 'kit-drawn', node: '1015:6211' },
  { key: 'battery-terminal', cat: 'battery-part', role: 'status-bar', origin: 'kit-drawn', node: '1015:6212' },
  { key: 'battery-fill-100', cat: 'battery-part', role: 'status-bar', origin: 'kit-drawn', node: '1015:6213' },
  { key: 'battery-fill-70', cat: 'battery-part', role: 'status-bar', origin: 'kit-drawn', node: '1016:5797' },
  { key: 'battery-fill-percentage', cat: 'battery-part', role: 'status-bar', origin: 'kit-drawn', node: '1707:15984' },
  { key: 'battery-outline-bolt-cut', cat: 'battery-part', role: 'status-bar', origin: 'composite', node: '1092:5701' },
  { key: 'battery-fill-bolt-cut', keepColor: true, cat: 'battery-part', role: 'status-bar', origin: 'composite', node: '1092:5704' },
  { key: 'bolt-fill', cat: 'battery-part', role: 'status-bar', origin: 'sf-symbol', node: '1092:5708' },
  { key: 'bolt-fill-small', cat: 'battery-part', role: 'status-bar', origin: 'sf-symbol', node: '1408:15982' },
  // Focus and time-area indicators
  { key: 'focus-sleep-bed', cat: 'focus', role: 'status-bar', origin: 'sf-symbol', node: '1180:12735' },
  { key: 'time-focus', cat: 'focus', role: 'status-bar', origin: 'composite', node: '1180:12692' },
  { key: 'time-pill-green', keepColor: true, cat: 'indicator', role: 'status-bar', origin: 'composite', node: '839:7101', dark: '839:7109' },
  { key: 'time-pill-blue', keepColor: true, cat: 'indicator', role: 'status-bar', origin: 'composite', node: '839:7103', dark: '839:7111' },
  { key: 'time-pill-orange', keepColor: true, cat: 'indicator', role: 'status-bar', origin: 'composite', node: '839:7105', dark: '839:7113' },
  { key: 'shareplay', cat: 'indicator', role: 'status-bar', origin: 'sf-symbol', node: '839:7201' },
  { key: 'back-to-app', cat: 'indicator', role: 'status-bar', origin: 'composite', node: '1016:5873', dark: '1016:5874' },
  { key: 'arrowtriangle-left-fill', cat: 'indicator', role: 'status-bar', origin: 'sf-symbol', node: '1016:5871' },
  // SF Symbols found elsewhere in the kit
  { key: 'moon-fill', cat: 'outside', role: 'outside', origin: 'sf-symbol', node: '1160:8127', title: 'SF Symbol / moon.fill (Lock Screen Focus button)' },
  { key: 'location-arrow-glyph', cat: 'outside', role: 'outside', origin: 'sf-symbol', node: '5:17', title: 'PUA U+1002D2 glyph (kit header icon; the file does not name the symbol)' },
  { key: 'phone-fill', cat: 'outside', role: 'outside', origin: 'sf-symbol', node: '140:11586' },
  { key: 'airplayvideo', cat: 'outside', role: 'outside', origin: 'sf-symbol', node: '221:5379' },
  { key: 'lock-fill', cat: 'outside', role: 'outside', origin: 'sf-symbol', node: '302:5656' },
];
// Full bars, for context only (not individual assets)
const CONTEXT = [
  ['statusbar-notch-light', '839:7136'], ['statusbar-notch-dark', '839:7248'],
  ['statusbar-island-light', '1503:15313'], ['statusbar-island-dark', '2012:16930'],
  ['statusbar-navigation-blue', '839:7166'], ['statusbar-recording-orange', '839:7181'], ['statusbar-shareplay', '839:7196'],
];

// ---------------------------------------------------------------------------------------------
const W = (p, s) => { fs.mkdirSync(path.dirname(p), { recursive: true }); fs.writeFileSync(p, s); };
const png = (svg, zoom, bg) => { if (process.env.TRACE) console.error('png', zoom, svg.length, svg.slice(0, 120)); return _png(svg, zoom, bg); };
const _png = (svg, zoom, bg) => new Resvg(svg, { fitTo: { mode: 'zoom', value: zoom }, background: bg, font: { loadSystemFonts: true, defaultFontFamily: 'Inter' } }).render().asPng();
const inner = svg => svg.replace(/^<svg[^>]*>/, '').replace(/<\/svg>$/, '');
const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
const TO_WHITE = { '#000000': '#ffffff' };

function findDescendant(rootId, name) {
  const stack = [N.get(rootId)];
  while (stack.length) {
    const n = stack.pop();
    if (n.name === name && id(n.guid) !== rootId) return id(n.guid);
    for (const c of kids.get(id(n.guid)) || []) stack.push(c);
  }
  return null;
}
function variants(n) {
  const p = N.get(id(n.parentIndex.guid));
  if (n.type !== 'SYMBOL') return [];
  return (kids.get(id(p.guid)) || []).filter(s => s.type === 'SYMBOL').map(s => `${id(s.guid)} ${s.name}`);
}

const manifest = {
  source: {
    file: path.basename(figPath), kitTitle: fig.meta && fig.meta.file_name, exportedAt: fig.meta && fig.meta.exported_at,
    figKiwiVersion: fig.version, nodes: fig.doc.nodeChanges.length, blobs: fig.doc.blobs.length,
    sha256: crypto.createHash('sha256').update(fs.readFileSync(figPath)).digest('hex'),
  },
  units: 'Figma points (1 pt = 1 dp). Layer path data is in the asset root coordinate space with all transforms applied.',
  assets: [], context: [], derived: [],
};
const rendered = {}; // key -> {light, dark}

for (const a of ASSETS) {
  const n = N.get(a.node);
  if (!n) throw new Error('missing node ' + a.node);
  const darkId = a.dark || (a.darkIn ? findDescendant(a.darkIn, n.name) : null);
  const light = R.toSvg(a.node);
  const dark = darkId ? R.toSvg(darkId) : null;
  // Previews: monochrome (alpha kept, like a status bar tint) unless colour carries meaning.
  const black = a.keepColor ? light : R.toSvg(a.node, { recolor: '#000000' });
  const white = a.keepColor ? (dark || light) : R.toSvg(a.node, { recolor: '#ffffff' });
  const dir = path.join(outDir, 'assets', a.key);
  W(path.join(dir, a.key + '.svg'), light.svg);
  if (dark) W(path.join(dir, a.key + '.dark.svg'), dark.svg);
  W(path.join(dir, a.key + '.black@16x.png'), png(black.svg, 16, '#ffffff'));
  W(path.join(dir, a.key + '.white-on-dark@16x.png'), png(white.svg, 16, '#1c1c1e'));
  for (const z of [1, 2.625, 3]) {
    W(path.join(dir, `${a.key}.black@${z}x.png`), png(black.svg, z, '#ffffff'));
    W(path.join(dir, `${a.key}.white-on-dark@${z}x.png`), png(white.svg, z, '#1c1c1e'));
  }
  const darkPreview = white;
  // Light/dark geometry: largest coordinate difference per layer name, or 'structure differs'.
  const geomDiff = !dark ? null : light.layers.map((l, i) => {
    const nums = d => d.match(/-?\d*\.?\d+(e-?\d+)?/g).map(Number), shape = d => d.replace(/[-\d. e]/g, '');
    const m = dark.layers.find((x, j) => x.name === l.name && shape(x.d) === shape(l.d)) || dark.layers[i];
    if (!m || shape(m.d) !== shape(l.d)) return { layer: l.name, structure: 'differs', alpha: [l.alpha, m && m.alpha] };
    const a = nums(l.d), b = nums(m.d);
    return { layer: l.name, maxDeltaPt: +Math.max(0, ...a.map((v, k) => Math.abs(v - b[k]))).toFixed(4), alpha: [l.alpha, m.alpha], color: [l.color, m.color] };
  });
  rendered[a.key] = { light: black, dark: white, original: light, a, darkId };
  manifest.assets.push({
    key: a.key, name: n.name, title: a.title || n.name, nodeId: a.node, type: n.type, category: a.cat, role: a.role, origin: a.origin,
    page: fig.page(n), sourcePath: fig.path(n).slice(1).join(' / '),
    size: { w: light.w, h: light.h }, variants: variants(n),
    dark: darkId ? { nodeId: darkId, comparedToLight: geomDiff } : null,
    files: { svg: `assets/${a.key}/${a.key}.svg`, darkSvg: dark ? `assets/${a.key}/${a.key}.dark.svg` : null },
    hiddenInSource: n.visible === false,
    warnings: light.warn,
    layers: light.layers,
  });
}
for (const [key, nodeId] of CONTEXT) {
  const o = R.toSvg(nodeId);
  W(path.join(outDir, 'context', key + '.svg'), o.svg);
  W(path.join(outDir, 'context', key + '@4x.png'), png(o.svg, 4, null));
  manifest.context.push({ key, nodeId, name: N.get(nodeId).name, size: { w: o.w, h: o.h }, warnings: o.warn });
  rendered[key] = { light: o };
}

// ---------------------------------------------------------------------------------------------
// Level compositions: the kit ships only full-strength signal and Wi-Fi, but stores each bar
// and arc as separate geometry. These compose those exact paths; the unlit opacity is NOT in
// the kit and is taken from the module (0.25 signal, 0.3 Wi-Fi) so the comparison is like for like.
function bbox(d) { const v = d.match(/-?\d*\.?\d+(e-?\d+)?/g).map(Number); let x = Infinity; for (let i = 0; i < v.length; i += 2) x = Math.min(x, v[i]); return x; }
function signalLevel(bars, color = '#000000') {
  const L = rendered['cellular-signal-4'].light.layers.slice().sort((p, q) => bbox(p.d) - bbox(q.d));
  return { w: 18, h: 12, body: L.map((l, i) => `<path d="${l.d}" fill="${color}" fill-opacity="${i < bars ? 1 : 0.25}"/>`).join('') };
}
function wifiLevel(bars, color = '#000000') {
  const parts = ['839:7147', '839:7148', '839:7149'].map(k => ({ n: N.get(k), o: R.toSvg(k) }));
  const body = parts.map(({ n, o }, i) => {
    const t = n.transform; const lit = bars >= parts.length - i;
    return `<g transform="matrix(${t.m00} ${t.m10} ${t.m01} ${t.m11} ${t.m02} ${t.m12})">${o.layers.map(l => `<path d="${l.d}" fill="${color}" fill-opacity="${lit ? 1 : 0.3}"${l.fillRule === 'evenodd' ? ' fill-rule="evenodd"' : ''}/>`).join('')}</g>`;
  }).join('');
  return { w: 17, h: 11.8333, body };
}
for (let b = 0; b <= 4; b++) {
  const s = signalLevel(b);
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="18" height="12" viewBox="0 0 18 12">${s.body}</svg>`;
  W(path.join(outDir, 'derived', `cellular-signal-${b}of4.svg`), svg);
  manifest.derived.push({ key: `cellular-signal-${b}of4`, from: '839:7150', note: 'kit bars, unlit bars at module alpha 0.25' });
}
for (let b = 0; b <= 3; b++) {
  const s = wifiLevel(b);
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="17" height="11.8333" viewBox="0 0 17 11.8333">${s.body}</svg>`;
  W(path.join(outDir, 'derived', `wifi-${b}of3.svg`), svg);
  manifest.derived.push({ key: `wifi-${b}of3`, from: ['839:7147', '839:7148', '839:7149'], note: 'kit arcs, unlit arcs at module alpha 0.3' });
}

// ---------------------------------------------------------------------------------------------
// Contact sheets. Cells: icon scaled by `zoom` (pt -> px) plus labels.
function sheet(file, title, subtitle, groups, { bg = '#ffffff', fg = '#000000', zoom = 6, cols = 6 } = {}) {
  fg = fg;
  const cellW = 300, pad = 24; let y = 90, s = '', maxX = 0;
  const muted = bg === '#ffffff' ? '#6e6e73' : '#98989d';
  for (const g of groups) {
    const outer = s, gy = y; s = '';
    const fg0 = fg; fg = g.fg || fg;
    s += `<text x="${pad}" y="${y}" font-size="20" font-weight="600" fill="${fg}">${esc(g.title)}</text>`;
    if (g.note) s += `<text x="${pad}" y="${y + 22}" font-size="13" fill="${muted}">${esc(g.note)}</text>`;
    y += g.note ? 44 : 28;
    const z = g.zoom || zoom, cw = g.cellW || cellW, limit = pad + cw * (g.cols || cols);
    let x = pad, rowH = 0;
    for (const it of g.items) {
      const w = Math.max(cw, it.w * z + 40);
      if (x > pad && x + w > limit + 1) { y += rowH; x = pad; rowH = 0; }
      maxX = Math.max(maxX, x + w);
      s += `<g transform="translate(${x} ${y}) scale(${z})">${it.body}</g>`;
      s += `<text x="${x}" y="${y + it.h * z + 18}" font-size="13" fill="${fg}">${esc(it.label)}</text>`;
      if (it.sub) s += `<text x="${x}" y="${y + it.h * z + 35}" font-size="11" fill="${muted}">${esc(it.sub)}</text>`;
      rowH = Math.max(rowH, it.h * z + 62); x += w;
    }
    y += rowH + 18;
    s = outer + (g.bg ? `<rect x="${pad / 2}" y="${gy - 26}" width="__W__" height="${y - gy + 14}" rx="12" fill="${g.bg}"/>` : '') + s;
    fg = fg0;
    if (g.bg) y += 16;
  }
  const width = Math.ceil(Math.max(pad * 2 + cellW * cols, maxX + pad));
  s = s.replace(/__W__/g, width - pad);
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${y + 10}"><rect width="100%" height="100%" fill="${bg}"/>` +
    `<text x="${pad}" y="40" font-size="28" font-weight="700" fill="${fg}">${esc(title)}</text>` +
    `<text x="${pad}" y="64" font-size="14" fill="${muted}">${esc(subtitle)}</text>${s}</svg>`;
  W(path.join(outDir, 'sheets', file), png(svg, 1, null));
}
const item = (key, which = 'light', label) => { const r = rendered[key], o = r[which] || r.light; return { body: inner(o.svg), w: o.w, h: o.h, label: label || key, sub: `${r.a ? (which === 'dark' && r.darkId ? r.darkId : r.a.node) : ''}  ${o.w}×${o.h} pt` }; };
const byCat = (...cats) => ASSETS.filter(a => cats.includes(a.cat)).map(a => a.key);
const SRC = `Source: ${fig.meta ? fig.meta.file_name : path.basename(figPath)} — geometry decoded from canvas.fig, rendered with resvg`;

const allGroups = which => [
  { title: 'Cellular and Wi-Fi', items: byCat('signal', 'wifi').map(k => item(k, which)) },
  { title: 'Battery', items: byCat('battery').map(k => item(k, which)) },
  { title: 'Battery parts', items: byCat('battery-part').map(k => item(k, which)) },
  { title: 'Focus and time-area indicators', items: byCat('focus', 'indicator').map(k => item(k, which)) },
  { title: 'SF Symbols found outside the status bar components', note: 'Not status bar layers in the kit; candidates only', items: byCat('outside').map(k => item(k, which)) },
];
sheet('1-all-light.png', 'iOS 16 kit — status bar assets (light)', SRC + ' · 6× zoom', allGroups('light'));
sheet('2-all-dark.png', 'iOS 16 kit — status bar assets (dark)', 'Dark Mode variants where the kit has them; otherwise black fills remapped to white, alpha kept', allGroups('dark'), { bg: '#1c1c1e', fg: '#ffffff' });

const lvl = (o, label, sub) => ({ body: o.body, w: o.w, h: o.h, label, sub });
// h: draw at this height (pt) so current glyphs compare at the kit glyph's height
const cur = (o, label, sub, h = o.vb[3]) => { const k = h / o.vb[3]; return { body: `<g transform="scale(${k}) translate(${-o.vb[0]} ${-o.vb[1]})">${o.body}</g>`, w: o.vb[2] * k, h, label, sub }; };
sheet('3-signal-levels.png', 'Signal strength levels', 'Kit has full strength only; levels compose its separate bar/arc paths. Unlit opacity from the module, not the kit.', [
  { title: 'Kit cellular (839:7150)', items: [0, 1, 2, 3, 4].map(b => lvl(signalLevel(b), `${b} of 4`, b === 4 ? 'kit variant' : 'composed')) },
  { title: 'Current iOS-Sb cellular (PxVectors)', items: [0, 1, 2, 3, 4].map(b => cur(current.signal(b), `${b} of 4`, '', 12)) },
  { title: 'Kit Wi-Fi (839:7147–7149)', items: [0, 1, 2, 3].map(b => lvl(wifiLevel(b), `${b} of 3`, b === 3 ? 'kit variant' : 'composed')) },
  { title: 'Current iOS-Sb Wi-Fi (IosGlyphs)', items: [0, 1, 2, 3].map(b => cur(current.wifi(b), `${b} of 3`, '', 11.8333)) },
  { title: 'On dark', bg: '#1c1c1e', fg: '#ffffff', items: [...[1, 2, 3, 4].map(b => lvl(signalLevel(b, '#ffffff'), `cell ${b}/4`)), ...[1, 2, 3].map(b => lvl(wifiLevel(b, '#ffffff'), `wifi ${b}/3`))], cols: 7, cellW: 160 },
], { zoom: 8 });
sheet('4-battery.png', 'Battery and charging', 'All battery variants in the kit, light and dark, plus their parts', [
  { title: 'Light', items: byCat('battery').map(k => item(k, 'light')), zoom: 8, cols: 5 },
  { title: 'Dark', bg: '#1c1c1e', fg: '#ffffff', items: byCat('battery').map(k => item(k, 'dark')), zoom: 8, cols: 5 },
  { title: 'Parts', items: byCat('battery-part').map(k => item(k, 'light')), zoom: 8, cols: 5 },
], { zoom: 8, cols: 5 });
sheet('5-additional.png', 'Additional status bar symbols', 'Focus, call/navigation/recording pills, SharePlay, back-to-app; and SF Symbols from elsewhere in the kit', [
  { title: 'In the kit status bar components', items: byCat('focus', 'indicator').map(k => item(k)), cols: 5, zoom: 6 },
  { title: 'Outside the status bar components', note: 'Candidates: moon.fill for Do Not Disturb, the arrow glyph for location', items: byCat('outside').map(k => item(k)), cols: 5, zoom: 6 },
], { cols: 5 });
sheet('6-compare-current.png', 'Kit vs current iOS-Sb glyphs', 'Current glyphs scaled to the kit glyph height, then both × 8. Kit first, current module second.', [
  { title: 'Cellular', items: [item('cellular-signal-4', 'light', 'kit'), cur(current.signal(4), 'iOS-Sb', 'scaled to 12 pt high', 12)], cols: 2 },
  { title: 'Wi-Fi', items: [item('wifi-3', 'light', 'kit'), cur(current.wifi(3), 'iOS-Sb', 'scaled to 11.83 pt high', 11.8333)], cols: 2 },
  { title: 'Battery 100% / 70% / charging', items: [item('battery-100', 'light', 'kit 100%'), cur(current.battery({ level: 100 }), 'iOS-Sb 100%', 'scaled to 13 pt high', 13), item('battery-70', 'light', 'kit 70%'), cur(current.battery({ level: 70 }), 'iOS-Sb 70%', 'scaled to 13 pt high', 13), item('battery-70-charging', 'light', 'kit charging'), cur(current.battery({ level: 70, charging: true, fill: '#34c759' }), 'iOS-Sb charging', 'scaled to 13 pt high', 13)], cols: 6, cellW: 260 },
  { title: 'Airplane mode', note: 'No airplane glyph exists in the kit; current module glyph shown alone', items: [cur(current.airplane(), 'iOS-Sb', 'scaled to 12 pt high', 12)], cols: 2 },
], { zoom: 8, cols: 6, });
sheet('0-context.png', 'Kit status bars (context)', 'Whole StatusBar components as composed in the kit', CONTEXT.map(([k]) => ({ title: k, items: [item(k)], cols: 1, zoom: 3, ...(/dark/.test(k) ? { bg: '#1c1c1e', fg: '#ffffff' } : {}) })), { cols: 1 });
const core = ['cellular-signal-4', 'wifi-3', 'battery-100', 'battery-70-charging', 'battery-percentage-charging', 'focus-sleep-bed', 'moon-fill', 'location-arrow-glyph'];
sheet('7-actual-size.png', 'Realistic pixel sizes', 'Unscaled renders: 1 pt = 2.625 px (420 dpi) and 3 px (480 dpi). View this image at 100%.', [
  { title: '2.625×, light', items: core.map(k => ({ ...item(k), label: k, sub: '' })), zoom: 2.625, cellW: 200, cols: 8 },
  { title: '3×, light', items: core.map(k => ({ ...item(k), label: k, sub: '' })), zoom: 3, cellW: 200, cols: 8 },
  { title: '2.625×, dark', bg: '#1c1c1e', fg: '#ffffff', items: core.map(k => ({ ...item(k, 'dark'), label: k, sub: '' })), zoom: 2.625, cellW: 200, cols: 8 },
  { title: '3×, dark', bg: '#1c1c1e', fg: '#ffffff', items: core.map(k => ({ ...item(k, 'dark'), label: k, sub: '' })), zoom: 3, cellW: 200, cols: 8 },
], { cols: 8 });

W(path.join(outDir, 'manifest.json'), JSON.stringify(manifest, null, 2));
console.log(`wrote ${manifest.assets.length} assets, ${manifest.context.length} context bars, ${manifest.derived.length} derived levels to ${outDir}`);
const warned = manifest.assets.filter(a => a.warnings.length);
for (const a of warned) console.log('warn', a.key, a.warnings.join('; '));
