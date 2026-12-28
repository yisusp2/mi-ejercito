package com.miejercito.mundo;

import java.util.Random;

/** Dibuja cada tipo de edificio con variaciones. */
public final class Architecture {
    private Architecture() {}

    public static final String[] JOBS = {"campesino", "lenador", "minero", "fundidor", "armero", "mercader", "pescador",
            "pastor", "carnicero", "panadero", "constructor", "curandero", "bibliotecario", "sastre", "alquimista",
            "cazador"};

    /** Ancho y fondo de cada tipo. */
    public static int[] size(String type, long seed) {
        Random r = new Random(seed ^ 0x5151L);
        return switch (type) {
            case "house" -> new int[] {9 + 2 * r.nextInt(2), 9 + 2 * r.nextInt(2)};
            case "shop" -> new int[] {11, 12};
            case "tavern" -> new int[] {17, 15};
            case "temple" -> new int[] {15, 25};
            case "barracks" -> new int[] {19, 13};
            case "manor" -> new int[] {29, 27};
            case "mansion" -> new int[] {41, 35};
            case "palace" -> new int[] {69, 59};
            case "stall" -> new int[] {7, 7};
            case "well" -> new int[] {9, 9};
            case "fountain" -> new int[] {13, 13};
            case "tower" -> new int[] {9, 9};
            case "tree" -> new int[] {5, 5};
            default -> new int[] {1, 1};
        };
    }

    public static Canvas build(String type, long seed, Palette palette) {
        int[] size = size(type, seed);
        Canvas c = new Canvas(size[0], size[1], palette, new Random(seed));
        if (type.startsWith("shop_")) return build(type.substring(5), seed, palette, "shop");
        switch (type) {
            case "house" -> house(c);
            case "tavern" -> tavern(c);
            case "temple" -> temple(c);
            case "barracks" -> barracks(c);
            case "manor" -> manor(c);
            case "mansion" -> mansion(c);
            case "palace" -> palace(c);
            case "stall" -> stall(c);
            case "well" -> well(c);
            case "fountain" -> fountain(c);
            case "tower" -> tower(c);
            case "tree" -> tree(c);
            case "lamp" -> lamp(c);
            default -> {}
        }
        c.settle();
        return c;
    }

    private static Canvas build(String job, long seed, Palette palette, String base) {
        int[] size = size(base, seed);
        Canvas c = new Canvas(size[0], size[1], palette, new Random(seed));
        shop(c, job);
        c.settle();
        return c;
    }

    // ---------- Habitaciones ----------

    private static void bedroom(Canvas c, int x1, int z1, int x2, int z2, int y, String loot) {
        for (int x = x1; x <= x2; x += 3) {
            c.bed(x, y, z2 - 1);
            if (x + 1 <= x2) c.set(x + 1, y, z2, "bookshelf");
        }
        c.chest(x1, y, z1, "south", loot);
        c.set(x2, y, z1, "crafting_table");
        for (int x = x1 + 1; x < x2; x++) {
            for (int z = z1 + 1; z < z2 - 1; z++) if (c.empty(x, y, z)) c.set(x, y, z, c.p.color() + "_carpet");
        }
    }

    private static void dining(Canvas c, int x1, int z1, int x2, int z2, int y) {
        int mz = (z1 + z2) / 2;
        for (int x = x1 + 2; x <= x2 - 2; x++) {
            c.table(x, y, mz);
            c.stair(x, y, mz - 1, c.p.stairs(), "north");
            c.stair(x, y, mz + 1, c.p.stairs(), "south");
            if ((x - x1) % 3 == 0) c.set(x, y + 1, mz, c.random.nextBoolean() ? "cake" : "lantern");
        }
    }

    private static void library(Canvas c, int x1, int z1, int x2, int z2, int y) {
        for (int x = x1; x <= x2; x++) c.fill(x, y, z2, x, y + 2, z2, "bookshelf");
        for (int z = z1 + 2; z <= z2 - 2; z += 3) {
            c.fill(x1, y, z, x1, y + 2, z, "bookshelf");
            c.fill(x2, y, z, x2, y + 2, z, "bookshelf");
        }
        c.set((x1 + x2) / 2, y, (z1 + z2) / 2, "lectern[facing=north]");
        c.table((x1 + x2) / 2 + 2, y, (z1 + z2) / 2);
    }

    private static void storeroom(Canvas c, int x1, int z1, int x2, int z2, int y, String loot) {
        for (int x = x1; x <= x2; x += 2) {
            c.set(x, y, z2, "barrel[facing=up]");
            if (c.random.nextBoolean()) c.set(x, y + 1, z2, "barrel[facing=up]");
        }
        c.chest(x1, y, z1 + 1, "east", loot);
        c.chest(x2, y, z1 + 1, "west", loot);
        c.set((x1 + x2) / 2, y, (z1 + z2) / 2, "smoker[facing=north]");
    }

