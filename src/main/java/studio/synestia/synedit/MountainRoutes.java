package studio.synestia.synedit;

import java.util.*;

/** Searches for longer alternating routes when a direct climb needs excessive grading. */
final class MountainRoutes {
    private static double error(List<PathMath.Point> points,PathRouter.Probe probe) {
        try {
            var profile=new PathProfile(PathMath.spline(points,PathMath.Curve.STRAIGHT),probe);
            double worst=0;
            for (double d=0;d<=profile.length();d+=1) {
                var p=profile.point(d);
                var cell=probe.at((int)Math.round(p.x()),(int)Math.round(p.z()),p.y());
                if (cell.kind()==PathRouter.Kind.BLOCKED) return Double.POSITIVE_INFINITY;
                worst=Math.max(worst,Math.abs(profile.height(d)-cell.y()-(cell.liquid()?1:0)));
            }
            return worst;
        } catch (IllegalArgumentException ex) { return Double.POSITIVE_INFINITY; }
    }
    static List<PathMath.Point> expand(List<PathMath.Point> marks,PathRouter.Probe probe) {
        List<PathMath.Point> out=new ArrayList<>(); out.add(marks.getFirst());
        for (int i=1;i<marks.size();i++) {
            var a=marks.get(i-1); var b=marks.get(i);
            double dx=b.x()-a.x(),dz=b.z()-a.z(),len=Math.hypot(dx,dz);
            if (len>=8 && error(List.of(a,b),probe)>2.7) {
                List<PathMath.Point> best=null; double cost=Double.POSITIVE_INFINITY;
                for (int turns:new int[]{2,4,6,8}) for (double amplitude:new double[]{4,8,12,18,26,38,52}) {
                    for (int sign:new int[]{1,-1}) {
                        List<PathMath.Point> candidate=new ArrayList<>(); candidate.add(a);
                        for (int k=1;k<=turns;k++) {
                            double t=(double)k/(turns+1), off=amplitude*sign*(k%2==1?1:-1);
                            double x=a.x()+dx*t+dz/len*off,z=a.z()+dz*t-dx/len*off;
                            var c=probe.at((int)Math.round(x),(int)Math.round(z),a.y()+t*(b.y()-a.y()));
                            candidate.add(new PathMath.Point(x,c.y(),z));
                        }
                        candidate.add(b);
                        if (error(candidate,probe)>2.7) continue;
                        double distance=0;
                        for (int k=1;k<candidate.size();k++) distance+=Math.hypot(
                                candidate.get(k).x()-candidate.get(k-1).x(),candidate.get(k).z()-candidate.get(k-1).z());
                        if (distance<cost) { cost=distance; best=candidate; }
                    }
                }
                if (best!=null) { out.addAll(best.subList(1,best.size())); continue; }
            }
            out.add(b);
        }
        return out;
    }
    private MountainRoutes() {}
}
