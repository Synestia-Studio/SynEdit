package studio.synestia.synedit;

import java.util.List;

/** Coordinate-based patterns. Values 0, 1 and 2 select palette entries. */
final class Motifs {
    static final List<String> NAMES = List.of(
            "seherringbone", "sechevron", "sebasketweave", "sepinwheel", "seversailles",
            "sehex", "seharlequin", "seashlar", "sewindmill", "seoctagondot",
            "semarble", "segranite", "sesediment", "sebasalt", "sewoodgrain",
            "sesandripples", "secrackedearth", "semossspread", "selichen", "semineral",
            "setruchet", "seconcentric", "sespiral", "seradial", "semosaic",
            "sevoronoiborders", "sewave", "secircuit", "sediamondlattice", "sefractal");
    private static final int[][] VERSAILLES = {{0,0,3,3},{3,0,3,2},{3,2,3,1},{0,3,2,3},{2,3,2,3},{4,3,2,3}};
    private Motifs() {}

    static int sample(String name, int x, int y, int z, int size, int seed,
                      int centerX, int centerZ, boolean third) {
        int s = Math.max(2, size);
        double u = (double)x / s, v = (double)z / s, h = (double)y / s;
        double n;
        boolean first;
        switch (name) {
            case "seherringbone": {
                int a = Math.floorDiv(x, s), b = Math.floorDiv(z, s);
                int r = Math.floorMod(a - b, 4), lx = Math.floorMod(x, s), lz = Math.floorMod(z, s);
                first = r < 2 ? lz != 0 && (r != 0 || lx != 0)
                              : lx != 0 && (r != 3 || lz != 0);
                break;
            }
            case "sechevron": {
                int t = Math.floorMod(x, 2*s);
                int slope = Math.abs(t - s);
                first = Math.floorMod(z + slope, s) != 0;
                break;
            }
            case "sebasketweave": {
                int a = Math.floorMod(x, 2*s), b = Math.floorMod(z, 2*s);
                boolean horizontal = ((Math.floorDiv(x, 2*s) + Math.floorDiv(z, 2*s)) & 1) == 0;
                first = a != 0 && b != 0 && (horizontal ? b != s : a != s);
                break;
            }
            case "sepinwheel":
            case "sewindmill": {
                int a = Math.floorMod(x, 3*s), b = Math.floorMod(z, 3*s);
                int col = a / s, row = b / s;
                boolean seam = a % s == 0 || b % s == 0;
                if (name.equals("sepinwheel")) {
                    // Center square and four two-cell arms.
                    boolean split = (col == 1 && row != 1 && a % s == 0)
                            || (row == 1 && col != 1 && b % s == 0);
                    first = !seam || split;
                } else {
                    first = (col == 1 && row == 1) || (!seam && (col == row || col + row == 2));
                }
                break;
            }
            case "seversailles": {
                first = true;
                int a = Math.floorMod(x, 6*s), b = Math.floorMod(z, 6*s);
                for (int[] t : VERSAILLES) if (a >= t[0]*s && a < (t[0]+t[2])*s &&
                        b >= t[1]*s && b < (t[1]+t[3])*s) {
                    first = a != t[0]*s && b != t[1]*s; break;
                }
                break;
            }
            case "sehex": {
                // Approximate a hexagonal grid with nearest staggered centers.
                double rowHeight = Math.sqrt(3) / 2;
                int row = (int)Math.floor(v / rowHeight);
                double d1 = Double.POSITIVE_INFINITY, d2 = d1;
                for (int j = row-1; j <= row+1; j++) {
                    int col = (int)Math.floor(u - (j & 1)*0.5);
                    for (int i = col-1; i <= col+1; i++) {
                        double a = u - i - (j & 1)*0.5, b = v - j*rowHeight;
                        double d = a*a + b*b;
                        if (d < d1) { d2 = d1; d1 = d; } else if (d < d2) d2 = d;
                    }
                }
                first = d2 - d1 > 0.8 / s; break;
            }
            case "seharlequin":
                first = ((Math.floorDiv(x+z, s) + Math.floorDiv(x-z, s)) & 1) == 0; break;
            case "seashlar": {
                int row = Math.floorDiv(z, s), a = Math.floorMod(x + (row & 1)*s, 4*s);
                int split = (hash(0,row,0,seed) & 1) == 0 ? s : 2*s;
                first = Math.floorMod(z, s) != 0 && a != 0 && a != split; break;
            }
            case "seoctagondot": {
                int a = Math.floorMod(x, 2*s), b = Math.floorMod(z, 2*s);
                int edge = Math.min(Math.min(a, 2*s-1-a), Math.min(b, 2*s-1-b));
                int corner = Math.min(a, 2*s-1-a) + Math.min(b, 2*s-1-b);
                first = edge > 0 && corner >= s/2; break;
            }
            case "semarble":
                n = fbm(u*0.65, h*0.65, v*0.65, seed);
                first = Math.abs(Math.sin((u + v*0.35 + n*3)*Math.PI)) > 0.20; break;
            case "segranite":
                first = hash(x,y,z,seed) % 100 < 55 + 35*noise(u,h,v,seed); break;
            case "sesediment":
                n = noise(u*0.35, 0, v*0.35, seed);
                first = Math.sin((h + n*0.65)*Math.PI*2) > -0.55; break;
            case "sebasalt": {
                Cell c = cells(u, v, seed);
                first = c.edge > 0.12 && Math.floorMod(y + c.id % s, 2*s) != 0; break;
            }
            case "sewoodgrain":
                n = noise(u*0.3,h*0.15,v*0.3,seed);
                first = Math.sin((Math.hypot(u + n*0.7, h*0.45 + v*0.1)*5)*Math.PI) > -0.55; break;
            case "sesandripples":
                n = noise(u*0.35,0,v*0.35,seed);
                first = Math.sin((v*2 + n*1.6)*Math.PI*2) > -0.45; break;
            case "secrackedearth":
            case "sevoronoiborders": {
                Cell c = cells(u, v, seed);
                first = c.edge > (name.equals("secrackedearth") ? 1.4 : 0.7) / s; break;
            }
            case "semossspread":
                first = fbm(u*0.7,h*0.7,v*0.7,seed) > 0.52; break;
            case "selichen":
                first = noise(u*1.5,h*1.5,v*1.5,seed) > 0.63 &&
                        hash(x,y,z,seed) % 100 > 12; break;
            case "semineral":
                n = fbm(u*0.8,h*0.8,v*0.8,seed);
                first = Math.abs(n - 0.52) < 0.045; break;
            case "setruchet": {
                int a = Math.floorMod(x,s), b = Math.floorMod(z,s);
                boolean flip = (hash(Math.floorDiv(x,s),0,Math.floorDiv(z,s),seed) & 1) == 0;
                double ax = a+0.5, bz = b+0.5;
                if (flip) ax = s-ax;
                double d = Math.min(Math.hypot(ax,bz), Math.hypot(s-ax,s-bz));
                first = Math.abs(d - s/2.0) < Math.max(0.65, s*0.08); break;
            }
            case "seconcentric":
                first = (((long)Math.floor(Math.hypot((double)x-centerX, (double)z-centerZ)/s)) & 1) == 0; break;
            case "sespiral":
                double radius = Math.hypot((double)x-centerX, (double)z-centerZ)/s;
                double angle = Math.atan2((double)z-centerZ, (double)x-centerX)/(Math.PI*2);
                first = (((long)Math.floor(radius - angle*4)) & 1) == 0; break;
            case "seradial":
                double sectorAngle = Math.atan2((double)z-centerZ, (double)x-centerX)/(Math.PI*2);
                first = (((long)Math.floor((sectorAngle+0.5)*12)) & 1) == 0; break;
            case "semosaic": {
                int k = hash(Math.floorDiv(x,s),0,Math.floorDiv(z,s),seed);
                return third ? k % 3 : k & 1;
            }
            case "sewave":
                first = Math.sin((v + Math.sin(u*0.8)*0.65)*Math.PI*2) > 0; break;
            case "secircuit": {
                int a = Math.floorMod(x,s), b = Math.floorMod(z,s);
                int k = hash(Math.floorDiv(x,s),0,Math.floorDiv(z,s),seed);
                first = a == s/2 || b == s/2 ||
                        ((k & 1) == 0 && Math.abs(a-s/2) <= 1 && Math.abs(b-s/2) <= 1); break;
            }
            case "sediamondlattice":
                first = Math.floorMod(x+z,s) == 0 || Math.floorMod(x-z,s) == 0; break;
            case "sefractal": {
                int a = Math.floorMod(x, 3*s), b = Math.floorMod(z, 3*s);
                first = true;
                for (int t = 3*s; t >= 3; t /= 3) {
                    if ((a*3/t)%3 == 1 && (b*3/t)%3 == 1) { first = false; break; }
                    if (t == 3) break;
                }
                break;
            }
            default: throw new IllegalArgumentException("Unknown motif " + name);
        }
        return first ? 0 : 1;
    }