    private static void furnish(Canvas c, int kind, int x1, int z1, int x2, int z2, int y, String loot) {
        switch (Math.floorMod(kind, 4)) {
            case 0 -> bedroom(c, x1, z1, x2, z2, y, loot);
            case 1 -> dining(c, x1, z1, x2, z2, y);
            case 2 -> library(c, x1, z1, x2, z2, y);
            default -> storeroom(c, x1, z1, x2, z2, y, loot);
        }
    }

    /**
     * Cuerpo de un gran edificio: varios pisos con ventanales, habitaciones separadas,
     * lamparas de arana y tejado. Los muros exteriores van de (x1,z1) a (x2,z2).
     */
    private static void wing(Canvas c, int x1, int z1, int x2, int z2, int floors, int h, String wall, String loot) {
        for (int f = 0; f < floors; f++) {
            int y = f * h;
            c.fill(x1, y, z1, x2, y, z2, c.p.planks());
            c.walls(x1, z1, x2, z2, y + 1, h - 1, wall, f == 0, h >= 6 ? 3 : 2);
            c.ring(x1, y, z1, x2, z2, c.p.stone());
            // Tabiques con paso
            boolean wide = x2 - x1 >= z2 - z1;
            int length = wide ? x2 - x1 : z2 - z1;
            int rooms = Math.max(1, length / 9);
            for (int i = 1; i < rooms; i++) {
                int cut = (wide ? x1 : z1) + i * length / rooms;
                if (wide) {
                    c.fill(cut, y + 1, z1 + 1, cut, y + h - 1, z2 - 1, wall);
                    int mid = (z1 + z2) / 2;
                    c.fill(cut, y + 1, mid - 1, cut, y + 3, mid + 1, "air");
                } else {
                    c.fill(x1 + 1, y + 1, cut, x2 - 1, y + h - 1, cut, wall);
                    int mid = (x1 + x2) / 2;
                    c.fill(mid - 1, y + 1, cut, mid + 1, y + 3, cut, "air");
                }
            }
            for (int i = 0; i < rooms; i++) {
                int from = (wide ? x1 : z1) + i * length / rooms + 1;
                int to = (wide ? x1 : z1) + (i + 1) * length / rooms - 1;
                int ax = wide ? from : x1 + 1, bx = wide ? to : x2 - 1;
                int az = wide ? z1 + 1 : from, bz = wide ? z2 - 1 : to;
                if (bx - ax < 3 || bz - az < 3) continue;
                furnish(c, i + f + c.random.nextInt(2), ax, az, bx, bz, y + 1, loot);
                c.chandelier((ax + bx) / 2, y + h, (az + bz) / 2, h >= 6 ? 2 : 1);
            }
        }
        c.fill(x1, floors * h, z1, x2, floors * h, z2, c.p.planks());
    }

    /** Torre con puerta al norte, pisos con escalera de mano, almenas o capitel. */
    private static void keepTower(Canvas c, int x1, int z1, int size, int height, boolean roofed) {
        int x2 = x1 + size - 1, z2 = z1 + size - 1, mx = x1 + size / 2;
        c.fill(x1, 0, z1, x2, 0, z2, c.p.stone());
        for (int y = 1; y <= height; y++) {
            c.fill(x1 + 1, y, z1 + 1, x2 - 1, y, z2 - 1, y % 6 == 0 ? c.p.planks() : "air");
            c.ring(x1, y, z1, x2, z2, y % 6 == 0 ? c.p.base() : c.p.stone());
            if (y % 6 == 3) {
                c.set(mx, y, z1, "glass_pane");
                c.set(mx, y, z2, "glass_pane");
                c.set(x1, y, z1 + size / 2, "glass_pane");
                c.set(x2, y, z1 + size / 2, "glass_pane");
                c.lantern(mx, y + 2, z1 + size / 2);
            }
        }
        for (int y = 1; y <= height; y++) c.set(x1 + 1, y, z2 - 1, "ladder[facing=east]");
        c.door(mx, 1, z1, "south", "left");
        if (roofed) {
            c.fill(x1, height + 1, z1, x2, height + 1, z2, c.p.stone());
            c.spire(x1, z1, x2, z2, height + 2);
        } else {
            c.battlements(x1, z1, x2, z2, height + 1);
        }
    }

    // ---------- Edificios corrientes ----------

