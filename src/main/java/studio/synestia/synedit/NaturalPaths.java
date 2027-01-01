package studio.synestia.synedit;

import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.*;
import java.util.*;

/** Composes a graded tread, borders, bridges and planted verges along a route. */
final class NaturalPaths {
    enum Layout { TRAIL, FORMAL, BOARDWALK, STEPPING }
    record Style(String base,String accent,String trim,String stairs,String post,String light,
                 String shrub,String flower,String support,Layout layout) {}
    static final Map<String,Style> STYLES=new LinkedHashMap<>();
    static {
        add("natural","dirt_path","coarse_dirt","rooted_dirt","cobblestone_stairs","oak_fence","lantern","oak_leaves","oxeye_daisy","oak_log",Layout.TRAIL);
        add("rustic","packed_mud","bricks","mud_bricks","mud_brick_stairs","spruce_fence","lantern","azalea_leaves","dandelion","spruce_log",Layout.TRAIL);
        add("stone","cobblestone","mossy_cobblestone","stone_bricks","cobblestone_stairs","spruce_fence","lantern","azalea_leaves","fern","stone_bricks",Layout.TRAIL);
        add("desert","sandstone","cut_sandstone","smooth_sandstone","sandstone_stairs","acacia_fence","lantern","dead_bush","dead_bush","cut_sandstone",Layout.TRAIL);
        add("garden","stone_bricks","mossy_stone_bricks","andesite","stone_brick_stairs","dark_oak_fence","lantern","flowering_azalea_leaves","allium","stone_bricks",Layout.TRAIL);
        add("village","dirt_path","coarse_dirt","bricks","brick_stairs","oak_fence","lantern","oak_leaves","poppy","oak_log",Layout.TRAIL);
        add("woodland","coarse_dirt","rooted_dirt","podzol","spruce_stairs","spruce_fence","lantern","spruce_leaves","fern","spruce_log",Layout.TRAIL);
        add("alpine","andesite","gravel","stone","andesite_stairs","spruce_fence","lantern","spruce_leaves","oxeye_daisy","stone",Layout.TRAIL);
        add("badlands","red_sandstone","red_terracotta","terracotta","red_sandstone_stairs","acacia_fence","lantern","dead_bush","dead_bush","red_sandstone",Layout.TRAIL);
        add("coastal","sandstone","sand","cut_sandstone","sandstone_stairs","oak_fence","lantern","dead_bush","dead_bush","cut_sandstone",Layout.TRAIL);
        add("courtyard","stone_bricks","cracked_stone_bricks","polished_andesite","stone_brick_stairs","dark_oak_fence","lantern","azalea_leaves","white_tulip","stone_bricks",Layout.FORMAL);
        add("twilight","deepslate_bricks","cracked_deepslate_bricks","polished_deepslate","deepslate_brick_stairs","dark_oak_fence","soul_lantern","azalea_leaves","allium","polished_deepslate",Layout.FORMAL);
        add("royal","stone_bricks","smooth_stone","deepslate_bricks","stone_brick_stairs","stone_brick_wall","lantern","oak_leaves","oxeye_daisy","stone_bricks",Layout.FORMAL);
        add("copper","waxed_cut_copper","waxed_exposed_cut_copper","waxed_oxidized_cut_copper","waxed_cut_copper_stairs","deepslate_brick_wall","soul_lantern","azalea_leaves","allium","polished_deepslate",Layout.FORMAL);
        add("boardwalk","oak_planks","stripped_oak_log","dark_oak_planks","oak_stairs","oak_fence","lantern","oak_leaves","oxeye_daisy","oak_log",Layout.BOARDWALK);
        add("spruce_walk","spruce_planks","stripped_spruce_log","dark_oak_planks","spruce_stairs","spruce_fence","lantern","spruce_leaves","fern","spruce_log",Layout.BOARDWALK);
        add("stepping","smooth_stone","diorite","stone","stone_brick_stairs","oak_fence","lantern","flowering_azalea_leaves","allium","stone",Layout.STEPPING);
        add("cherry","cherry_planks","pink_terracotta","stripped_cherry_log","cherry_stairs","cherry_fence","lantern","cherry_leaves","pink_tulip","cherry_log",Layout.FORMAL);
        add("marble","quartz_block","smooth_quartz","polished_diorite","quartz_stairs","quartz_pillar","lantern","azalea_leaves","white_tulip","quartz_block",Layout.FORMAL);
        add("brickway","bricks","terracotta","granite","brick_stairs","brick_wall","lantern","oak_leaves","poppy","bricks",Layout.FORMAL);
        add("nether","nether_bricks","red_nether_bricks","blackstone","nether_brick_stairs","nether_brick_fence","soul_lantern","crimson_roots","crimson_roots","nether_bricks",Layout.FORMAL);
        add("crimson","crimson_planks","crimson_hyphae","red_nether_bricks","crimson_stairs","crimson_fence","soul_lantern","crimson_roots","crimson_roots","crimson_stem",Layout.BOARDWALK);
        add("warped","warped_planks","warped_hyphae","oxidized_cut_copper","warped_stairs","warped_fence","soul_lantern","warped_roots","warped_roots","warped_stem",Layout.BOARDWALK);
        add("basalt","polished_basalt","polished_blackstone","blackstone","polished_blackstone_brick_stairs","polished_blackstone_brick_wall","soul_lantern","blackstone","magma_block","basalt",Layout.FORMAL);
        add("fortress","polished_blackstone_bricks","cracked_polished_blackstone_bricks","blackstone","polished_blackstone_brick_stairs","polished_blackstone_brick_wall","lantern","blackstone","blackstone","blackstone",Layout.FORMAL);
        add("end","end_stone_bricks","end_stone","purpur_block","end_stone_brick_stairs","purpur_pillar","end_rod","end_stone","chorus_flower","end_stone_bricks",Layout.FORMAL);
        add("purpur","purpur_block","purpur_pillar","end_stone_bricks","purpur_stairs","purpur_pillar","end_rod","purpur_block","chorus_flower","purpur_block",Layout.FORMAL);
        add("chorus","end_stone","end_stone_bricks","purpur_block","end_stone_brick_stairs","purpur_pillar","end_rod","purpur_block","chorus_flower","end_stone",Layout.TRAIL);
        add("void","obsidian","crying_obsidian","purpur_block","polished_blackstone_brick_stairs","polished_blackstone_brick_wall","end_rod","obsidian","amethyst_cluster","obsidian",Layout.FORMAL);
    }
    private static void add(String name,String base,String accent,String trim,String stairs,String post,
                            String light,String shrub,String flower,String support,Layout layout) {
        STYLES.put(name,new Style(base,accent,trim,stairs,post,light,shrub,flower,support,layout));
    }

