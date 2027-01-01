package studio.synestia.synedit;

record BridgePalette(String deck,String trim,String rail,String support,boolean arch) {
    static BridgePalette select(WorkshopOptions settings,boolean lava) {
        String style=settings.has(WorkshopOptions.Feature.BRIDGES)?settings.bridgeStyle():"auto";
        if (lava) style="nether";
        return switch (style) {
            case "wood" -> new BridgePalette("spruce_planks","dark_oak_planks","spruce_fence","spruce_log",false);
            case "stone" -> new BridgePalette("stone_bricks","polished_andesite","stone_brick_wall","stone_bricks",true);
            case "nether" -> new BridgePalette("nether_bricks","red_nether_bricks","nether_brick_fence","polished_blackstone",true);
            case "end" -> new BridgePalette("end_stone_bricks","purpur_block","purpur_pillar","end_stone_bricks",true);
            default -> null;
        };
    }
    static int archDepth(double fraction) {
        return 1+(int)Math.floor(3*(1-Math.sin(Math.PI*Math.max(0,Math.min(1,fraction)))));
    }
    static double fraction(PathCrossings.Span span,int x,int z) {
        double dx=span.b().x()-span.a().x(),dz=span.b().z()-span.a().z();
        return ((x-span.a().x())*dx+(z-span.a().z())*dz)/(dx*dx+dz*dz);
    }
}