    private static void house(Canvas c) {
        int x1 = 1, z1 = 1, x2 = c.width - 2, z2 = c.depth - 2, mx = c.width / 2;
        int floors = c.random.nextInt(3) == 0 ? 2 : 1;
        String wall = c.random.nextInt(3) == 0 ? c.p.wall2() : c.p.wall();
        int h = 4;
        c.fill(x1, 0, z1, x2, 0, z2, c.p.planks());
        for (int f = 0; f < floors; f++) {
            c.fill(x1, f * h, z1, x2, f * h, z2, c.p.planks());
            c.walls(x1, z1, x2, z2, f * h + 1, h - 1, wall, f == 0, 1);
            c.lantern(mx, f * h + h - 1, (z1 + z2) / 2);
        }
        int top = floors * h;
        c.fill(x1, top, z1, x2, top, z2, c.p.planks());
        int roof = c.random.nextInt(3);
        if (roof == 0) c.gable(x1, z1, x2, z2, top, true, wall);
        else if (roof == 1) c.gable(x1, z1, x2, z2, top, false, wall);
        else c.hip(x1, z1, x2, z2, top);
        c.door(mx, 1, z1, "south", "left");
        c.set(mx, 1, z1 + 1, "air");
        // Flores y farol en la fachada
        c.set(mx - 2, 0, 0, "grass_block");
        c.set(mx - 2, 1, 0, c.random.nextBoolean() ? "poppy" : "dandelion");
        c.set(mx + 2, 0, 0, "grass_block");
        c.set(mx + 2, 1, 0, c.random.nextBoolean() ? "cornflower" : "azure_bluet");
        int by = (floors - 1) * h + 1;
        if (floors == 2) {
            for (int y = 1; y <= h; y++) c.set(x2 - 1, y, (z1 + z2) / 2, "ladder[facing=west]");
        }
        c.bed(x1 + 1, by, z2 - 2);
        if (c.random.nextBoolean()) c.bed(x2 - 1, by, z2 - 2);
        c.chest(x1 + 1, 1, z2 - 1, "north", "casa");
        c.table(x1 + 1, 1, z1 + 2);
        c.stair(x1 + 1, 1, z1 + 1, c.p.stairs(), "north");
        c.set(x2 - 1, 1, z1 + 1, "crafting_table");
        c.set(x2 - 1, 1, z1 + 2, c.random.nextBoolean() ? "furnace[facing=west]" : "barrel[facing=up]");
        if (c.random.nextBoolean()) {
            c.fill(x2 - 1, 1, z2 - 1, x2 - 1, top + 4, z2 - 1, "bricks");
            c.set(x2 - 1, top + 5, z2 - 1, "campfire");
        }
        if (c.random.nextInt(5) < 3) c.spawn(mx, 1, (z1 + z2) / 2, "citizen");
    }

    private static void shop(Canvas c, String job) {
        int x1 = 1, z1 = 3, x2 = c.width - 2, z2 = c.depth - 2, mx = c.width / 2;
        String wall = c.random.nextBoolean() ? c.p.wall() : c.p.wall2();
        c.fill(x1, 0, 0, x2, 0, z2, c.p.planks());
        c.walls(x1, z1, x2, z2, 1, 4, wall, true, 2);
        c.fill(x1, 5, z1, x2, 5, z2, c.p.planks());
        if (c.random.nextBoolean()) c.gable(x1, z1, x2, z2, 5, true, wall);
        else c.hip(x1, z1, x2, z2, 5);
        c.door(mx, 1, z1, "south", "left");
        // Toldo a rayas con su mostrador
        for (int x = x1; x <= x2; x++) {
            String wool = x % 2 == 0 ? c.p.color() + "_wool" : "white_wool";
            c.set(x, 4, 1, wool);
            c.set(x, 4, 2, wool);
        }
        c.fill(x1, 1, 1, x1, 3, 1, c.p.fence());
        c.fill(x2, 1, 1, x2, 3, 1, c.p.fence());
        c.set(x1 + 1, 1, 1, "barrel[facing=up]");
        c.set(x2 - 1, 1, 1, "barrel[facing=up]");
        // Mesa del oficio, cofre y ajuar
        c.set(mx, 1, z2 - 1, "miejercito:mesa_" + job);
        c.chest(mx + 1, 1, z2 - 1, "north", "taller");
        c.table(x1 + 1, 1, z2 - 1);
        c.set(x1 + 1, 2, z2 - 1, "flower_pot");
        c.fill(x2 - 1, 1, z2 - 1, x2 - 1, 2, z2 - 1, "bookshelf");
        c.lantern(mx, 4, (z1 + z2) / 2);
        c.spawn(mx, 1, z1 + 2, "citizen");
    }

