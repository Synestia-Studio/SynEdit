package studio.synestia.synedit;

record PathOptions(PathMath.Curve curve, boolean route, boolean bridges, boolean trees,
                   boolean edges, boolean lights, int decoration, boolean steps, boolean stagger) {
    static PathOptions defaults() {
        return new PathOptions(PathMath.Curve.GENTLE,true,true,true,true,true,2,true,true);
    }
    PathOptions change(String key,String value) {
        return switch (key) {
            case "curve" -> new PathOptions(PathMath.Curve.valueOf(value.toUpperCase(java.util.Locale.ROOT)),route,bridges,trees,edges,lights,decoration,steps,stagger);
            case "route" -> new PathOptions(curve,flag(value),bridges,trees,edges,lights,decoration,steps,stagger);
            case "bridges" -> new PathOptions(curve,route,flag(value),trees,edges,lights,decoration,steps,stagger);
            case "trees" -> new PathOptions(curve,route,bridges,flag(value),edges,lights,decoration,steps,stagger);
            case "edges" -> new PathOptions(curve,route,bridges,trees,flag(value),lights,decoration,steps,stagger);
            case "lights" -> new PathOptions(curve,route,bridges,trees,edges,flag(value),decoration,steps,stagger);
            case "steps" -> new PathOptions(curve,route,bridges,trees,edges,lights,decoration,flag(value),stagger);
            case "stagger" -> new PathOptions(curve,route,bridges,trees,edges,lights,decoration,steps,flag(value));
            case "decoration" -> {
                int n=Integer.parseInt(value);
                if (n<0 || n>3) throw new IllegalArgumentException("Decoration must be 0–3");
                yield new PathOptions(curve,route,bridges,trees,edges,lights,n,steps,stagger);
            }
            default -> throw new IllegalArgumentException("Unknown path option");
        };
    }
    private static boolean flag(String s) {
        if (s.equalsIgnoreCase("on")) return true;
        if (s.equalsIgnoreCase("off")) return false;
        throw new IllegalArgumentException("Use on or off");
    }
}
