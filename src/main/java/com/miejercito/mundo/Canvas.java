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
        return b == null || b.equals("air") || b.contains("carpet");
    }

    /** Aparta a quien haya quedado dentro de un mueble o un seto. */
    public void settle() {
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

    public void table(int x, int y, int z) { set(x, y, z, p.slab() + "[type=top]"); }

    public void lantern(int x, int y, int z) { set(x, y, z, "lantern[hanging=true]"); }

    public void chandelier(int x, int ceiling, int z, int drop) {
        for (int i = 1; i < drop; i++) set(x, ceiling - i, z, "chain");
        lantern(x, ceiling - drop, z);
    }

    public void pillar(int x, int y1, int y2, int z, String log) { fill(x, y1, z, x, y2, z, log + "[axis=y]"); }

    // ---------- Muros y tejados ----------

    /**
     * Muros de un piso desde y hasta y+h-1: esquinas y pilares de madera o piedra, zocalo,
     * ventanas entre pilares y viga de remate.
     */
    public void walls(int x1, int z1, int x2, int z2, int y, int h, String wall, boolean ground, int window) {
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
                        block = window > 1 ? p.color() + "_stained_glass_pane" : "glass_pane";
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
        set(mx, level + 1, mz, p.fence());
        set(mx, level + 2, mz, p.fence());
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
