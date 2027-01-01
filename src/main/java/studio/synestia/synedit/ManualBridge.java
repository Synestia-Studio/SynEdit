package studio.synestia.synedit;

import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BlockState;
import java.util.*;

final class ManualBridge {
    static void build(Operations op,List<BlockVector3> marks,int width,Pattern paving,String rail) {
        // Resolve the rail before changing any blocks.
        BlockState.get("minecraft:"+rail);
        var points=marks.stream().map(p->new PathMath.Point(p.x(),p.y(),p.z())).toList();
        var line=PathMath.spline(points,PathMath.Curve.GENTLE);
        var field=PathMath.rasterLine(line,width/2.0+1,op.maxColumns);
        Map<Long,Integer> deck=new LinkedHashMap<>();
        Map<Long,PathMath.Column> columns=new HashMap<>();
        for (var c:field.values()) {
            double half=width/2.0;
            if (c.distance()>half+1e-6 ||
                    (Math.abs(c.distance()-half)<1e-6 && c.side()<0)) continue;
            long key=PathMath.key(c.x(),c.z());
            int y=(int)Math.round(c.y());
            if (y<op.minY+1 || y+2>=op.maxY) continue;
            deck.put(key,y); columns.put(key,c);
        }
        var rails=width>=3?PathRails.trace(line,Math.max(0.5,(width-1)/2.0),deck):Map.<Long,Integer>of();
        var railBlocks=PathRails.blocks(rails);
        for (var entry:deck.entrySet()) {
            var c=columns.get(entry.getKey()); int y=entry.getValue();
            op.put(c.x(),y,c.z(),paving);
            op.put(c.x(),y-1,c.z(),paving);
            if ((int)Math.floor(c.station())%8==0 && Math.abs(c.side())<1.5) {
                for (int h=y-2;h>=Math.max(op.minY,y-24);h--) {
                    if (op.edit.getBlock(c.x(),h,c.z()).getBlockType().getMaterial().isMovementBlocker()) break;
                    op.put(c.x(),h,c.z(),paving);
                }
            }
        }
        for (var p:railBlocks) {
            var state=BlockState.get("minecraft:"+PathRails.state(rail,p,railBlocks));
            op.put(BlockVector3.at(p.x(),p.y(),p.z()),state.toBaseBlock());
        }
    }
    static String validateRail(String name) {
        if (!name.matches("[a-z0-9_]+") || !(name.endsWith("_fence") || name.endsWith("_wall") || name.equals("iron_bars")))
            throw new IllegalArgumentException("Rail must be a vanilla fence, wall or iron_bars");
        BlockState.get("minecraft:"+name);
        return name;
    }
    private ManualBridge() {}
}
