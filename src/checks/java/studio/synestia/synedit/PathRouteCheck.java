package studio.synestia.synedit;

import java.util.List;

public final class PathRouteCheck {
    private static void check(boolean value,String message) {
        if (!value) throw new AssertionError(message);
    }
    private static PathMath.Point p(int x,int y,int z) { return new PathMath.Point(x,y,z); }
    public static void main(String[] args) {
        var options=PathOptions.defaults();
        PathRouter.Probe flat=(x,z,y)->new PathRouter.Cell(64,PathRouter.Kind.LAND);
        var straight=new PathRouter(flat,options,4).route(List.of(p(0,64,0),p(30,64,0)));
        check(straight.size()==2,"flat route");
        PathRouter.Probe tree=(x,z,y)->new PathRouter.Cell(64,
                x>=12 && x<=15 && z>=-3 && z<=3?PathRouter.Kind.BLOCKED:PathRouter.Kind.LAND);
        var detour=new PathRouter(tree,options,2).route(List.of(p(0,64,0),p(30,64,0)));
        check(detour.size()>2 && detour.stream().anyMatch(v->Math.abs(v.z())>3),"tree detour");
        PathRouter.Probe river=(x,z,y)->new PathRouter.Cell(64,
                x>=12 && x<=17?PathRouter.Kind.WATER:PathRouter.Kind.LAND);
        var bridge=new PathRouter(river,options,2).route(List.of(p(0,64,0),p(30,64,0)));
        check(bridge.size()==2,"river crossing");
        PathRouter.Probe hill=(x,z,y)->new PathRouter.Cell(64+(int)Math.floor(x*0.8),PathRouter.Kind.LAND);
        var climb=new PathRouter(hill,options,2).route(List.of(p(0,64,0),p(24,83,0)));
        check(climb.size()>2 && climb.stream().anyMatch(v->Math.abs(v.z())>3),"slope detour");
        var profile=new PathProfile(PathMath.spline(climb,options.curve()),hill);
        for (double d=1;d<profile.length();d++)
            check(Math.abs(profile.height(d)-profile.height(d-1))<=0.500001,"grade limit");
        for (var curve:PathMath.Curve.values()) {
            var line=PathMath.spline(List.of(p(0,64,0),p(8,64,5),p(16,64,0)),curve);
            check(line.getFirst().x()==0 && line.getLast().x()==16,"curve endpoints "+curve);
        }
        check(options.change("lights","off").lights()==false,"light toggle");
        check(options.change("decoration","3").decoration()==3,"density");
        var router=new PathRouter(tree,options,2);
        var snapped=router.route(List.of(p(13,64,0),p(30,64,0)));
        check(!router.notices().isEmpty() && snapped.getFirst().x()!=13,"obstructed mark snapped");
        check(PathTread.level(64.5,true)==129 && PathTread.level(64.5,false)==130,"quantized levels");
        check(PathTread.choose(129,null,null,null,null,1,0,true)
                .equals(new PathTread.Piece(65,PathTread.Shape.SLAB,0,0)),"half rise");
        check(PathTread.choose(130,130,129,130,130,1,0,true)
                .equals(new PathTread.Piece(65,PathTread.Shape.STAIR,1,0)),"east uphill");
        check(PathTread.choose(130,129,130,130,130,-1,0,true)
                .equals(new PathTread.Piece(65,PathTread.Shape.STAIR,-1,0)),"west uphill");
        check(PathTread.choose(130,130,129,126,130,1,0,true).shape()==PathTread.Shape.FULL,
                "avoid transverse ridge");
        check(PathTread.choose(-7,null,null,null,null,1,0,true).y()==-3,"negative elevation");
        check(PathTread.choose(128,128,128,128,128,1,0,true).shape()==PathTread.Shape.FULL,"level tread");
        check(PathTread.choose(130,130,129,130,130,1,0,false).shape()==PathTread.Shape.FULL,"disabled steps");
        var stair=new PathTread.Piece(65,PathTread.Shape.STAIR,1,0);
        boolean inset=false, retained=false;
        for (int x=0;x<40;x++) for (int z=0;z<12;z++) {
            var a=PathTread.inset(stair,x,z,2,2,42);
            check(a.equals(PathTread.inset(stair,x,z,2,2,42)),"stable insets");
            if (a.shape()==PathTread.Shape.SLAB) {
                check(a.y()==stair.y(),"inset stays at stair base");
                inset=true;
            } else retained=true;
        }
        check(inset && retained,"mixed stair and slab treads");
        check(!options.change("stagger","off").stagger(),"stagger toggle");
        check(PathTread.inset(new PathTread.Piece(65,PathTread.Shape.FULL,0,0),0,0,2,2,42)
                .shape()==PathTread.Shape.FULL,"preserve landings");
        check(PathTread.slab("stone_brick_stairs").equals("stone_brick_slab"),"matching slab");
    }
}
