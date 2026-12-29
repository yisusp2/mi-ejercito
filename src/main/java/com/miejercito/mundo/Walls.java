package com.miejercito.mundo;

/**
 * La muralla de una ciudad: tres bloques de grosor con adarve, parapeto almenado, matacanes,
 * contrafuertes, torres redondas, puertas fortificadas y arqueros vigilando.
 * Las coordenadas del lienzo van desplazadas: el centro de la ciudad esta en {@code offset}.
 */
public final class Walls {
    private Walls() {}

    /** Margen alrededor del radio para torres y contrafuertes. */
    public static final int MARGIN = 6;

    public static Canvas build(CityPlan.Size size, long seed, Palette p) {
        int r = size.radius, o = r + MARGIN;
        Canvas c = new Canvas(o * 2 + 1, o * 2 + 1, p, new java.util.Random(seed));
        int height = size == CityPlan.Size.VILLAGE ? 5 : size == CityPlan.Size.CAPITAL ? 9 : 7;
        for (int side = 0; side < 4; side++) {
            side(c, side, r, o, height);
        }
        // Torres en las esquinas y cada cierto tramo
        int step = size == CityPlan.Size.CAPITAL ? 36 : 28;
        for (int side = 0; side < 4; side++) {
            for (int a = -r; a < r; a += 1) {
                boolean corner = a == -r;
                if (!corner && (Math.abs(a) < 14 || Math.abs(a) > r - 14 || Math.floorMod(a, step) != 0)) continue;
                int[] at = at(side, a, r);
                Castle.roundTower(c, o + at[0], o + at[1], corner ? 4 : 3, height + (corner ? 7 : 4), true);
                // Paso del adarve a traves de la torre
                opening(c, side, a, r, o, height + 1, corner);
                if (corner) opening(c, (side + 3) % 4, r - 1, r, o, height + 1, true);
            }
            gatehouse(c, side, r, o, height);
        }
        c.settle();
        return c;
    }

    /** Posicion del tramo {@code a} del lado, a {@code d} bloques del centro. 0 norte, 1 este, 2 sur, 3 oeste. */
    private static int[] at(int side, int a, int d) {
        return switch (side) {
            case 0 -> new int[] {a, -d};
            case 1 -> new int[] {d, a};
            case 2 -> new int[] {-a, d};
            default -> new int[] {-d, -a};
        };
    }

    private static void put(Canvas c, int o, int side, int a, int d, int y, String block) {
        int[] p = at(side, a, d);
        c.set(o + p[0], y, o + p[1], block);
    }

    private static final String[] FACING = {"south", "west", "north", "east"};
    private static final int[] LOOK = {180, -90, 0, 90};

