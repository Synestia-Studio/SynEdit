package studio.synestia.synedit;

import java.util.*;

/** Routes between user marks over traversable terrain, using a bounded search. */
final class PathRouter {
    enum Kind { LAND, WATER, LAVA, BLOCKED }
    record Cell(int y,Kind kind) {
        boolean liquid() { return kind==Kind.WATER || kind==Kind.LAVA; }
    }
    interface Probe { Cell at(int x,int z,double expected); }
    private record Node(int x,int z) {}
    private record Visit(Node node,double cost,double estimate) {}
    private final Probe probe;
    private final PathOptions options;
    private final int clearance;
    private final List<String> notices=new ArrayList<>();
    List<String> notices() { return List.copyOf(notices); }
    PathRouter(Probe probe,PathOptions options,int width) {
        this.probe=probe; this.options=options; clearance=(int)Math.ceil(width/2.0)+1;
    }
    private boolean pass(Cell c) {
        return c.kind==Kind.LAND || (options.bridges() && c.liquid());
    }
    private Cell cell(int x,int z,double y) { return probe.at(x,z,y); }
    private boolean clear(int x,int z,double y) {
        if (!pass(cell(x,z,y))) return false;
        if (!options.trees()) return true;
        // Check diagonal edges too. A tree can sit between the four cardinal probes.
        int diagonal=(int)Math.round(clearance/Math.sqrt(2));
        int[][] offsets={{clearance,0},{-clearance,0},{0,clearance},{0,-clearance},
                {diagonal,diagonal},{diagonal,-diagonal},{-diagonal,diagonal},{-diagonal,-diagonal}};
        for (var offset:offsets)
            if (!pass(cell(x+offset[0],z+offset[1],y))) return false;
        // Also sample the interior of the corridor, where a trunk can fall
        // between the center and the outer clearance checks.
        int stride=clearance<=4?1:2;
        for (int dx=-clearance+1;dx<clearance;dx+=stride)
            for (int dz=-clearance+1;dz<clearance;dz+=stride)
                if (dx*dx+dz*dz<clearance*clearance && !pass(cell(x+dx,z+dz,y))) return false;
        return true;
    }
    private double height(Cell c) { return c.y+(c.liquid()?1:0); }
    private boolean link(int ax,int az,int bx,int bz,double ay,double by) {
        double len=Math.hypot(bx-ax,bz-az);
        if (Math.abs(height(cell(bx,bz,by))-height(cell(ax,az,ay))) > len*0.55+0.25) return false;
        int n=Math.max(1,(int)Math.ceil(len/1.5));
        double last=height(cell(ax,az,ay));
        for (int i=1;i<=n;i++) {
            double t=(double)i/n, y=ay+(by-ay)*t;
            int x=(int)Math.round(ax+(bx-ax)*t), z=(int)Math.round(az+(bz-az)*t);
            if (!clear(x,z,y)) return false;
            double h=height(cell(x,z,y));
            if (Math.abs(h-last)>2.01) return false;
            last=h;
        }
        return true;
    }
    List<PathMath.Point> route(List<PathMath.Point> marks) {
        notices.clear();
        if (!options.route()) return marks;
        List<PathMath.Point> adjusted=new ArrayList<>();
        for (int i=0;i<marks.size();i++) adjusted.add(resolveMark(marks.get(i),i+1));
        marks=adjusted;
        List<PathMath.Point> out=new ArrayList<>();
        for (int i=1;i<marks.size();i++) {
            var a=marks.get(i-1); var b=marks.get(i);
            if (Math.hypot(b.x()-a.x(),b.z()-a.z())>512)
                throw new IllegalArgumentException("Split routes longer than 512 blocks between marks");
            var part=segment(a,b);
            if (out.isEmpty()) out.add(part.getFirst());
            out.addAll(part.subList(1,part.size()));
        }
        return out;
    }
    private PathMath.Point resolveMark(PathMath.Point mark,int number) {
        int ax=(int)Math.round(mark.x()), az=(int)Math.round(mark.z());
        if (clear(ax,az,mark.y())) return mark;
        int bestX=0,bestZ=0;
        double best=Double.POSITIVE_INFINITY;
        // Search near the mark for a clear corridor of the requested width.
        // Penalize vertical changes to avoid snapping onto a different ledge.
        for (int r=1;r<=12;r++) {
            if (r*r>best) break;
            for (int dx=-r;dx<=r;dx++) for (int dz=-r;dz<=r;dz++) {
                if (Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                int x=ax+dx,z=az+dz;
                double distance=dx*dx+dz*dz;
                if (distance>=best || !clear(x,z,mark.y())) continue;
                double dy=Math.abs(height(cell(x,z,mark.y()))-mark.y());
                double score=distance+2*dy*dy;
                if (score<best) { best=score; bestX=x; bestZ=z; }
            }
        }
        if (!Double.isFinite(best))
            throw new IllegalArgumentException("Route mark "+number+" is obstructed near X "+ax+", Z "+az+
                    ". No clear corridor within 12 blocks. Move the mark or reduce width.");
        notices.add("Route mark "+number+" moved from X "+ax+", Z "+az+" to X "+bestX+", Z "+bestZ+".");
        return new PathMath.Point(bestX,height(cell(bestX,bestZ,mark.y())),bestZ);
    }
    private List<PathMath.Point> segment(PathMath.Point a,PathMath.Point b) {
        int ax=(int)Math.round(a.x()), az=(int)Math.round(a.z()), bx=(int)Math.round(b.x()), bz=(int)Math.round(b.z());
        double length=Math.hypot(bx-ax,bz-az);
        if (length<1) return List.of(a,b);
        if (!clear(ax,az,a.y()) || !clear(bx,bz,b.y()))
            throw new IllegalArgumentException("Route corridor is obstructed near X "+ax+", Z "+az+" or X "+bx+", Z "+bz+".");
        if (link(ax,az,bx,bz,a.y(),b.y()))
            return List.of(new PathMath.Point(ax,height(cell(ax,az,a.y())),az),
                    new PathMath.Point(bx,height(cell(bx,bz,b.y())),bz));
        final int step=3, margin=Math.min(64,Math.max(18,(int)(length/3)));
        int minX=Math.min(ax,bx)-margin,maxX=Math.max(ax,bx)+margin;
        int minZ=Math.min(az,bz)-margin,maxZ=Math.max(az,bz)+margin;
        Node start=new Node(ax,az);
        var open=new PriorityQueue<Visit>(Comparator.comparingDouble(Visit::estimate));
        var cost=new HashMap<Node,Double>();
        var parent=new HashMap<Node,Node>();
        cost.put(start,0.0); open.add(new Visit(start,0,length));
        Node end=null;
        int visited=0;
        while (!open.isEmpty() && visited++<16000) {
            var v=open.remove(); var n=v.node;
            if (v.cost>cost.getOrDefault(n,Double.POSITIVE_INFINITY)+1e-8) continue;
            double expected=expected(a,b,n.x,n.z);
            if (Math.hypot(bx-n.x,bz-n.z)<=step*1.5 && link(n.x,n.z,bx,bz,expected,b.y())) {
                end=n; break;
            }
            Cell from=cell(n.x,n.z,expected);
            // Longer diagonal moves allow a route to climb across a steep hillside.
            int[][] moves={{3,0},{-3,0},{0,3},{0,-3},{3,3},{3,-3},{-3,3},{-3,-3},
                    {3,6},{3,-6},{-3,6},{-3,-6},{6,3},{6,-3},{-6,3},{-6,-3}};
            for (var move:moves) {
                int dx=move[0], dz=move[1];
                int x=n.x+dx,z=n.z+dz;
                if (x<minX || x>maxX || z<minZ || z>maxZ) continue;
                double ey=expected(a,b,x,z);
                if (!clear(x,z,ey) || !link(n.x,n.z,x,z,expected,ey)) continue;
                Cell to=cell(x,z,ey);
                double dist=Math.hypot(dx,dz), slope=Math.abs(height(to)-height(from))/dist;
                // Steep routes prefer contour travel, producing switchbacks where space permits.
                double deviation=distanceToLine(a,b,x,z);
                double next=v.cost+dist*(1+12*slope*slope+(to.liquid()?1.8:0)+0.012*deviation);
                var dest=new Node(x,z);
                if (next>=cost.getOrDefault(dest,Double.POSITIVE_INFINITY)) continue;
                cost.put(dest,next); parent.put(dest,n);
                open.add(new Visit(dest,next,next+Math.hypot(bx-x,bz-z)));
            }
        }
        if (end==null) throw new IllegalArgumentException("No clear route between X "+ax+", Z "+az+" and X "+bx+", Z "+bz+". Add a waypoint or reduce width.");
        List<Node> nodes=new ArrayList<>();
        for (Node n=end;n!=null;n=parent.get(n)) nodes.add(n);
        Collections.reverse(nodes);
        if (!nodes.getLast().equals(new Node(bx,bz))) nodes.add(new Node(bx,bz));
        List<PathMath.Point> result=new ArrayList<>();
        for (int i=0;i<nodes.size();i++) {
            var n=nodes.get(i);
            if (i>0 && i<nodes.size()-1) {
                var prev=nodes.get(i-1); var next=nodes.get(i+1);
                int ux=n.x-prev.x, uz=n.z-prev.z, vx=next.x-n.x, vz=next.z-n.z;
                if (ux*vz==uz*vx && ux*vx+uz*vz>0) continue;
            }
            double y=height(cell(n.x,n.z,expected(a,b,n.x,n.z)));
            result.add(new PathMath.Point(n.x,y,n.z));
        }
        return result;
    }
    private static double expected(PathMath.Point a,PathMath.Point b,int x,int z) {
        double dx=b.x()-a.x(), dz=b.z()-a.z(), len=dx*dx+dz*dz;
        double t=len==0?0:Math.max(0,Math.min(1,((x-a.x())*dx+(z-a.z())*dz)/len));
        return a.y()+t*(b.y()-a.y());
    }
    private static double distanceToLine(PathMath.Point a,PathMath.Point b,int x,int z) {
        double dx=b.x()-a.x(), dz=b.z()-a.z(), len=dx*dx+dz*dz;
        double t=len==0?0:Math.max(0,Math.min(1,((x-a.x())*dx+(z-a.z())*dz)/len));
        return Math.hypot(x-a.x()-t*dx,z-a.z()-t*dz);
    }
}