    private final Operations op;
    private final long seed;
    private final PathOptions options;
    private final PathTerrain terrain;
    private final WorkshopOptions workshop;
    private int startWidth;
    private final Map<String,BaseBlock> palette=new HashMap<>();
    private final Map<BlockVector3,BaseBlock> changes=new LinkedHashMap<>();
    private Style style;
    private final List<String> notices=new ArrayList<>();
    List<String> notices() { return List.copyOf(notices); }
    private record Surface(PathMath.Column column,PathRouter.Cell ground,int level,PathRouter.Kind bridgeKind) {
        boolean bridge() { return bridgeKind!=null; }
    }
    NaturalPaths(Operations op,long seed) { this(op,seed,PathOptions.defaults()); }
    NaturalPaths(Operations op,long seed,PathOptions options) {
        this(op,seed,options,WorkshopOptions.defaults());
    }
    NaturalPaths(Operations op,long seed,PathOptions options,WorkshopOptions workshop) {
        this.op=op; this.seed=seed; this.options=options; this.workshop=workshop; terrain=new PathTerrain(op);
    }
    private BaseBlock block(String name) {
        return palette.computeIfAbsent(name,k -> {
            try { return BlockState.get("minecraft:"+k).toBaseBlock(); }
            catch (Exception ex) { throw new IllegalArgumentException("Invalid path block "+k,ex); }
        });
    }
    private void put(int x,int y,int z,String name) { put(BlockVector3.at(x,y,z),block(name)); }
    private void put(BlockVector3 p,BaseBlock b) {
        if (p.y()<op.minY || p.y()>=op.maxY) return;
        changes.put(p,b);
        if (changes.size()>op.maxBlocks) throw new IllegalArgumentException("Path exceeds the block limit");
    }
    private boolean free(int x,int y,int z) {
        return !changes.containsKey(BlockVector3.at(x,y,z)) && terrain.free(x,y,z);
    }
    private static String facing(double dx,double dz) {
        return Math.abs(dx)>Math.abs(dz)?(dx>0?"east":"west"):(dz>0?"south":"north");
    }
    void generate(List<BlockVector3> marks,int width,String name,boolean decorated,Pattern override) {
        plan(marks,width,name,decorated,override).forEach(op::put);
    }
    Map<BlockVector3,BaseBlock> plan(List<BlockVector3> marks,int width,String name,boolean decorated,Pattern override) {
        changes.clear();
        notices.clear();
        startWidth=width;
        if (workshop.has(WorkshopOptions.Feature.PRESETS) && name.equals("natural"))
            name=switch(workshop.preset()) {
                case "nether" -> "nether"; case "end" -> "end"; case "desert" -> "desert"; default -> name;
            };
        style=STYLES.get(name);
        if (style==null) throw new IllegalArgumentException("Unknown path style: "+name);
        var points=marks.stream().map(p -> new PathMath.Point(p.x(),p.y(),p.z())).toList();
        PathRouter.Probe routeTerrain=workshop.has(WorkshopOptions.Feature.TREES)?new TreeProtection(terrain):terrain;
        if (workshop.has(WorkshopOptions.Feature.SWITCHBACKS) && options.route()) {
            var expanded=MountainRoutes.expand(points,routeTerrain);
            if (expanded.size()>points.size()) notices.add("Added mountain switchbacks to reduce grading.");
            points=expanded;
        }
        var router=new PathRouter(routeTerrain,options,Math.max(width,workshop.has(WorkshopOptions.Feature.WIDTH)?workshop.endWidth():width));
        var route=router.route(points);
        notices.addAll(router.notices());
        double half=Math.max(width,workshop.has(WorkshopOptions.Feature.WIDTH)?workshop.endWidth():width)/2.0;
        var line=PathMath.spline(route,options.curve());
        PathProfile profile;
        PathCrossings crossings;
        try {
            crossings=PathCrossings.plan(line,terrain,half,options.bridges());
            line=crossings.line();
            profile=new PathProfile(line,profileProbe(crossings));
        } catch (PathProfile.Obstacle ex) {
            if (!options.route() || options.curve()==PathMath.Curve.STRAIGHT) throw ex;
            line=PathMath.spline(route,PathMath.Curve.STRAIGHT);
            crossings=PathCrossings.plan(line,terrain,half,options.bridges());
            line=crossings.line();
            profile=new PathProfile(line,profileProbe(crossings));
        }
        profile.pinBridges(crossings.spans());
        if (options.steps() && workshop.has(WorkshopOptions.Feature.STAIRS)) profile.addLandings();
        var field=PathMath.rasterLine(line,half+4,op.maxColumns);
        var columns=new ArrayList<>(field.values());
        columns.sort(Comparator.comparingDouble(PathMath.Column::station).thenComparingInt(PathMath.Column::x)
                .thenComparingInt(PathMath.Column::z));
        var surfaces=new LinkedHashMap<Long,Surface>();
        for (var c:columns) {
            var span=crossings.at(c.x(),c.z());
            double wobble=options.edges() && style.layout==Layout.TRAIL
                    ? (PathMath.noise(c.x(),c.z(),8,seed+7)-0.5)*1.8 : 0;
            double localHalf=span!=null?half:halfAt(c.station(),profile.length());
            double edge=c.distance()-localHalf-wobble;
            if (span==null && edge>0.15) continue;
            if (span==null && options.edges() && style.layout==Layout.TRAIL && edge> -0.5 &&
                    PathMath.noise(c.x(),c.z(),2.3,seed+13)<0.38) continue;
            var ground=terrain.at(c.x(),c.z(),c.y());
            if (ground.kind()==PathRouter.Kind.BLOCKED) {
                // Preserve obstacles at the verge. Never cut trees or structures to fill an edge.
                if (c.distance()<Math.max(0.75,localHalf-1.25))
                    throw new IllegalArgumentException("Path center is obstructed at X "+c.x()+", Z "+c.z()
                            +". Move the nearby point or reduce width.");
                continue;
            }
            boolean bridge=span!=null;
            // Small water patches are filled under the path. Preserve lava at
            // the verge when the straight bridge footprint does not cover it.
            if (!bridge && ground.kind()==PathRouter.Kind.LAVA) continue;
            if (style.layout==Layout.STEPPING && !bridge && !ground.liquid() && Math.floor(c.station()/2)%2!=0) continue;
            int level=PathTread.level(profile.height(c.station()),options.steps());
            if (bridge) level=2*span.deckY();
            else if (ground.kind()==PathRouter.Kind.WATER) level=Math.max(level,2*ground.y());
            surfaces.put(PathMath.key(c.x(),c.z()),new Surface(c,ground,level,bridge?span.kind():null));
        }
        for (var surface:surfaces.values()) {
            var c=surface.column();
            var ground=surface.ground();
            boolean bridge=surface.bridge();
            int x=c.x(),z=c.z();
            var dir=profile.tangent(c.station());
            var piece=PathTread.choose(surface.level(),
                    levelAt(surfaces,x+1,z),levelAt(surfaces,x-1,z),
                    levelAt(surfaces,x,z+1),levelAt(surfaces,x,z-1),
                    dir[0],dir[1],options.steps());
            if (bridge) piece=new PathTread.Piece(Math.floorDiv(surface.level(),2),PathTread.Shape.FULL,0,0);
            if (options.stagger() && !bridge && piece.shape()==PathTread.Shape.STAIR) {
                Integer uphill=levelAt(surfaces,x+piece.dx(),z+piece.dz());
                // Keep the inset within a half block of the upper landing.
                if (uphill!=null && uphill==surface.level())
                    piece=PathTread.inset(piece,x,z,c.side(),halfAt(c.station(),profile.length()),seed);
            }
            int y=piece.y();
            if (!ground.liquid() && Math.abs(y-ground.y())>3)
                throw new IllegalArgumentException("Terrain needs more than 3 blocks of grading. Add a waypoint or enable routing.");
            if (!ground.liquid()) {
                for (int h=ground.y()+1;h<y;h++) put(x,h,z,style.support);
                for (int h=y+1;h<=ground.y()+2 && h<op.maxY;h++) {
                    var existing=op.edit.getBlock(x,h,z);
                    if (existing.isAir() || PathTerrain.soft(PathTerrain.id(existing)) ||
                            (h<=ground.y() && PathTerrain.land(PathTerrain.id(existing)))) put(x,h,z,"air");
                    else break;
                }
            }
            var bp=bridge?BridgePalette.select(workshop,surface.bridgeKind()==PathRouter.Kind.LAVA):null;
            String tread=bp!=null?(border(surfaces,x,z)?bp.trim():bp.deck())
                    :surface.bridgeKind()==PathRouter.Kind.LAVA?"polished_blackstone_bricks":material(c,halfAt(c.station(),profile.length()),bridge,border(surfaces,x,z));
            if (tread.endsWith("_log")) {
                tread+="[axis="+(Math.abs(dir[0])>Math.abs(dir[1])?"z":"x")+"]";
            }
            // Match partial blocks to the style's stair material. Lava crossings
            // use solid nonflammable decking instead.
            if (surface.bridgeKind()!=PathRouter.Kind.LAVA) {
                if (piece.shape()==PathTread.Shape.SLAB) {
                    tread=PathTread.slab(style.stairs)+"[type=bottom]";
                } else if (piece.shape()==PathTread.Shape.STAIR) {
                    tread=style.stairs+"[facing="+facing(piece.dx(),piece.dz())+"]";
                }
            }
            var p=BlockVector3.at(x,y,z);
            if (override!=null && c.distance()<halfAt(c.station(),profile.length())-0.75 && !bridge && piece.shape()==PathTread.Shape.FULL) put(p,override.applyBlock(p));
            else put(x,y,z,tread);
            if (ground.kind()==PathRouter.Kind.WATER && !bridge) {
                boolean supported=false;
                for (int h=y-1;h>=Math.max(op.minY,y-16);h--) {
                    var existing=op.edit.getBlock(x,h,z);
                    String id=PathTerrain.id(existing);
                    if (!existing.isAir() && !id.equals("water")) { supported=true; break; }
                    put(x,h,z,style.support);
                }
                if (!supported) throw new IllegalArgumentException("Water is too deep to fill near X "+x+", Z "+z
                        +". Widen the crossing or use a manual bridge.");
            }
            if (bridge && ground.liquid()) {
                String support=bp!=null?bp.support():surface.bridgeKind()==PathRouter.Kind.LAVA?"polished_blackstone":style.support;
                put(x,y-1,z,support);
                if (bp!=null && bp.arch()) {
                    var span=crossings.at(x,z);
                    int depth=BridgePalette.archDepth(BridgePalette.fraction(span,x,z));
                    for (int h=2;h<=depth;h++) put(x,y-h,z,support);
                }
                if ((int)Math.floor(c.station())%6==0 && Math.abs(c.side())<1.4) {
                    for (int h=y-2;h>=Math.max(op.minY,y-16);h--) {
                        var s=op.edit.getBlock(x,h,z);
                        String id=PathTerrain.id(s);
                        if (!s.isAir() && !id.equals("water") && !id.equals("lava")) break;
                        put(x,h,z,support);
                    }
                }
            }
        }
        if (workshop.has(WorkshopOptions.Feature.DRAINAGE)) drainage(profile,half,surfaces);
        if (workshop.has(WorkshopOptions.Feature.RETAINING)) retainingWalls(surfaces);
        if (options.edges()) bridgeRails(line,surfaces,half);
        if (decorated && (options.decoration()>0 || options.lights())) verges(profile,half);
        if (decorated && options.decoration()>0 && workshop.has(WorkshopOptions.Feature.GARDENS))
            gardenClusters(profile,half);
        if (decorated && workshop.has(WorkshopOptions.Feature.MODULES) && !workshop.module().isEmpty())
            modules(profile);
        return new LinkedHashMap<>(changes);
    }