    private static void tavern(Canvas c) {
        int x1 = 1, z1 = 1, x2 = c.width - 2, z2 = c.depth - 2, mx = c.width / 2;
        c.fill(x1, 0, z1, x2, 0, z2, c.p.planks());
        c.walls(x1, z1, x2, z2, 1, 4, c.p.base(), true, 2);
        c.fill(x1, 5, z1, x2, 5, z2, c.p.planks());
        c.walls(x1, z1, x2, z2, 6, 4, c.p.wall(), false, 2);
        c.fill(x1, 10, z1, x2, 10, z2, c.p.planks());
        c.gable(x1, z1, x2, z2, 10, true, c.p.wall());
        c.door(mx - 1, 1, z1, "south", "left");
        c.door(mx, 1, z1, "south", "right");
        // Barra y toneles
        c.fill(x1 + 2, 1, z2 - 3, x2 - 6, 1, z2 - 3, c.p.log() + "[axis=x]");
        for (int x = x1 + 2; x <= x2 - 6; x += 2) c.fill(x, 1, z2 - 1, x, 2, z2 - 1, "barrel[facing=north]");
        for (int x : new int[] {x1 + 3, mx, x2 - 3}) {
            for (int z : new int[] {z1 + 3, z1 + 6}) {
                c.table(x, 1, z);
                c.stair(x - 1, 1, z, c.p.stairs(), "west");
                c.stair(x + 1, 1, z, c.p.stairs(), "east");
            }
        }
        c.chandelier(mx - 3, 5, z1 + 4, 1);
        c.chandelier(mx + 3, 5, z1 + 4, 1);
        c.chest(x2 - 1, 1, z2 - 1, "west", "casa");
        // Habitaciones arriba
        for (int x = x1 + 1; x <= x2 - 2; x += 3) c.bed(x, 6, z2 - 2);
        c.staircase(x2 - 3, z2 - 7, 0, 5);
        c.lantern(mx, 9, (z1 + z2) / 2);
        c.spawn(mx, 1, z2 - 2, "citizen");
        c.spawn(mx - 2, 1, z1 + 4, "citizen");
    }

    private static void temple(Canvas c) {
        int x1 = 2, z1 = 5, x2 = c.width - 3, z2 = c.depth - 2, mx = c.width / 2;
        c.fill(x1, 0, z1, x2, 0, z2, c.p.stone());
        c.walls(x1, z1, x2, z2, 1, 8, c.p.stone(), true, 5);
        c.fill(x1, 9, z1, x2, 9, z2, c.p.planks());
        c.gable(x1, z1, x2, z2, 9, false, c.p.stone());
        // Campanario en la entrada
        keepTower(c, mx - 3, 0, 7, 17, true);
        c.door(mx, 1, 6, "south", "left");
        c.fill(mx, 1, z1, mx, 3, 6, "air");
        c.door(mx, 1, z1, "south", "left");
        c.set(mx, 14, 3, "bell[attachment=floor]");
        // Nave: alfombra, bancos, columnas y altar
        c.fill(mx, 1, z1 + 1, mx, 1, z2 - 4, c.p.color() + "_carpet");
        for (int z = z1 + 3; z <= z2 - 6; z += 2) {
            for (int x = x1 + 2; x <= mx - 2; x++) c.stair(x, 1, z, c.p.stairs(), "north");
            for (int x = mx + 2; x <= x2 - 2; x++) c.stair(x, 1, z, c.p.stairs(), "north");
        }
        for (int z = z1 + 3; z <= z2 - 3; z += 5) {
            c.pillar(x1 + 1, 1, 8, z, c.p.log());
            c.pillar(x2 - 1, 1, 8, z, c.p.log());
            c.chandelier(mx, 9, z, 2);
        }
        c.fill(mx - 3, 1, z2 - 3, mx + 3, 1, z2 - 1, c.p.stone());
        c.set(mx, 2, z2 - 2, "gold_block");
        c.set(mx - 2, 2, z2 - 2, "candle[candles=4,lit=true]");
        c.set(mx + 2, 2, z2 - 2, "candle[candles=4,lit=true]");
        c.spawn(mx, 1, z2 - 6, "citizen");
    }

    private static void barracks(Canvas c) {
        int x1 = 1, z1 = 1, x2 = c.width - 2, z2 = c.depth - 2, mx = c.width / 2;
        c.fill(x1, 0, z1, x2, 0, z2, c.p.stone());
        c.walls(x1, z1, x2, z2, 1, 5, c.p.stone(), true, 1);
        c.battlements(x1, z1, x2, z2, 6);
        c.door(mx - 1, 1, z1, "south", "left");
        c.door(mx, 1, z1, "south", "right");
        for (int x = x1 + 1; x <= x2 - 1; x += 3) c.bed(x, 1, z2 - 2);
        for (int x = x1 + 2; x <= x1 + 5; x++) c.table(x, 1, z1 + 3);
        c.chest(x2 - 1, 1, z1 + 1, "west", "cuartel");
        c.chest(x2 - 1, 1, z1 + 2, "west", "cuartel");
        c.set(x2 - 1, 1, z1 + 4, "grindstone[face=floor]");
        c.set(x2 - 3, 1, z1 + 2, "hay_block");
        c.set(x2 - 3, 2, z1 + 2, "carved_pumpkin[facing=north]");
        c.lantern(mx - 3, 5, (z1 + z2) / 2);
        c.lantern(mx + 3, 5, (z1 + z2) / 2);
        c.spawn(mx - 2, 1, z1 + 5, "guard");
        c.spawn(mx + 2, 1, z1 + 5, "guard");
        c.spawn(mx, 1, 0, "guard");
    }

