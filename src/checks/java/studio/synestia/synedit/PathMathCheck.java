package studio.synestia.synedit;

import java.util.List;

public final class PathMathCheck {
    private static void check(boolean value,String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        var a=new PathMath.Point(-20,64,-10);
        var b=new PathMath.Point(0,68,0);
        var c=new PathMath.Point(20,65,-10);
        var points=List.of(a,b,c);
        var spline=PathMath.spline(points);
        check(spline.getFirst().equals(a) && spline.getLast().equals(c),"endpoints");
        check(spline.stream().anyMatch(p -> Math.abs(p.x())<1e-8 && Math.abs(p.z())<1e-8),"waypoint");
        var field=PathMath.raster(points,5,10000);
        check(field.get(PathMath.key(0,0)).distance()<1e-8,"centerline");
        check(field.containsKey(PathMath.key(-20,-10)),"negative coordinates");
        check(field.values().stream().allMatch(p -> p.distance()<=5.000001),"radius");
        check(field.equals(PathMath.raster(points,5,10000)),"deterministic raster");
        boolean limited=false;
        try { PathMath.raster(points,5,10); } catch (IllegalArgumentException ex) { limited=true; }
        check(limited,"column limit");
        double n=PathMath.noise(-4.2,3.8,5,42);
        check(n>=0 && n<=1 && n==PathMath.noise(-4.2,3.8,5,42),"noise range and repeatability");
        check(Math.abs(n-PathMath.noise(-4.199,3.8,5,42))<0.001,"noise continuity");
    }
}