    private void modules(PathProfile profile) {
        var clip=PathModules.load(op,workshop.module());
        for (double d=4;d<profile.length()-2;d+=12) {
            var p=profile.point(d); var dir=profile.tangent(d);
            int side=PathMath.hash((int)d,0,seed)>0.5?1:-1;
            double offset=halfAt(d,profile.length())+3;
            int x=(int)Math.round(p.x()+dir[1]*offset*side);
            int z=(int)Math.round(p.z()-dir[0]*offset*side);
            var ground=terrain.at(x,z,p.y());
            if (ground.kind()!=PathRouter.Kind.LAND) continue;
            var blocks=PathModules.plan(clip,BlockVector3.at(x,ground.y()+1,z),dir[0],dir[1]);
            boolean clear=true;
            for (var v:blocks.keySet()) if (!free(v.x(),v.y(),v.z())) { clear=false; break; }
            if (clear) blocks.forEach(this::put);
        }
    }

    private double halfAt(double d,double length) {
        return workshop.has(WorkshopOptions.Feature.WIDTH)
                ?PathWidths.half(d,length,startWidth,workshop.endWidth()):startWidth/2.0;
    }

    private PathRouter.Probe profileProbe(PathCrossings crossings) {
        return (x,z,y) -> {
            var cell=terrain.at(x,z,y);
            if (cell.kind()==PathRouter.Kind.WATER && crossings.at(x,z)==null)
                return new PathRouter.Cell(cell.y(),PathRouter.Kind.LAND);
            return cell;
        };
    }

