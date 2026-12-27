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
    }
}
