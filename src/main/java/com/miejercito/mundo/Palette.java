package com.miejercito.mundo;

/** Materiales de cada cultura. El orden sigue al de las razas. */
public record Palette(String wall, String wall2, String base, String log, String planks, String stairs, String slab,
                      String roofStairs, String roof, String door, String fence, String color, String leaves,
                      String stone, String stoneStairs, String stoneWall, String lane, String plaza) {

    /** La misma cultura con otro tipo de teja. */
    public Palette roofed(int variant) {
        String[][] roofs = {{roofStairs, roof}, {roofStairs, roof}, {"brick_stairs", "bricks"},
                {"deepslate_tile_stairs", "deepslate_tiles"}, {"mangrove_stairs", "mangrove_planks"},
                {"spruce_stairs", "spruce_planks"}};
        String[] r = roofs[Math.floorMod(variant, roofs.length)];
        return new Palette(wall, wall2, base, log, planks, stairs, slab, r[0], r[1], door, fence, color, leaves,
                stone, stoneStairs, stoneWall, lane, plaza);
    }

    private Palette of(String wall, String wall2, String base, String log, String planks, String leaves, String stone,
                       String stoneStairs, String stoneWall, String lane, String plaza) {
        String wood = planks.replace("_planks", "");
        boolean same = planks.equals(planks());
        return new Palette(wall, wall2, base, log, planks, same ? stairs : wood + "_stairs", same ? slab : wood + "_slab", roofStairs, roof,
                same ? door : wood + "_door", same ? fence : wood + "_fence", color, leaves, stone, stoneStairs, stoneWall, lane, plaza);
    }

    /**
     * La misma cultura, construyendo con lo que da el lugar: la piedra y el arbolado son los del sitio, y los
     * tejados y colores los suyos. Los lugares son los de {@code Geography.setting}.
     */
    public Palette local(int place) {
        return switch (place) {
            // Desierto: arenisca
            case 1 -> of("smooth_sandstone", wall, "sandstone", "stripped_acacia_log", "acacia_planks", "acacia_leaves", "cut_sandstone",
                    "sandstone_stairs", "sandstone_wall", "packed_mud", "smooth_sandstone");
            // Nieve: piedra y madera oscura
            case 2 -> of(wall, wall2, "cobblestone", "spruce_log", "spruce_planks", "spruce_leaves", "stone_bricks", "stone_brick_stairs",
                    "stone_brick_wall", "gravel", "polished_andesite");
            // Selva: ladrillo con musgo y madera de selva
            case 3 -> of(wall, wall2, "mossy_cobblestone", "jungle_log", "jungle_planks", "jungle_leaves", "mossy_stone_bricks",
                    "mossy_stone_brick_stairs", "mossy_stone_brick_wall", "moss_block", "mossy_stone_bricks");
            // Alta montana: andesita y pizarra
            case 4 -> of(wall, wall2, "cobbled_deepslate", "spruce_log", planks, "spruce_leaves", "polished_andesite",
                    "polished_andesite_stairs", "andesite_wall", "andesite", "stone_bricks");
            // Costa: casas blancas sobre piedra clara
            case 5 -> of("white_concrete", "light_blue_terracotta", "diorite", log, planks, leaves, "polished_diorite",
                    "polished_diorite_stairs", "diorite_wall", "gravel", "smooth_stone");
            // Tierras rojas: arenisca roja y barro
            case 6 -> of("terracotta", "white_terracotta", "red_sandstone", "stripped_acacia_log", "acacia_planks", "acacia_leaves",
                    "cut_red_sandstone", "red_sandstone_stairs", "red_sandstone_wall", "packed_mud", "smooth_red_sandstone");
            default -> this;
        };
    }

    public static final Palette[] ALL = {
            // Humanos: entramado claro y tejados de roble oscuro
            new Palette("white_terracotta", "bricks", "cobblestone", "oak_log", "spruce_planks", "oak_stairs",
                    "oak_slab", "dark_oak_stairs", "dark_oak_planks", "oak_door", "oak_fence", "red", "oak_leaves",
                    "stone_bricks", "stone_brick_stairs", "stone_brick_wall", "gravel", "stone_bricks"),
            // Elfos: piedra blanca, abedul y tejados verdes azulados
            new Palette("calcite", "smooth_quartz", "mossy_stone_bricks", "stripped_birch_log", "birch_planks",
                    "birch_stairs", "birch_slab", "dark_prismarine_stairs", "dark_prismarine", "birch_door",
                    "birch_fence", "green", "flowering_azalea_leaves", "quartz_bricks", "quartz_stairs",
                    "mossy_stone_brick_wall", "moss_block", "smooth_quartz"),
            // Enanos: pizarra profunda y cobre
            new Palette("deepslate_bricks", "stone_bricks", "polished_blackstone", "polished_basalt",
                    "spruce_planks", "spruce_stairs", "spruce_slab", "waxed_cut_copper_stairs", "waxed_cut_copper",
                    "spruce_door", "nether_brick_fence", "orange", "spruce_leaves", "polished_blackstone_bricks",
                    "polished_blackstone_brick_stairs", "polished_blackstone_brick_wall", "cobbled_deepslate",
                    "polished_andesite"),
            // Perro: ladrillo y roble
            new Palette("bricks", "yellow_terracotta", "stone_bricks", "stripped_oak_log", "oak_planks",
                    "oak_stairs", "oak_slab", "spruce_stairs", "spruce_planks", "oak_door", "spruce_fence", "yellow",
                    "oak_leaves", "stone_bricks", "stone_brick_stairs", "stone_brick_wall", "coarse_dirt",
                    "cobblestone"),
            // Gato: arenisca y acacia
            new Palette("smooth_sandstone", "white_terracotta", "cut_sandstone", "stripped_acacia_log",
                    "acacia_planks", "acacia_stairs", "acacia_slab", "mangrove_stairs", "mangrove_planks",
                    "acacia_door", "acacia_fence", "purple", "acacia_leaves", "cut_sandstone", "sandstone_stairs",
                    "sandstone_wall", "packed_mud", "smooth_sandstone"),
            // Lobo: maderos oscuros y piedra musgosa
            new Palette("spruce_planks", "stripped_spruce_log", "mossy_cobblestone", "spruce_log", "dark_oak_planks",
                    "dark_oak_stairs", "dark_oak_slab", "deepslate_tile_stairs", "deepslate_tiles", "spruce_door",
                    "spruce_fence", "blue", "spruce_leaves", "cobblestone", "cobblestone_stairs", "cobblestone_wall",
                    "gravel", "andesite"),
    };
}
