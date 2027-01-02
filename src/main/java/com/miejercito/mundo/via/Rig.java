package com.miejercito.mundo.via;

import com.miejercito.mundo.Canvas;
import com.miejercito.mundo.Palette;
import com.miejercito.mundo.urbe.Works;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Como es un vehiculo: los bloques de la caja, a su escala, y donde van ruedas, tiro y asientos. No sabe nada del juego; el
 * servidor mira los asientos y el cliente lo dibuja. El frente es hacia +z y el origen, el centro a ras de suelo.
 */
public final class Rig {
    /** Cada vehiculo, con lo que puede llevar y lo que corre comparado con un carruaje corriente. */
    public enum Kind {
        COACH("Carruaje público", Link.Mode.ROAD, 1.0), CARRIAGE("Carruaje privado", Link.Mode.ROAD, 1.1), ROYAL("Carroza noble", Link.Mode.ROAD, 1.1),
        CART("Carreta", Link.Mode.ROAD, 0.72), WAGON("Carro de caravana", Link.Mode.ROAD, 0.72), ORE("Carreta minera", Link.Mode.ROAD, 0.6), WAR("Carro militar", Link.Mode.ROAD, 0.8),
        RIDER("Jinete", Link.Mode.ROAD, 1.35), TROOP("Patrulla a caballo", Link.Mode.ROAD, 0.95),
        FERRY("Falucho de pasajeros", Link.Mode.SEA, 1.0), SHIP("Nao mercante", Link.Mode.SEA, 0.95), YACHT("Nave de recreo", Link.Mode.SEA, 1.15), WARSHIP("Galera de guerra", Link.Mode.SEA, 1.05), SMACK("Barca pesquera", Link.Mode.SEA, 0.8),
        AIRSHIP("Nave celeste", Link.Mode.SKY, 1.0), SKIFF("Carro alado", Link.Mode.SKY, 1.25);

        public final String label;
        public final Link.Mode mode;
        public final double haste;

        Kind(String label, Link.Mode mode, double haste) {
            this.label = label;
            this.mode = mode;
            this.haste = haste;
        }
    }

    /** Los animales que tiran: en el orden en que se dibujan. */
    public enum Beast { HORSE, WHITE, MULE, DONKEY, CAMEL, BONE }

    /** Un asiento: donde quedan los pies, y hacia donde mira respecto al vehiculo, en grados. */
    public record Seat(double x, double y, double z, float turn) {}

    public record Wheel(double x, double z, double radius) {}

    public record Draft(double x, double z) {}

    public final Kind kind;
    public Canvas body;
    /** Lo que mide cada bloque de la caja, y lo que se levanta la primera fila del suelo. */
    public double scale = 0.5, lift;
    public final List<Seat> seats = new ArrayList<>();
    public final List<Wheel> wheels = new ArrayList<>();
    public final List<Draft> drafts = new ArrayList<>();
    public Beast beast = Beast.HORSE;
    /** Medidas de la caja, en bloques del mundo. */
    public double width = 2, height = 2.4, length = 4;
    public String wood = "spruce_planks";

    private Rig(Kind kind) { this.kind = kind; }

    private static Beast beast(int people, int seed) {
        return switch (people) {
            case 1, 6, 8 -> Beast.WHITE;
            case 2 -> Beast.MULE;
            case 4 -> Beast.CAMEL;
            case 3, 5 -> seed % 2 == 0 ? Beast.HORSE : Beast.DONKEY;
            case 7 -> Beast.BONE;
            default -> Beast.HORSE;
        };
    }

    /** "load" es lo que lleva a la vista: el bloque de la mercancia, o nada. */
    public static Rig of(Kind kind, int people, int style, int seed, String load) {
        Rig r = new Rig(kind);
        Palette p = Palette.ALL[people].regional(people, style);
        r.wood = p.planks();
        r.beast = beast(people, seed);
        Random random = new Random(seed);
        switch (kind) {
            case COACH -> r.cabin(p, people, 9, false, random);
            case CARRIAGE -> r.cabin(p, people, 8, true, random);
            case ROYAL -> {
                r.cabin(p, people, 10, true, random);
                r.gild(p, people);
            }
            case CART, ORE, WAR -> r.cart(p, people, kind, load, random);
            case WAGON -> r.wagon(p, people, load, random);
            case RIDER -> r.riders(1);
            case TROOP -> r.riders(3);
            case FERRY, SMACK, YACHT -> r.hull(p, people, kind, load);
            case SHIP, WARSHIP -> r.ship(p, people, style, seed, kind);
            case AIRSHIP -> r.balloon(p, people);
            case SKIFF -> r.skiff(p, people);
        }
        return r;
    }