    private static void side(Canvas c, int side, int r, int o, int height) {
        String inward = FACING[side], outward = FACING[(side + 2) % 4];
        String stairs = c.p.stoneStairs();
        for (int a = -r - 1; a <= r + 1; a++) {
            // Cuerpo: zocalo en talud, paño y cordon decorativo
            for (int d = r - 1; d <= r + 1; d++) {
                for (int y = 0; y <= height; y++) {
                    String block = y < 2 ? c.p.base() : y == height - 2 && d == r + 1 ? c.p.wall2() : c.p.stone();
                    if (y >= 2 && y < height - 2 && Math.floorMod(a * 7 + y * 13, 23) == 0) block = c.p.base();
                    put(c, o, side, a, d, y, block);
                }
            }
            put(c, o, side, a, r + 2, 1, stairs + "[facing=" + inward + "]");
            put(c, o, side, a, r + 2, 0, c.p.base());
            // Matacan y parapeto
            put(c, o, side, a, r + 2, height, stairs + "[facing=" + inward + ",half=top]");
            put(c, o, side, a, r + 2, height + 1, c.p.stone());
            if (Math.floorMod(a, 3) != 0) put(c, o, side, a, r + 2, height + 2, c.p.stone());
            else put(c, o, side, a, r + 2, height + 2, c.p.stoneWall());
            // Barandilla interior
            if (Math.floorMod(a, 9) == 0) {
                put(c, o, side, a, r - 2, height, stairs + "[facing=" + outward + ",half=top]");
                put(c, o, side, a, r - 2, height + 1, c.p.stoneWall());
                put(c, o, side, a, r - 2, height + 2, "lantern");
            }
            // Contrafuertes y saeteras
            if (Math.floorMod(a, 7) == 3) {
                for (int y = 0; y <= height - 3; y++) put(c, o, side, a, r + 2, y, c.p.stone());
                put(c, o, side, a, r + 2, height - 2, stairs + "[facing=" + inward + "]");
                for (int y = 1; y <= 3; y++) put(c, o, side, a, r + 3, y, c.p.stone());
                put(c, o, side, a, r + 3, 4, stairs + "[facing=" + inward + "]");
            } else if (Math.floorMod(a, 7) == 0 && height > 5) {
                put(c, o, side, a, r + 1, height - 4, Canvas.arrowSlit(outward, "bottom"));
                put(c, o, side, a, r + 1, height - 3, Canvas.arrowSlit(outward, "top"));
            }
        }
        // Escaleras para subir al adarve, por dentro y junto a la puerta
        for (int i = 0; i <= height; i++) {
            int a = 9 + i;
            for (int y = 0; y < i; y++) put(c, o, side, a, r - 2, y, c.p.stone());
            put(c, o, side, a, r - 2, i, stairs + "[facing=" + FACING[(side + 3) % 4] + "]");
        }
        // Arqueros repartidos por el adarve
        for (int a = -r + 9; a <= r - 9; a += 22) {
            if (Math.abs(a) < 8) continue;
            int[] p = at(side, a, r);
            c.spawn(o + p[0], height + 1, o + p[1], "archer:" + LOOK[side]);
        }
    }

    private static void opening(Canvas c, int side, int a, int r, int o, int y, boolean corner) {
        int reach = corner ? 5 : 4;
        for (int da = -reach; da <= reach; da++) {
            for (int d = r - 1; d <= r; d++) {
                put(c, o, side, a + da, d, y, "air");
                put(c, o, side, a + da, d, y + 1, "air");
                put(c, o, side, a + da, d, y - 1, c.p.stone());
            }
        }
    }

    private static void gatehouse(Canvas c, int side, int r, int o, int height) {
        String banner = c.p.color() + "_wall_banner[facing=" + FACING[(side + 2) % 4] + "]";
        for (int a : new int[] {-8, 8}) {
            int[] p = at(side, a, r);
            Castle.roundTower(c, o + p[0], o + p[1], 4, height + 8, true);
        }
        for (int a = -4; a <= 4; a++) {
            int arch = 6 - Math.max(0, Math.abs(a) - 1);
            for (int d = r - 2; d <= r + 3; d++) {
                for (int y = 0; y <= height + 3; y++) {
                    boolean hole = Math.abs(a) <= 3 && y >= 1 && y <= arch;
                    put(c, o, side, a, d, y, hole ? "air" : y == 0 ? c.p.plaza() : c.p.stone());
                }
            }
            // Rastrillo recogido en lo alto del arco
            if (Math.abs(a) <= 3) put(c, o, side, a, r + 2, arch, "iron_bars");
            if (Math.floorMod(a, 2) == 0) {
                put(c, o, side, a, r + 3, height + 4, c.p.stone());
                put(c, o, side, a, r - 2, height + 4, c.p.stone());
            }
        }
        for (int a : new int[] {-4, 4}) {
            put(c, o, side, a, r + 4, 3, "wall_torch[facing=" + FACING[(side + 2) % 4] + "]");
            put(c, o, side, a, r + 4, height, banner);
        }
        put(c, o, side, 0, r + 3, height, c.p.wall2());
        put(c, o, side, 0, r + 4, height, banner);
        put(c, o, side, 0, r, 6, "lantern[hanging=true]");
        for (int a : new int[] {-2, 2}) {
            int[] p = at(side, a, r);
            c.spawn(o + p[0], height + 4, o + p[1], "archer:" + LOOK[side]);
            int[] g = at(side, a * 2, r - 4);
            c.spawn(o + g[0], 1, o + g[1], "guard");
        }
    }
}
