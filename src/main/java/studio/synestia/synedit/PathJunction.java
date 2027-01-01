package studio.synestia.synedit;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.*;
import java.util.*;

final class PathJunction {
    static void build(Operations op,List<BlockVector3> marks,String style,int width,WorkshopOptions settings,PathOptions options) {
        if (marks.size()<3) throw new IllegalArgumentException("Mark the junction center, then at least two arm endpoints.");
        var design=NaturalPaths.STYLES.get(style);
        if (design==null) throw new IllegalArgumentException("Unknown path style");
        var center=marks.getFirst();
        Map<BlockVector3,BaseBlock> plan=new LinkedHashMap<>();
        var designer=new NaturalPaths(op,0,options,settings);
        for (int i=1;i<marks.size();i++)
            plan.putAll(designer.plan(List.of(center,marks.get(i)),width,style,false,null));
        var terrain=new PathTerrain(op);
        var ground=terrain.at(center.x(),center.z(),center.y());
        if (ground.kind()!=PathRouter.Kind.LAND) throw new IllegalArgumentException("Junction center must be on land.");
        var paving=BlockState.get("minecraft:"+design.base()).toBaseBlock();
        double radius=width/2.0+0.5;
        for (int dx=-(int)Math.ceil(radius);dx<=Math.ceil(radius);dx++)
            for (int dz=-(int)Math.ceil(radius);dz<=Math.ceil(radius);dz++) {
                if (Math.hypot(dx,dz)>radius) continue;
                int x=center.x()+dx,z=center.z()+dz;
                var cell=terrain.at(x,z,ground.y());
                if (cell.kind()!=PathRouter.Kind.LAND || Math.abs(cell.y()-ground.y())>2) continue;
                plan.put(BlockVector3.at(x,ground.y(),z),paving);
                for (int y=cell.y()+1;y<ground.y();y++)
                    plan.put(BlockVector3.at(x,y,z),BlockState.get("minecraft:"+design.support()).toBaseBlock());
                for (int y=ground.y()+1;y<=cell.y();y++)
                    plan.put(BlockVector3.at(x,y,z),BlockTypes.AIR.getDefaultState().toBaseBlock());
            }
        if (plan.size()>op.maxBlocks) throw new IllegalArgumentException("Junction exceeds block limit");
        plan.forEach(op::put);
    }
    private PathJunction() {}
}
