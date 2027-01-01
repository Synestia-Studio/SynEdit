package studio.synestia.synedit;

public final class PatternMathCheck {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        check(PatternMath.first("secheck", 0, 0, 0, 2), "origin");
        check(!PatternMath.first("secheck", -1, 0, 0, 2), "negative checker");
        check(PatternMath.first("secheck", 0, 10, 0, 2), "floor checker");
        check(!PatternMath.first("secheck3d", 0, 2, 0, 2), "3D checker");
        check(PatternMath.first("segrid", 0, 0, 1, 2), "grid line");
        check(!PatternMath.first("segrid", 1, 0, 1, 2), "grid interior");
        check(PatternMath.first("sedots", -3, 0, 3, 2), "negative dots");
        check(!PatternMath.first("sediagonal", 2, 0, 0, 2), "diagonal band");
        check(PatternMath.first("sestripe", 0, 0, 4, 2), "stripe");
        check(PatternMath.first("sebrick", 1, 0, 0, 2), "mortar");
        check(PatternMath.first("sezigzag", 0, 0, 2, 2), "zigzag");
        check(PatternMath.first("sefloorbrick",1,100,0,3),"floor mortar");
        check(!PatternMath.first("sefloorbrick",1,100,1,3),"floor brick interior");
        check(PatternMath.first("sefloorbrick",3,0,5,3),"staggered floor joint");
        check(PatternMath.first("seherringbone",0,0,0,1) ==
                PatternMath.first("seherringbone",1,0,0,1),"horizontal herringbone tile");
        check(PatternMath.first("seherringbone",3,0,0,1) ==
                PatternMath.first("seherringbone",3,0,1,1),"vertical herringbone tile");
        check(Motifs.NAMES.size() == 30, "motif count");
        for (String name : Motifs.NAMES) {
            boolean[] seen = new boolean[3];
            for (int x = -24; x <= 24; x += 2) for (int z = -24; z <= 24; z += 2) {
                int a = Motifs.sample(name, x, x/2, z, 6, 42, 0, 0, true);
                check(a >= 0 && a < 3, name + " palette index");
                check(a == Motifs.sample(name, x, x/2, z, 6, 42, 0, 0, true), name + " deterministic");
                seen[a] = true;
            }
            check(seen[0] && seen[1], name + " must use both materials");
        }
    }
}
