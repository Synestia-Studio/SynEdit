package studio.synestia.synedit;

import java.util.*;

/** Plans straight bridge spans across substantial water and lava crossings. */
final class PathCrossings {
    static final int MIN_WATER_LENGTH=5;
    record Span(PathMath.Point a,PathMath.Point b,int deckY,PathRouter.Kind kind,double from,double to) {
        double length() { return Math.hypot(b.x()-a.x(),b.z()-a.z()); }
        boolean contains(int x,int z,double half) {
            double len=length();
            if (len<1e-6) return false;
            double dx=(b.x()-a.x())/len,dz=(b.z()-a.z())/len;
            double along=(x-a.x())*dx+(z-a.z())*dz;
            double side=(x-a.x())*dz-(z-a.z())*dx;
            return along>=-0.15 && along<=len+0.15 && Math.abs(side)<=half+0.15;
        }
    }
    private final List<Span> spans;
    private final List<PathMath.Point> line;
    private final double half;
    private PathCrossings(List<Span> spans,List<PathMath.Point> line,double half) {
        this.spans=List.copyOf(spans); this.line=List.copyOf(line); this.half=half;
    }
    List<Span> spans() { return spans; }
    List<PathMath.Point> line() { return line; }
    Span at(int x,int z) {
        for (var span:spans) if (span.contains(x,z,half)) return span;
        return null;
    }

    private static final class Line {
        final List<PathMath.Point> points;
        final double[] d;
        Line(List<PathMath.Point> points) {
            this.points=points; d=new double[points.size()];
            for (int i=1;i<d.length;i++) d[i]=d[i-1]+Math.hypot(points.get(i).x()-points.get(i-1).x(),
                    points.get(i).z()-points.get(i-1).z());
        }
        double length() { return d[d.length-1]; }
        PathMath.Point at(double s) {
            if (s<=0) return points.getFirst();
            if (s>=length()) return points.getLast();
            int i=Arrays.binarySearch(d,s);
            if (i>=0) return points.get(i);
            i=-i-2;
            return mix(points.get(i),points.get(i+1),(s-d[i])/(d[i+1]-d[i]));
        }
    }
    private static PathMath.Point mix(PathMath.Point a,PathMath.Point b,double t) {
        return new PathMath.Point(a.x()+t*(b.x()-a.x()),a.y()+t*(b.y()-a.y()),a.z()+t*(b.z()-a.z()));
    }
    private static PathRouter.Cell cell(PathRouter.Probe probe,PathMath.Point p) {
        return probe.at((int)Math.round(p.x()),(int)Math.round(p.z()),p.y());
    }
    static PathCrossings plan(List<PathMath.Point> original,PathRouter.Probe probe,double half,boolean enabled) {
        var path=new Line(original);
        int n=(int)Math.ceil(path.length());
        var cells=new PathRouter.Cell[n+1];
        for (int i=0;i<=n;i++) cells[i]=cell(probe,path.at(i));
        List<Span> spans=new ArrayList<>();
        for (int i=0;i<=n;) {
            var kind=cells[i].kind();
            if (kind!=PathRouter.Kind.WATER && kind!=PathRouter.Kind.LAVA) { i++; continue; }
            int first=i,last=i;
            while (last+1<=n && cells[last+1].kind()==kind) last++;
            boolean bridge=kind==PathRouter.Kind.LAVA || last-first+1>=MIN_WATER_LENGTH;
            if (bridge) {
                if (!enabled) throw new IllegalArgumentException("Enable bridges for the crossing near X "
                        +(int)Math.round(path.at(first).x())+", Z "+(int)Math.round(path.at(first).z())+".");
                // Extend onto the banks when possible. Keep separate spans from overlapping.
                int start=Math.max(0,first-2),end=Math.min(n,last+2);
                if (!spans.isEmpty()) start=Math.max(start,(int)Math.ceil(spans.getLast().to())+1);
                var a=path.at(start); var b=path.at(end);
                if (Math.hypot(b.x()-a.x(),b.z()-a.z())>=1) {
                    int y=Math.max(cell(probe,a).y(),cell(probe,b).y());
                    for (int j=first;j<=last;j++) y=Math.max(y,cells[j].y()+1);
                    spans.add(new Span(a,b,y,kind,start,end));
                }
            }
            i=last+1;
        }
        if (spans.isEmpty()) return new PathCrossings(spans,original,half);
        List<PathMath.Point> straight=new ArrayList<>();
        double cursor=0;
        for (var span:spans) {
            appendOriginal(straight,path,cursor,span.from());
            int count=Math.max(1,(int)Math.ceil(span.length()*3));
            for (int j=1;j<=count;j++) straight.add(mix(span.a(),span.b(),(double)j/count));
            cursor=span.to();
        }
        appendOriginal(straight,path,cursor,path.length());
        return new PathCrossings(spans,straight,half);
    }
    private static void appendOriginal(List<PathMath.Point> out,Line line,double from,double to) {
        if (out.isEmpty()) out.add(line.at(from));
        for (int i=0;i<line.d.length;i++) if (line.d[i]>from+1e-6 && line.d[i]<to-1e-6)
            out.add(line.points.get(i));
        var end=line.at(to);
        if (!out.getLast().equals(end)) out.add(end);
    }
}
