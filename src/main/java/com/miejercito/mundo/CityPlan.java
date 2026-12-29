package com.miejercito.mundo;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Trazado de una ciudad: plaza, dos avenidas, edificios orientados a ellas, callejuelas y muralla.
 * Todo sale de la semilla, asi que se puede recalcular en cualquier momento.
 */
public final class CityPlan {
    /** El orden se guarda en la partida. */
    public enum Size {
        VILLAGE("Aldea", 40), TOWN("Villa", 56), CITY("Ciudad", 72), CAPITAL("Capital", 116);

        public final String label;
        public final int radius;

        Size(String label, int radius) {
            this.label = label;
            this.radius = radius;
        }
    }

    /** side: hacia donde mira la puerta (0 norte, 1 este, 2 sur, 3 oeste). x y z son la esquina minima. */
    public record Lot(String type, int x, int z, int side, long seed, int w, int d) {
        /** Ancho y fondo ya girados. */
        public int sizeX() { return side % 2 == 0 ? w : d; }

        public int sizeZ() { return side % 2 == 0 ? d : w; }
    }

    public enum Ground { OUTSIDE, WALL, GATE, AVENUE, PLAZA, LANE, GRASS }

    public final Size size;
    public final int plaza;
    public final List<Lot> lots = new ArrayList<>();
    private final Random random;
    private final byte[][] cells;
    private final int reach;

    public CityPlan(Size size, long seed) {
        this.size = size;
        this.random = new Random(seed);
        this.plaza = size == Size.VILLAGE ? 9 : size == Size.CAPITAL ? 15 : 12;
        this.reach = size.radius + 4;
        this.cells = new byte[reach * 2 + 1][reach * 2 + 1];
        layout();
        paint();
    }

    private void layout() {
        int r = size.radius;
        // Corazon de la plaza
        String centre = size == Size.VILLAGE ? "well" : "fountain";
        long seed = random.nextLong();
        int[] s = Architecture.size(centre, seed);
        lots.add(new Lot(centre, -s[0] / 2, -s[1] / 2, 0, seed, s[0], s[1]));
        if (size == Size.CAPITAL) {
            seed = random.nextLong();
            s = Architecture.size("palace", seed);
            lots.add(new Lot("palace", -s[0] / 2, -(plaza + 4 + s[1]), 2, seed, s[0], s[1]));
        }
        int[] plan = switch (size) {
            //             mansion, manor, temple, tavern, barracks, shop, stall, house
            case VILLAGE -> new int[] {0, 1, 0, 1, 0, 4, 2, 10};
            case TOWN -> new int[] {0, 2, 1, 1, 1, 8, 4, 18};
            case CITY -> new int[] {1, 3, 1, 2, 1, 12, 6, 28};
            case CAPITAL -> new int[] {3, 5, 2, 3, 3, 20, 8, 44};
        };
        String[] types = {"mansion", "manor", "temple", "tavern", "barracks", "shop", "stall", "house"};
        List<Integer> jobs = new ArrayList<>();
        for (int i = 0; i < Architecture.JOBS.length; i++) jobs.add(i);
        java.util.Collections.shuffle(jobs, random);
        int job = 0;
        for (int i = 0; i < types.length; i++) {
            for (int n = 0; n < plan[i]; n++) {
                String type = types[i];
                seed = random.nextLong();
                s = Architecture.size(type, seed);
                if (type.equals("shop")) type = "shop_" + jobs.get(job++ % jobs.size());
                place(type, seed, s[0], s[1], type.equals("stall") ? plaza + 8 : r);
            }
        }
        decorate();
    }

    private boolean free(int x, int z, int w, int d, int gap, int limit) {
        int r = Math.min(limit, size.radius) - 5;
        if (x < -r || z < -r || x + w > r || z + d > r) return false;
        // La plaza y las avenidas quedan despejadas
        if (x < plaza && x + w > -plaza && z < plaza && z + d > -plaza) return false;
        if (x <= 3 && x + w >= -3 || z <= 3 && z + d >= -3) return false;
        for (Lot o : lots) {
            if (x < o.x() + o.sizeX() + gap && x + w + gap > o.x()
                    && z < o.z() + o.sizeZ() + gap && z + d + gap > o.z()) return false;
        }
        return true;
    }

    /** Coloca el edificio lo mas cerca posible del centro, con la puerta hacia la avenida mas proxima. */
    private void place(String type, long seed, int w, int d, int limit) {
        int r = size.radius;
        Lot best = null;
        double bestScore = Double.MAX_VALUE;
        for (int x = -r; x < r; x += 2) {
            for (int z = -r; z < r; z += 2) {
                int cx = x + w / 2, cz = z + d / 2;
                double score = Math.hypot(cx, cz) + random.nextDouble() * 6;
                if (score >= bestScore) continue;
                int side = Math.abs(cx) < Math.abs(cz) ? (cx < 0 ? 1 : 3) : (cz < 0 ? 2 : 0);
                int sx = side % 2 == 0 ? w : d, sz = side % 2 == 0 ? d : w;
                if (!free(x, z, sx, sz, 3, limit)) continue;
                bestScore = score;
                best = new Lot(type, x, z, side, seed, w, d);
            }
        }
        if (best != null) lots.add(best);
    }

