package studio.synestia.synedit;

/** Converts a planned height field into connected Minecraft surface blocks. */
final class PathTread {
    enum Shape { FULL, SLAB, STAIR }
    record Piece(int y,Shape shape,int dx,int dz) {}

    static int level(double height,boolean steps) {
        return steps ? (int)Math.round(height*2) : 2*(int)Math.round(height);
    }

    // Levels are measured in half blocks relative to the full-block base Y.
    // Neighbors outside the planned surface are null. A stair is only useful
    // where its low side meets a lower tread and its high side meets the next tread.
    static Piece choose(int level,Integer east,Integer west,Integer south,Integer north,
                        double tangentX,double tangentZ,boolean steps) {
        int base=Math.floorDiv(level,2);
        if (!steps) return new Piece(base,Shape.FULL,0,0);
        if (Math.floorMod(level,2)!=0) return new Piece(base+1,Shape.SLAB,0,0);
        int[] dx={1,-1,0,0}, dz={0,0,1,-1};
        Integer[] neighbors={east,west,south,north};
        double best=-1;
        Piece result=new Piece(base,Shape.FULL,0,0);
        for (int i=0;i<4;i++) {
            Integer up=neighbors[i], down=neighbors[i^1];
            if (up==null || down==null || up<level || down>=level || down<level-2) continue;
            // Do not turn a transverse edge into a raised ridge.
            int side=i<2?2:0;
            if ((neighbors[side]!=null && neighbors[side]<level-1) ||
                (neighbors[side+1]!=null && neighbors[side+1]<level-1)) continue;
            double alignment=Math.abs(dx[i]*tangentX+dz[i]*tangentZ);
            if (alignment<0.6 || alignment<=best) continue;
            best=alignment;
            result=new Piece(base,Shape.STAIR,dx[i],dz[i]);
        }
        return result;
    }

    // Lower selected stair treads by half a block. This leaves a walkable
    // half-block transition to both the lower approach and the upper landing.
    // Coherent noise groups the insets instead of scattering isolated blocks.
    static Piece inset(Piece piece,int x,int z,double side,double half,long seed) {
        if (piece.shape()!=Shape.STAIR) return piece;
        double edge=Math.min(1,Math.abs(side)/Math.max(1,half));
        double threshold=0.76-0.18*edge;
        if (PathMath.noise(x,z,3.2,seed+941)>threshold)
            return new Piece(piece.y(),Shape.SLAB,0,0);
        return piece;
    }

    static String slab(String stairs) {
        if (!stairs.endsWith("_stairs")) throw new IllegalArgumentException("Expected a stair block");
        return stairs.substring(0,stairs.length()-"_stairs".length())+"_slab";
    }
    private PathTread() {}
}
