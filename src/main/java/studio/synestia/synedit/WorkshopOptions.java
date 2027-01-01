package studio.synestia.synedit;

import java.util.*;

record WorkshopOptions(Set<Feature> enabled,String bridgeStyle,String preset,String module,int endWidth,
                       String pattern) {
    enum Feature {
        SWITCHBACKS("Mountain switchbacks","IRON_PICKAXE"),
        JUNCTIONS("Path junctions","CROSSBOW"),
        BRIDGES("Bridge styles","OAK_LOG"),
        RETAINING("Retaining walls","STONE_BRICK_WALL"),
        STAIRS("Smart stairs","STONE_BRICK_STAIRS"),
        TREES("Tree preservation","OAK_SAPLING"),
        GARDENS("Decorative gardens","FLOWERING_AZALEA"),
        DRAINAGE("Drainage","WATER_BUCKET"),
        WIDTH("Variable width","RULER"),
        PATTERNS("Custom patterns","PAINTING"),
        MODULES("Schematic modules","STRUCTURE_BLOCK"),
        LIVE("Live editing","SPYGLASS"),
        DIAGNOSTICS("Terrain diagnostics","COMPASS"),
        PRESETS("Dimension presets","ENDER_EYE"),
        REPAIR("Path repair","ANVIL");
        static final int RELEASED=10;
        boolean available() { return ordinal()<RELEASED; }
        final String label,icon;
        Feature(String label,String icon) { this.label=label; this.icon=icon; }
    }
    WorkshopOptions { enabled=Set.copyOf(enabled); }
    static WorkshopOptions defaults() {
        var all=EnumSet.allOf(Feature.class);
        all.remove(Feature.WIDTH); all.remove(Feature.DRAINAGE); all.remove(Feature.MODULES);
        return new WorkshopOptions(all,"auto","overworld","",5,"none");
    }
    boolean has(Feature f) { return enabled.contains(f); }
    WorkshopOptions toggle(Feature f) {
        if (!f.available()) throw new IllegalArgumentException("Feature is not available yet");
        var copy=EnumSet.noneOf(Feature.class); copy.addAll(enabled);
        if (!copy.remove(f)) copy.add(f);
        return new WorkshopOptions(copy,bridgeStyle,preset,module,endWidth,pattern);
    }
    WorkshopOptions setting(String key,String value) {
        return switch(key) {
            case "bridge" -> new WorkshopOptions(enabled,value,preset,module,endWidth,pattern);
            case "preset" -> new WorkshopOptions(enabled,bridgeStyle,value,module,endWidth,pattern);
            case "module" -> new WorkshopOptions(enabled,bridgeStyle,preset,value,endWidth,pattern);
            case "width" -> new WorkshopOptions(enabled,bridgeStyle,preset,module,Integer.parseInt(value),pattern);
            case "pattern" -> new WorkshopOptions(enabled,bridgeStyle,preset,module,endWidth,value);
            default -> throw new IllegalArgumentException("Unknown workshop setting");
        };
    }
}
