package studio.synestia.synedit;

import java.util.*;

final class PathDiagnostics {
    record Finding(int x,int y,int z,String reason) {}
    static List<Finding> inspect(List<PathMath.Point> marks,PathRouter.Probe probe) {
        var line=PathMath.spline(marks,PathMath.Curve.STRAIGHT);
        var columns=PathMath.rasterLine(line,0.6,20000).values().stream()
                .sorted(Comparator.comparingDouble(PathMath.Column::station)).toList();
        List<Finding> out=new ArrayList<>();
        PathMath.Column previous=null; PathRouter.Cell last=null;
        for (var c:columns) {
            var cell=probe.at(c.x(),c.z(),c.y());
            String reason=null;
            if (cell.kind()==PathRouter.Kind.BLOCKED) reason="obstacle";
            else if (cell.liquid()) reason=cell.kind().name().toLowerCase(Locale.ROOT);
            else if (previous!=null && last!=null && Math.abs(cell.y()-last.y())>
                    Math.max(0.5,(c.station()-previous.station())*0.55)+0.01) reason="steep grade";
            if (reason!=null && out.size()<64) out.add(new Finding(c.x(),cell.y(),c.z(),reason));
            previous=c; last=cell;
        }
        return out;
    }
}
