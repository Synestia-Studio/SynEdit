package studio.synestia.synedit;

import java.util.*;

/** Rasterizes bridge rails onto cardinally connected deck cells. */
final class PathRails {
    record Pos(int x,int y,int z) {}
    private record Sample(double x,double z,double tx,double tz) {}
    private static final int[][] DIR={{0,-1},{1,0},{0,1},{-1,0}};
    private static final String[] NAMES={"north","east","south","west"};

    private static List<Sample> samples(List<PathMath.Point> line) {
        double[] d=new double[line.size()];
        for (int i=1;i<d.length;i++) d[i]=d[i-1]+Math.hypot(line.get(i).x()-line.get(i-1).x(),
                line.get(i).z()-line.get(i-1).z());
        List<Sample> out=new ArrayList<>();
        int i=0;
        for (double s=0;s<=d[d.length-1]+1e-6;s+=0.5) {
            while (i+1<d.length-1 && d[i+1]<s) i++;
            var a=line.get(i); var b=line.get(i+1);
            double len=d[i+1]-d[i];
            if (len<1e-8) continue;
            double t=Math.min(1,(s-d[i])/len);
            out.add(new Sample(a.x()+t*(b.x()-a.x()),a.z()+t*(b.z()-a.z()),
                    (b.x()-a.x())/len,(b.z()-a.z())/len));
        }
        return out;
    }

    static Map<Long,Integer> trace(List<PathMath.Point> line,double offset,Map<Long,Integer> deck) {
        Map<Long,Integer> rails=new LinkedHashMap<>();
        var samples=samples(line);
        for (int side : new int[]{-1,1}) {
            Long last=null;
            for (var s:samples) {
                double x=s.x+s.tz*offset*side,z=s.z-s.tx*offset*side;
                Long nearest=null;
                double best=1.35*1.35;
                int cx=(int)Math.round(x),cz=(int)Math.round(z);
                for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
                    int bx=cx+dx,bz=cz+dz;
                    long key=PathMath.key(bx,bz);
                    if (!deck.containsKey(key)) continue;
                    double lateral=((bx-s.x)*s.tz-(bz-s.z)*s.tx)*side;
                    if (lateral<0.25) continue;
                    double dist=(bx-x)*(bx-x)+(bz-z)*(bz-z);
                    if (dist<best) { best=dist; nearest=key; }
                }
                if (nearest==null) { last=null; continue; }
                if (last!=null && !last.equals(nearest)) {
                    var path=join(last,nearest,deck);
                    if (path.isEmpty()) { last=null; continue; }
                    for (long key:path) rails.put(key,deck.get(key));
                } else rails.put(nearest,deck.get(nearest));
                last=nearest;
            }
        }
        return rails;
    }
    private static int x(long key) { return (int)(key>>32); }
    private static int z(long key) { return (int)key; }

    // Only join through real deck cells, keeping the diagonal rail on the deck.
    private static List<Long> join(long from,long to,Map<Long,Integer> deck) {
        var queue=new ArrayDeque<Long>();
        var parent=new HashMap<Long,Long>();
        queue.add(from); parent.put(from,from);
        while (!queue.isEmpty() && parent.size()<64) {
            long n=queue.remove();
            if (n==to) {
                List<Long> result=new ArrayList<>();
                while (n!=from) { result.add(n); n=parent.get(n); }
                result.add(from);
                return result;
            }
            for (var dir:DIR) {
                long k=PathMath.key(x(n)+dir[0],z(n)+dir[1]);
                if (!deck.containsKey(k) || parent.containsKey(k) ||
                        Math.abs(x(k)-x(from))+Math.abs(z(k)-z(from))>4) continue;
                if (Math.abs(deck.get(k)-deck.get(n))>1) continue;
                parent.put(k,n); queue.add(k);
            }
        }
        return List.of();
    }

    static Set<Pos> blocks(Map<Long,Integer> rails) {
        Set<Pos> out=new LinkedHashSet<>();
        rails.forEach((key,y)-> {
            int x=x(key),z=z(key);
            out.add(new Pos(x,y+1,z));
            // Stack the lower post at a one-block change so the rail can join.
            for (var dir:DIR) {
                Integer other=rails.get(PathMath.key(x+dir[0],z+dir[1]));
                if (other!=null && other==y+1) out.add(new Pos(x,y+2,z));
            }
        });
        return out;
    }
    static String state(String material,Pos p,Set<Pos> blocks) {
        boolean wall=material.endsWith("_wall");
        if (!wall && !material.endsWith("_fence") && !material.equals("iron_bars")) return material;
        boolean[] connected=new boolean[4];
        int count=0;
        for (int i=0;i<4;i++) {
            connected[i]=blocks.contains(new Pos(p.x+DIR[i][0],p.y,p.z+DIR[i][1]));
            if (connected[i]) count++;
        }
        StringJoiner props=new StringJoiner(",",material+"[","]");
        for (int i=0;i<4;i++) props.add(NAMES[i]+"="+(wall?(connected[i]?"low":"none"):Boolean.toString(connected[i])));
        if (wall) {
            boolean straight=count==2 && ((connected[0] && connected[2]) || (connected[1] && connected[3]));
            props.add("up="+(!straight || blocks.contains(new Pos(p.x,p.y+1,p.z))));
        }
        return props.toString();
    }
    static String railMaterial(String post) {
        return post.endsWith("_wall") || post.endsWith("_fence") ? post : "iron_bars";
    }
    private PathRails() {}
}
