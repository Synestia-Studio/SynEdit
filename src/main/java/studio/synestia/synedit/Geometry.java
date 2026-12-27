package studio.synestia.synedit;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.ArrayList;
import java.util.List;

final class Geometry {
    private Geometry() {}

    // Catmull-Rom interpolation through the marked points.
    static List<BlockVector3> path(List<BlockVector3> points, boolean curved) {
        List<BlockVector3> result = new ArrayList<>();
        for (int i = 0; i < points.size() - 1; i++) {
            var a = points.get(Math.max(0, i - 1));
            var b = points.get(i);
            var c = points.get(i + 1);
            var d = points.get(Math.min(points.size() - 1, i + 2));
            int steps = Math.max(1, (int) Math.ceil(b.distance(c) * (curved ? 2 : 1)));
            if (steps > 20000 || result.size() + steps > 100000)
                throw new IllegalArgumentException("Path is too long");
            for (int j = 0; j < steps; j++) {
                double t = (double) j / steps;
                int x = curved ? curve(a.x(), b.x(), c.x(), d.x(), t) : lerp(b.x(), c.x(), t);
                int y = curved ? curve(a.y(), b.y(), c.y(), d.y(), t) : lerp(b.y(), c.y(), t);
                int z = curved ? curve(a.z(), b.z(), c.z(), d.z(), t) : lerp(b.z(), c.z(), t);
                addDistinct(result, BlockVector3.at(x, y, z));
            }
        }
        addDistinct(result, points.getLast());
        return result;
    }

    private static void addDistinct(List<BlockVector3> list, BlockVector3 p) {
        if (list.isEmpty() || !list.getLast().equals(p)) list.add(p);
    }

    private static int lerp(int a, int b, double t) {
        return (int) Math.round(a + (b - a) * t);
    }

    private static int curve(int a, int b, int c, int d, double t) {
        return (int) Math.round(0.5 * (2.0*b + (-a+c)*t +
                (2.0*a-5.0*b+4.0*c-d)*t*t + (-a+3.0*b-3.0*c+d)*t*t*t));
    }

    static double[] right(List<BlockVector3> path, int i) {
        var a = path.get(Math.max(0, i - 1));
        var b = path.get(Math.min(path.size() - 1, i + 1));
        double dx = b.x() - a.x(), dz = b.z() - a.z();
        double len = Math.hypot(dx, dz);
        return len == 0 ? new double[]{1, 0} : new double[]{dz / len, -dx / len};
    }
}
