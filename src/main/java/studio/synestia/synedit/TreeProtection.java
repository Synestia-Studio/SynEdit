package studio.synestia.synedit;

import java.util.*;

final class TreeProtection implements PathRouter.Probe {
    private final PathTerrain terrain;
    private final Map<Long,Boolean> roots=new HashMap<>();
    TreeProtection(PathTerrain terrain) { this.terrain=terrain; }
    @Override public PathRouter.Cell at(int x,int z,double expected) {
        var c=terrain.at(x,z,expected);
        if (c.kind()!=PathRouter.Kind.LAND) return c;
        boolean protectedArea=roots.computeIfAbsent(PathMath.key(x,z),k -> {
            for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++)
                for (int y=c.y()+1;y<=c.y()+3 && y<terrain.op.maxY;y++) {
                    if (y<terrain.op.minY) continue;
                    String id=PathTerrain.id(terrain.op.edit.getBlock(x+dx,y,z+dz));
                    if (id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_stem") || id.endsWith("_hyphae"))
                        return true;
                }
            return false;
        });
        return protectedArea?new PathRouter.Cell(c.y(),PathRouter.Kind.BLOCKED):c;
    }
}
