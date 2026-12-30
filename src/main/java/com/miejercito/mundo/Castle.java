package com.miejercito.mundo;

/**
 * El castillo real: recinto con torres redondas y puerta fortificada, patio de honor con
 * jardines y una fortaleza central con salon del trono, alas, contrafuertes y capiteles.
 */
final class Castle {
    private Castle() {}

    static final int WIDTH = 95, DEPTH = 81;

    static void build(Canvas c) {
        int mx = c.width / 2;
        boolean tallSpires = c.random.nextBoolean();
        int extra = c.random.nextInt(3) * 3;
        String wall = c.random.nextInt(4) == 0 ? c.p.stone() : c.p.wall();

        c.fill(0, 0, 0, c.width - 1, 0, c.depth - 1, "grass_block");
        curtain(c);
        grounds(c);
        keep(c, wall, extra, tallSpires);

        // Guardia de la puerta y del patio
        for (int z : new int[] {8, 16, 24}) {
            c.spawn(mx - 4, 1, z, "guard");
            c.spawn(mx + 4, 1, z, "guard");
        }
    }

    // ---------- Torres redondas ----------

    private static boolean disc(int dx, int dz, double r) { return dx * dx + dz * dz <= r * r; }

    /** Torre redonda hueca con pisos, saeteras, matacan y tejado conico o almenas. */
    static void roundTower(Canvas c, int cx, int cz, int r, int height, boolean roofed) {
        roundTower(c, cx, cz, r, 0, height, roofed);
    }

