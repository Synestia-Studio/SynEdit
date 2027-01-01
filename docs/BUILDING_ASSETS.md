# Building assets for SynEdit

A good path combines a terrain-aware route with consistent, hand-built details. Build small pieces that can be placed and rotated independently. The generator should choose pieces using slope, available space, water depth and the selected style.

This guide describes a proposed asset format. SynEdit 0.6.3 does not load custom path schematics yet. You can prepare and share the files now for the next implementation.

## What to build

| Piece | Suggested size | Notes |
| --- | --- | --- |
| Lamp | 1–3 blocks wide | Include the base and light. Mark the ground attachment point. |
| Bush or flower cluster | 1–3 blocks wide | Make several variations, with a clear ground anchor. |
| Rock or planter | 2–4 blocks wide | Keep the footprint compact. |
| Bridge deck | 4–8 blocks long | Build one repeatable straight section with identical cross sections at both ends. |
| Bridge entrance | 3–6 blocks long | Make one shore approach and a separate exit if the design is asymmetric. |
| Bridge support | As needed | Build a vertical pier or a short stackable section with matching ends. |
| Bridge rail | 2–4 blocks long | Make a repeatable rail section and a corner or end post if needed. |
| Slope transition | 3–6 blocks long | Use aligned stairs and slabs, with level connections at both ends. |

For a bridge, one repeatable deck section is enough for the straight middle. A complete kit also benefits from entrances, supports and rails. Build separate curved or turning pieces only if you want deliberately designed turns. The generator can repeat sections to fit a span; it cannot stretch a schematic without distorting blocks.

## Export from WorldEdit or FAWE

Use Sponge schematic files with the .schem extension. Build in a vanilla-block test world with the piece pointing south (+Z). Use a WorldEdit selection around just the piece, including its foundations and any deliberate empty space. Stand at the chosen anchor block position before copying. Use the same anchor convention for every piece in a kit.

```text
//wand
//copy
//schem save syn_bridge_deck_01
```

Select the two corners with the wand before running the copy command. WorldEdit stores the copy origin relative to your position. Record the anchor coordinates and selection minimum separately so the importer can verify them. The exact save syntax may vary by WorldEdit version, so check `//help schem save` if needed.

Send the .schem files, a screenshot of each piece and a small text or YAML manifest. For example, the following is a proposed manifest, not an installed configuration format.

```yaml
id: rustic_bridge_deck_01
type: bridge_deck
file: syn_bridge_deck_01.schem
forward: south
size: [7, 4, 6]       # X, Y, Z in blocks
anchor: [3, 1, 0]    # relative to selection minimum
entry: [3, 1, 0]
exit: [3, 1, 5]
walkable_width: 5
repeat_axis: z
repeatable: true
air: ignore
```

Define connector coordinates as deck block positions relative to the selection minimum. Use the same deck height and width at each connector. Include a note if air must clear terrain, if a section needs support below it, or if any blocks should never be overwritten. For repeating pieces, check two copies end to end for seams. Avoid entities and custom mod blocks in the first kit. Directional block states must be rotated with the piece.

Start with one lamp, two vegetation clusters, one bridge deck, two approaches and one support. Include a screenshot showing the deck repeated three times. This gives us a small kit to validate before creating many styles.