    // ---------- Nobleza y realeza ----------

    private static void garden(Canvas c, int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
                c.set(x, 0, z, "grass_block");
                if (edge) c.set(x, 1, z, c.p.leaves() + "[persistent=true]");
                else if (c.random.nextInt(3) == 0) {
                    String[] flowers = {"poppy", "dandelion", "cornflower", "oxeye_daisy", "allium", "orange_tulip"};
                    c.set(x, 1, z, flowers[c.random.nextInt(flowers.length)]);
                }
            }
        }
    }

    private static void fence(Canvas c, int gateHalf) {
        int mx = c.width / 2;
        for (int x = 0; x < c.width; x++) {
            for (int z = 0; z < c.depth; z++) {
                if (x != 0 && z != 0 && x != c.width - 1 && z != c.depth - 1) continue;
                if (z == 0 && Math.abs(x - mx) <= gateHalf) continue;
                boolean post = (x + z) % 6 == 0 || z == 0 && Math.abs(x - mx) == gateHalf + 1;
                c.set(x, 0, z, c.p.stone());
                c.set(x, 1, z, post ? c.p.stone() : c.p.stoneWall());
                if (post) {
                    c.set(x, 2, z, c.p.stoneWall());
                    c.set(x, 3, z, "lantern");
                }
            }
        }
    }

    private static void entrance(Canvas c, int mx, int z) {
        c.fill(mx - 1, 1, z, mx, 4, z, "air");
        c.door(mx - 1, 1, z, "south", "left");
        c.door(mx, 1, z, "south", "right");
        for (int x : new int[] {mx - 3, mx + 2}) {
            c.pillar(x, 1, 4, z - 1, c.p.log());
            c.set(x, 5, z - 1, "lantern");
        }
        for (int x = mx - 3; x <= mx + 2; x++) c.set(x, 4, z - 1, c.p.slab() + "[type=top]");
        c.set(mx - 2, 3, z - 1, c.p.color() + "_wall_banner[facing=north]");
        c.set(mx + 1, 3, z - 1, c.p.color() + "_wall_banner[facing=north]");
    }

    private static String grandWall(Canvas c) {
        String[] walls = {c.p.wall(), c.p.wall2(), c.p.stone()};
        return walls[c.random.nextInt(walls.length)];
    }

    /** Cubre un cuerpo con tejado a cuatro aguas, a dos aguas o con azotea almenada. */
    private static void cover(Canvas c, int x1, int z1, int x2, int z2, int y, int style, String wall) {
        if (style == 0) c.hip(x1, z1, x2, z2, y);
        else if (style == 1) c.gable(x1, z1, x2, z2, y, x2 - x1 >= z2 - z1, wall);
        else c.battlements(x1, z1, x2, z2, y);
    }

    /** Tres plantas de casa noble: en U, con torreones o en H. */
    private static void manor(Canvas c) {
        int mx = c.width / 2;
        fence(c, 2);
        String wall = grandWall(c);
        int back = c.depth - 3, shape = c.random.nextInt(3), roof = c.random.nextInt(3);
        int front = back - 10, floors = shape == 2 ? 2 : 3;
        wing(c, 2, front, c.width - 3, back, floors, 5, wall, "noble");
        cover(c, 2, front, c.width - 3, back, floors * 5, roof, wall);
        if (shape != 1) {
            // Alas hacia delante
            int start = shape == 2 ? 10 : 6;
            wing(c, 2, start, 10, front, 2, 5, wall, "noble");
            wing(c, c.width - 11, start, c.width - 3, front, 2, 5, wall, "noble");
            cover(c, 2, start, 10, front - 1, 10, roof == 2 ? 2 : 1, wall);
            cover(c, c.width - 11, start, c.width - 3, front - 1, 10, roof == 2 ? 2 : 1, wall);
            c.door(10, 1, start + 4, "west", "left");
            c.door(c.width - 11, 1, start + 4, "east", "left");
        } else {
            keepTower(c, 2, front - 4, 7, 20, roof != 2);
            keepTower(c, c.width - 9, front - 4, 7, 20, roof != 2);
        }
        entrance(c, mx, front);
        c.fill(mx - 1, 1, front + 1, mx, 3, front + 1, "air");
        c.fill(mx - 1, 0, 0, mx, 0, front - 1, c.p.plaza());
        garden(c, 11, 3, mx - 3, front - 2);
        garden(c, mx + 2, 3, c.width - 12, front - 2);
        c.staircase(c.width - 6, back - 8, 0, 5);
        if (floors == 3) c.staircase(4, back - 8, 5, 5);
        c.spawn(mx, 1, back - 5, "noble");
        c.spawn(mx - 4, 1, back - 5, "noble");
        c.spawn(mx, 1, 3, "guard");
    }

    private static void mansion(Canvas c) {
        int mx = c.width / 2;
        fence(c, 3);
        String wall = grandWall(c);
        int back = c.depth - 3, roof = c.random.nextInt(3), tall = 20 + c.random.nextInt(3) * 3;
        boolean spires = c.random.nextBoolean(), frontTowers = c.random.nextBoolean();
        wing(c, 7, back - 13, c.width - 8, back, 3, 6, wall, "noble");
        wing(c, 2, 8, 12, back - 6, 2, 6, wall, "noble");
        wing(c, c.width - 13, 8, c.width - 3, back - 6, 2, 6, wall, "noble");
        cover(c, 7, back - 13, c.width - 8, back, 18, roof, wall);
        cover(c, 2, 8, 12, back - 6, 12, roof == 0 ? 1 : roof, wall);
        cover(c, c.width - 13, 8, c.width - 3, back - 6, 12, roof == 0 ? 1 : roof, wall);
        keepTower(c, 2, back - 7, 7, tall, spires);
        keepTower(c, c.width - 9, back - 7, 7, tall, spires);
        if (frontTowers) {
            keepTower(c, 2, 4, 7, 16, spires);
            keepTower(c, c.width - 9, 4, 7, 16, spires);
        }
        entrance(c, mx, back - 13);
        c.fill(mx - 1, 0, 0, mx, 0, back - 14, c.p.plaza());
        garden(c, 14, 3, mx - 3, back - 16);
        garden(c, mx + 2, 3, c.width - 15, back - 16);
        c.door(12, 1, 12, "west", "left");
        c.door(c.width - 13, 1, 12, "east", "left");
        c.staircase(10, back - 11, 0, 6);
        c.staircase(c.width - 12, back - 11, 6, 6);
        c.spawn(mx, 1, back - 6, "cacique");
        c.spawn(mx - 5, 1, back - 6, "noble");
        c.spawn(mx + 5, 1, back - 6, "noble");
        c.spawn(mx - 3, 1, 3, "guard");
        c.spawn(mx + 2, 1, 3, "guard");
    }

    private static void throneRoom(Canvas c, int x1, int z1, int x2, int z2, int h) {
        int mx = c.width / 2;
        c.fill(mx - 1, 1, z1 + 1, mx + 1, 1, z2 - 5, "red_carpet");
        for (int z = z1 + 3; z < z2 - 4; z += 4) {
            for (int x : new int[] {mx - 6, mx + 6}) {
                c.pillar(x, 1, h - 1, z, c.p.log());
                c.set(x + (x < mx ? 1 : -1), 4, z, "wall_torch[facing=" + (x < mx ? "east" : "west") + "]");
            }
            c.chandelier(mx, h, z, 4);
            c.chandelier(mx - 4, h, z, 3);
            c.chandelier(mx + 4, h, z, 3);
        }
        c.fill(mx - 5, 1, z2 - 4, mx + 5, 1, z2 - 1, c.p.stone());
        c.fill(mx - 2, 1, z2 - 5, mx + 2, 1, z2 - 5, c.p.stoneStairs() + "[facing=south]");
        for (int x : new int[] {mx - 1, mx + 1}) {
            c.stair(x, 2, z2 - 2, c.p.stairs(), "south");
            c.fill(x, 2, z2 - 1, x, 4, z2 - 1, "gold_block");
        }
        for (int x : new int[] {mx - 4, mx + 4}) {
            c.set(x, 2, z2 - 2, "gold_block");
            c.set(x, 3, z2 - 2, "lantern");
        }
        for (int x = mx - 3; x <= mx + 3; x += 2) c.set(x, 6, z2 - 1, c.p.color() + "_wall_banner[facing=north]");
    }

    private static void palace(Canvas c) {
        int mx = c.width / 2;
        String wall = grandWall(c);
        int wingRoof = c.random.nextInt(3), mainRoof = c.random.nextInt(3), tall = c.random.nextInt(3) * 3;
        boolean spires = c.random.nextInt(3) != 0, frontSpires = c.random.nextBoolean();
        // Recinto amurallado con jardines
        fence(c, 4);
        int back = c.depth - 3;
        // Alas laterales y cuerpo de poniente y levante
        wing(c, 4, 14, 17, back - 4, 3, 6, wall, "real");
        wing(c, c.width - 18, 14, c.width - 5, back - 4, 3, 6, wall, "real");
        cover(c, 4, 14, 17, back - 4, 18, wingRoof, wall);
        cover(c, c.width - 18, 14, c.width - 5, back - 4, 18, wingRoof, wall);
        // Cuerpo central: salon del trono de doble altura y aposentos encima
        int x1 = 17, x2 = c.width - 18, z1 = 20, z2 = back;
        c.fill(x1, 0, z1, x2, 0, z2, c.p.stone());
        c.walls(x1, z1, x2, z2, 1, 11, c.p.stone(), true, 6);
        c.fill(x1 + 1, 1, z1 + 1, x2 - 1, 11, z2 - 1, "air");
        throneRoom(c, x1, z1, x2, z2, 12);
        wing(c, x1, z1, x2, z2, 0, 6, wall, "real");
        c.fill(x1, 12, z1, x2, 12, z2, c.p.planks());
        for (int f = 0; f < 2; f++) {
            int y = 12 + f * 6;
            c.fill(x1, y, z1, x2, y, z2, c.p.planks());
            c.walls(x1, z1, x2, z2, y + 1, 5, wall, false, 3);
            c.ring(x1, y, z1, x2, z2, c.p.stone());
            int third = (x2 - x1) / 3;
            for (int cut : new int[] {x1 + third, x2 - third}) {
                c.fill(cut, y + 1, z1 + 1, cut, y + 5, z2 - 1, wall);
                c.fill(cut, y + 1, (z1 + z2) / 2 - 1, cut, y + 3, (z1 + z2) / 2 + 1, "air");
            }
            bedroom(c, x1 + 1, z1 + 1, x1 + third - 1, z2 - 1, y + 1, "real");
            if (f == 0) dining(c, x1 + third + 1, z1 + 1, x2 - third - 1, z2 - 1, y + 1);
            else library(c, x1 + third + 1, z1 + 1, x2 - third - 1, z2 - 1, y + 1);
            storeroom(c, x2 - third + 1, z1 + 1, x2 - 1, z2 - 1, y + 1, "real");
            for (int x = x1 + 6; x < x2; x += 9) c.chandelier(x, y + 6, (z1 + z2) / 2, 2);
        }
        c.fill(x1, 24, z1, x2, 24, z2, c.p.planks());
        cover(c, x1, z1, x2, z2, 24, mainRoof, wall);
        // Escaleras a los aposentos
        c.staircase(x1 + 2, z1 + 3, 0, 12);
        c.staircase(x2 - 3, z1 + 3, 12, 6);
        // Cuatro torres y dos mas flanqueando la puerta
        keepTower(c, 2, 9, 9, 24 + tall, frontSpires);
        keepTower(c, c.width - 11, 9, 9, 24 + tall, frontSpires);
        keepTower(c, 2, c.depth - 11, 9, 28 + tall, spires);
        keepTower(c, c.width - 11, c.depth - 11, 9, 28 + tall, spires);
        keepTower(c, x1, z1 - 4, 7, 24 + tall / 2, spires);
        keepTower(c, x2 - 6, z1 - 4, 7, 24 + tall / 2, spires);
        // En algunos, un torreon central sobre el tejado
        if (mainRoof == 2 && c.random.nextBoolean()) keepTower(c, mx - 4, (z1 + z2) / 2 - 4, 9, 40, true);
        // Portada principal
        c.fill(mx - 2, 1, z1, mx + 2, 6, z1, "air");
        for (int x = mx - 3; x <= mx + 3; x++) c.set(x, 7, z1, c.p.stone());
        c.fill(mx - 3, 1, z1, mx - 3, 6, z1, c.p.log() + "[axis=y]");
        c.fill(mx + 3, 1, z1, mx + 3, 6, z1, c.p.log() + "[axis=y]");
        for (int x : new int[] {mx - 5, mx + 5}) {
            c.set(x, 6, z1 - 1, c.p.color() + "_wall_banner[facing=north]");
            c.set(x, 3, z1 - 1, "wall_torch[facing=north]");
        }
        c.door(17, 1, 30, "west", "left");
        c.door(c.width - 18, 1, 30, "east", "left");
        // Patio de honor
        c.fill(mx - 3, 0, 0, mx + 3, 0, z1 - 1, c.p.plaza());
        c.fill(mx - 1, 0, 1, mx + 1, 0, z1 - 1, c.p.stone());
        garden(c, 20, 3, mx - 7, z1 - 6);
        garden(c, mx + 7, 3, c.width - 21, z1 - 6);
        for (int z = 3; z < z1 - 2; z += 5) {
            for (int x : new int[] {mx - 4, mx + 4}) {
                c.set(x, 1, z, c.p.stoneWall());
                c.set(x, 2, z, "lantern");
            }
        }
        c.spawn(mx, 2, z2 - 3, "king");
        c.spawn(mx + 2, 2, z2 - 3, "queen");
        c.spawn(mx - 3, 1, z2 - 6, "prince");
        c.spawn(mx + 3, 1, z2 - 6, "prince");
        for (int z = z1 + 3; z < z2 - 6; z += 6) {
            c.spawn(mx - 3, 1, z, "guard");
            c.spawn(mx + 3, 1, z, "guard");
        }
        c.spawn(mx - 3, 1, 2, "guard");
        c.spawn(mx + 3, 1, 2, "guard");
        c.spawn(mx - 9, 1, z1 + 6, "noble");
        c.spawn(mx + 9, 1, z1 + 6, "citizen");
    }

    // ---------- Plazas y adornos ----------

    private static void stall(Canvas c) {
        for (int x : new int[] {1, 5}) {
            for (int z : new int[] {1, 5}) c.fill(x, 1, z, x, 3, z, c.p.fence());
        }
        for (int x = 0; x < 7; x++) {
            String wool = x % 2 == 0 ? c.p.color() + "_wool" : "white_wool";
            for (int z = 0; z < 7; z++) c.set(x, z == 0 || z == 6 ? 4 : 5, z, wool);
        }
        String[] goods = {"hay_block", "pumpkin", "melon", "barrel[facing=up]", "composter"};
        for (int x = 2; x <= 4; x++) {
            c.set(x, 1, 2, "barrel[facing=north]");
            c.set(x, 2, 2, c.random.nextBoolean() ? "lantern" : "flower_pot");
        }
        c.set(1, 1, 4, goods[c.random.nextInt(goods.length)]);
        c.set(5, 1, 4, goods[c.random.nextInt(goods.length)]);
    }

    private static void well(Canvas c) {
        c.fill(1, 0, 1, 7, 0, 7, c.p.plaza());
        c.fill(3, -2, 3, 5, 0, 5, c.p.base());
        c.set(4, -1, 4, "water");
        c.set(4, 0, 4, "water");
        c.ring(3, 1, 3, 5, 5, c.p.stoneWall());
        c.set(4, 1, 3, "air");
        for (int x : new int[] {3, 5}) {
            for (int z : new int[] {3, 5}) c.fill(x, 2, z, x, 3, z, c.p.fence());
        }
        c.hip(3, 3, 5, 5, 4);
        c.lantern(4, 3, 4);
    }

    private static void fountain(Canvas c) {
        int m = 6;
        c.fill(0, 0, 0, 12, 0, 12, c.p.plaza());
        c.fill(2, 0, 2, 10, 0, 10, c.p.base());
        c.ring(2, 1, 2, 10, 10, c.p.stone());
        c.fill(3, 1, 3, 9, 1, 9, "water");
        c.fill(m, 1, m, m, 5, m, c.p.stone());
        c.ring(m - 1, 4, m - 1, m + 1, m + 1, c.p.stoneStairs() + "[half=top]");
        c.set(m, 6, m, "water");
        for (int x : new int[] {0, 12}) {
            for (int z : new int[] {0, 12}) {
                c.set(x, 1, z, c.p.stoneWall());
                c.set(x, 2, z, c.p.fence());
                c.set(x, 3, z, "lantern");
            }
        }
    }

    private static void tower(Canvas c) {
        keepTower(c, 1, 1, 7, 14, c.random.nextBoolean());
        c.spawn(4, 1, 4, "guard");
    }

    private static void tree(Canvas c) {
        int h = 3 + c.random.nextInt(3);
        c.set(2, 0, 2, "dirt");
        c.pillar(2, 1, h, 2, c.p.log().startsWith("polished") ? "spruce_log" : c.p.log());
        String leaves = c.p.leaves() + "[persistent=true]";
        for (int y = h - 1; y <= h + 1; y++) {
            int r = y == h + 1 ? 1 : 2;
            for (int x = 2 - r; x <= 2 + r; x++) {
                for (int z = 2 - r; z <= 2 + r; z++) {
                    if (Math.abs(x - 2) + Math.abs(z - 2) <= r + 1 && c.empty(x, y, z)) c.set(x, y, z, leaves);
                }
            }
        }
    }

    private static void lamp(Canvas c) {
        c.set(0, 1, 0, c.p.stoneWall());
        c.set(0, 2, 0, c.p.fence());
        c.set(0, 3, 0, c.p.fence());
        c.set(0, 4, 0, "lantern");
    }
}
