package com.miejercito.mundo.urbe;

import com.miejercito.mundo.Canvas;
import com.miejercito.mundo.Palette;

import java.util.Random;

/**
 * Cualquier casa de una ciudad: desde la choza de una pieza hasta el palacete. Por fuera cambia con la cultura, el reino y
 * la riqueza; por dentro se reparte en habitaciones unidas por un pasillo y una escalera de verdad.
 */
public final class House {
    private House() {}

    /** Como construye cada cultura: formas de muro y de tejado entre las que elige cada reino. */
    static final int TIMBER = 0, STONE = 1, PLASTER = 2, LOGS = 3, ADOBE = 4, MARBLE = 5, GOTHIC = 6;
    static final int GABLE = 0, STEEP = 1, HIP = 2, FLAT = 3, PAGODA = 4, MANSARD = 5;
    private static final int[][] WALLS = {{TIMBER, TIMBER, STONE, PLASTER}, {MARBLE, PLASTER, TIMBER}, {STONE, STONE, PLASTER}, {TIMBER, STONE}, {ADOBE, ADOBE, PLASTER}, {LOGS, LOGS, STONE}, {MARBLE, MARBLE, PLASTER}, {GOTHIC, GOTHIC, STONE}, {TIMBER, PLASTER}};
    private static final int[][] ROOFS = {{GABLE, STEEP, STEEP, HIP}, {STEEP, HIP, STEEP}, {GABLE, MANSARD}, {GABLE, HIP}, {FLAT, FLAT, HIP}, {STEEP, GABLE}, {HIP, FLAT, MANSARD}, {STEEP, MANSARD}, {PAGODA, PAGODA, GABLE}};

    /**
     * Que casa se pide.
     *
     * @param use    "casa", "palacete" o el nombre de un oficio o servicio (ver {@link #rooms})
     * @param rank   0 pobre, 1 media, 2 rica, 3 noble
     * @param people raza de quien la construye
     * @param style  numero del reino: dentro de el las casas se parecen
     */
    public record Spec(String use, int rank, int floors, int people, int style, boolean worn) {}

    public static Canvas build(Spec s, int w, int d, long seed, Palette palette) {
        Random r = new Random(seed * 31 + 7);
        Canvas c = new Canvas(w, d, palette, r);
        int x1 = 1, z1 = s.rank > 2 && d > 14 ? 3 : 2, x2 = w - 2, z2 = d - 2;
        // Cada reino tiene dos maneras de hacer; las demas de su raza, en otros reinos
        int[] walls = WALLS[s.people], roofs = ROOFS[s.people];
        int wall = walls[(s.style + (r.nextInt(5) == 0 ? 1 : 0)) % walls.length], roof = roofs[((s.style >> 3) + (r.nextInt(3) == 0 ? 1 : 0)) % roofs.length];
        if (s.rank > 2 && wall == TIMBER) wall = STONE;
        int floors = s.floors, h = s.rank > 1 ? 5 : 4;
        boolean hall = s.rank > 2;
        if (roof == PAGODA || wall == MARBLE && s.rank > 1) hall = true;
        String upper = r.nextInt(3) == 0 ? palette.wall2() : palette.wall();
        String lower = floors > 1 && wall != GOTHIC && wall != MARBLE && wall != ADOBE ? palette.stone() : upper;
        if (s.rank == 0) lower = upper = poor(palette, r);

        c.fill(x1, 0, z1, x2, 0, z2, s.rank == 0 ? r.nextBoolean() ? "coarse_dirt" : palette.planks() : s.rank > 2 ? palette.plaza() : palette.planks());
        c.fill(0, 0, 0, w - 1, 0, z1 - 1, s.rank == 0 ? "dirt_path" : palette.lane());
        // En las ciudades viejas los pisos altos vuelan sobre la calle
        boolean jetty = floors > 1 && (wall == TIMBER || wall == LOGS) && s.rank < 3 && z1 > 1;
        for (int f = 0; f < floors; f++) {
            int front = f > 0 && jetty ? z1 - 1 : z1;
            if (f > 0) c.fill(x1, f * h, front, x2, f * h, z2, palette.planks());
            shell(c, f == 0 && wall == TIMBER && floors > 1 ? STONE : wall, x1, front, x2, z2, f * h + 1, h - 1, f == 0 ? lower : upper, f == 0, s.rank);
        }
        int top = floors * h, front = floors > 1 && jetty ? z1 - 1 : z1;
        c.fill(x1, top, front, x2, top, z2, palette.planks());
        if (jetty) for (int x = x1; x <= x2; x += Math.max(2, x2 - x1)) c.set(x, h - 1, z1 - 1, palette.stairs() + "[facing=south,half=top]");
        roof(c, roof, x1, front, x2, z2, top, upper, s.rank);

        int mx = (x1 + x2) / 2;
        inside(c, s, x1, z1, x2, z2, h, mx, r);
        // La entrada, despues de los tabiques
        c.door(mx, 1, z1, "south", "left");
        for (int z = 0; z < z1; z++) for (int y = 1; y < 3; y++) if (!c.empty(mx, y, z)) c.clear(mx, y, z);
        front(c, s, x1, z1, x2, z2, h, mx, jetty, r, hall, top);
        for (int f = 0; f < floors && s.rank > 0; f++) c.curtains(x1, f > 0 && jetty ? z1 - 1 : z1, x2, z2, f * h + 2);
        if (s.worn || s.rank == 0) wear(c, r, top);
        c.settle();
        return c;
    }

