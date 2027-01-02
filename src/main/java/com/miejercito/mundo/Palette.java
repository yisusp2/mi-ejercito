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
            // Angeles: cuarzo, oro y cubiertas de cobre verde
            new Palette("white_concrete", "smooth_quartz", "polished_diorite", "quartz_pillar", "birch_planks", "birch_stairs", "birch_slab",
                    "waxed_oxidized_cut_copper_stairs", "waxed_oxidized_cut_copper", "birch_door", "birch_fence", "light_blue", "flowering_azalea_leaves",
                    "quartz_bricks", "quartz_stairs", "diorite_wall", "calcite", "polished_diorite"),
            // Demonios: piedra negra, ladrillo del infierno y vidrio rojo
            new Palette("deepslate_bricks", "polished_blackstone_bricks", "blackstone", "stripped_crimson_hyphae", "crimson_planks", "crimson_stairs", "crimson_slab",
                    "red_nether_brick_stairs", "red_nether_bricks", "crimson_door", "nether_brick_fence", "red", "mangrove_leaves",
                    "polished_blackstone_bricks", "polished_blackstone_brick_stairs", "polished_blackstone_brick_wall", "cobbled_deepslate", "polished_basalt"),
            // Kitsune: pilares rojos, cal y tejas oscuras
            new Palette("white_concrete", "calcite", "stone_bricks", "stripped_mangrove_log", "cherry_planks", "cherry_stairs", "cherry_slab",
                    "deepslate_tile_stairs", "deepslate_tiles", "cherry_door", "cherry_fence", "pink", "cherry_leaves",
                    "stone_bricks", "stone_brick_stairs", "stone_brick_wall", "gravel", "polished_andesite"),
    };

    private static final String[][] WALLS = {{"white_terracotta", "white_concrete", "calcite", "yellow_terracotta", "smooth_sandstone", "light_gray_terracotta"},
            {"calcite", "smooth_quartz", "white_concrete", "mossy_cobblestone"}, {"deepslate_bricks", "stone_bricks", "tuff", "polished_andesite"},
            {"bricks", "yellow_terracotta", "white_terracotta", "orange_terracotta"}, {"smooth_sandstone", "white_terracotta", "smooth_red_sandstone", "orange_terracotta"},
            {"spruce_planks", "stripped_spruce_log", "cobblestone", "dark_oak_planks"}, {"white_concrete", "quartz_bricks", "calcite"},
            {"deepslate_bricks", "deepslate_tiles", "nether_bricks"}, {"white_concrete", "calcite", "white_terracotta"}};
    private static final String[][] ROOFS = {{"brick", "dark_oak", "deepslate_tile", "brick", "spruce", "waxed_weathered_cut_copper", "mangrove"},
            {"dark_prismarine", "waxed_oxidized_cut_copper", "prismarine_brick", "warped"}, {"waxed_cut_copper", "deepslate_tile", "waxed_exposed_cut_copper", "polished_blackstone_brick"},
            {"spruce", "brick", "dark_oak"}, {"mangrove", "acacia", "waxed_cut_copper", "prismarine_brick"}, {"deepslate_tile", "spruce", "dark_oak"},
            {"waxed_oxidized_cut_copper", "warped", "prismarine_brick", "dark_prismarine"}, {"red_nether_brick", "nether_brick", "crimson", "polished_blackstone_brick"},
            {"deepslate_tile", "dark_prismarine", "dark_oak", "polished_blackstone_brick"}};
    private static final String[] COLORS = {"red", "blue", "green", "yellow", "purple", "light_blue", "orange", "cyan", "white", "pink", "black", "lime"};

    /** El aire de cada reino: muros, tejas y colores propios dentro de lo que construye su raza. */
    public Palette regional(int race, int style) {
        String w = WALLS[race][Math.floorMod(style, WALLS[race].length)], r = ROOFS[race][Math.floorMod(style / 7, ROOFS[race].length)];
        String full = r.equals("brick") || r.endsWith("_tile") || r.endsWith("_brick") ? r + "s" : r.endsWith("copper") || r.endsWith("prismarine") ? r : r + "_planks";
        return new Palette(w, wall2.equals(w) ? wall : wall2, base, log, planks, stairs, slab, r + "_stairs", full, door, fence, COLORS[Math.floorMod(style / 61, 12)], leaves,
                stone, stoneStairs, stoneWall, lane, plaza);
    }
}
