package studio.synestia.synedit;

import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.transform.BlockTransformExtent;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.world.block.BaseBlock;
import java.io.*;
import java.util.*;

final class PathModules {
    static Clipboard load(Operations op,String name) {
        if (!name.matches("[A-Za-z0-9_-]+") || op.assets==null)
            throw new IllegalArgumentException("Select a schematic module in the workshop.");
        File f=new File(op.assets,name+".schem");
        if (!f.isFile()) throw new IllegalArgumentException("Module not found: "+name+".schem");
        try {
            var clip=Operations.load(f);
            if (clip.getRegion().getVolume()>4096) throw new IllegalArgumentException("Module exceeds 4096 blocks.");
            return clip;
        } catch (IOException ex) { throw new IllegalArgumentException("Cannot read module "+name,ex); }
    }
    static Map<BlockVector3,BaseBlock> plan(Clipboard clip,BlockVector3 anchor,double dx,double dz) {
        int turns=Math.floorMod((int)Math.round(Math.atan2(dx,dz)/(Math.PI/2)),4);
        var transform=new AffineTransform().rotateY(turns*90);
        Map<BlockVector3,BaseBlock> result=new LinkedHashMap<>();
        for (var p:clip.getRegion()) {
            var block=clip.getFullBlock(p);
            if (block.toImmutableState().isAir()) continue;
            var v=p.subtract(clip.getOrigin());
            int x=v.x(),z=v.z();
            for (int i=0;i<turns;i++) { int t=x; x=z; z=-t; }
            var dest=anchor.add(x,v.y(),z);
            result.put(dest,BlockTransformExtent.transform(block,transform));
        }
        return result;
    }
    private PathModules() {}
}
