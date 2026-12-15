# iOS 16 status bar icons from the Figma kit: extraction report

This report covers Phases 1–3 (decode, discover, catalogue) for *iOS 16 UI Kit for Figma (Community)* by Joey Banks. No module code has changed. The icon replacements wait for approval, and so does the licensing decision below.

- **Source file:** ZIP (161 entries) holding `canvas.fig`, `meta.json`, `thumbnail.png` and `images/` (157 files). Exported 2026-12-12.
- **Container:** `fig-kiwi`, version 101. The schema chunk is raw deflate (31 KB) and the message chunk is zstd (1.2 MB).
- **Decoded:** 8,268 nodes, 2,399 geometry blobs and 12 pages. 621 nodes are components (Figma's `SYMBOL` type).
- **Tooling:** [`tools/figma-extract`](../tools/figma-extract/README.md). Running it writes the catalogue to the git-ignored `ios16-catalog/` folder.

## 1. Decoder choice

| Candidate | Verdict |
| --- | --- |
| [figma/kiwi](https://github.com/figma/kiwi) | Used, through its JS package `kiwi-schema` 0.5.0 (MIT, evanw/kiwi). The `.fig` file carries its own schema, so `decodeBinarySchema` + `compileSchema` decode the message without any hand-written field layout. |
| [OpenFig-org/openfig-core](https://github.com/OpenFig-org/openfig-core) | Reviewed, not a dependency. Its loader stands on the same three packages (`kiwi-schema`, `fzstd`, `fflate`) and needs a TypeScript build. I used its `vector.ts` to confirm the geometry command encoding: 0 close, 1 move, 2 line, 4 cubic, float32 LE. |
| [itharea/figma-to-ui](https://github.com/itharea/figma-to-ui) | Reviewed, not used. It is a broader design-to-code harness (MIT) on the same `kiwi-schema` base. Its IR adds nothing for vector extraction. |

npm was reachable, so the dependencies are pinned in `package.json`/`package-lock.json`. The decoder itself is about 60 lines (`fig.js`).

### Why nothing is approximated

Figma stores the geometry it renders: per-node `fillGeometry` and `strokeGeometry`, the final shape of each boolean operation, and shaped glyph outlines for text (`derivedTextData.glyphs`). The renderer reads those blobs and nothing else. Two consequences:

- SF Symbols that the kit places as text (private-use characters such as U+10066A) still come out as real vectors.
- The output does not depend on how faithfully my code re-implements boolean operations or text layout.

Rendering checks: the whole `StatusBar` component came out identical to the kit's own composition ("9:41", notch, signal, Wi-Fi, battery). Two Figma rendering rules had to be reproduced:

- **Frame clips** use the frame's own rounded geometry. The percentage battery needs this.
- **Inside and outside strokes** are cached as a centred stroke at twice the weight, which Figma clips against the shape when drawing. The plain battery outline is a 1 pt inside stroke.

The manifest records both clips on the flattened layers (`clipTo`, `subtract`), so generated code can reproduce them with `Path.op`.

## 2. Inventory

Node IDs are `sessionID:localID` as Figma stores them. Sizes are in points (1 pt = 1 dp).

### Successfully extracted: status bar components

| Asset | Node | Size | Notes |
| --- | --- | --- | --- |
| Cellular signal, 4 bars | `839:7150` | 18×12 | Full strength only. The four bars are four separate geometry entries, so levels can be composed without redrawing. Dark variant `839:7262` has identical geometry. |
| Wi-Fi, 3 bars | `839:7146` | 17×11.83 | Boolean XOR result. The three arcs are also separate vectors (`839:7147`, `839:7148`, `839:7149`), which gives levels. Dark `839:7258` has identical geometry. |
| Battery 100% / 70% | `1015:6210` / `1016:5794` | 27.4×13 | Body 25×13 with a 4 pt radius and a 1 pt *inside* stroke at 35%. Fill 21×9 (100%) or 15×9 (70%) with a 2 pt radius at (2, 2). Terminal 1.4×4.22 at x = 26 at 40%. Dark variants `1015:6219` and `1092:5685` differ in paint, plus at most 0.055 pt on the outline. |
| Battery charging 70% | `1092:5700` | 27.4×13 | Outline and green fill (#34C759) have the bolt cut out (Subtract). On top sits a white `bolt.fill`, 8.38×13. Dark variant `1093:5677` has the same cut geometry; its terminal is a differently built path at 35%. |
| Battery percentage + charging | `1408:15978` | 27.4×13 | White SF Pro digits "80" and a small bolt (4.84×7.51) on a solid capsule: #1C1C1E in light, green in dark (`1408:15989`). |
| Battery parts | `1015:6211`, `1015:6212`, `1015:6213`, `1016:5797`, `1707:15984`, `1092:5701`, `1092:5704` | – | Outline, terminal, fills and the bolt-cut shapes, extracted separately. |
| `bolt.fill` (2 sizes) | `1092:5708`, `1408:15982` | 8.38×13, 4.84×7.51 | SF Symbol outline. |
| Sleep Focus `bed.double.fill` | `1180:12735` | 16.52×11.18 | Inside `StatusBar-time / Type=Focus` (`1180:12692`). This is the only Focus glyph in the status bar components. |
| Time pills: green / blue / orange | `839:7101` / `839:7103` / `839:7105` | 66×24 | The kit uses blue for "Navigation", orange for "Recording" and green behind SharePlay. Dark variants have identical geometry. |
| SharePlay | `839:7201` | 27×20 | SF Symbol in two parts; the arcs are at 80% opacity. |
| Back to app | `1016:5873` | 48×13 | `arrowtriangle.left.fill` (`1016:5871`, 7×7) plus "Search" in SF Pro. |

### Successfully extracted: SF Symbols elsewhere in the kit (candidates only)

| Asset | Node | Found in | Possible use |
| --- | --- | --- | --- |
| `moon.fill` | `1160:8127` | Lock Screen Focus button, 14.45 pt | Do Not Disturb |
| Arrow glyph U+1002D2 | `5:17` (text, hidden) | Kit page header icon | Location. The file does not name the symbol; it is a filled navigation arrow. |
| `phone.fill`, `airplayvideo`, `lock.fill` | `140:11586`, `221:5379`, `302:5656` | Call notification, video player, Safari URL bar | None. They are not the iOS status bar symbols for calls, mirroring or orientation lock, so I don't recommend them. |

### Found, but extraction is incomplete or not usable as-is

| Item | Reason |
| --- | --- |
| Battery percentage, not charging (`1408:15962`) | The master stores black "80" text on a black fill, with both paints solid black and normal blend. It extracts faithfully but shows as a solid bar. The knock-out iOS displays is not in the master. Its flattened layers in the manifest also omit the rounded clip (warned). |
| Signal levels 0–3 and Wi-Fi levels 0–2 | These are not kit variants. `derived/` composes them from the kit's own bar and arc paths; the unlit opacity (0.25 and 0.3) comes from the module, not the kit. |
| Battery levels other than 100% and 70% | Not in the kit. At runtime they would be the 21×9 fill clipped to the level, which is what the module does today. |
| Low battery and Low Power Mode colours | Not in the kit. The module's own colours stay. |

### Absent from the kit

Dual SIM signal; airplane mode; VPN; Bluetooth; alarm; Do Not Disturb inside the status bar (only `moon.fill` on the Lock Screen); Focus modes other than Sleep; portrait orientation lock; headphones; Personal Hotspot glyph; screen mirroring; screen recording glyph (only the orange pill); LTE / 4G / 5G / 5G+ / E / H / SOS text; location inside the status bar; call glyph inside the status bar (only the coloured pill).

The search was a full sweep, not a name match. It covered every private-use glyph (29 unique) and every vector or boolean node up to 34 pt (201 unique geometries). It also included a text search for network-type strings: the only hits were the alphabet index letters "E" and "H".

### Comparison with the current iOS-Sb glyphs (sheet 6)

- **Cellular:** the kit's bars are wider (3 pt bars with 2 pt gaps) and their ends are rounder than `PxVectors`'.
- **Wi-Fi:** at equal height the kit fan is about 5% wider than the module's own drawing (17 vs 16.2 pt), with thicker arcs and a larger base wedge.
- **Battery:** the shapes are very close. The kit body is 25×13 with a 4 pt radius and a 1 pt stroke at 35% (the module: 40%). Its fill has a 2 pt radius with a 1 pt gap to the stroke, and its terminal is a separate half-capsule with a 1 pt gap. The main difference is charging: the kit cuts the bolt out of both outline and fill and draws it white, where the module (Iconify) draws a tinted bolt with a knock-out rim.
- **Airplane:** no kit equivalent; the current glyph stays.

## 3. Licensing findings

1. **No licence statement in the file.** The FAQ only says the kit is independent and not affiliated with Apple. Figma's help centre says [free Community files are published under CC BY 4.0](https://help.figma.com/hc/en-us/articles/360042296374-Figma-Community-copyright-and-licensing), and creators may add licences on top of that ([Community terms](https://www.figma.com/legal/community-terms/)). The licence on the kit's Community page itself has not been checked (figma.com is outside this session's network). Please confirm it there.
2. **Kit-drawn shapes** (signal bars, Wi-Fi arcs, battery outline, terminal and fills). If CC BY 4.0 applies, these may be redistributed and adapted with attribution to Joey Banks. CC BY 4.0 is one-way compatible with GPL-3.0, so NOTICE.md would need an attribution entry. Separately, they reproduce Apple's UI appearance. The project already accepts that, and NOTICE.md already carries the trademark note.
3. **SF Symbols and SF Pro outlines** (`bolt.fill`, `bed.double.fill`, `moon.fill`, the arrow glyph, SharePlay, `arrowtriangle.left.fill`, and the digits in the pills and percentage battery). These are Apple's artwork. The kit's CC BY licence cannot relicense them. Apple's terms treat SF Symbols as system-provided images for apps on Apple platforms, and the SF fonts licence limits use to Apple-platform UI mock-ups ([developer forum discussion](https://developer.apple.com/forums/thread/757407); [Apple fonts](https://developer.apple.com/fonts/)). Using them in an Android SystemUI module and publishing them in a public GPL repository is outside those terms. **Redistribution rights for these remain uncertain to negative.** The extraction output is therefore git-ignored, and none of these is proposed for the public module without your explicit decision.

## 4. Proposed implementation (Phase 4, awaiting approval)

Scope follows the licensing split: kit-drawn shapes first, SF Symbol items only if you approve them.

1. **Generated vector constants.** Add a `--emit-java` step that writes `KitVectors.java` from `manifest.json`, mirroring `PxVectors`. It would hold path strings in kit point coordinates plus opacities, with a header that records node IDs and attribution. Paths are parsed once in static initialisers through the existing `SvgPath`, which already handles `M L H V C S Q T Z`. Nothing is parsed while drawing.
2. **`IosGlyphs`, cellular.** Swap `PxVectors.SIGNAL_BARS` for the kit's four bars. Keep the left-to-right ordering, `signalWidth()` and the unlit alpha 0.25, so `IosCluster` sizing, scaling and the 0.1-step offsets still work. The `Path[]` arrays stay preallocated.
3. **`IosGlyphs`, Wi-Fi.** Replace `wifiOuter`, `wifiInner` and `wifiBase` with the kit arcs. Keep the alpha 0.3 for unlit arcs and the no-internet "!" logic.
4. **`IosGlyphs`, battery.**
   - Kit body (25×13, radius 4) as a 1 pt inside stroke at 0.35, and the terminal at 0.4.
   - Level fill inside the kit's 21×9 area at (2, 2) with a 2 pt radius, clipped to the level as today.
   - The current state colours (charging, power saving, low) and the existing `saveLayer` knock-out are unchanged.
   - Bolt: keep Iconify's unless you approve `bolt.fill`. With approval, switch to the kit's style: cut the bolt from outline and fill with the existing CLEAR stroke, then draw it in the fill's contrast colour.
5. **Native Samsung icons (optional).**
   - `moon.fill` for Do Not Disturb and the arrow glyph for location are the only candidates, and both are SF Symbols, so they depend on point 3 of the licensing section.
   - If approved: one hook on `StatusBarIconView`'s icon update, limited to an allow-list of slots verified on the S25. It would swap in a cached tint-aware `Drawable` and leave visibility, order and lifecycle untouched. The Samsung drawable comes back when the module is disabled.
   - Bluetooth, alarm, hotspot, VPN, headphones and the rest stay Samsung's, since the kit has no glyph for them. Camera and microphone privacy dots are not touched.
6. **No other changes.** Preferences, preference keys, `PreviewBar` (it already draws through `IosCluster`), notification and music features, build files and signing stay as they are.
7. **Verification.** Run the unit tests, including a new `KitVectors` parse and bar-count test, and `assembleDebug`, then compare the preview against sheet 6.

## 5. Decisions needed

1. Approve or reject each kit-drawn replacement: cellular, Wi-Fi, battery outline and fill.
2. Licensing: confirm the kit's Community-page licence, and choose whether SF Symbol outlines (bolt, moon, arrow) may ship in this public repository.
3. Signal and Wi-Fi levels: keep the module's unlit opacities (0.25 and 0.3) or pick others. The kit does not define them.