    private Canvas canvas(int w, int d, Palette p, Random random) {
        body = new Canvas(w, d, p, random);
        width = w * scale;
        length = d * scale;
        return body;
    }

    /** Un punto de la caja en coordenadas del vehiculo. */
    private double cx(double x) { return (x + 0.5 - body.width / 2.0) * scale; }

    private double cz(double z) { return (z + 0.5 - body.depth / 2.0) * scale; }

    private double top(double y) { return lift + (y + 1) * scale; }

    /** Asiento sobre un banco cuya tabla queda a esa altura. */
    private void sit(double x, double bench, double z, float turn) { seats.add(new Seat(cx(x), bench - 0.62, cz(z), turn)); }

    private void axles(double front, double back, double big, double small) {
        double side = body.width * scale / 2 + 0.08;
        for (int s = -1; s <= 1; s += 2) {
            wheels.add(new Wheel(s * side, cz(back), big));
            wheels.add(new Wheel(s * side, cz(front), small));
        }
    }

    private void team(int pairs) {
        double front = body.depth * scale / 2;
        for (int k = 0; k < pairs; k++) for (int s = -1; s <= 1; s += 2) drafts.add(new Draft(s * 0.72, front + 1.5 + k * 2.4));
    }

    private static String panel(Palette p, int people) {
        return switch (people) {
            case 2 -> "waxed_cut_copper";
            case 7 -> "polished_blackstone_bricks";
            case 6 -> "smooth_quartz";
            case 8 -> "stripped_mangrove_log[axis=z]";
            default -> p.planks();
        };
    }

    /** Coche cerrado, con ventanas sin cristal para ver el paisaje. */
    private void cabin(Palette p, int people, int d, boolean fine, Random random) {
        Canvas c = canvas(5, d, p, random);
        String side = panel(p, people), paint = fine ? p.color() + "_concrete" : side, post = p.fence();
        int front = d - 3;
        c.fill(0, 1, 0, 4, 1, d - 1, p.planks());
        // Paredes, con hueco para la puerta a los lados
        int door = front / 2;
        for (int z = 1; z <= front; z++) for (int x : new int[] {0, 4}) {
            c.set(x, 2, z, z == door ? p.slab() : paint);
            c.set(x, 3, z, z == door ? "air" : paint);
        }
        for (int x = 1; x < 4; x++) for (int z : new int[] {1, front}) {
            c.set(x, 2, z, paint);
            c.set(x, 3, z, paint);
        }
        for (int x : new int[] {0, 4}) for (int z : new int[] {1, front}) c.fill(x, 4, z, x, 5, z, fine ? p.log() + "[axis=y]" : post);
        if (front > 5) for (int x : new int[] {0, 4}) for (int z : new int[] {door - 1, door + 1}) c.fill(x, 4, z, x, 5, z, post);
        // Techo con alero y equipaje
        for (int x = 0; x < 5; x++) for (int z = 1; z <= front; z++) c.set(x, 6, z, x == 0 || x == 4 || z == 1 || z == front ? p.roofStairs().replace("_stairs", "_slab") + "[type=bottom]" : p.roof());
        if (!fine) {
            c.set(1, 7, 2, "barrel[facing=up]");
            c.set(3, 7, 3, p.color() + "_wool");
            c.set(2, 7, 3, "chest[facing=south]");
            if (random.nextBoolean()) c.set(2, 7, front - 1, "hay_block");
        }
        // Dos bancos frente a frente
        for (int x = 1; x < 4; x++) {
            c.stair(x, 2, 2, fine ? "red_nether_brick_stairs" : p.stairs(), "north");
            c.stair(x, 2, front - 1, fine ? "red_nether_brick_stairs" : p.stairs(), "south");
        }
        // El pescante
        c.fill(0, 1, d - 2, 4, 1, d - 1, p.planks());
        for (int x = 1; x < 4; x++) c.set(x, 2, d - 2, p.slab() + "[type=top]");
        for (int x : new int[] {0, 4}) {
            c.set(x, 2, d - 2, post);
            c.set(x, 3, d - 2, people == 7 ? "soul_lantern" : "lantern");
        }
        c.set(2, 2, 0, "barrel[facing=north]");
        c.set(1, 2, 0, p.slab());
        c.set(3, 2, 0, p.slab());
        switch (people) {
            case 1 -> {
                for (int z = 1; z <= front; z += 2) for (int x : new int[] {0, 4}) c.set(x, 7, z, "flowering_azalea_leaves[persistent=true]");
            }
            case 2 -> {
                for (int x : new int[] {0, 4}) c.set(x, 2, door, "iron_bars");
            }
            case 7 -> {
                for (int x : new int[] {0, 4}) for (int z : new int[] {1, front}) c.set(x, 7, z, "pointed_dripstone[vertical_direction=up]");
            }
            case 8 -> {
                for (int x : new int[] {0, 4}) for (int z : new int[] {1, front}) c.set(x, 7, z, "deepslate_tile_slab");
                c.fill(2, 7, 1, 2, 7, front, "stripped_mangrove_log[axis=z]");
            }
            default -> {}
        }
        sit(2, top(2), d - 2, 0);
        double bench = top(2) - 0.5 * scale;
        sit(1.1, bench, 2, 0);
        sit(2.9, bench, 2, 0);
        sit(1.1, bench, front - 1, 180);
        sit(2.9, bench, front - 1, 180);
        axles(front, 1.6, 0.82, 0.66);
        team(fine || d > 9 ? 2 : 1);
        height = 3.4;
    }