    private static Integer levelAt(Map<Long,Surface> surfaces,int x,int z) {
        var surface=surfaces.get(PathMath.key(x,z));
        return surface==null?null:surface.level();
    }

    private static boolean border(Map<Long,Surface> surfaces,int x,int z) {
        return !surfaces.containsKey(PathMath.key(x+1,z)) || !surfaces.containsKey(PathMath.key(x-1,z))
                || !surfaces.containsKey(PathMath.key(x,z+1)) || !surfaces.containsKey(PathMath.key(x,z-1));
    }

    private String bridgeBase() {
        return switch(style.base()) {
            case "dirt_path","coarse_dirt","packed_mud" -> "oak_planks";
            case "cobblestone","mossy_stone_bricks","stone_bricks","smooth_stone" -> "stone_bricks";
            case "sandstone","red_sandstone" -> style.base();
            default -> style.layout()==Layout.TRAIL ? style.support().endsWith("_log")
                    ? "spruce_planks" : "stone_bricks" : style.base();
        };
    }
    private String material(PathMath.Column c,double half,boolean bridge,boolean border) {
        double side=Math.abs(c.side());
        if (bridge) {
            if (options.edges() && border && style.layout()!=Layout.TRAIL)
                return style.layout()==Layout.BOARDWALK ? style.trim() : style.support();
            return style.layout()==Layout.BOARDWALK && ((int)c.station()%5==0)?style.accent():bridgeBase();
        }
        if (options.edges() && style.layout()!=Layout.TRAIL && border) return style.trim();
        if (style.layout()==Layout.FORMAL) {
            if (side<0.7 && (int)Math.floor(c.station())%6==0) return style.accent();
            return style.base();
        }
        if (style.layout()==Layout.BOARDWALK) {
            if ((int)Math.floor(c.station())%6==0) return style.accent();
            return style.base();
        }
        if (style.layout()==Layout.STEPPING) return side<1?style.base():style.accent();
        double patch=PathMath.noise(c.x(),c.z(),3.6,seed+31);
        if (options.edges() && border && patch<0.55) return style.trim();
        return patch>0.72?style.accent():style.base();
    }

