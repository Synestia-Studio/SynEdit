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

## Additional patterns

The gallery contains 30 more coordinate-based patterns. They select between two block patterns using the same FAWE syntax as the original eight. These are voxel approximations of the named designs. Most architectural motifs are drawn in the X/Z plane and repeat vertically.

```text
//set #seherringbone[oak_planks][spruce_planks][8]
//set #semarble[white_concrete][gray_concrete][12][42]
//set #semosaic[terracotta][white_terracotta][6][42][red_terracotta]
//set #sespiral[quartz_block][blackstone][8][120][-40]
```

The general form is `#name[A][B][size][seed]`. Size defaults to 8 and accepts 2–256. Seed defaults to 0 and controls the patterns that use randomness. Mosaic accepts an optional fifth argument for a third block pattern. For concentric, spiral and radial patterns, use `#name[A][B][size][centerX][centerZ]` to set the world-coordinate center. The default center is X=0, Z=0.

| Pattern | Effect |
| --- | --- |
| `#seherringbone` | Interlocking rectangular seams |
| `#sechevron` | V-shaped bands |
| `#sebasketweave` | Alternating woven tile groups |
| `#sepinwheel` | Repeating pinwheel modules |
| `#seversailles` | Mixed-size rectangular paving |
| `#sehex` | Hexagonal cell borders |
| `#seharlequin` | Diamond tile seams |
| `#seashlar` | Staggered masonry courses |
| `#sewindmill` | Windmill-inspired tile motif |
| `#seoctagondot` | Clipped corners and small accents |
| `#semarble` | Warped mineral veins |
| `#segranite` | Deterministic stone speckles |
| `#sesediment` | Wavy horizontal strata |
| `#sebasalt` | Column-cell variation |
| `#sewoodgrain` | Warped growth-ring bands |
| `#sesandripples` | Wavy sand bands |
| `#secrackedearth` | Wide irregular cell cracks |
| `#semossspread` | Clusters of moss-like patches |
| `#selichen` | Smaller patchy weathering |
| `#semineral` | Narrow mineral bands |
| `#setruchet` | Seeded, connected arc tiles |
| `#seconcentric` | Rings around a center |
| `#sespiral` | Spiral bands around a center |
| `#seradial` | Alternating angular sectors |
| `#semosaic` | Seeded tile colors, optionally three |
| `#sevoronoiborders` | Thin irregular cell borders |
| `#sewave` | Sinusoidal bands |
| `#secircuit` | Grid traces and nodes |
| `#sediamondlattice` | Crossing diagonal lines |
| `#sefractal` | Repeating recursive square cutouts |

Natural patterns are material selectors. To preserve the shape of terrain, apply them to selected blocks or use a suitable FAWE mask. They do not generate terrain or change block orientation.

## Initial release limitations

The roof generator uses a rectangular bounding footprint and creates a single layer. It does not yet support overhangs, stair orientation or complex roof intersections. Routes use sampled Catmull–Rom curves. Terrain detection scans downward from 12 blocks above each route point and can encounter trees or other structures. Scatter does not check for overlapping schematics. Detail brushes can replace any exposed non-air block within their radius, so use care around containers and builds. Custom biome generation is planned for a later version.

## Build

```bash
./gradlew build
```

The JAR is written to `build/libs/`. Build dependencies are compile-only and are provided by Paper and FAWE at runtime. The project has been compiled against the versions above. In-game behavior still needs validation on a test server.
