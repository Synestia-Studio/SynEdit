package studio.synestia.synedit;

import java.util.*;

public final class PathRailsCheck {
    private static void check(boolean value,String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        var line=PathMath.spline(List.of(new PathMath.Point(0,64,0),new PathMath.Point(12,64,12)),
                PathMath.Curve.GENTLE);
        var field=PathMath.rasterLine(line,3,10000);
        Map<Long,Integer> deck=new HashMap<>();
        field.forEach((key,c)-> { if (c.distance()<=2.5) deck.put(key,64); });
        var rails=PathRails.trace(line,2,deck);
        check(rails.size()>20,"diagonal rails");
        check(deck.keySet().containsAll(rails.keySet()),"rails on deck");
        var blocks=PathRails.blocks(rails);
        boolean connected=false;
        for (var p:blocks) {
            String state=PathRails.state("stone_brick_wall",p,blocks);
            if (state.contains("north=low") || state.contains("east=low") ||
                    state.contains("south=low") || state.contains("west=low")) connected=true;
        }
        check(connected,"wall connections");
        var rise=Map.of(PathMath.key(0,0),64,PathMath.key(1,0),65);
        var stepped=PathRails.blocks(rise);
        check(stepped.contains(new PathRails.Pos(0,66,0)),"step connection");
        check(PathRails.state("oak_fence",new PathRails.Pos(0,66,0),stepped).contains("east=true"),"fence connection");
    }
}