    private record Cell(double edge, int id) {}
    private static Cell cells(double x, double z, int seed) {
        int ix = (int)Math.floor(x), iz = (int)Math.floor(z), id = 0;
        double first = Double.POSITIVE_INFINITY, second = first;
        for (int a=ix-2; a<=ix+2; a++) for (int b=iz-2; b<=iz+2; b++) {
            int k = hash(a,0,b,seed);
            double px = a + 0.15 + 0.7 * ((k & 65535) / 65535.0);
            double pz = b + 0.15 + 0.7 * (((k >>> 16) & 32767) / 32767.0);
            double d = (x-px)*(x-px) + (z-pz)*(z-pz);
            if (d < first) { second = first; first = d; id = k; }
            else if (d < second) second = d;
        }
        return new Cell(Math.sqrt(second) - Math.sqrt(first), id);
    }
    private static int hash(int x, int y, int z, int seed) {
        long k = (long)x * 0x9E3779B97F4A7C15L ^ (long)y * 0xC2B2AE3D27D4EB4FL ^
                (long)z * 0x165667B19E3779F9L ^ seed;
        k = (k ^ (k >>> 30)) * 0xBF58476D1CE4E5B9L;
        k = (k ^ (k >>> 27)) * 0x94D049BB133111EBL;
        return (int)(k ^ (k >>> 31)) & 0x7fffffff;
    }
    private static double smooth(double t) { return t*t*(3-2*t); }
    private static double mix(double a, double b, double t) { return a+(b-a)*t; }
    private static double noise(double x, double y, double z, int seed) {
        int ix = (int)Math.floor(x), iy = (int)Math.floor(y), iz = (int)Math.floor(z);
        double fx = smooth(x-ix), fy = smooth(y-iy), fz = smooth(z-iz);
        double a = 0, b = 0;
        for (int k=0; k<2; k++) {
            double lo = mix(value(ix,iy,iz+k,seed), value(ix+1,iy,iz+k,seed),fx);
            double hi = mix(value(ix,iy+1,iz+k,seed), value(ix+1,iy+1,iz+k,seed),fx);
            if (k == 0) a = mix(lo,hi,fy); else b = mix(lo,hi,fy);
        }
        return mix(a,b,fz);
    }
    private static double value(int x, int y, int z, int seed) {
        return hash(x,y,z,seed) / 2147483647.0;
    }
    private static double fbm(double x, double y, double z, int seed) {
        return (noise(x,y,z,seed)*4 + noise(x*2,y*2,z*2,seed+1)*2 +
                noise(x*4,y*4,z*4,seed+2)) / 7;
    }
}
