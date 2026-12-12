# Figma status bar extraction

Pulls the iOS 16 status bar vectors out of a Figma `.fig` export without opening Figma. It writes SVGs, PNG previews, contact sheets and a manifest so the icons can be reviewed before any of them goes into the module.

```bash
cd tools/figma-extract
npm ci
node extract.js "/path/to/iOS 16 UI Kit for Figma (Community).fig" ../../ios16-catalog
```

The output folder `ios16-catalog/` is git-ignored on purpose. It holds the kit's vectors and Apple SF Symbol outlines, and those must not be committed until the licensing questions in [docs/ios16-figma-extraction.md](../../docs/ios16-figma-extraction.md) are settled.

## How it works

1. **`fig.js`** unzips the export (`canvas.fig`, `meta.json`, `images/`). It checks the `fig-kiwi` prelude and splits the container into chunks: chunk 0 is the kiwi schema (raw deflate) and chunk 1 is the message (zstd). The file's own schema is compiled with `kiwi-schema` (the JS package of evanw/kiwi, which figma/kiwi mirrors), so field layouts never need hard-coding. Finally it builds the node tree from `guid` and `parentIndex`.
2. **`render.js`** turns any node into SVG using only geometry that Figma cached in the file:
   - `fillGeometry` and `strokeGeometry` command blobs (`0` close, `1` move, `2` line, `3` quad, `4` cubic, float32 LE)
   - the cached result of each boolean operation
   - shaped glyph outlines from `derivedTextData.glyphs`, which covers SF Pro digits and SF Symbols private-use characters

   It applies the 2×3 transforms, node and paint opacity, winding rules, masks, frame clipping (with the frame's own rounded geometry), instance overrides and dark-mode variants. It also outputs flattened layers (absolute path data with alpha) for code generation.
3. **`extract.js`** holds the curated asset list. It came from surveying every SF private-use glyph and every vector or boolean node up to 34 pt, deduplicated by geometry. The script renders each asset and writes the sheets and `manifest.json`.
4. **`current.js`** ports the glyphs the module draws today to SVG, for the comparison sheets. The signal and airplane path strings are read straight from `PxVectors.java`.

## Output

| Path | Contents |
| --- | --- |
| `assets/<key>/<key>.svg` | Original colours and opacity; `.dark.svg` when the kit has a Dark Mode variant |
| `assets/<key>/*.black@16x.png`, `*.white-on-dark@16x.png` | Enlarged previews (monochrome, alpha kept; semantic colours kept for charging and the time pills) |
| `assets/<key>/*@1x / @2.625x / @3x.png` | Realistic sizes (1 pt = 1 dp) |
| `derived/` | Signal and Wi-Fi levels composed from the kit's separate bar and arc paths |
| `context/` | Whole kit StatusBar components |
| `sheets/0-7*.png` | Contact sheets |
| `manifest.json` | Node IDs, source paths, sizes, variants, origin (kit-drawn or SF Symbol), dark-variant geometry check, warnings, flattened layers |
