// SVG ports of the glyphs iOS-Sb draws today, for side-by-side comparison only.
// Numbers are copied from core/PxVectors.java and core/IosGlyphs.java; each function returns
// an SVG body plus the viewBox that matches the bounds the Java code crops to.
'use strict';
const fs = require('fs');
const path = require('path');

const CORE = path.join(__dirname, '../../app/src/main/java/dev/cybr47/iossb/core');

// Read the concatenated Java string constant so the port cannot drift from the source.
function javaString(file, name) {
  const src = fs.readFileSync(path.join(CORE, file), 'utf8');
  const m = src.match(new RegExp(`static final String ${name} = ([\\s\\S]*?);\\n`));
  if (!m) throw new Error(`${name} not found in ${file}`);
  return [...m[1].matchAll(/"([^"]*)"/g)].map(x => x[1]).join('');
}

const rr = (l, t, r, b, rad, ccw) => {
  // Android addRoundRect; direction only matters for even-odd here, so it is ignored.
  return `M${l + rad} ${t}H${r - rad}A${rad} ${rad} 0 0 1 ${r} ${t + rad}V${b - rad}A${rad} ${rad} 0 0 1 ${r - rad} ${b}` +
    `H${l + rad}A${rad} ${rad} 0 0 1 ${l} ${b - rad}V${t + rad}A${rad} ${rad} 0 0 1 ${l + rad} ${t}Z`;
};

function signal(bars = 4, color = '#000') {
  const d = javaString('PxVectors.java', 'SIGNAL_BARS');
  const sub = d.split(/(?=M)/); // four subpaths, written right-to-left in the source
  const order = sub.map(s => ({ s, x: parseFloat(s.slice(1)) })).sort((a, b) => a.x - b.x);
  const body = order.map((o, i) => `<path d="${o.s}" fill="${color}" fill-opacity="${i < bars ? 1 : 0.25}"/>`).join('');
  // matrix: scale(1.10677,1.04167) then translate(-0.5,-3.1); bounds of the bars after that
  const x0 = 2.16 * 1.10677 - 0.5, x1 = 17.398 * 1.10677 - 0.5, y0 = 3.974 * 1.04167 - 3.1, y1 = 16.026 * 1.04167 - 3.1;
  return { body: `<g transform="translate(-0.5 -3.1) scale(1.10677 1.04167)">${body}</g>`, vb: [x0, y0, x1 - x0, y1 - y0] };
}

function airplane(color = '#000') {
  const d = javaString('PxVectors.java', 'AIRPLANE');
  const x0 = 4.266 * .64 - 1, x1 = 29.066 * .64 - 1, y0 = 6.015 * .64 - 3.6, y1 = 27.985 * .64 - 3.6;
  return { body: `<g transform="translate(-1 -3.6) scale(.64)"><path d="${d}" fill="${color}"/></g>`, vb: [x0, y0, x1 - x0, y1 - y0] };
}

function wifi(bars = 3, color = '#000') {
  const outer = 'M.15 3.1C4.25 -.95 11.17 -.95 15.28 3.1Q15.57 3.42 15.24 3.77L14.17 4.85Q13.91 5.12 13.55 4.82C10.46 1.88 4.99 1.88 1.88 4.82Q1.55 5.13 1.25 4.81L.16 3.73Q-.15 3.4 .15 3.1Z';
  const inner = 'M2.99 5.92C5.45 3.71 9.99 3.71 12.44 5.92Q12.71 6.18 12.44 6.47L11.27 7.64Q11.01 7.89 10.7 7.63C9.16 6.41 6.28 6.41 4.73 7.63Q4.43 7.89 4.16 7.64L2.99 6.47Q2.72 6.18 2.99 5.92Z';
  const base = 'M5.85 8.78Q7.72 7.2 9.59 8.78Q9.9 9.04 9.58 9.35L8.02 10.96Q7.71 11.26 7.42 10.96L5.86 9.35Q5.53 9.04 5.85 8.78Z';
  const parts = [outer, inner, base];
  const body = parts.map((d, i) => `<path d="${d}" fill="${color}" fill-opacity="${bars >= parts.length - i ? 1 : 0.3}"/>`).join('');
  return { body, vb: [0, 0, 15.45, 11.3] };
}

function battery({ level = 100, charging = false, fill = null } = {}, color = '#000') {
  const frame = rr(.97, .78, 21.03, 11.22, 2.82) + rr(2, 1.75, 20, 10.25, 2) + 'M21.82 7.59C23.43 7.11 23.43 4.89 21.82 4.41L21.82 7.59Z';
  const L = 2.87, T = 2.63, R = 19.13, B = 9.37;
  const right = level >= 95 ? R : L + (R - L) * level / 100;
  const w = Math.max(right, L + .6) - L, rad = Math.min(1.45, w / 2);
  const bolt = 'M10.39 6.94L7.95 6.94Q7.30 6.86 7.70 6.29L11.98 1.28C12.34 .91 13.07 1.16 12.71 2.02L11.53 5.06L13.97 5.06Q14.62 5.14 14.21 5.71L9.94 10.72C9.58 11.09 8.84 10.84 9.21 9.98L10.39 6.94Z';
  let body = `<path d="${frame}" fill="${color}" fill-opacity=".4" fill-rule="evenodd"/>` +
    (level > 0 ? `<path d="${rr(L, T, L + w, B, rad)}" fill="${fill || color}"/>` : '');
  if (charging) {
    const mid = 'cur_bolt_' + Math.random().toString(36).slice(2, 8);
    body = `<mask id="${mid}" maskUnits="userSpaceOnUse" x="0" y="0" width="30" height="20"><rect width="30" height="20" fill="#fff"/>` +
      `<path d="${bolt}" fill="none" stroke="#000" stroke-width="1.4" stroke-linejoin="round"/></mask><g mask="url(#${mid})">${body}</g>` +
      `<path d="${bolt}" fill="${color}"/>`;
  }
  return { body, vb: [.97, .78, 23.03 - .97, 11.22 - .78] };
}

module.exports = { signal, wifi, battery, airplane, javaString };
