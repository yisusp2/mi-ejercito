package com.miejercito.mundo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Lienzo de un edificio. No depende de Minecraft: los bloques son textos como
 * "oak_stairs[facing=south]". La fachada mira al norte (z = 0) e y = 0 es el suelo.
 */
public final class Canvas {
    public record Pos(int x, int y, int z) {}

    /** Donde aparece alguien: "citizen", "guard", "king", "queen", "prince", "cacique", "duke" o "noble". */
    public record Spawn(Pos pos, String role) {}

    public final int width, depth;
    public final Map<Pos, String> blocks = new LinkedHashMap<>();
    public final List<Spawn> spawns = new ArrayList<>();
    /** Cofres que se rellenan: posicion y categoria del botin. */
    public final Map<Pos, String> loot = new LinkedHashMap<>();
    public final Palette p;
    public final Random random;

    public Canvas(int width, int depth, Palette palette, Random random) {
        this.width = width;
        this.depth = depth;
        this.p = palette;
        this.random = random;
    }

    public void set(int x, int y, int z, String block) {
        if (x >= 0 && z >= 0 && x < width && z < depth) blocks.put(new Pos(x, y, z), block);
    }

    public String get(int x, int y, int z) { return blocks.get(new Pos(x, y, z)); }

    public void clear(int x, int y, int z) { blocks.remove(new Pos(x, y, z)); }

    boolean stone(int x, int y, int z) { return p.stone().equals(get(x, y, z)); }

    boolean ladder(int x, int y, int z) {
        String b = get(x, y, z);
        return b != null && b.startsWith("ladder");
    }

