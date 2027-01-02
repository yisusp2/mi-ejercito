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
        VILLAGE("Aldea", 46, 24), TOWN("Villa", 66, 24), CITY("Ciudad", 84, 24), CAPITAL("Capital", 116, 8);

        public final String label;
        public final int radius;
        /** Cuanto se extienden los campos fuera del radio (nada puede pasar de 127 bloques del centro). */
        public final int fields;

        Size(String label, int radius, int fields) {
            this.label = label;
            this.radius = radius;
            this.fields = fields;
        }
    }

    /** side: hacia donde mira la puerta (0 norte, 1 este, 2 sur, 3 oeste). x y z son la esquina minima. */
    public record Lot(String type, int x, int z, int side, long seed, int w, int d) {
        /** Ancho y fondo ya girados. */
        public int sizeX() { return side % 2 == 0 ? w : d; }

        public int sizeZ() { return side % 2 == 0 ? d : w; }
    }

    public enum Ground { OUTSIDE, WALL, GATE, AVENUE, PLAZA, LANE, GRASS }

    public final Shape shape;

    public final Size size;
    public final int plaza;
    public final List<Lot> lots = new ArrayList<>();
    private final Random random;
    private final byte[][] cells;
    private final int reach;
    private float[][] distances;

    public CityPlan(Size size, long seed) {
        this.size = size;
        this.random = new Random(seed);
        this.plaza = size == Size.VILLAGE ? 11 : size == Size.CAPITAL ? 18 : 14;
        this.shape = new Shape(size, seed);
        this.reach = size.radius + 6;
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
            lots.add(new Lot("palace", -s[0] / 2, -(plaza + 1 + s[1]), 2, seed, s[0], s[1]));
        }
        // Puestos de mercado en las esquinas de la plaza
        for (int i = 0; i < 4; i++) {
            seed = random.nextLong();
            s = Architecture.size("stall", seed);
            int near = plaza - s[0];
            int x = i % 2 == 0 ? -plaza : near, z = i < 2 ? -plaza : near;
            if (clearOf(x, z, s[0], s[1])) lots.add(new Lot("stall", x, z, i < 2 ? 2 : 0, seed, s[0], s[1]));
        }
        int[] plan = switch (size) {
            //             cathedral, guild, mansion, manor, temple, tavern, barracks, shop, house
            case VILLAGE -> new int[] {0, 0, 0, 1, 1, 1, 0, 4, 18};
            case TOWN -> new int[] {0, 1, 0, 2, 1, 1, 1, 8, 36};
            case CITY -> new int[] {1, 1, 1, 2, 0, 2, 1, 12, 60};
            case CAPITAL -> new int[] {1, 1, 2, 4, 1, 4, 3, 22, 110};
        };
        String[] types = {"cathedral", "guild", "mansion", "manor", "temple", "tavern", "barracks", "shop", "house"};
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
                place(type, seed, s[0], s[1]);
            }
        }
        decorate();
    }

    /** Calle de ronda circular, que da a las villas grandes sus calles curvas. */
    private double ring() { return size.radius < 72 ? -100 : plaza + (size.radius - plaza) * 0.55; }

    private boolean inside(int x, int z, int margin) { return distance(x, z) < -margin; }

    /** Distancia al contorno, recordada: el trazado la consulta millones de veces. */
    private double distance(int x, int z) {
        if (Math.abs(x) > reach || Math.abs(z) > reach) return reach;
        int i = x + reach, j = z + reach;
        if (distances == null) distances = new float[reach * 2 + 1][reach * 2 + 1];
        if (distances[i][j] == 0) distances[i][j] = (float) shape.distance(x, z);
        return distances[i][j];
    }

    private boolean free(int x, int z, int w, int d, int gap) {
        // Dentro de la muralla, sin pisarla
        if (!inside(x, z, 5) || !inside(x + w, z, 5) || !inside(x, z + d, 5) || !inside(x + w, z + d, 5)
                || !inside(x + w / 2, z, 5) || !inside(x + w / 2, z + d, 5) || !inside(x, z + d / 2, 5)
                || !inside(x + w, z + d / 2, 5)) return false;
        // La plaza y las avenidas quedan despejadas
        if (x < plaza && x + w > -plaza && z < plaza && z + d > -plaza) return false;
        if (x <= 3 && x + w >= -3 || z <= 3 && z + d >= -3) return false;
        // Y la calle de ronda, salvo para los edificios enormes
        if (w * d < 600) {
            double near = Math.hypot(Math.max(Math.max(x, -x - w), 0), Math.max(Math.max(z, -z - d), 0));
            double far = Math.hypot(Math.max(Math.abs(x), Math.abs(x + w)), Math.max(Math.abs(z), Math.abs(z + d)));
            if (near < ring() + 1 && far > ring() - 1) return false;
        }
        for (Lot o : lots) {
            if (x < o.x() + o.sizeX() + gap && x + w + gap > o.x()
                    && z < o.z() + o.sizeZ() + gap && z + d + gap > o.z()) return false;
        }
        return true;
    }

    /** Los pasos que hay que dejar libres delante de cada puerta. */
    private static final int PORCH = 2;

    /** El rectangulo {x1, z1, x2, z2} (sin incluir el final) delante de la fachada; null si no tiene puerta. */
    private static int[] porch(String type, int x, int z, int w, int d, int side) {
        if (!(type.equals("house") || type.startsWith("shop") || type.equals("tavern") || type.equals("temple")
                || type.equals("barracks") || type.equals("manor") || type.equals("mansion") || type.equals("guild")
                || type.equals("cathedral") || type.equals("tower"))) return null;
        // Solo importa el paso hasta la puerta, que esta en el centro de la fachada. Las casas y
        // tiendas ya guardan una celda entre vecinos y otra dentro de su parcela
        int deep = type.equals("house") || type.startsWith("shop") ? 1 : PORCH;
        int ax = x + w / 2 - 2, bx = x + w / 2 + 3, az = z + d / 2 - 2, bz = z + d / 2 + 3;
        return switch (side) {
            case 0 -> new int[] {ax, z - deep, bx, z};
            case 1 -> new int[] {x + w, az, x + w + deep, bz};
            case 2 -> new int[] {ax, z + d, bx, z + d + deep};
            default -> new int[] {x - deep, az, x, bz};
        };
    }

    private static boolean overlaps(int[] r, int x, int z, int w, int d) {
        return r != null && x < r[2] && x + w > r[0] && z < r[3] && z + d > r[1];
    }

    /** Coloca el edificio lo mas cerca posible del centro, con la puerta hacia la avenida mas proxima. */
    private void place(String type, long seed, int w, int d) {
        int r = size.radius;
        int gap = type.equals("house") || type.startsWith("shop") ? 1 : 2;
        Lot best = null;
        double bestScore = Double.MAX_VALUE;
        for (int x = -r - 4; x < r; x += 2) {
            for (int z = -r - 4; z < r; z += 2) {
                int cx = x + w / 2, cz = z + d / 2;
                double score = Math.hypot(cx, cz) + random.nextDouble() * 9;
                if (score >= bestScore) continue;
                int side = Math.abs(cx) < Math.abs(cz) ? (cx < 0 ? 1 : 3) : (cz < 0 ? 2 : 0);
                int sx = side % 2 == 0 ? w : d, sz = side % 2 == 0 ? d : w;
                if (!free(x, z, sx, sz, gap)) continue;
                int px = x, pz = z;
                // Ni tapa la puerta de un vecino ni queda la suya tapada
                int[] front = porch(type, x, z, sx, sz, side);
                if (lots.stream().anyMatch(o -> overlaps(porch(o.type(), o.x(), o.z(), o.sizeX(), o.sizeZ(), o.side()),
                        px, pz, sx, sz) || overlaps(front, o.x(), o.z(), o.sizeX(), o.sizeZ()))) continue;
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
                if (inside(p[0], p[1], 3) && clearOf(p[0], p[1], 1, 1)) lots.add(new Lot("lamp", p[0], p[1], 0, 1L, 1, 1));
            }
        }
        String[] street = {"statue", "bench", "cart", "flowerbed", "crates"};
        for (int tries = 0, placed = 0; tries < r * 12 && placed < r / 2; tries++) {
            String type = street[random.nextInt(street.length)];
            long seed = random.nextLong();
            int[] s = Architecture.size(type, seed);
            int x = random.nextInt(r * 2 - 20) - r + 8, z = random.nextInt(r * 2 - 20) - r + 8;
            if (Math.abs(x + 2) < 8 || Math.abs(z + 2) < 8 || !inside(x + 2, z + 2, 6) || !clearOf(x - 1, z - 1, s[0] + 2, s[1] + 2)) continue;
            lots.add(new Lot(type, x, z, 0, seed, s[0], s[1]));
            placed++;
        }
        for (int tries = 0; tries < r * 10; tries++) {
            int x = random.nextInt(r * 2 - 12) - r + 4, z = random.nextInt(r * 2 - 12) - r + 4;
            if (Math.abs(x + 2) < 8 || Math.abs(z + 2) < 8) continue;
            if (inside(x + 2, z + 2, 6) && clearOf(x - 1, z - 1, 7, 7)) lots.add(new Lot("tree", x, z, 0, random.nextLong(), 5, 5));
        }
    }

    private boolean clearOf(int x, int z, int w, int d) {
        for (Lot o : lots) {
            if (x < o.x() + o.sizeX() && x + w > o.x() && z < o.z() + o.sizeZ() && z + d > o.z()) return false;
            if (overlaps(porch(o.type(), o.x(), o.z(), o.sizeX(), o.sizeZ(), o.side()), x, z, w, d)) return false;
        }
        return true;
    }

    private void paint() {
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                double edge = distance(x, z);
                Ground g;
                if (edge > 2.5) g = Ground.OUTSIDE;
                else if (edge >= -1.5) g = Math.abs(x) <= 3 || Math.abs(z) <= 3 ? Ground.GATE : Ground.WALL;
                else if (Math.abs(x) <= plaza && Math.abs(z) <= plaza) g = Ground.PLAZA;
                else if (Math.abs(x) <= 2 || Math.abs(z) <= 2) g = Ground.AVENUE;
                else if (Math.abs(Math.hypot(x, z) - ring()) <= 1.6) g = Ground.LANE;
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

    private static boolean twoWay(String name) {
        return name.startsWith("mcwwindows:") && name.endsWith("_window") && !name.endsWith("pane_window")
                && !name.endsWith("four_window");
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
            // Las ventanas simples de Macaw's solo admiten norte y este
            if (kv[0].equals("facing") && twoWay(block.substring(0, open))) {
                value = value.equals("south") ? "north" : value.equals("west") ? "east" : value;
            }
            if (kv[0].equals("rotation")) value = String.valueOf((Integer.parseInt(value) + turns * 4) % 16);
            if (kv[0].equals("axis") && turns % 2 == 1) value = value.equals("x") ? "z" : value.equals("z") ? "x" : value;
            out.append(i > 0 ? "," : "").append(kv[0]).append('=').append(value);
        }
        return out.append(']').toString();
    }
}
