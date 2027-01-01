package studio.synestia.synedit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Continuous spline sampling and horizontal distance fields for paths. */
final class PathMath {
    record Point(double x, double y, double z) {}
    record Column(int x, int z, double distance, double side, double y, double station) {}
    enum Curve { STRAIGHT, GENTLE, BALANCED, TIGHT }
    private PathMath() {}

    static long key(int x, int z) { return ((long)x << 32) ^ (z & 0xffffffffL); }

    static double curve(double a, double b, double c, double d, double t) {
        return 0.5 * (2*b + (-a+c)*t + (2*a-5*b+4*c-d)*t*t + (-a+3*b-3*c+d)*t*t*t);
    }

    static double shaped(double a,double b,double c,double d,double t,Curve curve) {
        if (curve==Curve.STRAIGHT) return b+(c-b)*t;
        double scale=switch(curve) { case GENTLE -> 1.25; case TIGHT -> 0.45; default -> 1.0; };
        double t2=t*t, t3=t2*t;
        return (2*t3-3*t2+1)*b+(t3-2*t2+t)*(c-a)*0.5*scale
                +(-2*t3+3*t2)*c+(t3-t2)*(d-b)*0.5*scale;
    }
    static List<Point> spline(List<Point> marks) { return spline(marks,Curve.BALANCED); }
    static List<Point> spline(List<Point> marks,Curve curve) {
        if (marks.size() < 2) throw new IllegalArgumentException("Mark at least two points");
        List<Point> out = new ArrayList<>();
        for (int i=0; i<marks.size()-1; i++) {
            Point a=marks.get(Math.max(0,i-1)), b=marks.get(i), c=marks.get(i+1),
                    d=marks.get(Math.min(marks.size()-1,i+2));
            double length=Math.hypot(c.x-b.x,c.z-b.z);
            if (length > 4096 || out.size()+Math.ceil(length*3) > 40000)
                throw new IllegalArgumentException("Path is too long");
            int steps=Math.max(1,(int)Math.ceil(length*3));
            for (int j=0; j<steps; j++) {
                double t=(double)j/steps;
                out.add(new Point(shaped(a.x,b.x,c.x,d.x,t,curve), shaped(a.y,b.y,c.y,d.y,t,curve),
                        shaped(a.z,b.z,c.z,d.z,t,curve)));
            }
        }
        out.add(marks.getLast());
        return out;
    }

    static Map<Long,Column> raster(List<Point> marks, double radius, int maxColumns) {
        return rasterLine(spline(marks),radius,maxColumns);
    }
    static Map<Long,Column> rasterLine(List<Point> line,double radius,int maxColumns) {
        Map<Long,Column> result=new HashMap<>();
        double station=0;
        for (int i=1; i<line.size(); i++) {
            Point a=line.get(i-1), b=line.get(i);
            double dx=b.x-a.x, dz=b.z-a.z, len2=dx*dx+dz*dz, len=Math.sqrt(len2);
            if (len < 1e-8) continue;
            int x0=(int)Math.floor(Math.min(a.x,b.x)-radius), x1=(int)Math.ceil(Math.max(a.x,b.x)+radius);
            int z0=(int)Math.floor(Math.min(a.z,b.z)-radius), z1=(int)Math.ceil(Math.max(a.z,b.z)+radius);
            for (int x=x0; x<=x1; x++) for (int z=z0; z<=z1; z++) {
                double t=Math.max(0,Math.min(1,((x-a.x)*dx+(z-a.z)*dz)/len2));
                double vx=x-(a.x+t*dx), vz=z-(a.z+t*dz), dist=Math.hypot(vx,vz);
                if (dist > radius) continue;
                long key=key(x,z);
                Column old=result.get(key);
                if (old == null || dist < old.distance) {
                    result.put(key,new Column(x,z,dist,(vx*dz-vz*dx)/len,
                            a.y+t*(b.y-a.y),station+t*len));
                    if (result.size()>maxColumns) throw new IllegalArgumentException("Path exceeds the column limit");
                }
            }
            station+=len;
        }
        if (result.isEmpty()) throw new IllegalArgumentException("Path points need different X/Z coordinates");
        return result;
    }

    static double hash(int x, int z, long seed) {
        long h=seed ^ (x*0x9E3779B97F4A7C15L) ^ (z*0xC2B2AE3D27D4EB4FL);
        h=(h^(h>>>30))*0xBF58476D1CE4E5B9L;
        h=(h^(h>>>27))*0x94D049BB133111EBL;
        return ((h^(h>>>31))>>>11)*0x1.0p-53;
    }

    static double noise(double x, double z, double scale, long seed) {
        double sx=x/scale, sz=z/scale;
        int ix=(int)Math.floor(sx), iz=(int)Math.floor(sz);
        double tx=sx-ix, tz=sz-iz;
        tx=tx*tx*(3-2*tx); tz=tz*tz*(3-2*tz);
        double a=hash(ix,iz,seed), b=hash(ix+1,iz,seed);
        double c=hash(ix,iz+1,seed), d=hash(ix+1,iz+1,seed);
        return (a+(b-a)*tx)*(1-tz)+(c+(d-c)*tx)*tz;
    }
}