    private static void roundTower(Canvas c, int cx, int cz, int r, int base, int height, boolean roofed) {
        double outer = r + 0.4D, inner = r - 0.8D;
        for (int y = base; y <= height; y++) {
            boolean floor = y % 7 == 0;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (!disc(dx, dz, outer)) continue;
                    if (!disc(dx, dz, inner)) {
                        c.set(cx + dx, y, cz + dz, y < 2 ? c.p.base() : y % 7 == 0 ? c.p.wall2() : c.p.stone());
                    } else {
                        c.set(cx + dx, y, cz + dz, floor ? c.p.planks() : "air");
                    }
                }
            }
            if (y % 7 == 3) {
                for (int[] d : new int[][] {{r, 0}, {-r, 0}, {0, r}, {0, -r}}) {
                    String face = d[0] > 0 ? "east" : d[0] < 0 ? "west" : d[1] > 0 ? "south" : "north";
                    c.set(cx + d[0], y, cz + d[1], Canvas.arrowSlit(face, "bottom"));
                    c.set(cx + d[0], y + 1, cz + d[1], Canvas.arrowSlit(face, "top"));
                }
                c.lantern(cx, y + 3, cz);
            }
        }
        // La puerta mira al centro y la escala queda al otro lado, adosada a un machon
        double tx = c.width / 2 - cx, tz = c.depth / 2 - cz, length = Math.hypot(tx, tz);
        double ux = length == 0 ? 0 : tx / length, uz = length == 0 ? 1 : tz / length;
        int ax = Math.abs(tx) >= Math.abs(tz) ? -(int) Math.signum(tx) : 0;
        int az = ax == 0 ? (tz < 0 ? 1 : -1) : 0;
        String ladder = "ladder[facing=" + (ax > 0 ? "west" : ax < 0 ? "east" : az > 0 ? "north" : "south") + "]";
        if (base == 0) {
            // Pasillo de dos de ancho y tres de alto que atraviesa la torre y el muro
            for (double t = 0; t <= r + 3; t += 0.5D) {
                for (double side : new double[] {-0.5D, 0.5D}) {
                    int x = (int) Math.round(cx + ux * t - uz * side), z = (int) Math.round(cz + uz * t + ux * side);
                    for (int y = 1; y <= 3; y++) c.set(x, y, z, "air");
                    if (c.empty(x, 0, z)) c.set(x, 0, z, c.p.plaza());
                }
            }
        }
        for (int y = base; y <= height; y++) c.set(cx + 2 * ax, y, cz + 2 * az, c.p.stone());
        // Matacan: la coronacion vuela un bloque
        for (int dx = -r - 1; dx <= r + 1; dx++) {
            for (int ez = -r - 1; ez <= r + 1; ez++) {
                if (!disc(dx, ez, r + 1.4D)) continue;
                c.set(cx + dx, height + 1, cz + ez, c.p.stone());
                if (!disc(dx, ez, r + 0.2D)) {
                    c.set(cx + dx, height, cz + ez, c.p.stoneStairs() + "[half=top,facing="
                            + (Math.abs(dx) > Math.abs(ez) ? (dx > 0 ? "west" : "east") : (ez > 0 ? "north" : "south")) + "]");
                    if ((dx + ez & 1) == 0 || !roofed) c.set(cx + dx, height + 2, cz + ez, (dx + ez & 1) == 0
                            ? c.p.stone() : c.p.stoneWall());
                }
            }
        }
        // La escala atraviesa todos los pisos y sale a la azotea
        c.set(cx + 2 * ax, height + 1, cz + 2 * az, c.p.stone());
        for (int y = base + 1; y <= height + 1; y++) c.set(cx + ax, y, cz + az, ladder);
        if (roofed) cone(c, cx, cz, r, height + 2);
    }

    /**
     * Hace pasar un adarve a la altura {@code y} por dentro de una torre: suelo entero y los
     * huecos en el muro por las celdas que indique {@code path}.
     */
    static void openWalk(Canvas c, int cx, int cz, int r, int y, java.util.function.BiPredicate<Integer, Integer> path) {
        double outer = r + 0.4D, inner = r - 0.8D;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!disc(dx, dz, outer)) continue;
                int x = cx + dx, z = cz + dz;
                boolean wall = !disc(dx, dz, inner);
                // Dentro de la torre el unico macizo suelto es el machon de la escala
                boolean keep = !wall && (c.stone(x, y + 1, z) || c.ladder(x, y + 1, z));
                if (keep || wall && !path.test(x, z)) continue;
                c.set(x, y, z, c.p.stone());
                for (int up = 1; up <= (wall ? 2 : 3); up++) {
                    if (!c.ladder(x, y + up, z)) c.set(x, y + up, z, "air");
                }
            }
        }
    }

    /** Capitel conico con aguja. */
    static void cone(Canvas c, int cx, int cz, int r, int y) {
        // Linterna bajo el tejado
        for (int[] d : new int[][] {{r, 0}, {-r, 0}, {0, r}, {0, -r}}) {
            c.fill(cx + d[0] * (r - 1) / r, y, cz + d[1] * (r - 1) / r, cx + d[0] * (r - 1) / r, y + 1,
                    cz + d[1] * (r - 1) / r, c.p.log() + "[axis=y]");
        }
        int level = y + 2;
        for (double radius = r + 0.4D; radius > 0.6D; radius -= 0.6D, level++) {
            int n = (int) Math.ceil(radius);
            for (int dx = -n; dx <= n; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    // Arriba las capas van macizas: si no, queda un pozo en el centro del tejado
                    if (disc(dx, dz, radius) && (radius <= 2.4D || !disc(dx, dz, radius - 1.6D))) {
                        c.set(cx + dx, level, cz + dz, c.p.roof());
                    }
                }
            }
        }
        c.set(cx, level, cz, c.p.roof());
        c.set(cx, level + 1, cz, c.p.roof());
        for (int up = 2; up <= 4; up++) c.set(cx, level + up, cz, c.p.log() + "[axis=y]");
        // Banderin
        c.set(cx + 1, level + 4, cz, c.p.color() + "_wool");
        c.set(cx + 2, level + 4, cz, c.p.color() + "_wool");
        c.set(cx + 1, level + 3, cz, c.p.color() + "_wool");
    }

    // ---------- Recinto ----------

    private static void curtain(Canvas c) {
        int x1 = 4, z1 = 5, x2 = c.width - 5, z2 = c.depth - 5, mx = c.width / 2;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                int side = Math.min(Math.min(x - x1, x2 - x), Math.min(z - z1, z2 - z));
                if (side > 2) continue;
                int along = x - x1 < 3 || x2 - x < 3 ? z : x;
                c.fill(x, 0, z, x, 7, z, c.p.stone());
                c.set(x, 4, z, c.p.wall2());
                // Adarve con parapeto almenado hacia fuera
                if (side == 0) {
                    c.set(x, 8, z, c.p.stone());
                    if (along % 3 != 0) c.set(x, 9, z, c.p.stone());
                } else if (side == 2 && along % 6 == 0) {
                    c.set(x, 8, z, c.p.stoneWall());
                    c.set(x, 9, z, Canvas.LIGHTS + "covered_lantern|lantern");
                }
            }
        }
        for (int x : new int[] {x1 + 1, x2 - 1, x1 + (x2 - x1) / 4, x2 - (x2 - x1) / 4}) {
            roundTower(c, x, z2 - 1, 4, 15, true);
        }
        roundTower(c, x1 + 1, z1 + 1, 4, 15, true);
        roundTower(c, x2 - 1, z1 + 1, 4, 15, true);
        roundTower(c, x1 + 1, (z1 + z2) / 2, 3, 13, true);
        roundTower(c, x2 - 1, (z1 + z2) / 2, 3, 13, true);
        // Puerta fortificada: dos torreones, arco, rastrillo y estandartes
        roundTower(c, mx - 8, z1 + 1, 4, 18, true);
        roundTower(c, mx + 8, z1 + 1, 4, 18, true);
        c.fill(mx - 4, 0, z1 - 1, mx + 4, 12, z1 + 3, c.p.stone());
        for (int x = mx - 3; x <= mx + 3; x++) {
            int top = 6 - Math.max(0, Math.abs(x - mx) - 1);
            c.fill(x, 1, z1 - 1, x, top, z1 + 3, "air");
            c.fill(x, 0, z1 - 1, x, 0, z1 + 3, c.p.plaza());
            c.set(x, top, z1, "iron_bars");
            if (Math.abs(x - mx) == 3) c.set(x, top - 1, z1, "iron_bars");
        }
        for (int x = mx - 4; x <= mx + 4; x += 2) c.set(x, 13, z1 - 1, c.p.stone());
        for (int x : new int[] {mx - 4, mx + 4}) {
            c.set(x, 6, z1 - 2, c.p.color() + "_wall_banner[facing=north]");
            c.set(x, 10, z1 - 2, c.p.color() + "_wall_banner[facing=north]");
            c.sconce(x, 3, z1 - 2, "south");
        }
        c.set(mx, 10, z1 - 2, "gold_block");
        c.lantern(mx, 5, z1 + 2);
        c.fill(mx - 3, 0, 0, mx + 3, 0, z1 - 2, c.p.plaza());
        // El adarve se recorre entero: pasa sobre la puerta y por dentro de las torres
        c.fill(mx - 4, 8, z1 + 1, mx + 4, 9, z1 + 1, "air");
        java.util.function.BiPredicate<Integer, Integer> walk = (x, z) ->
                Math.min(Math.min(x - x1, x2 - x), Math.min(z - z1, z2 - z)) == 1;
        for (int x : new int[] {x1 + 1, x2 - 1, x1 + (x2 - x1) / 4, x2 - (x2 - x1) / 4}) openWalk(c, x, z2 - 1, 4, 7, walk);
        for (int x : new int[] {x1 + 1, x2 - 1}) {
            openWalk(c, x, z1 + 1, 4, 7, walk);
            openWalk(c, x, (z1 + z2) / 2, 3, 7, walk);
        }
        openWalk(c, mx - 8, z1 + 1, 4, 7, walk);
        openWalk(c, mx + 8, z1 + 1, 4, 7, walk);
        // Escaleras desde el patio al adarve, en los muros de este y oeste
        for (int[] wing : new int[][] {{x1 + 3, 1}, {x2 - 3, -1}}) {
            for (int i = 0; i <= 7; i++) {
                for (int x : new int[] {wing[0], wing[0] + wing[1]}) {
                    int z = z1 + 10 + i;
                    if (i > 0) c.fill(x, 1, z, x, i - 1 < 1 ? 1 : i - 1, z, c.p.stone());
                    c.set(x, i, z, c.p.stoneStairs() + "[facing=south]");
                    c.fill(x, i + 1, z, x, i + 3, z, "air");
                }
            }
            for (int x : new int[] {wing[0], wing[0] + wing[1]}) {
                c.fill(x, 1, z1 + 18, x, 7, z1 + 18, c.p.stone());
                c.fill(x, 8, z1 + 18, x, 10, z1 + 18, "air");
            }
            c.fill(wing[0] - wing[1], 8, z1 + 17, wing[0] - wing[1], 10, z1 + 18, "air");
        }
        // Arqueros del recinto, mirando hacia fuera
        for (int x : new int[] {x1 + 12, mx - 16, mx + 16, x2 - 12}) {
            c.spawn(x, 8, z1 + 1, "archer:180");
            c.spawn(x, 8, z2 - 1, "archer:0");
        }
        for (int z : new int[] {z1 + 16, z2 - 16}) {
            c.spawn(x1 + 1, 8, z, "archer:90");
            c.spawn(x2 - 1, 8, z, "archer:-90");
        }
    }

    private static void grounds(Canvas c) {
        int mx = c.width / 2;
        c.fill(mx - 4, 0, 8, mx + 4, 0, 30, c.p.plaza());
        c.fill(mx - 1, 0, 8, mx + 1, 0, 30, c.p.stone());
        for (int side : new int[] {-1, 1}) {
            int near = mx + side * 8, far = mx + side * 32;
            parterre(c, Math.min(near, far), 11, Math.max(near, far), 26);
            int fx = mx + side * 20;
            // Fuente en mitad de cada jardin
            c.ring(fx - 3, 1, 15, fx + 3, 21, c.p.stone());
            c.fill(fx - 2, 1, 16, fx + 2, 1, 20, "water");
            c.fill(fx, 1, 18, fx, 4, 18, c.p.stone());
            c.set(fx, 5, 18, "water");
        }
        for (int z = 10; z <= 28; z += 6) {
            for (int x : new int[] {mx - 5, mx + 5}) {
                c.streetLamp(x, 1, z);
            }
        }
    }

    private static void parterre(Canvas c, int x1, int z1, int x2, int z2) {
        String[] flowers = {"poppy", "dandelion", "cornflower", "oxeye_daisy", "allium", "orange_tulip", "azure_bluet"};
        String hedge = c.hedge();
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean border = x == x1 || x == x2 || z == z1 || z == z2;
                if (border && (x - x1) % 8 != 4) c.set(x, 1, z, hedge);
                else if (!border && (x + z) % 4 == 0) c.set(x, 1, z, flowers[Math.floorMod(x / 3 + z / 3, flowers.length)]);
            }
        }
        for (int x : new int[] {x1, x2}) {
            for (int z : new int[] {z1, z2}) {
                c.set(x, 2, z, hedge);
                c.set(x, 3, z, hedge);
            }
        }
    }

    // ---------- Fortaleza ----------

    /** Ventanal ojival de tres de ancho en un muro que corre de este a oeste o de norte a sur. */
    private static void arched(Canvas c, int x, int y, int z, boolean alongX, int height) {
        String glass = c.stainedGlass();
        for (int i = -1; i <= 1; i++) {
            for (int dy = 0; dy < height - (i == 0 ? 0 : 1); dy++) {
                c.set(alongX ? x + i : x, y + dy, alongX ? z : z + i, dy == height / 2 && i == 0 ? "glowstone" : glass);
            }
        }
    }

    /** Contrafuerte escalonado pegado a un muro, saliendo hacia ese lado. */
    private static void buttress(Canvas c, int x, int z, String outward, int height) {
        int dx = outward.equals("east") ? 1 : outward.equals("west") ? -1 : 0;
        int dz = outward.equals("south") ? 1 : outward.equals("north") ? -1 : 0;
        String toWall = dx > 0 ? "west" : dx < 0 ? "east" : dz > 0 ? "north" : "south";
        c.fill(x + dx, 1, z + dz, x + dx, height, z + dz, c.p.stone());
        c.set(x + dx, height + 1, z + dz, c.p.stoneStairs() + "[facing=" + toWall + "]");
        c.fill(x + 2 * dx, 1, z + 2 * dz, x + 2 * dx, height / 2, z + 2 * dz, c.p.stone());
        c.set(x + 2 * dx, height / 2 + 1, z + 2 * dz, c.p.stoneStairs() + "[facing=" + toWall + "]");
        c.set(x + 2 * dx, height / 2 + 2, z + 2 * dz, "lantern");
    }

    private static void keep(Canvas c, String wall, int extra, boolean tallSpires) {
        int mx = c.width / 2;
        int x1 = mx - 16, x2 = mx + 16, z1 = 32, z2 = c.depth - 13;

        // Alas laterales de tres plantas
        for (int[] w : new int[][] {{13, x1}, {x2, c.width - 14}}) {
            Architecture.wing(c, w[0], z1 + 8, w[1], z2 - 4, 3, 6, wall, "real");
            c.gable(w[0], z1 + 8, w[1], z2 - 4, 18, true, wall);
        }
        for (int z = z1 + 14; z <= z2 - 8; z += 8) {
            buttress(c, 13, z, "west", 13);
            buttress(c, c.width - 14, z, "east", 13);
        }

        // Nave central: salon del trono de doble altura
        c.fill(x1, 0, z1, x2, 0, z2, c.p.stone());
        c.walls(x1, z1, x2, z2, 1, 14, c.p.stone(), true, 1);
        c.fill(x1 + 1, 1, z1 + 1, x2 - 1, 14, z2 - 1, "air");
        for (int z = z1 + 5; z < z2 - 3; z += 6) {
            arched(c, x1, 8, z, false, 6);
            arched(c, x2, 8, z, false, 6);
        }
        Architecture.throneRoom(c, x1, z1, x2, z2, 15);
        // Dos plantas de aposentos encima
        for (int f = 0; f < 2; f++) {
            int y = 15 + f * 6;
            c.fill(x1, y, z1, x2, y, z2, c.p.planks());
            c.walls(x1, z1, x2, z2, y + 1, 5, wall, false, 3);
            c.ring(x1, y, z1, x2, z2, c.p.stone());
            for (int x = x1 + 6; x < x2 - 2; x += 8) {
                arched(c, x, y + 1, z1, true, 4);
                arched(c, x, y + 1, z2, true, 4);
            }
            int third = (x2 - x1) / 3;
            for (int cut : new int[] {x1 + third, x2 - third}) {
                c.fill(cut, y + 1, z1 + 1, cut, y + 5, z2 - 1, wall);
                c.fill(cut, y + 1, (z1 + z2) / 2 - 1, cut, y + 3, (z1 + z2) / 2 + 1, "air");
            }
            Architecture.bedroom(c, x1 + 1, z1 + 1, x1 + third - 1, z2 - 1, y + 1, "real");
            if (f == 0) Architecture.dining(c, x1 + third + 1, z1 + 1, x2 - third - 1, z2 - 1, y + 1);
            else Architecture.library(c, x1 + third + 1, z1 + 1, x2 - third - 1, z2 - 1, y + 1);
            Architecture.storeroom(c, x2 - third + 1, z1 + 1, x2 - 1, z2 - 1, y + 1, "real");
            for (int x = x1 + 6; x < x2; x += 9) c.chandelier(x, y + 6, (z1 + z2) / 2, 2);
        }
        c.fill(x1, 27, z1, x2, 27, z2, c.p.planks());
        c.gable(x1, z1, x2, z2, 27, false, wall);
        c.staircase(x1 + 2, z1 + 4, 0, 15);
        c.staircase(x2 - 3, z1 + 4, 15, 6);
        for (int z = z1 + 8; z <= z2 - 6; z += 8) {
            buttress(c, x1, z, "west", 11);
            buttress(c, x2, z, "east", 11);
        }
        for (int x = x1 + 8; x <= x2 - 8; x += 8) buttress(c, x, z2, "south", 17);

        // Torres de la fortaleza y torre del homenaje
        roundTower(c, x1 - 1, z1 - 1, 4, 32 + extra, tallSpires);
        roundTower(c, x2 + 1, z1 - 1, 4, 32 + extra, tallSpires);
        roundTower(c, x1 - 1, z2 + 1, 4, 36 + extra, true);
        roundTower(c, x2 + 1, z2 + 1, 4, 36 + extra, true);
        // La torre del homenaje nace sobre la nave
        roundTower(c, mx, (z1 + z2) / 2, 6, 27, 48 + extra, true);
        roundTower(c, 13, z1 + 8, 3, 24, true);
        roundTower(c, c.width - 14, z1 + 8, 3, 24, true);
        roundTower(c, 13, z2 - 4, 3, 24, true);
        roundTower(c, c.width - 14, z2 - 4, 3, 24, true);

        // Fachada: portico, gran puerta, roseton y balcon
        for (int x : new int[] {mx - 7, mx - 4, mx + 4, mx + 7}) {
            c.fill(x, 1, z1 - 3, x, 7, z1 - 3, c.p.log() + "[axis=y]");
            c.set(x, 1, z1 - 3, c.p.stone());
        }
        c.fill(mx - 8, 8, z1 - 3, mx + 8, 8, z1 - 1, c.p.stone());
        for (int x = mx - 8; x <= mx + 8; x++) c.set(x, 9, z1 - 3, c.p.stoneWall());
        c.fill(mx - 2, 1, z1, mx + 2, 5, z1, "air");
        c.fill(mx - 1, 6, z1, mx + 1, 6, z1, "air");
        c.fill(mx - 2, 9, z1, mx + 2, 11, z1, "air");
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                if (dx * dx + dy * dy > 10) continue;
                c.set(mx + dx, 18 + dy, z1, dx == 0 || dy == 0 ? c.p.stone() : c.stainedGlass());
            }
        }
        c.set(mx, 18, z1, "glowstone");
        for (int x : new int[] {mx - 10, mx + 10}) {
            arched(c, x, 3, z1, true, 6);
            c.set(x + (x < mx ? 3 : -3), 7, z1 - 1, c.p.color() + "_wall_banner[facing=north]");
            c.sconce(x + (x < mx ? 3 : -3), 3, z1 - 1, "south");
        }
        c.door(13, 1, z1 + 17, "east", "left");
        for (int x : new int[] {x1, x2}) {
            c.fill(x, 1, (z1 + z2) / 2 - 1, x, 4, (z1 + z2) / 2 + 1, "air");
        }

        c.spawn(mx, 2, z2 - 3, "king");
        c.spawn(mx + 2, 2, z2 - 3, "queen");
        c.spawn(mx - 3, 1, z2 - 6, "prince");
        c.spawn(mx + 3, 1, z2 - 6, "prince");
        for (int z = z1 + 4; z < z2 - 8; z += 8) {
            c.spawn(mx - 3, 1, z, "guard");
            c.spawn(mx + 3, 1, z, "guard");
        }
        c.spawn(mx - 9, 1, z1 + 6, "noble");
        c.spawn(mx + 9, 1, z1 + 6, "noble");
    }
}