    private void decorate() {
        int r = size.radius;
        // Faroles a lo largo de las avenidas y en las esquinas de la plaza
        for (int a = plaza; a < r - 4; a += 10) {
            for (int[] p : new int[][] {{4, a}, {-4, a}, {4, -a}, {-4, -a}, {a, 4}, {a, -4}, {-a, 4}, {-a, -4}}) {
                if (clearOf(p[0], p[1], 1, 1)) lots.add(new Lot("lamp", p[0], p[1], 0, 1L, 1, 1));
            }
        }
        String[] street = {"statue", "bench", "cart", "flowerbed", "crates"};
        for (int tries = 0, placed = 0; tries < r * 12 && placed < r / 2; tries++) {
            String type = street[random.nextInt(street.length)];
            long seed = random.nextLong();
            int[] s = Architecture.size(type, seed);
            int x = random.nextInt(r * 2 - 20) - r + 8, z = random.nextInt(r * 2 - 20) - r + 8;
            if (Math.abs(x + 2) < 8 || Math.abs(z + 2) < 8 || !clearOf(x - 1, z - 1, s[0] + 2, s[1] + 2)) continue;
            lots.add(new Lot(type, x, z, 0, seed, s[0], s[1]));
            placed++;
        }
        for (int tries = 0; tries < r * 6; tries++) {
            int x = random.nextInt(r * 2 - 12) - r + 4, z = random.nextInt(r * 2 - 12) - r + 4;
            if (Math.abs(x + 2) < 8 || Math.abs(z + 2) < 8) continue;
            if (clearOf(x - 1, z - 1, 7, 7)) lots.add(new Lot("tree", x, z, 0, random.nextLong(), 5, 5));
        }
    }

    private boolean clearOf(int x, int z, int w, int d) {
        for (Lot o : lots) {
            if (x < o.x() + o.sizeX() && x + w > o.x() && z < o.z() + o.sizeZ() && z + d > o.z()) return false;
        }
        return true;
    }

    private void paint() {
        int r = size.radius;
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                int edge = Math.max(Math.abs(x), Math.abs(z));
                Ground g;
                if (edge > r + 1) g = Ground.OUTSIDE;
                else if (edge >= r) g = Math.abs(x) <= 3 || Math.abs(z) <= 3 ? Ground.GATE : Ground.WALL;
                else if (Math.abs(x) <= plaza && Math.abs(z) <= plaza) g = Ground.PLAZA;
                else if (Math.abs(x) <= 2 || Math.abs(z) <= 2) g = Ground.AVENUE;
                else g = Ground.GRASS;
                cells[x + reach][z + reach] = (byte) g.ordinal();
            }
        }
        // Callejuelas: todo lo que rodea a un edificio
        for (Lot lot : lots) {
            if (lot.type().equals("tree") || lot.type().equals("lamp")) continue;
            for (int x = lot.x() - 2; x < lot.x() + lot.sizeX() + 2; x++) {
                for (int z = lot.z() - 2; z < lot.z() + lot.sizeZ() + 2; z++) {
                    if (ground(x, z) == Ground.GRASS) cells[x + reach][z + reach] = (byte) Ground.LANE.ordinal();
                }
            }
        }
    }

    public Ground ground(int x, int z) {
        if (Math.abs(x) > reach || Math.abs(z) > reach) return Ground.OUTSIDE;
        return Ground.values()[cells[x + reach][z + reach]];
    }

    /** Pasa de coordenadas del lienzo a coordenadas de la ciudad, segun la orientacion. */
    public static int[] turn(Lot lot, int x, int z) {
        return switch (lot.side()) {
            case 1 -> new int[] {lot.x() + lot.d() - 1 - z, lot.z() + x};
            case 2 -> new int[] {lot.x() + lot.w() - 1 - x, lot.z() + lot.d() - 1 - z};
            case 3 -> new int[] {lot.x() + z, lot.z() + lot.w() - 1 - x};
            default -> new int[] {lot.x() + x, lot.z() + z};
        };
    }

    private static final String[] SIDES = {"north", "east", "south", "west"};

    private static String turnSide(String side, int turns) {
        for (int i = 0; i < 4; i++) if (SIDES[i].equals(side)) return SIDES[(i + turns) % 4];
        return side;
    }

    /** Gira las propiedades de direccion de un bloque. */
    public static String turn(String block, int turns) {
        int other = block.indexOf('|');
        if (other >= 0) return turn(block.substring(0, other), turns) + "|" + turn(block.substring(other + 1), turns);
        int open = block.indexOf('[');
        if (turns == 0 || open < 0) return block;
        String[] parts = block.substring(open + 1, block.length() - 1).split(",");
        StringBuilder out = new StringBuilder(block.substring(0, open)).append('[');
        for (int i = 0; i < parts.length; i++) {
            String[] kv = parts[i].split("=");
            String value = kv[1];
            if (kv[0].equals("facing")) value = turnSide(value, turns);
            if (kv[0].equals("axis") && turns % 2 == 1) value = value.equals("x") ? "z" : value.equals("z") ? "x" : value;
            out.append(i > 0 ? "," : "").append(kv[0]).append('=').append(value);
        }
        return out.append(']').toString();
    }
}
