# SynEdit

A builder toolkit for Paper 26.1.2 and FastAsyncWorldEdit (FAWE). SynEdit adds a guide menu, architectural and terrain tools, schematic placement, and custom FAWE patterns.

## Requirements

- Paper 26.1.2
- Java 25
- FastAsyncWorldEdit 2.15.1, used as the compile-time target

Install FAWE and the SynEdit JAR in the server's `plugins/` directory, then restart. Do not install standalone WorldEdit alongside FAWE. Give builders `synedit.use` and `synedit.edit` as appropriate. Both default to operators.

## Getting started

Run `/synedit` or `/se` to open the guide. The menu provides presets and material choices. Run `/se help` for command syntax and `/se patterns` for pattern examples.

Use the FAWE wand to select a footprint for roofs or a region for scatter. For routes, look at a block and run `/se point` at each waypoint. Use `/se clear` to start over. Points are stored per player and world during the current server session.

| Command | Use |
| --- | --- |
| `/se roof gable 1 stone_bricks` | Generate a gable roof over the selection's bounding rectangle. Also supports `hip` and `flat`. |
| `/se path 5 gravel` | Paint a curved path along the terrain through the marked points. |
| `/se road 7 stone_bricks` | Grade terrain along a smoothed route and paint the road. |
| `/se bridge 5 stone_bricks` | Build a curved deck at waypoint elevations with edge rails and periodic supports. |
| `/se extrude` | Sweep the first XY slice of the FAWE clipboard along the marked route. |
| `/se scatter oak.schem 8 123` | Place a schematic across the selected area with spacing 8 and an optional seed. |
| `/se tree oak.schem` | Arm a schematic placement brush. Right-click a block with a blaze rod. |
| `/se detail 4 0.25 mossy_stone_bricks` | Arm a surface replacement brush with radius 4 and 25% chance. |
| `/se off` | Disarm the brush. |

Roof pitch is rise per horizontal block. The roof starts at the selection's minimum Y. The extrude cross-section uses the clipboard's minimum Z slice, with its X and Y coordinates relative to the clipboard origin. Block states retain their original orientation during extrusion.

Put your own `.schem` or `.schematic` files in `plugins/SynEdit/schematics/`. Use filenames containing letters, digits, underscores or hyphens. The tree and scatter menus discover files automatically. Placement uses the schematic's saved origin at the block above the clicked or detected surface. Air in the schematic is skipped.

Edits use FAWE edit sessions and are recorded for `//undo` and `//redo` when FAWE history is enabled. Large edits can hit the configured limits in `config.yml`. If an operation stops after making changes, undo the partial edit before retrying.

## Patterns

Use these directly in FAWE pattern arguments.

```text
//set #secheck[stone][andesite][4]
//set #secheck3d[stone][granite][2]
//set #sestripe[white_concrete][black_concrete][3]
//set #segrid[stone_bricks][smooth_stone][4]
//set #sebrick[gray_concrete][bricks][3]
//set #sediagonal[stone][diorite][3]
//set #sedots[moss_block][stone][3]
//set #sezigzag[white_concrete][black_concrete][3]
```

Checker, stripes, grid, brick courses, diagonal bands, dots and zigzags use world coordinates. Size is optional and defaults to 1. Grid and dot size controls spacing. The existing FAWE `#simplex` pattern remains available.

## Initial release limitations

The roof generator uses a rectangular bounding footprint and creates a single layer. It does not yet support overhangs, stair orientation or complex roof intersections. Routes use sampled Catmull–Rom curves. Terrain detection scans downward from 12 blocks above each route point and can encounter trees or other structures. Scatter does not check for overlapping schematics. Detail brushes can replace any exposed non-air block within their radius, so use care around containers and builds. Custom biome generation is planned for a later version.

## Build

```bash
./gradlew build
```

The JAR is written to `build/libs/`. Build dependencies are compile-only and are provided by Paper and FAWE at runtime. The project has been compiled against the versions above. In-game behavior still needs validation on a test server.
