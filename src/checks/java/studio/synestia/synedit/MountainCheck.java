package studio.synestia.synedit;
import java.util.List;
public final class MountainCheck {
    public static void main(String[] args) {
        PathRouter.Probe hill=(x,z,y)->new PathRouter.Cell(64+(int)Math.floor(x*.9),PathRouter.Kind.LAND);
        var p=List.of(new PathMath.Point(0,64,0),new PathMath.Point(40,100,0));
        if (MountainRoutes.expand(p,hill).size()<=2) throw new AssertionError("switchbacks");
        if (MountainRoutes.expand(p,(x,z,y)->new PathRouter.Cell(64,PathRouter.Kind.LAND)).size()!=2)
            throw new AssertionError("flat terrain");
    }
}
