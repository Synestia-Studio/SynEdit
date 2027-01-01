package studio.synestia.synedit;

final class PathWidths {
    static double half(double station,double length,int start,int end) {
        double t=length<=0?0:Math.max(0,Math.min(1,station/length));
        t=t*t*(3-2*t);
        return (start+(end-start)*t)/2;
    }
    private PathWidths() {}
}