    private void drainage(PathProfile profile,double half,Map<Long,Surface> surfaces) {
        for (double d=2;d<profile.length()-2;d+=0.5) {
            var p=profile.point(d); var dir=profile.tangent(d);
            for (int side:new int[]{-1,1}) {
                int x=(int)Math.round(p.x()+dir[1]*(halfAt(d,profile.length())+1.25)*side);
                int z=(int)Math.round(p.z()-dir[0]*(halfAt(d,profile.length())+1.25)*side);
                if (surfaces.containsKey(PathMath.key(x,z))) continue;
                var g=terrain.at(x,z,p.y());
                if (g.kind()!=PathRouter.Kind.LAND || g.y()-1<op.minY) continue;
                String top=PathTerrain.id(op.edit.getBlock(x,g.y(),z));
                if (!PathTerrain.land(top)) continue;
                put(x,g.y()-1,z,"gravel");
                put(x,g.y(),z,"air");
                if ((int)Math.floor(d)%8==0 && Math.abs(d-Math.floor(d))<0.1)
                    put(x,g.y(),z,"iron_trapdoor[half=bottom,open=false]");
            }
        }
    }

    private void retainingWalls(Map<Long,Surface> surfaces) {
        Set<PathRails.Pos> wall=new HashSet<>();
        int[][] dirs={{1,0},{-1,0},{0,1},{0,-1}};
        for (var surface:surfaces.values()) {
            if (surface.bridge()) continue;
            var c=surface.column();
            int y=Math.floorDiv(surface.level(),2);
            for (var d:dirs) {
                int x=c.x()+d[0],z=c.z()+d[1];
                if (surfaces.containsKey(PathMath.key(x,z))) continue;
                var ground=terrain.at(x,z,c.y());
                if (ground.kind()!=PathRouter.Kind.LAND || y-ground.y()<2 || y-ground.y()>4) continue;
                for (int h=ground.y()+1;h<y;h++)
                    if (free(x,h,z)) wall.add(new PathRails.Pos(x,h,z));
            }
        }
        String material=style.base().contains("sandstone")?"sandstone_wall":
                style.base().contains("nether")?"polished_blackstone_brick_wall":"stone_brick_wall";
        for (var p:wall) put(p.x(),p.y(),p.z(),PathRails.state(material,p,wall));
    }

