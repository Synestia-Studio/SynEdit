package studio.synestia.synedit;

import java.util.*;

/** Smoothed longitudinal grade, sampled by distance along the curve. */
final class PathProfile {
    static final class Obstacle extends IllegalArgumentException {
        Obstacle(int x,int z) {
            super("The route meets an obstacle near X "+x+", Z "+z+". Move or add a waypoint.");
        }
    }
    private final double[] station, height;
    private final List<PathMath.Point> line;
    private final double[] distances;
    private record Plateau(double start,double end,double y) {}
    private final List<Plateau> plateaus=new ArrayList<>();
    private final List<Plateau> landings=new ArrayList<>();
    void addLandings() {
        for (double d=8;d<length()-4;d+=10) {
            double before=height(d-4),after=height(d+4);
            if (Math.abs(after-before)<1.5) continue;
            boolean near=false;
            for (var p:plateaus) if (d>=p.start-4 && d<=p.end+4) near=true;
            if (!near) landings.add(new Plateau(d-1,d+1,(int)Math.round(height(d)*2)/2.0));
        }
    }
    PathProfile(List<PathMath.Point> line,PathRouter.Probe probe) {
        this.line=line;
        distances=new double[line.size()];
        for (int i=1;i<line.size();i++) distances[i]=distances[i-1]+Math.hypot(
                line.get(i).x()-line.get(i-1).x(),line.get(i).z()-line.get(i-1).z());
        double length=distances[distances.length-1];
        int n=Math.max(2,(int)Math.ceil(length)+1);
        station=new double[n]; height=new double[n];
        double[] raw=new double[n], minimum=new double[n];
        for (int i=0;i<n;i++) {
            double d=length*i/(n-1); station[i]=d;
            var p=point(d);
            var cell=probe.at((int)Math.round(p.x()),(int)Math.round(p.z()),p.y());
            if (cell.kind()==PathRouter.Kind.BLOCKED)
                throw new Obstacle((int)Math.round(p.x()),(int)Math.round(p.z()));
            raw[i]=cell.y()+(cell.liquid()?1:0);
            minimum[i]=cell.liquid()?raw[i]:raw[i]-2;
        }
        // Average a short window to remove isolated one-block bumps.
        for (int i=0;i<n;i++) {
            double sum=0,weight=0;
            for (int j=Math.max(0,i-3);j<=Math.min(n-1,i+3);j++) {
                double w=4-Math.abs(i-j); sum+=raw[j]*w; weight+=w;
            }
            height[i]=Math.max(minimum[i],sum/weight);
        }
        // Limit the grade to one block of rise per two blocks of travel.
        for (int i=1;i<n;i++) height[i]=Math.max(height[i],height[i-1]-(station[i]-station[i-1])*0.5);
        for (int i=n-2;i>=0;i--) height[i]=Math.max(height[i],height[i+1]-(station[i+1]-station[i])*0.5);
    }
    void pinBridges(List<PathCrossings.Span> spans) {
        for (var span:spans) {
            double a=nearestStation(span.a()), b=nearestStation(span.b());
            plateaus.add(new Plateau(Math.min(a,b),Math.max(a,b),span.deckY()));
        }
    }
    private double nearestStation(PathMath.Point p) {
        int best=0; double dist=Double.POSITIVE_INFINITY;
        for (int i=0;i<line.size();i++) {
            double d=Math.hypot(line.get(i).x()-p.x(),line.get(i).z()-p.z());
            if (d<dist) { dist=d; best=i; }
        }
        return distances[best];
    }
    private double bridgeHeight(double d,double h) {
        double lower=Double.NEGATIVE_INFINITY,upper=Double.POSITIVE_INFINITY;
        for (var p:plateaus) {
            if (d>=p.start && d<=p.end) return p.y;
            double distance=d<p.start?p.start-d:d-p.end;
            lower=Math.max(lower,p.y-distance*0.5);
            upper=Math.min(upper,p.y+distance*0.5);
        }
        return lower>upper?Math.max(h,lower):Math.max(lower,Math.min(upper,h));
    }
    private int index(double d) {
        int i=Arrays.binarySearch(distances,Math.max(0,Math.min(distances[distances.length-1],d)));
        return i>=0?Math.min(i,distances.length-2):Math.max(0,Math.min(distances.length-2,-i-2));
    }
    PathMath.Point point(double d) {
        int i=index(d); var a=line.get(i); var b=line.get(i+1);
        double len=distances[i+1]-distances[i], t=len<1e-8?0:Math.max(0,Math.min(1,(d-distances[i])/len));
        return new PathMath.Point(a.x()+t*(b.x()-a.x()),a.y()+t*(b.y()-a.y()),a.z()+t*(b.z()-a.z()));
    }
    double length() { return distances[distances.length-1]; }
    double height(double d) {
        double h;
        if (d<=0) h=height[0];
        else if (d>=station[station.length-1]) h=height[height.length-1];
        else {
            int i=Arrays.binarySearch(station,d);
            if (i>=0) h=height[i];
            else {
                i=-i-2;
                double t=(d-station[i])/(station[i+1]-station[i]);
                h=height[i]+t*(height[i+1]-height[i]);
            }
        }
        for (var p:landings) {
            double distance=d<p.start?p.start-d:d>p.end?d-p.end:0;
            h=Math.max(p.y-distance*0.5,Math.min(p.y+distance*0.5,h));
        }
        return bridgeHeight(d,h);
    }
    double[] tangent(double d) {
        var a=point(d-1); var b=point(d+1);
        double dx=b.x()-a.x(), dz=b.z()-a.z(), len=Math.hypot(dx,dz);
        return len<1e-8?new double[]{1,0}:new double[]{dx/len,dz/len};
    }
}
