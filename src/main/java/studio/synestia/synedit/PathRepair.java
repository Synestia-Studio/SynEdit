package studio.synestia.synedit;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.*;
import java.util.*;

final class PathRepair {
    private static final Set<String> NATURAL=Set.of("grass_block","dirt","coarse_dirt","rooted_dirt",
            "podzol","sand","red_sand","gravel","stone","andesite","granite","diorite","netherrack",
            "end_stone","basalt","moss_block","blackstone","terracotta");
    static void apply(Operations op,List<BlockVector3> marks,String style,int width,String source) {
        var target=NaturalPaths.STYLES.get(style);
        if (target==null) throw new IllegalArgumentException("Unknown path style.");
        Set<String> known=new HashSet<>();
        for (var s:NaturalPaths.STYLES.values()) {
            known.add(s.base()); known.add(s.accent()); known.add(s.trim());
            known.add(s.stairs()); known.add(PathTread.slab(s.stairs()));
        }
        known.removeAll(NATURAL);
        var points=marks.stream().map(p->new PathMath.Point(p.x(),p.y(),p.z())).toList();
        var field=PathMath.raster(points,width/2.0,op.maxColumns);
        var terrain=new PathTerrain(op);
        Map<BlockVector3,BaseBlock> plan=new LinkedHashMap<>();
        for (var c:field.values()) {
            var g=terrain.at(c.x(),c.z(),c.y());
            if (g.kind()!=PathRouter.Kind.LAND) continue;
            var old=op.edit.getBlock(c.x(),g.y(),c.z());
            String id=PathTerrain.id(old);
            if (source==null?!known.contains(id):!id.equals(source)) continue;
            String name=target.base(),props="";
            if (id.endsWith("_stairs")) name=target.stairs();
            else if (id.endsWith("_slab")) name=PathTread.slab(target.stairs());
            if (id.endsWith("_stairs") || id.endsWith("_slab")) {
                String text=old.getAsString(); int bracket=text.indexOf('[');
                if (bracket>=0) props=text.substring(bracket);
            }
            plan.put(BlockVector3.at(c.x(),g.y(),c.z()),BlockState.get("minecraft:"+name+props).toBaseBlock());
        }
        if (plan.isEmpty()) throw new IllegalArgumentException("No matching path blocks found.");
        if (plan.size()>op.maxBlocks) throw new IllegalArgumentException("Repair exceeds block limit.");
        plan.forEach(op::put);
    }
    private PathRepair() {}
}
