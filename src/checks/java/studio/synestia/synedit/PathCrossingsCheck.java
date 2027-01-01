package studio.synestia.synedit;

import java.util.List;

public final class PathCrossingsCheck {
    private static void check(boolean value,String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        var line=PathMath.spline(List.of(new PathMath.Point(0,64,0),new PathMath.Point(18,64,4),
                new PathMath.Point(36,64,0)),PathMath.Curve.GENTLE);
        PathRouter.Probe puddle=(x,z,y)->new PathRouter.Cell(63,
                x>=10 && x<=11?PathRouter.Kind.WATER:PathRouter.Kind.LAND);
        check(PathCrossings.plan(line,puddle,2.5,true).spans().isEmpty(),"small puddle stays path");
        PathRouter.Probe river=(x,z,y)->new PathRouter.Cell(63,
                x>=10 && x<=25?PathRouter.Kind.WATER:PathRouter.Kind.LAND);
        var plan=PathCrossings.plan(line,river,2.5,true);
        check(plan.spans().size()==1,"river span");
        var span=plan.spans().getFirst();
        check(span.deckY()==64,"deck above water");
        check(span.contains((int)Math.round((span.a().x()+span.b().x())/2),
                (int)Math.round((span.a().z()+span.b().z())/2),2.5),"straight footprint");
        var profile=new PathProfile(plan.line(),river);
        profile.pinBridges(plan.spans());
        check(profile.height(profile.length()/2)==64,"level bridge");
        boolean rejected=false;
        try { PathCrossings.plan(line,river,2.5,false); }
        catch (IllegalArgumentException ex) { rejected=true; }
        check(rejected,"disabled bridge");
    }
}