    private void bridgeRails(List<PathMath.Point> line,Map<Long,Surface> surfaces,double half) {
        Map<Long,Integer> deck=new HashMap<>();
        Map<Long,Integer> lava=new HashMap<>();
        surfaces.forEach((key,s)-> {
            if (s.bridge()) {
                deck.put(key,Math.floorDiv(s.level(),2));
                if (s.bridgeKind()==PathRouter.Kind.LAVA) lava.put(key,1);
            }
        });
        if (deck.isEmpty()) return;
        var rails=PathRails.trace(line,Math.max(0.5,half-0.55),deck);
        var blocks=new HashSet<>(PathRails.blocks(rails));
        blocks.removeIf(p -> !free(p.x(),p.y(),p.z()));
        for (var p:blocks) {
            boolean hot=lava.containsKey(PathMath.key(p.x(),p.z()));
            var bp=BridgePalette.select(workshop,hot);
            String rail=bp!=null?PathRails.railMaterial(bp.rail()):hot?"polished_blackstone_brick_wall"
                    :PathRails.railMaterial(style.post());
            put(p.x(),p.y(),p.z(),PathRails.state(rail,p,blocks));
        }
    }

    private void verges(PathProfile profile,double half) {
        int density=options.decoration();
        double spacing=switch(density) { case 0 -> 16; case 1 -> 12; case 2 -> 8; default -> 5; };
        for (double d=2;d<profile.length()-1;d+=spacing) {
            var p=profile.point(d); var tangent=profile.tangent(d);
            for (int side : new int[]{-1,1}) {
                double roll=PathMath.hash((int)Math.round(p.x()),(int)Math.round(p.z()),seed+side*71);
                if (style.layout==Layout.TRAIL && roll<0.28) continue;
                double offset=halfAt(d,profile.length())+1.2+(style.layout==Layout.TRAIL?roll:0);
                int x=(int)Math.round(p.x()+tangent[1]*offset*side);
                int z=(int)Math.round(p.z()-tangent[0]*offset*side);
                var cell=terrain.at(x,z,p.y());
                if (cell.kind()!=PathRouter.Kind.LAND) continue;
                int y=cell.y()+1;
                boolean lamp=options.lights() && (style.layout==Layout.FORMAL || style.layout==Layout.BOARDWALK
                        ? ((int)Math.floor(d/spacing)%2==0) : roll>0.72);
                if (lamp && free(x,y,z) && free(x,y+1,z) && free(x,y+2,z)) {
                    put(x,y,z,style.trim); put(x,y+1,z,style.post); put(x,y+2,z,style.light);
                }
                // Place short runs of foliage, with flowers beside them.
                if (density==0) continue;
                int count=style.layout==Layout.FORMAL?3:2+(int)(roll*3);
                for (int j=lamp?2:0;j<count+ (lamp?2:0);j++) {
                    int bx=(int)Math.round(x+tangent[0]*j), bz=(int)Math.round(z+tangent[1]*j);
                    var g=terrain.at(bx,bz,p.y());
                    if (g.kind()!=PathRouter.Kind.LAND || Math.abs(g.y()-cell.y())>1 || !free(bx,g.y()+1,bz)) continue;
                    if (style.shrub.equals("dead_bush") && !flowerGround("dead_bush",bx,g.y(),bz)) continue;
                    if ((style.shrub.equals("crimson_roots") || style.shrub.equals("warped_roots"))
                            && !flowerGround(style.shrub,bx,g.y(),bz)) continue;
                    put(bx,g.y()+1,bz,leaf(style.shrub));
                    if (density>=2) {
                        int fx=(int)Math.round(bx+tangent[1]*side), fz=(int)Math.round(bz-tangent[0]*side);
                        var f=terrain.at(fx,fz,p.y());
                        if (f.kind()==PathRouter.Kind.LAND && free(fx,f.y()+1,fz) && flowerGround(style.flower,fx,f.y(),fz)) {
                            put(fx,f.y()+1,fz,style.flower);
                        }
                    }
                }
            }
        }
    }
    private void gardenClusters(PathProfile profile,double half) {
        for (double d=4;d<profile.length()-2;d+=Math.max(4,12-options.decoration()*2)) {
            var p=profile.point(d); var dir=profile.tangent(d);
            int side=PathMath.hash((int)d,0,seed)>0.5?1:-1;
            for (int j=0;j<5;j++) {
                double offset=halfAt(d,profile.length())+1.5+(j%2)*0.9;
                int x=(int)Math.round(p.x()+dir[1]*offset*side+dir[0]*(j/2.0-1));
                int z=(int)Math.round(p.z()-dir[0]*offset*side+dir[1]*(j/2.0-1));
                var g=terrain.at(x,z,p.y()); int y=g.y()+1;
                if (g.kind()!=PathRouter.Kind.LAND || !free(x,y,z)) continue;
                if (j==0 && style.layout==Layout.TRAIL) put(x,y,z,style.trim);
                else if (j%2==0 && flowerGround(style.flower,x,g.y(),z)) put(x,y,z,style.flower);
                else if (flowerGround(style.shrub,x,g.y(),z)) put(x,y,z,leaf(style.shrub));
            }
        }
    }

    private String leaf(String name) { return name.endsWith("_leaves")?name+"[persistent=true]":name; }
    private boolean flowerGround(String flower,int x,int y,int z) {
        String ground=PathTerrain.id(op.edit.getBlock(x,y,z));
        if (flower.equals("crimson_roots")) return ground.equals("crimson_nylium");
        if (flower.equals("warped_roots")) return ground.equals("warped_nylium");
        if (flower.equals("chorus_flower")) return ground.equals("end_stone");
        if (flower.equals("chain") || flower.equals("magma_block") || flower.equals("blackstone")) return false;
        if (flower.equals("amethyst_cluster")) return true;
        if (flower.equals("dead_bush")) return Set.of("sand","red_sand","terracotta","red_terracotta").contains(ground);
        return Set.of("grass_block","dirt","coarse_dirt","rooted_dirt","podzol","moss_block").contains(ground);
    }
}
