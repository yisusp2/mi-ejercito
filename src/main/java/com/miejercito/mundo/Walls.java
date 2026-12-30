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
        Shape shape = new Shape(size, seed);
        body(c, shape, o, height);
        towers(c, shape, o, height);
        for (int side = 0; side < 4; side++) {
            gatehouse(c, shape, side, r, o, height);
            // Despues de la puerta, para que sus torres no se coman la escalera
            stairs(c, side, r, o, height);
        }
        archers(c, shape, o, height);
        c.settle();
        return c;
    }

    /** Lado cardinal hacia el que mas apunta un vector. */
    private static String side(double x, double z) {
        if (Math.abs(x) > Math.abs(z)) return x > 0 ? "east" : "west";
        return z > 0 ? "south" : "north";
    }

    /** El paño de muralla siguiendo el contorno: tres de ancho, matacan, talud y parapeto. */
    private static void body(Canvas c, Shape shape, int o, int height) {
        String stairs = c.p.stoneStairs();
        for (int x = -o; x <= o; x++) {
            for (int z = -o; z <= o; z++) {
                double d = shape.distance(x, z);
                if (d < -2.5 || d > 2.5) continue;
                // Normal hacia fuera
                double nx = shape.distance(x + 1, z) - shape.distance(x - 1, z);
                double nz = shape.distance(x, z + 1) - shape.distance(x, z - 1);
                String outer = side(nx, nz), inner = Canvas.opposite(outer);
                int cx = o + x, cz = o + z;
                // Faroles en una repisa por dentro, sin estrechar el adarve
                if (d < -1.5) {
                    if (Math.floorMod(x * 3 + z, 11) == 0) {
                        c.set(cx, height, cz, stairs + "[facing=" + outer + ",half=top]");
                        c.set(cx, height + 1, cz, c.p.stoneWall());
                        c.set(cx, height + 2, cz, Canvas.LIGHTS + "covered_lantern|lantern");
                    }
                    continue;
                }
                if (d <= 1.5) {
                    for (int y = 0; y <= height; y++) {
                        String block = y < 2 ? c.p.base() : y == height - 2 && d > 0.5 ? c.p.wall2() : c.p.stone();
                        if (y >= 2 && y < height - 2 && Math.floorMod(x * 7 + y * 13 + z * 5, 23) == 0) block = c.p.base();
                        c.set(cx, y, cz, block);
                    }
                    if (d > 0.5 && height > 5 && Math.floorMod(x + z, 7) == 0 && Math.abs(Math.abs(nx) - Math.abs(nz)) > 1) {
                        c.set(cx, height - 4, cz, Canvas.arrowSlit(outer, "bottom"));
                        c.set(cx, height - 3, cz, Canvas.arrowSlit(outer, "top"));
                    }
                } else {
                    c.set(cx, 0, cz, c.p.base());
                    c.set(cx, 1, cz, stairs + "[facing=" + inner + "]");
                    c.set(cx, height, cz, stairs + "[facing=" + inner + ",half=top]");
                    c.set(cx, height + 1, cz, c.p.stone());
                    c.set(cx, height + 2, cz, Math.floorMod(x + z, 2) == 0 ? c.p.stone() : c.p.stoneWall());
                }
            }
        }
    }

    /** Torres redondas en cada quiebro, con el adarve pasando por dentro. */
    private static void towers(Canvas c, Shape shape, int o, int height) {
        for (Shape.Vertex v : shape.vertices) {
            if (!v.tower()) continue;
            int vx = (int) Math.round(v.x()), vz = (int) Math.round(v.z());
            Castle.roundTower(c, o + vx, o + vz, 4, height + 7, true);
            Castle.openWalk(c, o + vx, o + vz, 4, height,
                    (x, z) -> Math.abs(shape.distance(x - o, z - o)) <= 1.4D);
        }
    }

    /** Escaleras para subir al adarve: dos de ancho, por dentro y a ambos lados de cada puerta. */
    private static void stairs(Canvas c, int side, int r, int o, int height) {
        String stairs = c.p.stoneStairs();
        for (int hand : new int[] {-1, 1}) {
            // Lo alto queda junto a la torre de la puerta y se baja alejandose de ella
            String climb = FACING[(side + (hand > 0 ? 1 : 3)) % 4];
            for (int i = 0; i <= height; i++) {
                int a = hand * (13 + height - i);
                for (int d = r - 3; d <= r - 2; d++) {
                    for (int y = 0; y < i; y++) put(c, o, side, a, d, y, c.p.stone());
                    put(c, o, side, a, d, i, stairs + "[facing=" + climb + "]");
                    for (int y = i + 1; y <= i + 3; y++) put(c, o, side, a, d, y, "air");
                }
            }
            // Rellano arriba, hasta la torre
            for (int d = r - 3; d <= r - 2; d++) {
                put(c, o, side, hand * 12, d, height, c.p.stone());
                for (int y = height + 1; y <= height + 3; y++) put(c, o, side, hand * 12, d, y, "air");
            }
        }
    }

    /** Arqueros en mitad de cada paño, mirando hacia fuera. */
    private static void archers(Canvas c, Shape shape, int o, int height) {
        var v = shape.vertices;
        for (int i = 0; i < v.size(); i++) {
            Shape.Vertex a = v.get(i), b = v.get((i + 1) % v.size());
            double dx = b.x() - a.x(), dz = b.z() - a.z(), length = Math.hypot(dx, dz);
            // El contorno va en sentido horario: la normal hacia fuera es (dz, -dx)
            double nx = dz / length, nz = -dx / length;
            int yaw = (int) Math.round(Math.toDegrees(Math.atan2(-nx, nz)));
            boolean gate = !a.tower() && !b.tower();
            double[] spots = gate ? new double[] {0.1, 0.9} : length > 36 ? new double[] {0.33, 0.67} : new double[] {0.5};
            for (double t : spots) {
                c.spawn(o + (int) Math.round(a.x() + dx * t), height + 1, o + (int) Math.round(a.z() + dz * t),
                        "archer:" + yaw);
            }
        }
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

    private static void gatehouse(Canvas c, Shape shape, int side, int r, int o, int height) {
        String banner = c.p.color() + "_wall_banner[facing=" + FACING[(side + 2) % 4] + "]";
        for (int a : new int[] {-8, 8}) {
            int[] p = at(side, a, r);
            Castle.roundTower(c, o + p[0], o + p[1], 4, height + 8, true);
        }
        for (int a = -4; a <= 4; a++) {
            int arch = Math.min(6, height - 1) - Math.max(0, Math.abs(a) - 1);
            for (int d = r - 2; d <= r + 3; d++) {
                for (int y = 0; y <= height + 3; y++) {
                    boolean hole = Math.abs(a) <= 3 && y >= 1 && y <= arch;
                    // El adarve cruza por encima del arco
                    boolean walk = d >= r - 1 && d <= r + 1 && y > height && y <= height + 2;
                    put(c, o, side, a, d, y, hole || walk ? "air" : y == 0 ? c.p.plaza() : c.p.stone());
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
        put(c, o, side, 0, r, Math.min(6, height - 1), "lantern[hanging=true]");
        for (int a : new int[] {-8, 8}) {
            int[] p = at(side, a, r);
            Castle.openWalk(c, o + p[0], o + p[1], 4, height,
                    (x, z) -> Math.abs(shape.distance(x - o, z - o)) <= 1.4D);
            // Desde la torre se sale a la azotea de la puerta
            Castle.openWalk(c, o + p[0], o + p[1], 4, height + 3,
                    (x, z) -> Math.abs(shape.distance(x - o, z - o)) <= 1.4D && Math.abs(side % 2 == 0 ? x - o : z - o) < 8);
        }
        for (int a : new int[] {-2, 2}) {
            int[] p = at(side, a, r);
            c.spawn(o + p[0], height + 4, o + p[1], "archer:" + LOOK[side]);
            int[] g = at(side, a * 2, r - 4);
            c.spawn(o + g[0], 1, o + g[1], "guard");
        }
    }
}
