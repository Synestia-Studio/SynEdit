package studio.synestia.synedit;

final class PatternMath {
    private PatternMath() {}
    static boolean first(String kind, int px, int py, int pz, int size) {
        int x = Math.floorDiv(px, size), y = Math.floorDiv(py, size), z = Math.floorDiv(pz, size);
        return switch (kind) {
            case "secheck" -> ((x + z) & 1) == 0;
            case "secheck3d" -> ((x + y + z) & 1) == 0;
            case "sestripe" -> (x & 1) == 0;
            case "segrid" -> Math.floorMod(px, size + 1) == 0 || Math.floorMod(pz, size + 1) == 0;
            case "sediagonal" -> (Math.floorDiv(px + pz, size) & 1) == 0;
            case "sedots" -> Math.floorMod(px, size + 1) == 0 && Math.floorMod(pz, size + 1) == 0;
            case "sezigzag" -> Math.floorMod(px + Math.abs(Math.floorMod(pz, 2 * size) - size), 2 * size) < size;
            case "sefloorbrick" -> Math.floorMod(pz,size+1)==0 ||
                    Math.floorMod(px + Math.floorDiv(pz,size+1)*size,2*size)==0;
            case "seherringbone" -> {
                int r=Math.floorMod(x-z,4);
                int startX=r<2?x-r:x;
                int startZ=r<2?z:z-(3-r);
                yield ((Math.floorDiv(startX,2)+Math.floorDiv(startZ,2)) & 1)==0;
            }
            case "sebrick" -> Math.floorMod(py, size + 1) == 0 ||
                    Math.floorMod(px + Math.floorDiv(py, size + 1) * size, 2 * size) == 0;
            default -> throw new IllegalArgumentException("Unknown pattern " + kind);
        };
    }
}