    private void gild(Palette p, int people) {
        Canvas c = body;
        int front = c.depth - 3;
        for (int x : new int[] {0, 4}) for (int z : new int[] {1, front}) {
            c.set(x, 6, z, "gold_block");
            c.set(x, 7, z, "end_rod[facing=up]");
            c.set(x, 2, z, "gold_block");
        }
        for (int z = 2; z < front; z++) for (int x : new int[] {0, 4}) c.set(x, 6, z, p.color() + "_wool");
        c.set(2, 7, front / 2 + 1, "gold_block");
        c.set(2, 8, front / 2 + 1, p.color() + "_banner[rotation=0]");
    }

    /** Carreta abierta con la carga a la vista. */
    private void cart(Palette p, int people, Kind kind, String load, Random random) {
        Canvas c = canvas(5, 8, p, random);
        boolean heavy = kind == Kind.ORE;
        String floor = heavy ? "polished_deepslate" : p.planks(), rail = heavy ? "iron_bars" : p.fence();
        c.fill(0, 1, 0, 4, 1, 7, floor);
        for (int z = 0; z < 6; z++) for (int x : new int[] {0, 4}) c.set(x, 2, z, heavy ? "polished_deepslate_slab" : z % 2 == 0 ? p.planks() : p.slab());
        for (int x = 1; x < 4; x++) c.set(x, 2, 0, heavy ? "polished_deepslate_slab" : p.slab());
        for (int x : new int[] {0, 4}) for (int z : new int[] {0, 5}) c.fill(x, 2, z, x, 3, z, heavy ? "chiseled_deepslate" : rail);
        if (!load.isEmpty()) for (int x = 1; x < 4; x++) for (int z = 1; z < 6; z++) {
            c.set(x, 2, z, load);
            if ((x == 2 || z > 1 && z < 5) && random.nextInt(4) > 0) c.set(x, 3, z, load);
            if (x == 2 && z > 1 && z < 5) c.set(x, 4, z, load);
        }
        if (kind == Kind.WAR) {
            for (int z = 1; z < 6; z += 2) {
                c.set(1, 2, z, "barrel[facing=up]");
                c.set(3, 2, z, "target");
                c.set(2, 2, z, "chest[facing=south]");
            }
            for (int x : new int[] {0, 4}) c.fill(x, 3, 1, x, 3, 4, "iron_trapdoor[facing=" + (x == 0 ? "west" : "east") + ",open=true]");
            c.set(0, 4, 0, p.color() + "_banner[rotation=8]");
            c.set(4, 4, 0, p.color() + "_banner[rotation=8]");
        }
        for (int x = 1; x < 4; x++) c.set(x, 2, 6, p.slab() + "[type=top]");
        c.set(0, 2, 6, rail);
        c.set(0, 3, 6, people == 7 ? "soul_lantern" : "lantern");
        sit(1.6, top(2), 6, 0);
        sit(3.1, top(2), 6, 0);
        axles(5, 1.4, heavy ? 0.66 : 0.8, heavy ? 0.66 : 0.7);
        team(heavy ? 2 : 1);
        height = 2.6;
    }

