package studio.synestia.synedit;

import java.util.*;

final class PathTerrain implements PathRouter.Probe {
    private static final Set<String> LAND=Set.of(
            "grass_block","dirt","coarse_dirt","rooted_dirt","podzol","mycelium","moss_block",
            "dirt_path","mud","packed_mud","mud_bricks","sand","red_sand","gravel","clay",
            "stone","andesite","diorite","granite","deepslate","cobbled_deepslate","tuff","calcite",
            "sandstone","red_sandstone","cut_sandstone","bricks","terracotta","brown_terracotta",
            "red_terracotta","cobblestone","mossy_cobblestone","stone_bricks","mossy_stone_bricks",
            "netherrack","soul_sand","soul_soil","basalt","smooth_basalt","blackstone","magma_block",
            "crimson_nylium","warped_nylium","nether_bricks","red_nether_bricks",
            "end_stone","end_stone_bricks","purpur_block","purpur_pillar");
    private static final Set<String> SOFT=Set.of(
            "short_grass","tall_grass","fern","large_fern","dead_bush","dandelion","poppy",
            "azure_bluet","cornflower","oxeye_daisy","pink_tulip","white_tulip","red_tulip",
            "orange_tulip","allium","pink_petals","moss_carpet","snow","lily_of_the_valley","sweet_berry_bush",
            "short_dry_grass","tall_dry_grass","wildflowers","leaf_litter","bush","firefly_bush",
            "sunflower","rose_bush","lilac","peony","blue_orchid",
            "lily_pad","seagrass","tall_seagrass","kelp","kelp_plant",
            "crimson_roots","warped_roots","nether_sprouts","brown_mushroom","red_mushroom",
            "crimson_fungus","warped_fungus");
    private static final Set<String> PATH_SURFACES=Set.of(
            "smooth_stone","polished_andesite","polished_deepslate","deepslate_bricks",
            "cracked_deepslate_bricks","mud_bricks","smooth_sandstone","polished_basalt",
            "polished_blackstone","polished_blackstone_bricks","cracked_polished_blackstone_bricks",
            "blackstone","waxed_cut_copper","waxed_exposed_cut_copper","waxed_oxidized_cut_copper",
            "oxidized_cut_copper","pink_terracotta","smooth_quartz","quartz_block",
            "stone_brick_stairs","sandstone_stairs","cobblestone_stairs","brick_stairs",
            "oak_planks","spruce_planks","cherry_planks","crimson_planks","warped_planks");
    final Operations op;
    private final Map<Long,PathRouter.Cell> cache=new HashMap<>();
    PathTerrain(Operations op) { this.op=op; }
    static String id(com.sk89q.worldedit.world.block.BlockState s) {
        return s.getBlockType().getId().replace("minecraft:","");
    }
    static boolean soft(String id) { return SOFT.contains(id); }
    private static final class PathParts {
        static final Set<String> IDS=new HashSet<>();
        static {
            for (var style:NaturalPaths.STYLES.values()) {
                IDS.add(style.stairs());
                IDS.add(PathTread.slab(style.stairs()));
            }
        }
    }
    static boolean land(String id) { return LAND.contains(id) || PATH_SURFACES.contains(id) || PathParts.IDS.contains(id); }
    @Override public PathRouter.Cell at(int x,int z,double expected) {
        return cache.computeIfAbsent(PathMath.key(x,z),k -> scan(x,z,expected));
    }
    private PathRouter.Cell scan(int x,int z,double expected) {
        int center=(int)Math.round(expected);
        // Prefer the nearest walkable surface. This avoids selecting a Nether ceiling
        // or a tree canopy above the player's route.
        for (int d=0;d<=48;d++) {
            for (int sign : d==0?new int[]{1}:new int[]{-1,1}) {
                if (sign>0 && d>16) continue;
                int y=center+sign*d;
                if (y<op.minY || y+2>=op.maxY) continue;
                var s=op.edit.getBlock(x,y,z);
                if (s.isAir() || soft(id(s))) continue;
                if (!free(x,y+1,z) || !free(x,y+2,z)) continue;
                String name=id(s);
                if (name.equals("water")) return new PathRouter.Cell(y,PathRouter.Kind.WATER);
                if (name.equals("lava")) return new PathRouter.Cell(y,PathRouter.Kind.LAVA);
                return new PathRouter.Cell(y,land(name)?PathRouter.Kind.LAND:PathRouter.Kind.BLOCKED);
            }
        }
        return new PathRouter.Cell(Math.max(op.minY,center-48),PathRouter.Kind.BLOCKED);
    }
    boolean free(int x,int y,int z) {
        if (y<op.minY || y>=op.maxY) return false;
        var s=op.edit.getBlock(x,y,z);
        return s.isAir() || soft(id(s));
    }
}
