'use strict';
// Compose Figma kiwi nodes into SVG using the geometry Figma itself cached in the file
// (fillGeometry / strokeGeometry blobs, boolean-operation results, shaped text glyphs).
// Nothing is redrawn: every path comes from a commandsBlob.
module.exports = function makeRenderer(fig) {
const { doc, N, kids, id } = fig;

const blobCache = new Map();
let uid = 0; // ids stay unique when several renders share one SVG document
function blob(i) {
  if (!blobCache.has(i)) blobCache.set(i, fig.blob(i));
  return blobCache.get(i);
}
const r = v => +v.toFixed(4);
// commands: 0 close, 1 moveTo, 2 lineTo, 3 quadTo, 4 cubicTo (float32 LE)
function blobToCmds(i) {
  const b = blob(i), out = []; let o = 0;
  while (o < b.length) {
    const c = b[o++];
    const f = k => { const a = []; for (let j = 0; j < k; j++) { a.push(b.readFloatLE(o)); o += 4; } return a; };
    if (c === 0) out.push(['Z']);
    else if (c === 1) out.push(['M', ...f(2)]);
    else if (c === 2) out.push(['L', ...f(2)]);
    else if (c === 3) out.push(['Q', ...f(4)]);
    else if (c === 4) out.push(['C', ...f(6)]);
    else throw new Error('unknown path command ' + c + ' in blob ' + i);
  }
  // a leading close (seen in glyph blobs) is a no-op
  while (out.length && out[0][0] === 'Z') out.shift();
  return out;
}
const cmdsToD = (cmds, m) => cmds.map(([c, ...p]) => {
  if (m) for (let k = 0; k < p.length; k += 2) { const x = p[k], y = p[k + 1]; p[k] = m[0] * x + m[2] * y + m[4]; p[k + 1] = m[1] * x + m[3] * y + m[5]; }
  return c + p.map(r).join(' ');
}).join('');

const mat = t => t ? [t.m00, t.m10, t.m01, t.m11, t.m02, t.m12] : [1, 0, 0, 1, 0, 0];
const mul = (a, b) => [a[0] * b[0] + a[2] * b[1], a[1] * b[0] + a[3] * b[1], a[0] * b[2] + a[2] * b[3], a[1] * b[2] + a[3] * b[3], a[0] * b[4] + a[2] * b[5] + a[4], a[1] * b[4] + a[3] * b[5] + a[5]];
const isId = m => m.every((v, i) => Math.abs(v - [1, 0, 0, 1, 0, 0][i]) < 1e-9);

function paintOf(p, warn) {
  if (!p || p.visible === false) return null;
  if (p.type !== 'SOLID') { warn.push('non-solid paint ' + p.type); return null; }
  const c = p.color, a = (c.a ?? 1) * (p.opacity ?? 1);
  const hex = '#' + [c.r, c.g, c.b].map(v => Math.round(v * 255).toString(16).padStart(2, '0')).join('');
  return { hex, a: r(a) };
}

// Render a node. ctx: {warn:[], layers:[] (flattened, absolute), recolor?:hex, noRootTransform}
function render(n, ctx, parentM, isRoot, overrides) {
  if (!n || (n.visible === false && !isRoot)) return '';
  const ov = overrides && overrides.get(id(n.guid));
  if (ov && ov.visible === false) return '';
  const local = isRoot ? [1, 0, 0, 1, 0, 0] : mat(n.transform);
  const M = mul(parentM, local);
  const op = (ov && ov.opacity != null ? ov.opacity : n.opacity) ?? 1;
  const opAcc = (ctx.opStack || 1) * op;
  let inner = '';
  const fillPaints = (ov && ov.fillPaints) || n.fillPaints || [];
  const emit = (geom, paints, kind) => {
    for (const g of geom || []) {
      const cmds = blobToCmds(g.commandsBlob);
      for (const p of paints) {
        const pp = paintOf(p, ctx.warn); if (!pp) continue;
        const fill = ctx.recolor || (ctx.recolorMap && ctx.recolorMap[pp.hex]) || pp.hex;
        const rule = g.windingRule === 'ODD' ? 'evenodd' : 'nonzero';
        inner += `<path d="${cmdsToD(cmds)}" fill="${fill}"${pp.a < 1 ? ` fill-opacity="${pp.a}"` : ''}${rule === 'evenodd' ? ' fill-rule="evenodd"' : ''}/>`;
        ctx.layers.push({ node: id(n.guid), name: n.name, kind, d: cmdsToD(cmds, M), fillRule: rule, color: pp.hex, alpha: r(pp.a * opAcc) });
      }
    }
  };
  if (n.type === 'TEXT') {
    const g = n.derivedTextData && n.derivedTextData.glyphs || [];
    for (const gl of g) {
      if (gl.commandsBlob == null) continue;
      const s = gl.fontSize; const gm = [s, 0, 0, -s, gl.position.x, gl.position.y];
      const cmds = blobToCmds(gl.commandsBlob);
      for (const p of fillPaints) {
        const pp = paintOf(p, ctx.warn); if (!pp) continue;
        inner += `<path d="${cmdsToD(cmds.map(c => c.slice()), gm)}" fill="${ctx.recolor || (ctx.recolorMap && ctx.recolorMap[pp.hex]) || pp.hex}"${pp.a < 1 ? ` fill-opacity="${pp.a}"` : ''}/>`;
        ctx.layers.push({ node: id(n.guid), name: n.name, kind: 'glyph', d: cmdsToD(cmds.map(c => c.slice()), mul(M, gm)), fillRule: 'nonzero', color: pp.hex, alpha: r(pp.a * opAcc) });
      }
    }
  } else {
    const leaf = n.type === 'VECTOR' || n.type === 'BOOLEAN_OPERATION' || /RECTANGLE|ELLIPSE|STAR|LINE|REGULAR_POLYGON/.test(n.type);
    emit(n.fillGeometry, fillPaints, 'fill');
    // Figma caches INSIDE/OUTSIDE strokes as a centred stroke of twice the weight and clips it
    // against the node's own shape when drawing, so do the same here.
    const align = n.strokeAlign || 'CENTER';
    if (n.strokeGeometry && n.strokeGeometry.length && align !== 'CENTER' && n.fillGeometry && n.fillGeometry.length) {
      const shape = n.fillGeometry.map(g => ({ d: cmdsToD(blobToCmds(g.commandsBlob)), rule: g.windingRule === 'ODD' ? 'evenodd' : 'nonzero' }));
      const cid = 's' + id(n.guid).replace(':', '_') + '_' + (++uid);
      const before = inner, nLayers = ctx.layers.length; inner = '';
      emit(n.strokeGeometry, n.strokePaints || [], 'stroke');
      const strokes = inner; inner = before;
      if (align === 'INSIDE') {
        inner += `<clipPath id="${cid}">${shape.map(x => `<path d="${x.d}" clip-rule="${x.rule}"/>`).join('')}</clipPath><g clip-path="url(#${cid})">${strokes}</g>`;
      } else {
        inner += `<mask id="${cid}" maskUnits="userSpaceOnUse" x="-1000" y="-1000" width="3000" height="3000"><rect x="-1000" y="-1000" width="3000" height="3000" fill="#fff"/>${shape.map(x => `<path d="${x.d}" fill="#000" fill-rule="${x.rule}"/>`).join('')}</mask><g mask="url(#${cid})">${strokes}</g>`;
      }
      const shapeAbs = n.fillGeometry.map(g => ({ d: cmdsToD(blobToCmds(g.commandsBlob), M), rule: g.windingRule === 'ODD' ? 'evenodd' : 'nonzero' }));
      for (let i = nLayers; i < ctx.layers.length; i++) ctx.layers[i][align === 'INSIDE' ? 'clipTo' : 'subtract'] = shapeAbs;
    } else {
      emit(n.strokeGeometry, n.strokePaints || [], 'stroke');
    }
    if (!leaf) {
      let ch = kids.get(id(n.guid)) || [];
      let childM = M, childOverrides = overrides;
      if (n.type === 'INSTANCE') {
        const sym = N.get(id(n.symbolData && n.symbolData.symbolID));
        if (!sym) { ctx.warn.push('missing symbol for ' + id(n.guid)); }
        else {
          ch = kids.get(id(sym.guid)) || [];
          if (Math.abs(sym.size.x - n.size.x) > 0.01 || Math.abs(sym.size.y - n.size.y) > 0.01) ctx.warn.push(`instance ${id(n.guid)} resized from master; master geometry used unscaled`);
          childOverrides = new Map(overrides || []);
          for (const o of n.symbolData.symbolOverrides || []) {
            const path = o.guidPath && o.guidPath.guids || [];
            if (path.length === 1) childOverrides.set(id(path[0]), o);
            else ctx.warn.push('nested override ignored on ' + id(n.guid));
          }
        }
      }
      // masks: a child with mask=true masks the following siblings
      let maskId = null, body = '';
      const saved = ctx.opStack; ctx.opStack = opAcc;
      for (const c of ch) {
        if (c.mask) {
          const sub = { warn: ctx.warn, layers: [], recolor: '#fff', opStack: 1, seq: ctx.seq };
          const m = render(c, sub, [1, 0, 0, 1, 0, 0], false, childOverrides);
          maskId = 'm' + id(c.guid).replace(':', '_') + '_' + (++uid);
          body += `<mask id="${maskId}" maskUnits="userSpaceOnUse" x="-1000" y="-1000" width="3000" height="3000">${m}</mask>`;
          ctx.warn.push('mask used by ' + c.name + ' ' + id(c.guid) + ' (flattened layers are unmasked)');
          continue;
        }
        const s = render(c, ctx, M, false, childOverrides);
        body += maskId ? `<g mask="url(#${maskId})">${s}</g>` : s;
      }
      ctx.opStack = saved;
      const clips = (n.type === 'FRAME' || n.type === 'SYMBOL' || n.type === 'INSTANCE') && n.frameMaskDisabled !== true && !isRoot;
      if (clips && body) {
        const cid = 'c' + id(n.guid).replace(':', '_') + '_' + (++uid);
        const cg = (n.fillGeometry && n.fillGeometry[0]) ? `<path d="${cmdsToD(blobToCmds(n.fillGeometry[0].commandsBlob))}"/>` : `<rect width="${r(n.size.x)}" height="${r(n.size.y)}"/>`;
        if (n.cornerRadius) ctx.warn.push('rounded clip on ' + id(n.guid) + ' (flattened layers are unclipped)');
        inner += `<clipPath id="${cid}">${cg}</clipPath><g clip-path="url(#${cid})">${body}</g>`;
      } else inner += body;
    }
  }
  if (!inner) return '';
  const t = isId(local) ? '' : ` transform="matrix(${local.map(r).join(' ')})"`;
  const o = op < 1 ? ` opacity="${r(op)}"` : '';
  return (t || o) ? `<g${t}${o} data-node="${id(n.guid)}">${inner}</g>` : inner;
}

function toSvg(nodeId, opts = {}) {
  const n = N.get(nodeId); if (!n) throw new Error('no node ' + nodeId);
  const ctx = { warn: [], layers: [], recolor: opts.recolor, recolorMap: opts.recolorMap };
  const body = render(n, ctx, [1, 0, 0, 1, 0, 0], true);
  const w = r(n.size.x), h = r(n.size.y);
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}">${body}</svg>`;
  return { svg, w, h, warn: [...new Set(ctx.warn)], layers: ctx.layers, node: n };
}

return { toSvg, blobToCmds, cmdsToD, mul };
};