    /** Carro de toldo de las caravanas. */
    private void wagon(Palette p, int people, String load, Random random) {
        Canvas c = canvas(5, 10, p, random);
        c.fill(0, 1, 0, 4, 1, 9, p.planks());
        String cloth = switch (people) {
            case 7 -> "red_wool";
            case 4 -> "orange_wool";
            default -> "white_wool";
        };
        for (int z = 0; z < 7; z++) {
            for (int x : new int[] {0, 4}) {
                c.set(x, 2, z, p.planks());
                c.fill(x, 3, z, x, 4, z, z == 3 ? p.color() + "_wool" : cloth);
            }
            for (int x = 1; x < 4; x++) c.set(x, 6, z, z == 3 ? p.color() + "_wool" : cloth);
            c.set(0, 5, z, cloth);
            c.set(4, 5, z, cloth);
        }
        for (int x = 1; x < 4; x++) for (int z = 1; z < 6; z++) c.set(x, 2, z, load.isEmpty() ? "barrel[facing=up]" : (x + z) % 3 == 0 ? "barrel[facing=up]" : load);
        for (int x = 1; x < 4; x++) c.set(x, 2, 7, p.slab() + "[type=top]");
        c.set(4, 2, 8, p.fence());
        c.set(4, 3, 8, people == 7 ? "soul_lantern" : "lantern");
        c.set(0, 2, 8, "barrel[facing=up]");
        sit(1.4, top(2), 7.4, 0);
        sit(2.8, top(2), 7.4, 0);
        axles(6.4, 1.2, 0.86, 0.72);
        team(1);
        height = 3.6;
    }

    private void riders(int n) {
        for (int k = 0; k < n; k++) {
            double x = n == 1 ? 0 : k == 0 ? 0 : k == 1 ? -1.1 : 1.1, z = k == 0 ? 0.8 : -1.8;
            drafts.add(new Draft(x, z));
            seats.add(new Seat(x, 0.86, z - 0.15, 0));
        }
        width = n == 1 ? 1.2 : 3;
        length = n == 1 ? 2.4 : 4.6;
        height = 2.6;
    }

    private static double beam(double t, double wide) { return wide * Math.pow(Math.sin(Math.PI * Math.min(1, t * 0.86 + 0.16)), 0.62); }