    private static String poor(Palette p, Random r) {
        return switch (r.nextInt(5)) {
            case 0 -> "cobblestone";
            case 1 -> p.planks();
            case 2 -> "mud_bricks";
            case 3 -> "packed_mud";
            default -> p.wall();
        };
    }

    // ---------- Por fuera ----------

    /** Cuantos bloques de una ventana a otra. */
    private static boolean bay(int step, int length) { return step % 4 == 2 && step < length; }

    static void shell(Canvas c, int style, int x1, int z1, int x2, int z2, int y, int h, String wall, boolean ground, int rank) {
        Palette p = c.p;
        if (style == TIMBER) {
            c.walls(x1, z1, x2, z2, y, h, wall, ground, 1);
            return;
        }
        String frame = new String[] {"window", "window2", "pane_window", "four_window"}[c.random.nextInt(4)];
        for (int dy = 0; dy < h; dy++) {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean alongX = z == z1 || z == z2, alongZ = x == x1 || x == x2;
                    if (!alongX && !alongZ) continue;
                    int step = alongX ? x - x1 : z - z1, length = alongX ? x2 - x1 : z2 - z1;
                    boolean corner = alongX && alongZ, pier = step % 4 == 0 && length - step > 1;
                    boolean open = !corner && bay(step, length);
                    int tall = rank > 1 || style == MARBLE || style == GOTHIC ? 2 : 1;
                    String axis = "[axis=" + (alongX ? "x" : "z") + "]";
                    String b = switch (style) {
                        case STONE -> corner ? dy % 2 == 0 ? p.base() : p.stone() : dy == 0 && ground ? p.base() : dy == h - 1 && rank > 0 ? p.stone() : wall;
                        case PLASTER -> corner ? p.stone() : dy == h - 1 ? p.stone() : dy == 0 && ground ? p.base() : wall;
                        case LOGS -> corner ? p.log() + "[axis=y]" : dy % 3 == 2 ? "stripped_" + p.log().replace("stripped_", "") + axis : p.log() + axis;
                        case ADOBE -> dy == h - 1 && step % 3 == 1 ? p.log() + "[axis=" + (alongX ? "z" : "x") + "]" : corner && rank > 1 ? p.stone() : wall;
                        case MARBLE -> corner || pier ? p.log() + "[axis=y]" : dy == h - 1 ? p.stone() : wall;
                        default -> corner || pier ? p.base() : dy == h - 1 ? p.stone() : wall;
                    };
                    if (open && dy >= 1 && dy <= tall) b = style == GOTHIC || tall > 1 && rank > 1 && style == MARBLE ? c.stainedGlass() : c.window(frame, alongX);
                    c.set(x, y + dy, z, b);
                }
            }
        }
    }

    static void roof(Canvas c, int kind, int x1, int z1, int x2, int z2, int y, String wall, int rank) {
        boolean alongX = x2 - x1 >= z2 - z1;
        switch (kind) {
            case GABLE -> c.gable(x1, z1, x2, z2, y, alongX, wall);
            case STEEP -> {
                // Un tejado muy ancho saldria mas alto que la casa
                if (Math.min(x2 - x1, z2 - z1) > 11) c.hip(x1, z1, x2, z2, y);
                else com.miejercito.mundo.Architecture.steepGable(c, x1, z1, x2, z2, y, alongX, wall);
            }
            case HIP -> c.hip(x1, z1, x2, z2, y);
            case FLAT -> {
                c.fill(x1, y, z1, x2, y, z2, c.p.stone());
                for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
                    if (x == x1 || x == x2 || z == z1 || z == z2) c.set(x, y + 1, z, (x + z) % 3 == 0 ? c.p.stone() : c.p.stoneStairs().replace("_stairs", "_slab"));
                }
                int mx = (x1 + x2) / 2, mz = (z1 + z2) / 2;
                if (rank > 1 && x2 - x1 > 8 && z2 - z1 > 8) dome(c, mx, y + 1, mz, Math.min(5, Math.min(x2 - x1, z2 - z1) / 3), c.p.roof(), c.p.roofStairs());
                else {
                    // Toldo en la azotea
                    c.set(x1 + 1, y + 1, z2 - 1, c.p.fence());
                    c.set(x1 + 1, y + 2, z2 - 1, c.p.fence());
                    c.set(x1 + 3, y + 1, z2 - 1, c.p.fence());
                    c.set(x1 + 3, y + 2, z2 - 1, c.p.fence());
                    for (int x = x1 + 1; x <= x1 + 3; x++) for (int z = z2 - 2; z < z2; z++) c.set(x, y + 3, z, c.p.color() + "_carpet|air");
                }
            }
            case PAGODA -> pagoda(c, x1, z1, x2, z2, y);
            default -> {
                // Mansarda: un piso casi vertical y la cubierta encima
                for (int k = 0; k < 3; k++) {
                    c.ring(x1, y + k, z1, x2, z2, c.p.roof());
                    for (int x = x1 + 2; k == 1 && x < x2; x += 4) {
                        c.set(x, y + 1, z1, "glass_pane");
                        c.set(x, y + 1, z2, "glass_pane");
                    }
                }
                for (int x = x1 - 1; x <= x2 + 1; x++) {
                    c.stair(x, y, z1 - 1, c.p.stoneStairs(), "south");
                    c.stair(x, y, z2 + 1, c.p.stoneStairs(), "north");
                }
                for (int z = z1 - 1; z <= z2 + 1; z++) {
                    c.stair(x1 - 1, y, z, c.p.stoneStairs(), "east");
                    c.stair(x2 + 1, y, z, c.p.stoneStairs(), "west");
                }
                int a = x1, b = z1, e = x2, f = z2;
                for (int k = 0; k < 2 && e - a > 3 && f - b > 3; k++, a++, b++, e--, f--) {
                    c.ring(a, y + 3 + k, b, e, f, c.p.roof());
                }
                c.fill(a, y + 5, b, e, y + 5, f, c.p.roofStairs().replace("_stairs", "_slab"));
            }
        }
    }

    /** Alero ancho con las puntas levantadas. */
    private static void pagoda(Canvas c, int x1, int z1, int x2, int z2, int y) {
        String slab = c.p.roofStairs().replace("_stairs", "_slab");
        int a = x1 - 1, b = z1 - 1, e = x2 + 1, f = z2 + 1;
        c.ring(a, y, b, e, f, slab + "[type=top]");
        for (int[] q : new int[][] {{a, b}, {e, b}, {a, f}, {e, f}}) c.set(q[0], y + 1, q[1], slab);
        int level = y + 1;
        a++;
        b++;
        e--;
        f--;
        while (e - a >= 0 && f - b >= 0) {
            for (int x = a; x <= e; x++) {
                c.stair(x, level, b, c.p.roofStairs(), "south");
                c.stair(x, level, f, c.p.roofStairs(), "north");
            }
            for (int z = b + 1; z < f; z++) {
                c.stair(a, level, z, c.p.roofStairs(), "east");
                c.stair(e, level, z, c.p.roofStairs(), "west");
            }
            if (e - a < 2 || f - b < 2) {
                c.fill(a, level, b, e, level, f, c.p.roof());
                break;
            }
            a++;
            b++;
            e--;
            f--;
            level++;
        }
    }

    /** Cupula de media esfera con linterna y remate dorado. */
    static void dome(Canvas c, int mx, int y, int mz, int r, String block, String stairs) {
        for (int dy = 0; dy <= r + 1; dy++) {
            for (int dx = -r - 1; dx <= r + 1; dx++) {
                for (int dz = -r - 1; dz <= r + 1; dz++) {
                    double q = Math.sqrt(dx * dx + dz * dz + dy * dy * 0.85);
                    if (q <= r + 0.45 && q > r - 0.75) c.set(mx + dx, y + dy, mz + dz, block);
                }
            }
        }
        c.set(mx, y + r + 1, mz, block);
        c.set(mx, y + r + 2, mz, "gold_block");
        c.set(mx, y + r + 3, mz, "lightning_rod");
    }

    private static void front(Canvas c, Spec s, int x1, int z1, int x2, int z2, int h, int mx, boolean jetty, Random r, boolean hall, int top) {
        Palette p = c.p;
        boolean shop = !s.use.equals("casa") && !s.use.equals("palacete");
        if (s.rank > 0) c.sconce(mx - 1, 3, z1 - 1, "south");
        if (shop && s.rank < 3) {
            // Toldo de colores y rotulo
            String[] stripes = {c.p.color(), "white"};
            for (int x = x1; x <= x2; x++) {
                if (Math.abs(x - mx) < 1 && h < 5 || jetty && !c.empty(x, h - 1, z1 - 1)) continue;
                c.set(x, h - 1, z1 - 1, FENCE_SAFE(stripes[x & 1]));
            }
            c.set(mx + 1, 2, z1 - 1, p.color() + "_wall_banner[facing=north]");
            if (x2 - x1 > 6) {
                c.set(x1 + 1, 1, z1 - 1, "barrel[facing=up]");
                c.crate(x2 - 1, 1, z1 - 1);
            }
        } else if (s.rank > 0 && s.rank < 3) {
            for (int x : new int[] {mx - 2, mx + 2}) if (x > x1 && x < x2) {
                c.set(x, 0, z1 - 1, "grass_block");
                c.set(x, 1, z1 - 1, new String[] {"poppy", "dandelion", "cornflower", "azure_bluet", "oxeye_daisy", "rose_bush|poppy"}[r.nextInt(5)]);
            }
        }
        if (s.rank > 2 && z1 > 2) {
            // Portico con columnas y balcon
            for (int x : new int[] {mx - 2, mx + 2}) c.fill(x, 1, 1, x, h - 1, 1, p.log() + "[axis=y]");
            c.fill(mx - 2, h, 1, mx + 2, h, z1 - 1, p.stone());
            for (int x = mx - 2; x <= mx + 2; x++) c.set(x, h + 1, 1, p.stoneWall());
            c.set(mx - 2, h + 1, 2, p.stoneWall());
            c.set(mx + 2, h + 1, 2, p.stoneWall());
            if (s.floors > 1) c.door(mx, h + 1, z1, "south", "left");
            for (int x : new int[] {x1 + 1, x2 - 1}) if (top > h) c.set(x, h + 3, z1 - 1, p.color() + "_wall_banner[facing=north]");
        }
        if (s.rank > 0 && (s.people == 0 || s.people == 3 || s.people == 1)) {
            for (int f = 0; f < s.floors; f++) Decorate(c, x1, f > 0 && jetty ? z1 - 1 : z1, x2, z2, f * h + 2);
        }
    }

    private static String FENCE_SAFE(String color) { return color + "_wool"; }

    private static void Decorate(Canvas c, int x1, int z1, int x2, int z2, int y) { com.miejercito.mundo.Decor.facade(c, x1, z1, x2, z2, y); }

    /** Casas viejas: desconchones, musgo y alguna teja de menos. */
    private static void wear(Canvas c, Random r, int top) {
        for (var e : new java.util.ArrayList<>(c.blocks.entrySet())) {
            String b = e.getValue();
            int y = e.getKey().y();
            if (y == 0) continue;
            int roll = r.nextInt(100);
            if (b.equals("cobblestone") && roll < 30) e = put(c, e, "mossy_cobblestone");
            else if (b.equals("stone_bricks") && roll < 30) e = put(c, e, roll < 15 ? "cracked_stone_bricks" : "mossy_stone_bricks");
            else if (y > top && b.contains("_stairs") && roll < 5) c.clear(e.getKey().x(), y, e.getKey().z());
            else if (y > 2 && y < top && roll < 4 && b.equals(c.p.wall())) put(c, e, "cobblestone");
        }
    }

    private static java.util.Map.Entry<Canvas.Pos, String> put(Canvas c, java.util.Map.Entry<Canvas.Pos, String> e, String b) {
        c.set(e.getKey().x(), e.getKey().y(), e.getKey().z(), b);
        return e;
    }

    // ---------- Por dentro ----------

    /** Que habitaciones tiene cada uso: la sala de la calle, las de detras y las de arriba. */
    static String[][] rooms(String use, int rank) {
        return switch (use) {
            case "casa" -> rank == 0 ? new String[][] {{"hogar"}, {"cocina", "despensa"}, {"servicio", "despensa"}}
                    : rank == 1 ? new String[][] {{"salon"}, {"cocina", "despensa"}, {"dormitorio", "hijos", "bano", "dormitorio"}}
                    : new String[][] {{"salon"}, {"comedor", "cocina", "despensa"}, {"principal", "biblioteca", "bano", "dormitorio", "despacho", "invitados"}};
            case "palacete" -> new String[][] {{"ceremonia", "vestibulo"}, {"comedor", "cocina", "servicio", "salon"}, {"principal", "biblioteca", "despacho", "bano", "invitados", "consejo", "hijos", "salon"}};
            case "taberna" -> new String[][] {{"taberna"}, {"cocina", "despensa"}, {"dormitorio", "invitados", "dormitorio", "bano"}};
            case "posada" -> new String[][] {{"comedor"}, {"cocina", "cuadra"}, {"invitados", "dormitorio", "bano", "invitados", "dormitorio"}};
            case "banco" -> new String[][] {{"banco"}, {"boveda", "oficina"}, {"despacho", "archivo", "consejo"}};
            case "aduana" -> new String[][] {{"oficina"}, {"almacen", "archivo"}, {"despacho", "archivo", "dormitorio"}};
            case "ayuntamiento" -> new String[][] {{"oficina"}, {"archivo", "consejo"}, {"consejo", "despacho", "biblioteca", "archivo"}};
            case "escuela" -> new String[][] {{"aula"}, {"biblioteca", "oficina"}, {"aula", "biblioteca", "dormitorio", "despacho"}};
            case "cuartel" -> new String[][] {{"rancho"}, {"armas", "cocina"}, {"tropa", "oficiales", "mando", "entreno", "tropa"}};
            case "almacen" -> new String[][] {{"almacen"}, {"almacen", "despensa"}, {"oficina", "almacen"}};
            case "hospital" -> new String[][] {{"enfermeria"}, {"tienda:botica", "cocina"}, {"enfermeria", "dormitorio", "enfermeria"}};
            case "termas" -> new String[][] {{"termas"}, {"bano", "despensa"}, {"salon", "bano"}};
            case "gremio" -> new String[][] {{"consejo"}, {"archivo", "almacen"}, {"despacho", "biblioteca", "salon", "comedor"}};
            case "cuadra" -> new String[][] {{"cuadra"}, {"cuadra", "despensa"}, {"servicio"}};
            case "burdel" -> new String[][] {{"taberna"}, {"almacen", "despensa"}, {"servicio", "almacen", "servicio"}};
            // Un comercio: la tienda da a la calle y arriba vive la familia
            default -> new String[][] {{"tienda:" + use}, {"despensa", "cocina"}, rank > 1 ? new String[] {"principal", "salon", "bano", "despacho"} : new String[] {"dormitorio", "hijos", "salon"}};
        };
    }

    private static void inside(Canvas c, Spec s, int x1, int z1, int x2, int z2, int h, int mx, Random r) {
        String[][] plan = rooms(s.use, s.rank);
        String wall = s.rank == 0 ? c.p.planks() : s.rank > 1 ? c.p.wall() : c.p.planks();
        int a1 = x1 + 1, b1 = z1 + 1, a2 = x2 - 1, b2 = z2 - 1, w = a2 - a1 + 1, d = b2 - b1 + 1;
        int floors = s.floors, free = h - 1;
        boolean stairs = w >= 6 && d >= 5 + h && floors > 1;
        if (!stairs && floors > 1) {
            // Casas estrechas: escala de mano en un rincon
            for (int f = 0; f < floors; f++) {
                boolean split = d >= 9;
                int cut = b1 + d / 2;
                if (split) partition(c, a1, a2, cut, f * h + 1, free, wall, true, (a1 + a2) / 2);
                Rooms one = new Rooms(c, a1, b1, a2, split ? cut - 1 : b2, f * h + 1, free, s.rank).keep(mx, b1).keep(mx, b1 + 1).keep((a1 + a2) / 2, cut - 1).keep(a2, b1).keep(a2, b1 + 1).keep(a2 - 1, b1);
                for (int y = f * h + 1; f < floors - 1 && y <= (f + 1) * h; y++) c.set(a2, y, b1, "ladder[facing=west]");
                if (f == floors - 1) c.set(a2, f * h, b1, "ladder[facing=west]");
                one.furnish(f == 0 ? plan[0][0] : plan[2][(f - 1) % plan[2].length]);
                if (split) new Rooms(c, a1, cut + 1, a2, b2, f * h + 1, free, s.rank).keep((a1 + a2) / 2, cut + 1).furnish(f == 0 ? plan[1][0] : plan[2][f % plan[2].length]);
            }
            return;
        }
        if (floors == 1) {
            if (d < 8) {
                new Rooms(c, a1, b1, a2, b2, 1, free, s.rank).keep(mx, b1).keep(mx, b1 + 1).furnish(plan[0][0]);
                return;
            }
            int cut = b1 + Math.max(3, d * 5 / 9), door = (a1 + a2) / 2;
            partition(c, a1, a2, cut, 1, free, wall, true, door);
            new Rooms(c, a1, b1, a2, cut - 1, 1, free, s.rank).keep(mx, b1).keep(mx, b1 + 1).keep(door, cut - 1).furnish(plan[0][0]);
            back(c, s, plan[1], a1, cut + 1, a2, b2, 1, free, wall, door, cut);
            return;
        }
        // Pasillo con la escalera: a un lado en las casas medianas, en medio en las grandes
        boolean central = w >= 15;
        int hall1 = central ? (a1 + a2) / 2 - 1 : a2 - 1, hall2 = central ? hall1 + 2 : a2, flight = hall2, walk = hall1;
        int front = Math.max(3, Math.min(d - h - 3, d * 4 / 9)), cut = b1 + front, start = cut + 1;
        int next = 0;
        for (int f = 0; f < floors; f++) {
            int y = f * h + 1;
            int from = f == 0 ? cut + 1 : b1;
            if (f == 0) partition(c, a1, a2, cut, y, free, wall, true, walk);
            // Tabiques del pasillo, y los que separan habitaciones a cada lado
            for (int side = 0; side < (central ? 2 : 1); side++) {
                int p = side == 0 ? hall1 - 1 : hall2 + 1, r1 = side == 0 ? a1 : p + 1, r2 = side == 0 ? p - 1 : a2;
                if (r2 - r1 < 1) continue;
                c.fill(p, y, from, p, y + free - 1, b2, wall);
                int length = b2 - from + 1, n = Math.max(1, length / (s.rank > 1 ? 7 : 5));
                for (int i = 0; i < n; i++) {
                    int q1 = from + i * (length + 1) / n, q2 = from + (i + 1) * (length + 1) / n - 2;
                    if (i < n - 1) c.fill(r1, y, q2 + 1, r2, y + free - 1, q2 + 1, wall);
                    // Nunca sobre la escalera
                    int door = Math.min(q2, Math.max(q1, (q1 + q2) / 2));
                    if (side == 1) door = doorOffFlight(door, q1, q2, start, h);
                    door(c, p, y, door, side == 0 ? "west" : "east", s.rank);
                    Rooms room = new Rooms(c, r1, q1, r2, q2, y, free, s.rank).keep(side == 0 ? r2 : r1, door).keep(side == 0 ? r2 - 1 : r1 + 1, door);
                    String[] list = plan[f == 0 ? 1 : 2];
                    room.furnish(list[next++ % list.length]);
                }
            }
            if (f == 0) {
                new Rooms(c, a1, b1, a2, cut - 1, 1, free, s.rank).keep(mx, b1).keep(mx, b1 + 1).keep(walk, cut - 1).furnish(plan[0][0]);
                next = 0;
            }
            if (s.rank > 1) for (int z = from; z <= b2; z++) if (c.empty(walk, y, z)) c.set(walk, y, z, c.p.color() + "_carpet");
            c.lantern(walk, y + free - 1, b2);
            if (f > 0) c.lantern(walk, y + free - 1, b1);
        }
        for (int f = 0; f < floors - 1; f++) {
            for (int i = 0; i < h; i++) {
                int z = start + i;
                for (int y = f * h + 1; y <= f * h + i; y++) if (c.get(flight, y, z) == null || c.get(flight, y, z).contains("carpet")) c.set(flight, y, z, c.p.planks());
                c.stair(flight, f * h + 1 + i, z, c.p.stairs(), "south");
                for (int y = f * h + 2 + i; y <= (f + 1) * h + Math.min(2, i); y++) c.clear(flight, y, z);
            }
            // Barandilla del hueco
            for (int i = 0; i < h - 1; i++) if (c.empty(walk, (f + 1) * h + 1, start + i) && !central && false) c.set(walk, (f + 1) * h + 1, start + i, c.p.fence());
        }
    }

    private static int doorOffFlight(int door, int q1, int q2, int start, int h) {
        for (int z = q2; z >= q1; z--) if (z >= start + h || z < start) return z;
        return door;
    }

    /** La trasera de una casa de una planta: una habitacion o dos. */
    private static void back(Canvas c, Spec s, String[] plan, int x1, int z1, int x2, int z2, int y, int free, String wall, int door, int cut) {
        if (x2 - x1 >= 8) {
            int p = door + 1;
            c.fill(p, y, z1, p, y + free - 1, z2, wall);
            door(c, p, y, z1 + (z2 - z1) / 2, "east", s.rank);
            new Rooms(c, x1, z1, p - 1, z2, y, free, s.rank).keep(door, z1).keep(p - 1, z1 + (z2 - z1) / 2).furnish(plan[0]);
            new Rooms(c, p + 1, z1, x2, z2, y, free, s.rank).keep(p + 1, z1 + (z2 - z1) / 2).furnish(s.use.equals("casa") ? s.rank == 0 ? "servicio" : "dormitorio" : plan[1 % plan.length]);
        } else new Rooms(c, x1, z1, x2, z2, y, free, s.rank).keep(door, z1).furnish(s.use.equals("casa") && s.rank > 0 ? "dormitorio" : plan[0]);
    }

    private static void partition(Canvas c, int x1, int x2, int z, int y, int free, String wall, boolean alongX, int door) {
        c.fill(x1, y, z, x2, y + free - 1, z, wall);
        c.door(door, y, z, "south", "right");
    }

    private static void door(Canvas c, int x, int y, int z, String facing, int rank) { c.door(x, y, z, facing, "left"); }
}
