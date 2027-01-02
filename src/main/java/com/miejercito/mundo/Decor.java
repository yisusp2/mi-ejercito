package com.miejercito.mundo;

/** Adornos de calle y remates de fachada. */
public final class Decor {
    private Decor() {}

    /** Contraventanas, jardineras y faroles bajo las ventanas de la fachada y los costados. */
    public static void facade(Canvas c, int x1, int z1, int x2, int z2, int y) {
        String shutter = c.p.door().replace("_door", "_trapdoor");
        for (int x = x1; x <= x2; x++) {
            dress(c, shutter, x, y, z1, x, z1 - 1, 1, 0, "north");
            dress(c, shutter, x, y, z2, x, z2 + 1, 1, 0, "south");
        }
        for (int z = z1; z <= z2; z++) {
            dress(c, shutter, x1, y, z, x1 - 1, z, 0, 1, "west");
            dress(c, shutter, x2, y, z, x2 + 1, z, 0, 1, "east");
        }
    }

    private static void dress(Canvas c, String shutter, int x, int y, int z, int ox, int oz, int dx, int dz,
                              String facing) {
        String window = c.get(x, y, z);
        if (window == null || !window.contains("glass") || !c.empty(ox, y, oz)) return;
        String open = shutter + "[facing=" + facing + ",open=true,half=bottom]";
        for (int side : new int[] {-1, 1}) {
            if (c.empty(ox + side * dx, y, oz + side * dz)) c.set(ox + side * dx, y, oz + side * dz, open);
        }
        if (c.empty(ox, y - 1, oz)) c.set(ox, y - 1, oz, shutter + "[facing=" + facing + ",half=top]");
        String[] flowers = {"potted_poppy", "potted_dandelion", "potted_cornflower", "potted_fern",
                "potted_oxeye_daisy"};
        c.set(ox, y, oz, flowers[c.random.nextInt(flowers.length)]);
    }

    static void bench(Canvas c) {
        c.stair(1, 1, 1, c.p.stairs(), "north");
        c.stair(2, 1, 1, c.p.stairs(), "north");
        c.set(0, 1, 1, c.p.fence());
        c.set(3, 1, 1, c.p.fence());
        c.set(0, 2, 1, "lantern");
        c.set(3, 2, 1, c.p.leaves() + "[persistent=true]");
    }

    static void cart(Canvas c) {
        for (int x = 1; x <= 3; x++) c.set(x, 1, 1, c.p.slab() + "[type=top]");
        c.set(1, 1, 0, c.p.door().replace("_door", "_trapdoor") + "[facing=north,open=true,half=bottom]");
        c.set(3, 1, 0, c.p.door().replace("_door", "_trapdoor") + "[facing=north,open=true,half=bottom]");
        c.set(1, 2, 1, "hay_block");
        c.set(2, 2, 1, c.random.nextBoolean() ? "pumpkin" : "melon");
        c.set(3, 2, 1, "hay_block[axis=x]");
        c.set(4, 1, 1, c.p.fence());
    }

    static void statue(Canvas c) {
        c.fill(0, 1, 0, 4, 1, 4, c.p.stoneStairs().replace("_stairs", "_slab"));
        c.fill(1, 1, 1, 3, 2, 3, c.p.stone());
        c.set(2, 3, 2, c.p.stoneWall());
        c.set(2, 4, 2, c.p.stone());
        c.set(1, 4, 2, c.p.stoneWall());
        c.set(3, 4, 2, c.p.stoneWall());
        c.set(2, 5, 2, "chiseled_stone_bricks");
        c.set(3, 5, 2, c.p.fence());
        c.set(3, 6, 2, "lantern");
        for (int x : new int[] {0, 4}) {
            for (int z : new int[] {0, 4}) c.set(x, 1, z, c.p.leaves() + "[persistent=true]");
        }
    }

    static void flowerbed(Canvas c) {
        String[] flowers = {"poppy", "dandelion", "cornflower", "allium", "oxeye_daisy", "pink_tulip"};
        String edge = c.p.door().replace("_door", "_trapdoor");
        c.fill(1, 0, 1, 3, 0, 3, "grass_block");
        for (int i = 1; i <= 3; i++) {
            c.set(i, 1, 0, edge + "[facing=north,open=true,half=bottom]");
            c.set(i, 1, 4, edge + "[facing=south,open=true,half=bottom]");
            c.set(0, 1, i, edge + "[facing=west,open=true,half=bottom]");
            c.set(4, 1, i, edge + "[facing=east,open=true,half=bottom]");
            for (int z = 1; z <= 3; z++) c.set(i, 1, z, flowers[c.random.nextInt(flowers.length)]);
        }
        c.set(2, 1, 2, c.p.leaves() + "[persistent=true]");
        c.set(2, 2, 2, c.p.leaves() + "[persistent=true]");
    }

    static void crates(Canvas c) {
        String[] things = {"barrel[facing=up]", "hay_block", c.p.planks(), "composter", "pumpkin"};
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 2; z++) {
                if (c.random.nextInt(4) == 0) continue;
                String thing = things[c.random.nextInt(things.length)];
                // Barriles y composteras son puestos de trabajo: solo arriba, fuera del alcance
                c.set(x, 1, z, thing.startsWith("barrel") || thing.equals("composter") ? c.p.planks() : thing);
                if (c.random.nextInt(3) == 0) c.set(x, 2, z, "hay_block");
            }
        }
    }
}