    /** Casco de vela latina: falucho de pasaje, barca de pesca o nave de recreo. */
    private void hull(Palette p, int people, Kind kind, String load) {
        boolean small = kind == Kind.SMACK, fine = kind == Kind.YACHT;
        int w = small ? 7 : 11, d = small ? 15 : 31, m = w / 2;
        lift = -1;
        Canvas c = canvas(w, d, p, new Random(d));
        String planks = p.planks(), dark = fine ? p.color() + "_concrete" : "dark_oak_planks";
        int rows = small ? 3 : 4;
        for (int z = 0; z < d; z++) {
            double t = z / (d - 1.0);
            int k = (int) Math.round(beam(t, m + 0.1));
            for (int y = 0; y <= rows; y++) {
                int n = y == 0 ? Math.max(0, k - 1) : k;
                for (int x = m - n; x <= m + n; x++) {
                    boolean side = Math.abs(x - m) == n || z == 0 || z == d - 1;
                    if (y == rows) {
                        if (side) c.set(x, y, z, z % 2 == 0 ? dark : fine ? "gold_block" : p.slab());
                    } else if (side || y == 0) c.set(x, y, z, y == rows - 1 ? dark : planks);
                    else if (y == rows - 1) c.set(x, y, z, "spruce_planks");
                }
            }
        }
        c.set(m, rows + 1, d - 1, "dark_oak_fence");
        c.set(m, rows + 2, d - 1, people == 7 ? "soul_lantern" : "lantern");
        int mast = small ? d / 2 : d / 2 + 2, high = small ? 12 : 22;
        c.fill(m, rows, mast, m, high, mast, "stripped_spruce_log[axis=y]");
        c.set(m, high + 1, mast, p.color() + "_banner[rotation=0]");
        String cloth = people == 6 ? "white_wool" : fine ? p.color() + "_wool" : "white_wool";
        for (int y = rows + 4; y < high; y++) {
            int half = (int) Math.round((small ? 3 : 5) * (1 - Math.pow((y - rows - 4.0) / (high - rows - 3), 2) * 0.55));
            for (int x = m - half; x <= m + half; x++) if (x >= 0 && x < w) c.set(x, y, mast + (y % 3 == 0 || Math.abs(x - m) == half ? 1 : 2), (y / 3) % 3 == 1 && !fine ? p.color() + "_wool" : cloth);
        }
        double deck = top(rows - 1);
        // El patron, a la caña
        seats.add(new Seat(0, deck - 0.1, cz(2.6), 0));
        c.fill(m, rows, 1, m, rows + 1, 1, "dark_oak_fence");
        if (small) {
            seats.add(new Seat(0, deck - 0.1, cz(10), 0));
            c.set(m - 1, rows, 9, "barrel[facing=up]");
            c.set(m + 1, rows, 9, "barrel[facing=up]");
        } else {
            for (int z : new int[] {7, 10, 20, 23}) for (int s = -1; s <= 1; s += 2) {
                for (int x = 1; x < 3; x++) c.set(m + s * (x + 1), rows, z, p.stairs() + "[facing=north]");
                seats.add(new Seat(cx(m + s * 2.5), deck + 0.25 - 0.62, cz(z), 0));
            }
            // Toldo a popa
            for (int x : new int[] {m - 4, m + 4}) for (int z : new int[] {4, 12}) c.fill(x, rows + 1, z, x, rows + 4, z, "dark_oak_fence");
            for (int x = m - 4; x <= m + 4; x++) for (int z = 4; z <= 12; z++) c.set(x, rows + 5, z, (x + 20) % 2 == 0 ? p.color() + "_carpet" : "white_carpet");
            c.set(m, rows, 14, "chest[facing=north]");
            c.set(m + 1, rows, 26, "barrel[facing=up]");
        }
        if (!load.isEmpty() && !small) for (int x = m - 1; x <= m + 1; x++) c.set(x, rows, 27, load);
        height = 4;
    }

    /** Las naos grandes son las mismas que se ven amarradas en los puertos. */
    private void ship(Palette p, int people, int style, int seed, Kind kind) {
        scale = 1;
        body = Works.build("barco", people, seed, p);
        width = body.width - 2;
        length = body.depth;
        if (kind == Kind.WARSHIP) {
            for (int z = 12; z < 30; z += 3) for (int x : new int[] {2, 10}) if (body.get(x, 3, z) != null) body.set(x, 3, z, "dispenser[facing=" + (x == 2 ? "west" : "east") + "]");
            List<Canvas.Pos> sails = new ArrayList<>();
            body.blocks.forEach((q, b) -> { if (b.equals("white_wool")) sails.add(q); });
            for (Canvas.Pos q : sails) body.set(q.x(), q.y(), q.z(), p.color() + "_wool");
        }
        // La cubierta queda a tres bloques del agua
        seats.add(new Seat(0, 5.95, cz(5), 0));
        for (int z : new int[] {12, 15, 19, 22}) for (int s = -1; s <= 1; s += 2) {
            body.set(6 + s * 2, 3, z, p.stairs() + "[facing=north]");
            seats.add(new Seat(s * 2, 3 + 0.5 - 0.62, cz(z), 0));
        }
        height = 7;
    }