    public boolean empty(int x, int y, int z) { return !blocks.containsKey(new Pos(x, y, z)); }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) set(x, y, z, block);
            }
        }
    }

    public void ring(int x1, int y, int z1, int x2, int z2, String block) {
        fill(x1, y, z1, x2, y, z1, block);
        fill(x1, y, z2, x2, y, z2, block);
        fill(x1, y, z1, x1, y, z2, block);
        fill(x2, y, z1, x2, y, z2, block);
    }

    public void spawn(int x, int y, int z, String role) { spawns.add(new Spawn(new Pos(x, y, z), role)); }

    private boolean passable(int x, int y, int z) {
        String b = get(x, y, z);
        return b == null || b.equals("air") || b.contains("carpet") || b.contains("curtain") || b.endsWith("|air")
                && b.contains("plate");
    }

    /** Muebles, setos y adornos que nunca deben quedar delante de una puerta. */
    private static final java.util.regex.Pattern CLUTTER = java.util.regex.Pattern.compile(
            "refurbished|hedge|fence|trapdoor|potted|flower|mcw|leaves|bookshelf|barrel|hay|chest|lectern|_bed");

    /** Deja libre el paso a los dos lados de cada puerta. */
    private void openDoors() {
        List<Map.Entry<Pos, String>> doors = blocks.entrySet().stream()
                .filter(e -> e.getValue().startsWith(p.door() + "[") && e.getValue().endsWith("lower]"))
                .map(e -> Map.entry(e.getKey(), e.getValue())).toList();
        for (var door : doors) {
            Pos at = door.getKey();
            boolean alongX = door.getValue().contains("facing=east") || door.getValue().contains("facing=west");
            for (int k : new int[] {-2, -1, 1, 2}) {
                for (int h = 0; h < 2; h++) {
                    int x = at.x() + (alongX ? k : 0), y = at.y() + h, z = at.z() + (alongX ? 0 : k);
                    String b = get(x, y, z);
                    if (b == null || b.equals("air") || b.contains("carpet") || b.contains("banner")
                            || b.startsWith(p.door() + "[")) continue;
                    // Pegado a la puerta no puede haber nada; un paso mas alla solo se quitan los estorbos
                    if (Math.abs(k) == 1 || CLUTTER.matcher(b).find()) set(x, y, z, "air");
                }
            }
        }
    }

    /** Aparta a quien haya quedado dentro de un mueble o un seto. */
    public void settle() {
        openDoors();
        for (int i = 0; i < spawns.size(); i++) {
            Spawn spawn = spawns.get(i);
            Pos from = spawn.pos(), best = null;
            int bestDistance = Integer.MAX_VALUE;
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    int x = from.x() + dx, z = from.z() + dz, distance = dx * dx + dz * dz;
                    if (distance >= bestDistance || x < 0 || z < 0 || x >= width || z >= depth
                            || !passable(x, from.y(), z) || !passable(x, from.y() + 1, z)) continue;
                    best = new Pos(x, from.y(), z);
                    bestDistance = distance;
                }
            }
            if (best != null) spawns.set(i, new Spawn(best, spawn.role()));
        }
    }

    public void chest(int x, int y, int z, String facing, String kind) {
        set(x, y, z, "chest[facing=" + facing + "]");
        loot.put(new Pos(x, y, z), kind);
    }

    // ---------- Piezas sueltas ----------

    public void stair(int x, int y, int z, String stairs, String facing) {
        set(x, y, z, stairs + "[facing=" + facing + "]");
    }

    /** Puerta; facing es hacia donde se entra. */
    public void door(int x, int y, int z, String facing, String hinge) {
        String door = p.door() + "[facing=" + facing + ",hinge=" + hinge + ",half=";
        set(x, y, z, door + "lower]");
        set(x, y + 1, z, door + "upper]");
    }

    /** Cama con la cabecera al sur. */
    public void bed(int x, int y, int z) {
        set(x, y, z, p.color() + "_bed[facing=south,part=foot]");
        set(x, y, z + 1, p.color() + "_bed[facing=south,part=head]");
    }

    // ---------- Bloques de otros mods ----------
    // "mod:bloque[..]|bloque_vanilla": se usa el primero que exista, asi los mods son opcionales.
    // Orientacion de los muebles: "wall" es el lado donde queda el respaldo (como en las escaleras).

    public static final String FURNITURE = "refurbished_furniture:", WINDOWS = "mcwwindows:",
            FENCES = "mcwfences:", LIGHTS = "mcwlights:";

    public static String cw(String side) {
        return switch (side) {
            case "north" -> "east";
            case "east" -> "south";
            case "south" -> "west";
            default -> "north";
        };
    }

    public static String opposite(String side) { return cw(cw(side)); }

    public String wood() { return p.door().replace("_door", ""); }

    public String furniture(String name, String wall, String vanilla) {
        return FURNITURE + name + "[facing=" + wall + "]|" + vanilla;
    }

    public void chair(int x, int y, int z, String wall) {
        set(x, y, z, furniture(wood() + "_chair", wall, p.stairs() + "[facing=" + wall + "]"));
    }

    public void stool(int x, int y, int z) {
        set(x, y, z, FURNITURE + p.color() + "_stool|" + p.stairs() + "[facing=north]");
    }

    public void sofa(int x, int y, int z, String wall) {
        set(x, y, z, furniture(p.color() + "_sofa", wall, p.stairs() + "[facing=" + wall + "]"));
    }

    public void table(int x, int y, int z) {
        set(x, y, z, FURNITURE + wood() + "_table|" + p.slab() + "[type=top]");
    }

    public void desk(int x, int y, int z, String wall) {
        set(x, y, z, furniture(wood() + "_desk", wall, p.slab() + "[type=top]"));
    }

    public void drawer(int x, int y, int z, String wall) {
        set(x, y, z, furniture(wood() + "_drawer", wall, p.planks()));
    }

    /** Armario de dos de alto. */
    public void wardrobe(int x, int y, int z, String wall) {
        for (int dy = 0; dy < 2; dy++) set(x, y + dy, z, furniture(wood() + "_storage_cabinet", wall, "bookshelf"));
    }

    /** Encimera de cocina: "cabinetry", "drawer" o "sink". */
    public void counter(int x, int y, int z, String wall, String kind) {
        set(x, y, z, furniture(wood() + "_kitchen_" + kind, wall, p.planks()));
    }

    public void crate(int x, int y, int z) { set(x, y, z, FURNITURE + wood() + "_crate|" + p.planks()); }

    public void jar(int x, int y, int z) { set(x, y, z, FURNITURE + wood() + "_storage_jar|flower_pot"); }

    public void plate(int x, int y, int z) { set(x, y, z, FURNITURE + "plate|air"); }

    public void candle(int x, int y, int z) { set(x, y, z, LIGHTS + "golden_candle_holder|lantern"); }

    /** Banera de dos bloques, con los grifos al norte. */
    public void bath(int x, int y, int z) {
        set(x, y, z, FURNITURE + wood() + "_bath[facing=north,type=head]|air");
        set(x, y, z + 1, FURNITURE + wood() + "_bath[facing=north,type=bottom]|air");
    }

    /** Lampara colgada en la pared que esta hacia "wall". */
    public void sconce(int x, int y, int z, String wall) {
        String out = opposite(wall);
        set(x, y, z, LIGHTS + "iron_wall_candle_holder[facing=" + out + "]|wall_torch[facing=" + out + "]");
    }

    public void lantern(int x, int y, int z) {
        set(x, y, z, LIGHTS + "tavern_lantern[hanging=true]|lantern[hanging=true]");
    }

    public void chandelier(int x, int ceiling, int z, int drop) {
        for (int i = 1; i < drop; i++) set(x, ceiling - i, z, "chain");
        String lamp = drop >= 2 ? "golden_chandelier" : "iron_small_chandelier";
        set(x, ceiling - drop, z, LIGHTS + lamp + "|lantern[hanging=true]");
    }

    /** Farola de tres bloques a partir de y. */
    public void streetLamp(int x, int y, int z) {
        String lamp = LIGHTS + "classic_street_lamp[lit=true,part=";
        set(x, y, z, lamp + "bottom]|" + p.stoneWall());
        set(x, y + 1, z, lamp + "middle]|" + p.fence());
        set(x, y + 2, z, lamp + "top]|lantern");
    }

    public String hedge() { return FENCES + wood() + "_hedge|" + p.leaves() + "[persistent=true]"; }

    public String picket() { return FENCES + wood() + "_picket_fence|" + p.fence(); }

    public static String ironFence() { return FENCES + "gothic_metal_fence|iron_bars"; }

    /** Ventana de madera para un muro que corre de este a oeste (alongX) o de norte a sur. */
    public String window(String style, boolean alongX) {
        return WINDOWS + wood() + "_" + style + "[facing=" + (alongX ? "north" : "east") + "]|glass_pane";
    }

    public String stainedGlass() {
        return WINDOWS + p.color() + "_mosaic_glass_pane|" + p.color() + "_stained_glass_pane";
    }

    /** Saetera en la cara "outer" de un muro; part: "bottom" o "top". */
    public static String arrowSlit(String outer, String part) {
        return WINDOWS + "stone_brick_arrow_slit[facing=" + cw(outer) + ",part=" + part + "]|iron_bars";
    }

    /** Cortina por dentro de una ventana; "wall" es el lado de la ventana. */
    public void curtain(int x, int y, int z, String wall) {
        if (empty(x, y, z)) set(x, y, z, WINDOWS + p.color() + "_curtain[facing=" + cw(wall) + ",tied=single]|air");
    }

    /** Cortinas en todas las ventanas del cuerpo (x1,z1)-(x2,z2) a la altura y. */
    public void curtains(int x1, int z1, int x2, int z2, int y) {
        for (int x = x1 + 1; x < x2; x++) {
            if (isWindow(x, y, z1)) curtain(x, y, z1 + 1, "north");
            if (isWindow(x, y, z2)) curtain(x, y, z2 - 1, "south");
        }
        for (int z = z1 + 1; z < z2; z++) {
            if (isWindow(x1, y, z)) curtain(x1 + 1, y, z, "west");
            if (isWindow(x2, y, z)) curtain(x2 - 1, y, z, "east");
        }
    }

    private boolean isWindow(int x, int y, int z) {
        String b = get(x, y, z);
        return b != null && (b.contains("window") || b.contains("glass"));
    }

    public void pillar(int x, int y1, int y2, int z, String log) { fill(x, y1, z, x, y2, z, log + "[axis=y]"); }

    // ---------- Muros y tejados ----------

    /**
     * Muros de un piso desde y hasta y+h-1: esquinas y pilares de madera o piedra, zocalo,
     * ventanas entre pilares y viga de remate.
     */
    public void walls(int x1, int z1, int x2, int z2, int y, int h, String wall, boolean ground, int window) {
        String style = new String[] {"window", "window2", "pane_window", "four_window"}[random.nextInt(4)];
        for (int dy = 0; dy < h; dy++) {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean alongX = z == z1 || z == z2, alongZ = x == x1 || x == x2;
                    if (!alongX && !alongZ) continue;
                    int step = alongX ? x - x1 : z - z1, length = alongX ? x2 - x1 : z2 - z1;
                    String block = wall;
                    boolean post = alongX && alongZ || step % 4 == 0 && length - step > 1;
                    if (post) block = p.log() + "[axis=y]";
                    else if (dy == h - 1) block = p.log() + "[axis=" + (alongX ? "x" : "z") + "]";
                    else if (dy == 0 && ground) block = p.base();
                    else if (dy >= 1 && dy <= window && step % 4 == 2 && step < length) {
                        block = window > 1 ? stainedGlass() : window(style, alongX);
                    }
                    set(x, y + dy, z, block);
                }
            }
        }
    }

    /** Dos aguas con alero. Si alongX la cumbrera va de este a oeste. */
    public void gable(int x1, int z1, int x2, int z2, int y, boolean alongX, String wall) {
        int low = (alongX ? z1 : x1) - 1, high = (alongX ? z2 : x2) + 1;
        int from = (alongX ? x1 : z1) - 1, to = (alongX ? x2 : z2) + 1;
        int level = y;
        for (; low < high; low++, high--, level++) {
            for (int a = from; a <= to; a++) {
                if (alongX) {
                    stair(a, level, low, p.roofStairs(), "south");
                    stair(a, level, high, p.roofStairs(), "north");
                } else {
                    stair(low, level, a, p.roofStairs(), "east");
                    stair(high, level, a, p.roofStairs(), "west");
                }
            }
            for (int b = low + 1; b < high; b++) {
                if (alongX) {
                    set(x1, level, b, wall);
                    set(x2, level, b, wall);
                } else {
                    set(b, level, z1, wall);
                    set(b, level, z2, wall);
                }
            }
        }
        if (low == high) {
            for (int a = from; a <= to; a++) {
                if (alongX) set(a, level, low, p.roof());
                else set(low, level, a, p.roof());
            }
        }
    }

    /** Tejado a cuatro aguas; devuelve la altura de la cumbrera. */
    public int hip(int x1, int z1, int x2, int z2, int y) {
        int a = x1 - 1, b = z1 - 1, c = x2 + 1, d = z2 + 1, level = y;
        while (a < c && b < d) {
            for (int x = a + 1; x < c; x++) {
                stair(x, level, b, p.roofStairs(), "south");
                stair(x, level, d, p.roofStairs(), "north");
            }
            for (int z = b + 1; z < d; z++) {
                stair(a, level, z, p.roofStairs(), "east");
                stair(c, level, z, p.roofStairs(), "west");
            }
            set(a, level, b, p.roofStairs() + "[facing=south,shape=outer_left]");
            set(c, level, b, p.roofStairs() + "[facing=south,shape=outer_right]");
            set(a, level, d, p.roofStairs() + "[facing=north,shape=outer_right]");
            set(c, level, d, p.roofStairs() + "[facing=north,shape=outer_left]");
            a++;
            b++;
            c--;
            d--;
            level++;
        }
        if (a <= c && b <= d) fill(a, level, b, c, level, d, p.roof());
        return level;
    }

    /** Capitel empinado para las torres, con aguja y estandarte de luz. */
    public void spire(int x1, int z1, int x2, int z2, int y) {
        int a = x1 - 1, b = z1 - 1, c = x2 + 1, d = z2 + 1, level = y;
        while (c - a > 1 && d - b > 1) {
            ring(a, level, b, c, d, p.roof());
            level++;
            a++;
            b++;
            c--;
            d--;
            ring(a, level, b, c, d, p.roof());
            level++;
        }
        int mx = (x1 + x2) / 2, mz = (z1 + z2) / 2;
        fill(Math.max(a, mx - 0), level, mz, mx, level, mz, p.roof());
        set(mx, level + 1, mz, p.log() + "[axis=y]");
        set(mx, level + 2, mz, p.log() + "[axis=y]");
        set(mx, level + 3, mz, "lantern");
    }

    /** Azotea con almenas. */
    public void battlements(int x1, int z1, int x2, int z2, int y) {
        fill(x1, y, z1, x2, y, z2, p.stone());
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
                if (edge) set(x, y + 1, z, (x + z) % 2 == 0 ? p.stone() : p.stoneWall());
            }
        }
    }

    /** Escalera de dos de ancho que sube hacia el sur de un piso al siguiente. */
    public void staircase(int x, int z, int floor, int rise) {
        for (int i = 0; i < rise; i++) {
            for (int w = 0; w < 2; w++) {
                stair(x + w, floor + 1 + i, z + i, p.stairs(), "south");
                for (int up = floor + 2 + i; up <= floor + rise + 2; up++) {
                    if (up <= floor + rise) clear(x + w, up, z + i);
                }
                if (i < rise - 1) clear(x + w, floor + rise, z + i);
            }
        }
    }
}
