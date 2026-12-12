// Loads a Figma .fig export without Figma: ZIP -> canvas.fig ("fig-kiwi" container) ->
// embedded kiwi schema (raw deflate) + message (zstd or deflate) -> node tree.
'use strict';
const fs = require('fs');
const zlib = require('zlib');
const { unzipSync } = require('fflate');
const kiwi = require('kiwi-schema');
const { decompress } = require('fzstd');

const isZstd = b => b[0] === 0x28 && b[1] === 0xb5 && b[2] === 0x2f && b[3] === 0xfd;
const inflate = b => isZstd(b) ? Buffer.from(decompress(b)) : zlib.inflateRawSync(b);
const id = g => g ? `${g.sessionID}:${g.localID}` : null;

function load(figPath) {
  let raw = fs.readFileSync(figPath), meta = null, zipNames = [];
  if (raw[0] === 0x50 && raw[1] === 0x4b) { // ZIP wrapper
    const files = unzipSync(new Uint8Array(raw));
    zipNames = Object.keys(files);
    if (!files['canvas.fig']) throw new Error('ZIP has no canvas.fig: ' + zipNames.join(', '));
    if (files['meta.json']) meta = JSON.parse(Buffer.from(files['meta.json']).toString());
    raw = Buffer.from(files['canvas.fig']);
  }
  const prelude = raw.subarray(0, 8).toString();
  if (prelude !== 'fig-kiwi') throw new Error('Not a fig-kiwi container: ' + JSON.stringify(prelude));
  const version = raw.readUInt32LE(8);
  const chunks = [];
  for (let o = 12; o < raw.length;) { const n = raw.readUInt32LE(o); chunks.push(raw.subarray(o + 4, o + 4 + n)); o += 4 + n; }
  const schema = kiwi.decodeBinarySchema(new kiwi.ByteBuffer(new Uint8Array(inflate(chunks[0]))));
  const doc = kiwi.compileSchema(schema).decodeMessage(new Uint8Array(inflate(chunks[1])));

  const N = new Map(), kids = new Map();
  for (const n of doc.nodeChanges) N.set(id(n.guid), n);
  for (const n of doc.nodeChanges) {
    const p = id(n.parentIndex && n.parentIndex.guid);
    if (!p) continue;
    if (!kids.has(p)) kids.set(p, []);
    kids.get(p).push(n);
  }
  for (const a of kids.values()) a.sort((x, y) => x.parentIndex.position < y.parentIndex.position ? -1 : 1);
  const parent = n => N.get(id(n.parentIndex && n.parentIndex.guid));
  const path = n => { const r = []; for (; n; n = parent(n)) r.unshift(n.name); return r; };
  const page = n => { for (; n; n = parent(n)) if (n.type === 'CANVAS') return n.name; return null; };
  const blob = i => Buffer.from(doc.blobs[i].bytes);
  return { doc, N, kids, id, path, page, blob, meta, version, zipNames, schema };
}
module.exports = { load };