    /** Barquilla colgada de un globo. */
    private void balloon(Palette p, int people) {
        int w = 15, d = 31, m = 7;
        Canvas c = canvas(w, d, p, new Random(5));
        String cloth = people == 6 ? "white_wool" : p.color() + "_wool", trim = people == 6 ? "gold_block" : "white_wool";
        for (int z = 5; z < 26; z++) {
            int k = (int) Math.round(beam((z - 5) / 20.0, 3.2));
            for (int y = 0; y <= 2; y++) {
                int n = y == 0 ? Math.max(0, k - 1) : k;
                for (int x = m - n; x <= m + n; x++) {
                    boolean side = Math.abs(x - m) == n || z == 5 || z == 25;
                    if (y == 2) {
                        if (side) c.set(x, 2, z, z % 3 == 0 ? trim.equals("gold_block") ? "gold_block" : p.log() + "[axis=y]" : p.slab());
                    } else if (side || y == 0 || y == 1) c.set(x, y, z, y == 1 && !side ? p.planks() : side && y == 1 ? panel(p, people) : p.planks());
                }
            }
        }
        // El globo, un huso con costuras
        for (int z = 0; z < d; z++) {
            double t = (z - 15) / 15.5, r = 6.4 * Math.sqrt(Math.max(0, 1 - t * t));
            for (int x = -7; x <= 7; x++) for (int y = -7; y <= 7; y++) {
                double q = Math.hypot(x, y * 1.12);
                if (q > r || q < r - 1.25 && r > 1.5) continue;
                c.set(m + x, 16 + y, z, z % 6 == 3 || Math.abs(x) == 0 && y < 0 ? trim : Math.floorMod((int) Math.round(Math.atan2(y, x) * 4 / Math.PI), 2) == 0 ? cloth : people == 6 ? "light_blue_wool" : "white_wool");
            }
        }
        for (int z : new int[] {8, 15, 22}) for (int s = -1; s <= 1; s += 2) c.fill(m + s * 3, 3, z, m + s * 3, 10, z, "chain[axis=y]");
        // Timon y farol
        for (int y = 12; y < 21; y++) for (int z = 0; z < 4; z++) if (c.empty(m, y, z)) c.set(m, y, z, trim.equals("gold_block") ? "smooth_quartz" : p.planks());
        c.set(m, 3, 25, people == 7 ? "soul_lantern" : "lantern");
        c.set(m, 2, 24, p.fence());
        c.set(m, 2, 7, "lectern[facing=north]");
        seats.add(new Seat(0, top(1) - 0.1, cz(8.6), 0));
        for (int z : new int[] {12, 15, 18, 21}) for (int s = -1; s <= 1; s += 2) {
            c.set(m + s * 2, 2, z, p.stairs() + "[facing=north]");
            seats.add(new Seat(cx(m + s * 1.9), top(1) + 0.25 - 0.62, cz(z), 0));
        }
        width = 3.5;
        length = 10.5;
        height = 4;
    }

    /** Carro alado, sin tiro: lo usan la nobleza y los mensajeros del cielo. */
    private void skiff(Palette p, int people) {
        Canvas c = canvas(21, 11, p, new Random(3));
        int m = 10;
        String body = people == 6 ? "smooth_quartz" : p.stone(), trim = "gold_block";
        for (int z = 1; z < 10; z++) {
            int k = z < 8 ? 2 : 9 - z;
            for (int x = m - k; x <= m + k; x++) {
                c.set(x, 0, z, body);
                if (Math.abs(x - m) == k || z == 1) {
                    c.set(x, 1, z, z % 2 == 0 ? trim : body);
                    if (z < 3 || z > 7) c.set(x, 2, z, body);
                }
            }
        }
        for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 8; k++) {
            int reach = 7 - k / 2;
            for (int z = 0; z < reach; z++) c.set(m + s * (3 + k), 1 + k / 2, 2 + z, z == reach - 1 ? trim : people == 6 ? "white_wool" : p.color() + "_wool");
        }
        for (int s = -1; s <= 1; s += 2) c.set(m + s * 2, 3, 1, p.color() + "_banner[rotation=8]");
        seats.add(new Seat(0, top(0) - 0.1, cz(7), 0));
        for (int s = -1; s <= 1; s += 2) {
            c.set(m + s, 1, 4, p.stairs() + "[facing=north]");
            seats.add(new Seat(cx(m + s), top(0) + 0.25 - 0.62, cz(4), 0));
        }
        width = 2.5;
        length = 5;
        height = 2.4;
    }
}
