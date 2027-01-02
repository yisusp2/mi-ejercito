package com.miejercito.mundo.urbe;

import com.miejercito.mundo.Architecture;
import com.miejercito.mundo.Canvas;
import com.miejercito.mundo.Palette;

import java.util.Random;

/** Las obras que no son casas: molinos, graneros, faros, barcos, minas, mercados, claustros y santuarios. */
public final class Works {
    private Works() {}

    /** Ancho y fondo de cada obra; las de {@link Architecture} tambien valen. */
    public static int[] size(String type, long seed) {
        return switch (type) {
            case "molino" -> new int[] {17, 17};
            case "granero" -> new int[] {13, 17};
            case "faro" -> new int[] {13, 13};
            case "barco" -> new int[] {13, 37};
            case "barca" -> new int[] {5, 11};
            case "grua" -> new int[] {7, 9};
            case "mina" -> new int[] {15, 15};
            case "fundicion" -> new int[] {19, 17};
            case "lonja" -> new int[] {25, 17};
            case "claustro" -> new int[] {37, 37};
            case "santuario" -> new int[] {21, 21};
            case "torre" -> new int[] {11, 11};
            case "arsenal" -> new int[] {27, 19};
            case "palacio" -> new int[] {Palace.WIDTH, Palace.DEPTH};
            case "campamento" -> new int[] {27, 27};
            case "portal" -> new int[] {11, 11};
            case "pajar" -> new int[] {5, 5};
            case "barricada" -> new int[] {9, 3};
            case "parada" -> new int[] {11, 6};
            case "acampada" -> new int[] {15, 13};
            case "embarcadero" -> new int[] {19, 19};
            default -> Architecture.size(type, seed);
        };
    }

    public static Canvas build(String type, int people, long seed, Palette p) {
        int[] s = size(type, seed);
        Canvas c = new Canvas(s[0], s[1], p, new Random(seed));
        switch (type) {
            case "molino" -> mill(c);
            case "granero" -> barn(c);
            case "faro" -> lighthouse(c);
            case "barco" -> ship(c);
            case "barca" -> boat(c);
            case "grua" -> crane(c);
            case "mina" -> mine(c);
            case "fundicion" -> foundry(c);
            case "lonja" -> market(c);
            case "claustro" -> cloister(c);
            case "santuario" -> shrine(c, people);
            case "torre" -> tower(c, people);
            case "arsenal" -> arsenal(c);
            case "palacio" -> Palace.build(c, people, (int) (seed >>> 5 & 0xfff));
            case "campamento" -> camp(c);
            case "portal" -> portal(c);
            case "pajar" -> rick(c);
            case "barricada" -> barricade(c);
            case "parada" -> halt(c);
            case "acampada" -> merchants(c);
            case "embarcadero" -> dock(c);
            default -> {
                return Architecture.build(type, seed, p);
            }
        }
        c.settle();
        return c;
    }

    /** Un tramo redondo de muro; con "fill" se rellena el piso. */
    static void disc(Canvas c, int mx, int y, int mz, double r, String block, boolean fill) {
        int k = (int) Math.ceil(r);
        for (int dx = -k; dx <= k; dx++) for (int dz = -k; dz <= k; dz++) {
            double q = Math.sqrt(dx * dx + dz * dz);
            if (q <= r + 0.3 && (fill || q > r - 0.75)) c.set(mx + dx, y, mz + dz, block);
        }
    }

    /** Molino de viento: base de piedra, cuerpo de madera que se estrecha y cuatro aspas de lona. */
    private static void mill(Canvas c) {
        int mx = 8, mz = 9;
        for (int y = 0; y < 17; y++) {
            double r = y < 6 ? 4.6 : y < 12 ? 4.1 : 3.6;
            disc(c, mx, y, mz, r, y < 5 ? y % 2 == 0 ? "cobblestone" : c.p.stone() : y == 5 || y == 11 ? c.p.log() + "[axis=x]" : c.p.planks(), y == 0 || y == 6 || y == 12);
        }
        disc(c, mx, 6, mz, 5.4, c.p.slab() + "[type=top]", false);
        for (int a = 0; a < 16; a++) c.set((int) Math.round(mx + 5.4 * Math.cos(a * Math.PI / 8)), 7, (int) Math.round(mz + 5.4 * Math.sin(a * Math.PI / 8)), c.p.fence());
        for (int k = 0; k < 5; k++) disc(c, mx, 17 + k, mz, 4.4 - k, c.p.roof(), k == 0 || k == 4);
        c.set(mx, 22, mz, c.p.fence());
        for (int[] w : new int[][] {{0, 1}, {1, 0}, {-1, 0}}) for (int y : new int[] {3, 9, 14}) c.set(mx + w[0] * (y < 6 ? 5 : 4), y, mz + w[1] * (y < 6 ? 5 : 4), "glass_pane");
        c.door(mx, 1, mz - 5, "south", "left");
        c.set(mx, 1, mz - 4, "air");
        c.set(mx, 2, mz - 4, "air");
        // Aspas
        int hy = 14, hz = mz - 5;
        c.fill(mx, hy, hz - 1, mx, hy, mz - 3, c.p.log() + "[axis=z]");
        boolean cross = c.random.nextBoolean();
        for (int arm = 0; arm < 4; arm++) {
            double a = arm * Math.PI / 2 + (cross ? Math.PI / 4 : 0);
            for (double t = 1; t <= 9.5; t += 0.5) {
                int x = (int) Math.round(mx + t * Math.cos(a)), y = (int) Math.round(hy + t * Math.sin(a));
                c.set(x, y, hz - 1, c.p.fence());
                if (t > 2) for (int w = 1; w <= 2; w++) {
                    int sx = (int) Math.round(mx + t * Math.cos(a) - w * Math.sin(a)), sy = (int) Math.round(hy + t * Math.sin(a) + w * Math.cos(a));
                    if (c.empty(sx, sy, hz - 1)) c.set(sx, sy, hz - 1, "white_wool");
                }
            }
        }
        for (int y = 1; y <= 12; y++) c.set(mx + 2, y, mz + 2, "ladder[facing=north]");
        c.set(mx, 1, mz, "grindstone[face=floor]");
        c.set(mx - 2, 1, mz + 1, "hay_block");
        c.set(mx - 2, 2, mz + 1, "hay_block");
        c.set(mx - 2, 1, mz - 1, "barrel[facing=up]");
        c.lantern(mx, 5, mz);
        c.lantern(mx, 11, mz);
        c.chest(mx + 2, 7, mz - 1, "west", "casa");
        c.spawn(mx, 1, mz + 2, Rooms.job(0));
    }

    private static void barn(Canvas c) {
        int x1 = 1, z1 = 1, x2 = 11, z2 = 15;
        c.fill(x1, 0, z1, x2, 0, z2, "coarse_dirt");
        House.shell(c, House.LOGS, x1, z1, x2, z2, 1, 5, c.p.planks(), true, 0);
        c.fill(x1, 6, z1, x2, 6, z2, "air");
        Architecture.steepGable(c, x1, z1, x2, z2, 6, false, c.p.planks());
        c.fill(5, 1, z1, 7, 4, z1, "air");
        for (int z = z1 + 2; z < z2; z += 3) {
            for (int x : new int[] {x1 + 3, x2 - 3}) {
                c.set(x, 1, z, c.p.fence());
                c.set(x, 2, z, c.p.fence());
            }
            c.set(x1 + 1, 1, z + 1, "hay_block");
            c.set(x2 - 1, 1, z + 1, c.random.nextBoolean() ? "hay_block" : "water_cauldron[level=3]");
        }
        // Pajar en alto
        for (int z = z2 - 5; z < z2; z++) for (int x = x1 + 1; x < x2; x++) {
            c.set(x, 5, z, c.p.slab() + "[type=top]");
            if (c.random.nextInt(3) > 0) c.set(x, 6, z, "hay_block");
        }
        for (int y = 1; y < 6; y++) c.set(6, y, z2 - 6, "ladder[facing=north]");
        for (int y = 1; y < 6; y++) c.set(6, y, z2 - 5, c.p.log() + "[axis=y]");
        c.lantern(6, 5, 5);
        c.chest(x1 + 1, 1, z1 + 1, "east", "casa");
        c.spawn(6, 1, 6, Rooms.job(0));
    }

    private static void lighthouse(Canvas c) {
        int m = 6;
        for (int y = 0; y < 30; y++) disc(c, m, y, m, y < 3 ? 5.2 : y < 14 ? 4.2 : 3.4, y < 3 ? c.p.base() : y / 5 % 2 == 0 ? "white_concrete" : c.p.stone(), y == 0 || y % 7 == 0 || y == 29);
        disc(c, m, 29, m, 4.6, c.p.stone(), false);
        for (int a = 0; a < 20; a++) c.set((int) Math.round(m + 4.6 * Math.cos(a * Math.PI / 10)), 30, (int) Math.round(m + 4.6 * Math.sin(a * Math.PI / 10)), "iron_bars");
        for (int y = 30; y < 34; y++) disc(c, m, y, m, 2.6, "glass", false);
        c.fill(m - 1, 30, m - 1, m + 1, 30, m + 1, "sea_lantern");
        c.set(m, 31, m, "glowstone");
        c.set(m, 32, m, "sea_lantern");
        for (int k = 0; k < 4; k++) disc(c, m, 34 + k, m, 3.6 - k, c.p.roof(), true);
        c.set(m, 38, m, "lightning_rod");
        for (int y = 1; y < 31; y++) c.set(m + 2, y, m, "ladder[facing=west]");
        c.door(m, 1, m - 5, "south", "left");
        for (int y : new int[] {5, 11, 18, 25}) c.set(m, y, m - (y < 14 ? 4 : 3), "glass_pane");
        c.bed(m - 2, 8, m);
        c.set(m, 8, m + 2, "barrel[facing=up]");
        c.spawn(m, 1, m + 1, Rooms.job(1));
    }

    /** Casco de un barco: media anchura a cada distancia de la popa. */
    private static double beam(double t, double w) { return w * Math.min(1, 1.15 - Math.pow(Math.max(0, t - 0.45) / 0.55, 2.2) * 1.15) * (t < 0.12 ? 0.72 + t * 2.3 : 1); }

    /** Nave de dos palos con velas. y = 0 es la superficie del agua. */
    private static void ship(Canvas c) {
        int mx = 6, len = 33, z0 = 2;
        String hull = c.p.planks(), dark = "dark_oak_planks";
        for (int i = 0; i < len; i++) {
            double t = i / (len - 1.0);
            for (int y = -2; y <= 3; y++) {
                double w = beam(t, 4.3) * (y < 0 ? 0.55 + 0.2 * (y + 3) : 1);
                int k = (int) Math.round(w);
                if (k < 0) continue;
                int z = z0 + i;
                for (int x = mx - k; x <= mx + k; x++) {
                    boolean side = Math.abs(x - mx) == k, floor = y == -2 || y == 2;
                    if (side && (y < 3 || i % 1 == 0)) c.set(x, y, z, y == 3 ? i % 2 == 0 ? "dark_oak_fence" : "dark_oak_slab" : y == 1 ? dark : hull);
                    else if (floor) c.set(x, y, z, y == 2 ? "spruce_planks" : hull);
                    else if (y < 2) c.set(x, y, z, "air");
                }
            }
        }
        // Castillo de popa
        for (int z = z0; z < z0 + 7; z++) {
            int k = (int) Math.round(beam((z - z0) / 32.0, 4.3));
            for (int x = mx - k; x <= mx + k; x++) {
                c.set(x, 5, z, "spruce_planks");
                if (Math.abs(x - mx) == k || z == z0 || z == z0 + 6) for (int y = 3; y < 5; y++) c.set(x, y, z, y == 4 && (x - mx) % 2 == 0 ? "glass_pane" : hull);
                if (Math.abs(x - mx) == k || z == z0) c.set(x, 6, z, "dark_oak_fence");
            }
        }
        c.door(mx, 3, z0 + 6, "north", "left");
        c.bed(mx - 1, 3, z0 + 2);
        c.set(mx + 2, 3, z0 + 2, "cartography_table");
        for (int y = 3; y < 6; y++) c.set(mx + 2, y, z0 + 7, "ladder[facing=south]");
        for (int s = 1; s < 6; s++) c.set(mx, 3 + s / 2, z0 + 32 + Math.min(2, s / 2), "dark_oak_fence");
        for (int[] mast : new int[][] {{z0 + 12, 20}, {z0 + 23, 17}}) {
            c.fill(mx, 3, mast[0], mx, mast[1], mast[0], "stripped_spruce_log[axis=y]");
            c.set(mx, mast[1] + 1, mast[0], c.p.color() + "_banner[rotation=4]");
            for (int[] yard : new int[][] {{mast[1] - 2, 3}, {mast[1] - 7, 5}}) {
                for (int x = mx - yard[1]; x <= mx + yard[1]; x++) {
                    c.set(x, yard[0], mast[0] + 1, "spruce_fence");
                    for (int dy = 1; dy < 5; dy++) if (yard[0] - dy > 6) c.set(x, yard[0] - dy, mast[0] + (dy == 1 || dy == 4 ? 1 : 2), Math.abs(x - mx) < 1 && dy < 3 ? c.p.color() + "_wool" : "white_wool");
                }
            }
        }
        for (int z = z0 + 9; z < z0 + 22; z += 4) c.crate(mx - 3, 3, z);
        c.set(mx + 2, 3, z0 + 15, "barrel[facing=up]");
        c.chest(mx - 2, -1, z0 + 14, "south", "taller");
        c.lantern(mx, 4, z0 + 4);
        c.set(mx, 7, z0, "lantern");
    }

    private static void boat(Canvas c) {
        for (int i = 0; i < 10; i++) {
            int k = i == 0 || i == 9 ? 0 : i == 1 || i == 8 ? 1 : 2;
            for (int x = 2 - k; x <= 2 + k; x++) {
                if (Math.abs(x - 2) == k) c.set(x, 0, i, c.p.planks());
                else c.set(x, 0, i, c.p.slab() + "[type=bottom]");
                if (Math.abs(x - 2) == k && k > 0) c.set(x, 1, i, c.p.slab());
            }
        }
        if (c.random.nextBoolean()) {
            c.fill(2, 1, 5, 2, 6, 5, c.p.fence());
            for (int y = 3; y < 6; y++) for (int z = 5 - (6 - y); z < 5; z++) c.set(2, y, z, "white_wool");
        }
        c.set(2, 1, 7, "barrel[facing=up]");
    }

    private static void crane(Canvas c) {
        c.fill(1, 0, 3, 5, 0, 7, c.p.stone());
        c.fill(3, 1, 5, 3, 9, 5, c.p.log() + "[axis=y]");
        c.fill(3, 10, 0, 3, 10, 7, c.p.log() + "[axis=z]");
        c.fill(2, 9, 6, 4, 9, 8, "stone_bricks");
        for (int k = 0; k < 4; k++) c.set(3, 9 - k, 4 - k, c.p.fence());
        for (int y = 5; y < 10; y++) c.set(3, y, 0, "chain");
        c.crate(3, 4, 0);
        for (int x : new int[] {1, 5}) c.crate(x, 1, 4);
        c.crate(1, 2, 4);
        c.set(5, 1, 7, "barrel[facing=up]");
    }

    /** Bocamina con castillete, vagonetas y el pozo bajando de verdad. */
    private static void mine(Canvas c) {
        int m = 7;
        c.fill(0, 0, 0, 14, 0, 14, "gravel");
        for (int y = -18; y <= 0; y++) {
            c.fill(m - 2, y, m - 2, m + 2, y, m + 2, y % 5 == 0 ? c.p.planks() : "cobblestone");
            c.fill(m - 1, y, m - 1, m + 1, y, m + 1, "air");
            c.set(m - 1, y, m, "ladder[facing=east]");
            if (y % 6 == 0) c.set(m + 1, y, m + 1, "lantern");
        }
        c.fill(m - 1, -19, m - 1, m + 1, -19, m + 1, "stone");
        // Galerias
        for (int[] g : new int[][] {{1, 0}, {-1, 0}, {0, 1}}) for (int k = 2; k < 7; k++) for (int w = -1; w <= 1; w++) {
            int x = m + g[0] * k + g[1] * w, z = m + g[1] * k + g[0] * w;
            c.fill(x, -18, z, x, -16, z, "air");
            if (k == 4 && w != 0) c.fill(x, -18, z, x, -17, z, c.p.fence());
            if (k == 4) c.set(x, -16, z, c.p.planks());
            if (k == 6) c.fill(x, -18, z, x, -16, z, new String[] {"stone", "iron_ore", "coal_ore", "copper_ore"}[c.random.nextInt(4)]);
            if (k == 5 && w == 0) c.set(x, -16, z, "lantern[hanging=true]");
        }
        for (int x : new int[] {m - 3, m + 3}) for (int z : new int[] {m - 3, m + 3}) c.fill(x, 1, z, x, 7, z, c.p.log() + "[axis=y]");
        c.fill(m - 3, 8, m - 3, m + 3, 8, m + 3, c.p.planks());
        c.hip(m - 3, m - 3, m + 3, m + 3, 9);
        for (int y = 2; y < 8; y++) c.set(m, y, m, "chain");
        for (int k = 0; k < 6; k++) c.set(2, 1, 2 + k * 2, k % 2 == 0 ? "raw_iron_block" : "coal_block");
        c.crate(12, 1, 3);
        c.crate(12, 1, 5);
        c.crate(12, 2, 5);
        c.set(12, 1, 8, "anvil[facing=north]");
        c.chest(12, 1, 11, "west", "taller");
        c.spawn(10, 1, 11, Rooms.job(12));
    }

    private static void foundry(Canvas c) {
        int x1 = 1, z1 = 1, x2 = 17, z2 = 15;
        c.fill(x1, 0, z1, x2, 0, z2, "polished_andesite");
        House.shell(c, House.STONE, x1, z1, x2, z2, 1, 7, "bricks", true, 1);
        c.fill(x1, 8, z1, x2, 8, z2, c.p.planks());
        c.gable(x1, z1, x2, z2, 8, true, "bricks");
        c.fill(7, 1, z1, 11, 4, z1, "air");
        for (int x = 4; x <= 14; x += 5) {
            // Hornos altos con su chimenea
            c.fill(x - 1, 1, z2 - 3, x + 1, 5, z2 - 1, "bricks");
            c.set(x, 1, z2 - 3, "blast_furnace[facing=north,lit=true]");
            c.set(x, 2, z2 - 3, "iron_bars");
            c.set(x, 2, z2 - 2, "lava");
            c.set(x, 1, z2 - 2, "bricks");
            c.fill(x, 6, z2 - 2, x, 19, z2 - 2, "bricks");
            c.set(x, 20, z2 - 2, "campfire[signal_fire=true]");
            c.set(x, 1, 7, "anvil[facing=east]");
            c.set(x + 1, 1, 7, "water_cauldron[level=3]");
        }
        for (int z = 3; z < 9; z += 2) {
            c.set(x1 + 1, 1, z, "raw_iron_block");
            c.set(x2 - 1, 1, z, z % 4 == 1 ? "iron_block" : "coal_block");
        }
        c.lantern(5, 7, 6);
        c.lantern(13, 7, 6);
        c.chest(x2 - 1, 1, z1 + 1, "west", "taller");
        c.spawn(6, 1, 9, Rooms.job(7));
        c.spawn(12, 1, 9, Rooms.job(8));
    }

    /** Lonja o mercado cubierto: soportales de piedra y puestos dentro. */
    private static void market(Canvas c) {
        int x1 = 1, z1 = 1, x2 = 23, z2 = 15;
        c.fill(0, 0, 0, 24, 0, 16, c.p.plaza());
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (!edge) continue;
            int step = z == z1 || z == z2 ? x - x1 : z - z1 + 1;
            boolean pier = step % 4 == 0 || (x == x1 || x == x2) && (z == z1 || z == z2);
            if (pier) c.fill(x, 1, z, x, 5, z, c.p.stone());
            else if (step % 4 != 2) c.set(x, 5, z, c.p.stoneStairs() + "[facing=" + (z == z1 || z == z2 ? step % 4 == 1 ? "west" : "east" : step % 4 == 1 ? "north" : "south") + ",half=top]");
            c.set(x, 6, z, c.p.stone());
        }
        c.fill(x1, 7, z1, x2, 7, z2, c.p.planks());
        c.hip(x1, z1, x2, z2, 8);
        for (int x = 4; x <= 20; x += 8) c.chandelier(x, 7, 8, 2);
        String[] goods = {"melon", "pumpkin", "hay_block", "barrel[facing=up]", "dried_kelp_block", "honeycomb_block", "red_wool", "blue_wool"};
        for (int x = 4; x <= 20; x += 4) for (int z = 4; z <= 12; z += 4) {
            c.counter(x, 1, z, "north", "drawer");
            c.counter(x + 1, 1, z, "north", "cabinetry");
            c.set(x, 2, z, goods[c.random.nextInt(goods.length)]);
            c.jar(x + 1, 2, z);
        }
        for (int k = 0; k < 4; k++) c.spawn(5 + 4 * k, 1, 6 + (k & 1) * 4, k < 2 ? Rooms.job(new int[] {0, 10}[k]) : "citizen");
        c.set(12, 13, 8, c.p.log() + "[axis=y]");
        c.set(12, 14, 8, "bell[attachment=floor]");
    }

    /** Universidad o monasterio: cuatro alas alrededor de un jardin porticado, con torre. */
    private static void cloister(Canvas c) {
        int n = 35, in = 10;
        c.fill(0, 0, 0, 36, 0, 36, c.p.lane());
        String[][] rooms = {{"vestibulo", "aula", "oficina", "aula"}, {"biblioteca", "aula", "archivo", "biblioteca"}, {"comedor", "cocina", "capilla", "aula"}, {"dormitorio", "despacho", "dormitorio", "enfermeria"}};
        // Alas de dos pisos: norte y sur enteras, este y oeste entre medias
        int[][] wing = {{1, 1, n, in}, {n - in + 1, in, n, n - in + 1}, {1, n - in + 1, n, n}, {1, in, in, n - in + 1}};
        for (int w = 0; w < 4; w++) {
            int[] q = wing[w];
            for (int f = 0; f < 2; f++) {
                c.fill(q[0], f * 5, q[1], q[2], f * 5, q[3], f == 0 ? c.p.plaza() : c.p.planks());
                House.shell(c, House.STONE, q[0], q[1], q[2], q[3], f * 5 + 1, 4, c.p.wall(), f == 0, 2);
            }
        }
        for (int w = 0; w < 4; w++) {
            int[] q = wing[w];
            boolean wide = q[2] - q[0] > q[3] - q[1];
            for (int f = 0; f < 2; f++) for (int k = 0; k < 2; k++) {
                int mid = wide ? (q[0] + q[2]) / 2 : (q[1] + q[3]) / 2;
                int a1 = wide ? k == 0 ? q[0] + 1 : mid + 1 : q[0] + 1, a2 = wide ? k == 0 ? mid - 1 : q[2] - 1 : q[2] - 1;
                int b1 = wide ? q[1] + 1 : k == 0 ? q[1] + 1 : mid + 1, b2 = wide ? q[3] - 1 : k == 0 ? mid - 1 : q[3] - 1;
                if (k == 1) {
                    if (wide) {
                        c.fill(mid, f * 5 + 1, q[1] + 1, mid, f * 5 + 4, q[3] - 1, c.p.wall());
                        c.door(mid, f * 5 + 1, (q[1] + q[3]) / 2, "east", "left");
                    } else {
                        c.fill(q[0] + 1, f * 5 + 1, mid, q[2] - 1, f * 5 + 4, mid, c.p.wall());
                        c.door((q[0] + q[2]) / 2, f * 5 + 1, mid, "south", "left");
                    }
                }
                // Paso a las alas vecinas
                if (!wide) {
                    c.door((q[0] + q[2]) / 2, f * 5 + 1, k == 0 ? q[1] : q[3], "south", "left");
                }
                new Rooms(c, a1, b1, a2, b2, f * 5 + 1, 4, 2).keep((a1 + a2) / 2, b1).keep((a1 + a2) / 2, b2).keep(a1, (q[1] + q[3]) / 2).keep(a2, (q[1] + q[3]) / 2)
                        .keep(18, b1).keep(18, b2).keep(18, b1 + 1).furnish(rooms[w][f * 2 + k]);
            }
        }
        c.ring(1, 10, 1, n, n, c.p.stone());
        for (int k = 0; k < 5; k++) {
            // Cubierta en anillo, a dos aguas hacia dentro y hacia fuera
            int a = k, b = n + 1 - k, e = in + 1 - k, g = n - in - 0 + k;
            for (int x = a; x <= b; x++) {
                c.stair(x, 10 + k, a, c.p.roofStairs(), "south");
                c.stair(x, 10 + k, b, c.p.roofStairs(), "north");
                if (x >= e && x <= g) {
                    c.stair(x, 10 + k, e, c.p.roofStairs(), "north");
                    c.stair(x, 10 + k, g, c.p.roofStairs(), "south");
                }
            }
            for (int z = a + 1; z < b; z++) {
                c.stair(a, 10 + k, z, c.p.roofStairs(), "east");
                c.stair(b, 10 + k, z, c.p.roofStairs(), "west");
                if (z > e && z < g) {
                    c.stair(e, 10 + k, z, c.p.roofStairs(), "west");
                    c.stair(g, 10 + k, z, c.p.roofStairs(), "east");
                }
            }
        }
        c.ring(5, 15, 5, n - 4, n - 4, c.p.roof());
        c.ring(6, 15, 6, n - 5, n - 5, c.p.roof());
        // Porticos y jardin
        for (int k = in + 1; k <= n - in; k++) for (int[] q : new int[][] {{k, in + 2}, {k, n - in - 1}, {in + 2, k}, {n - in - 1, k}}) {
            if ((k - in) % 3 == 1) c.fill(q[0], 1, q[1], q[0], 3, q[1], c.p.log() + "[axis=y]");
            c.set(q[0], 4, q[1], c.p.slab() + "[type=top]");
        }
        for (int x = in + 3; x < n - in - 1; x++) for (int z = in + 3; z < n - in - 1; z++) if (x != 18 && z != 18) {
            c.set(x, 0, z, "grass_block");
            if (c.random.nextInt(4) == 0) c.set(x, 1, z, new String[] {"allium", "oxeye_daisy", "azalea", "fern"}[c.random.nextInt(4)]);
        }
        c.set(18, 0, 18, "water");
        c.ring(17, 1, 17, 19, 19, c.p.stoneStairs().replace("_stairs", "_slab"));
        // Escaleras de los pisos, en las cuatro esquinas del claustro
        for (int y = 1; y <= 5; y++) {
            c.set(3, y, 3, "ladder[facing=south]");
            c.set(n - 2, y, n - 2, "ladder[facing=north]");
        }
        c.door(18, 1, 1, "south", "left");
        c.door(18, 1, in, "south", "left");
        c.door(18, 1, n - in + 1, "south", "left");
        // Torre del reloj sobre la entrada
        for (int y = 11; y < 26; y++) c.ring(15, y, 2, 21, 8, y % 7 == 0 ? c.p.base() : c.p.stone());
        for (int y : new int[] {18, 19, 20}) for (int x = 17; x < 20; x++) c.set(x, y, 2, x == 18 && y == 19 ? "glowstone" : "smooth_quartz");
        for (int y = 22; y < 25; y++) for (int k = 17; k < 20; k++) {
            c.set(k, y, 2, "air");
            c.set(k, y, 8, "air");
        }
        c.set(18, 24, 5, "bell[attachment=ceiling]");
        c.fill(15, 25, 2, 21, 25, 8, c.p.planks());
        c.spire(15, 2, 21, 8, 26);
        c.spawn(18, 1, 5, Rooms.job(4));
        c.spawn(20, 1, 14, "citizen");
        c.spawn(14, 1, 20, Rooms.job(5));
        c.spawn(18, 1, 30, Rooms.job(6));
    }

    /** El lugar sagrado de cada raza. */
    private static void shrine(Canvas c, int people) {
        int m = 10;
        Random r = c.random;
        switch (people) {
            case 1 -> {
                // Elfos: un arbol enorme con un altar entre las raices
                disc(c, m, 0, m, 9, "moss_block", true);
                for (int y = 0; y < 22; y++) disc(c, m, y, m, y < 4 ? 3.4 - y * 0.35 : 2, "birch_wood", y < 3);
                for (int a = 0; a < 6; a++) for (double t = 2; t < 8; t += 0.5) c.set((int) Math.round(m + t * Math.cos(a * 1.047)), t < 5 ? 1 : 0, (int) Math.round(m + t * Math.sin(a * 1.047)), "birch_wood");
                for (int i = 0; i < 9; i++) {
                    int bx = m + r.nextInt(11) - 5, by = 17 + r.nextInt(8), bz = m + r.nextInt(11) - 5;
                    double rr = 3.6 + r.nextDouble();
                    for (int dx = -5; dx <= 5; dx++) for (int dy = -3; dy <= 3; dy++) for (int dz = -5; dz <= 5; dz++) {
                        if (dx * dx + dy * dy * 2.2 + dz * dz < rr * rr && c.empty(bx + dx, by + dy, bz + dz)) c.set(bx + dx, by + dy, bz + dz, (r.nextInt(4) == 0 ? "flowering_azalea_leaves" : "azalea_leaves") + "[persistent=true]");
                    }
                }
                c.fill(m - 1, 1, 3, m + 1, 1, 4, "smooth_quartz");
                c.set(m, 2, 4, "amethyst_cluster[facing=up]");
                for (int a = 0; a < 8; a++) c.set((int) Math.round(m + 8.4 * Math.cos(a * 0.785)), 1, (int) Math.round(m + 8.4 * Math.sin(a * 0.785)), a % 2 == 0 ? "sea_lantern" : "flowering_azalea");
            }
            case 8 -> {
                // Kitsune: torii y pabellon rojo
                c.fill(0, 0, 0, 20, 0, 20, "gravel");
                c.fill(m - 1, 0, 0, m + 1, 0, 9, "polished_andesite");
                for (int z : new int[] {1, 5}) {
                    for (int x : new int[] {m - 3, m + 3}) c.fill(x, 1, z, x, 6, z, "stripped_mangrove_log[axis=y]");
                    c.fill(m - 4, 5, z, m + 4, 5, z, "stripped_mangrove_log[axis=x]");
                    c.fill(m - 5, 7, z, m + 5, 7, z, "red_nether_bricks");
                    c.set(m - 5, 8, z, "red_nether_brick_slab");
                    c.set(m + 5, 8, z, "red_nether_brick_slab");
                }
                c.fill(4, 1, 9, 16, 1, 19, c.p.planks());
                House.shell(c, House.TIMBER, 5, 10, 15, 18, 2, 5, "white_concrete", false, 2);
                House.roof(c, House.PAGODA, 4, 9, 16, 19, 7, "white_concrete", 2);
                c.fill(m - 1, 2, 10, m + 1, 4, 10, "air");
                c.stair(m, 1, 8, "cherry_stairs", "south");
                c.fill(m - 1, 2, 17, m + 1, 2, 17, "gold_block");
                c.set(m, 3, 17, "jack_o_lantern[facing=north]");
                for (int x : new int[] {3, 17}) for (int z = 2; z < 9; z += 3) {
                    c.set(x, 1, z, "stone_brick_wall");
                    c.set(x, 2, z, "lantern");
                }
                c.chandelier(m, 7, 14, 1);
            }
            case 3, 4, 5 -> {
                // Gente bestia: circulo de piedras con el animal tallado en medio
                disc(c, m, 0, m, 9, people == 4 ? "smooth_sandstone" : "podzol", true);
                String stone = people == 4 ? "cut_sandstone" : people == 5 ? "mossy_cobblestone" : "stone_bricks";
                for (int a = 0; a < 10; a++) {
                    int x = (int) Math.round(m + 8 * Math.cos(a * 0.628)), z = (int) Math.round(m + 8 * Math.sin(a * 0.628));
                    c.fill(x, 1, z, x, 4 + a % 3, z, stone);
                    c.set(x, 5 + a % 3, z, a % 2 == 0 ? "campfire" : stone);
                }
                c.fill(m - 2, 1, m - 2, m + 2, 2, m + 2, stone);
                // Animal sentado, mirando a la entrada
                c.fill(m - 1, 3, m - 1, m + 1, 5, m + 2, c.p.planks());
                c.fill(m - 1, 6, m - 1, m + 1, 8, m + 1, c.p.planks());
                c.set(m - 1, 9, m, c.p.stairs() + "[facing=south]");
                c.set(m + 1, 9, m, c.p.stairs() + "[facing=south]");
                c.fill(m, 6, m - 2, m, 6, m - 2, c.p.planks());
                c.set(m - 1, 7, m - 1, "gold_block");
                c.set(m + 1, 7, m - 1, "gold_block");
                c.fill(m, 3, m + 3, m, 4, m + 3, c.p.log() + "[axis=y]");
                c.set(m, 1, 4, "campfire");
            }
            case 7 -> {
                // Demonios: obelisco entre brasas
                disc(c, m, 0, m, 9, "polished_blackstone_bricks", true);
                disc(c, m, 0, m, 6, "magma_block", false);
                for (int y = 1; y < 24; y++) disc(c, m, y, m, Math.max(0, 2.6 - y * 0.11), y % 6 == 0 ? "gilded_blackstone" : "polished_blackstone_bricks", true);
                c.set(m, 24, m, "crying_obsidian");
                for (int a = 0; a < 6; a++) {
                    int x = (int) Math.round(m + 8 * Math.cos(a * 1.047 + 0.5)), z = (int) Math.round(m + 8 * Math.sin(a * 1.047 + 0.5));
                    for (int y = 1; y < 9; y++) c.set((int) Math.round(x + (m - x) * y * y * 0.006), y, (int) Math.round(z + (m - z) * y * y * 0.006), "blackstone");
                    c.set(x, 1, z, "blackstone");
                }
                c.fill(m - 1, 1, 4, m + 1, 1, 4, "polished_blackstone");
                c.set(m, 2, 4, "soul_lantern");
            }
            case 2 -> {
                // Enanos: el yunque de los antepasados
                c.fill(0, 0, 0, 20, 0, 20, "polished_andesite");
                for (int x : new int[] {2, 18}) for (int z = 2; z <= 18; z += 4) {
                    c.fill(x, 1, z, x, 9, z, "polished_basalt[axis=y]");
                    c.set(x, 10, z, "waxed_cut_copper");
                }
                c.fill(1, 11, 1, 19, 11, 19, c.p.stone());
                c.fill(4, 11, 4, 16, 11, 16, "air");
                House.dome(c, m, 11, m, 7, c.p.roof(), c.p.roofStairs());
                c.fill(m - 4, 1, m - 3, m + 4, 1, m + 3, "polished_blackstone");
                c.fill(m - 1, 2, m - 1, m + 1, 3, m + 1, "iron_block");
                c.fill(m - 3, 4, m - 1, m + 3, 5, m + 1, "iron_block");
                for (int x : new int[] {m - 4, m + 4}) c.set(x, 2, m, "campfire");
                c.chandelier(m, 18, m, 2);
            }
            default -> {
                // Humanos y angeles: rotonda de columnas con cupula
                disc(c, m, 0, m, 9.4, c.p.stone(), true);
                disc(c, m, 1, m, 8, c.p.plaza(), true);
                for (int a = 0; a < 12; a++) {
                    int x = (int) Math.round(m + 7.4 * Math.cos(a * 0.5236)), z = (int) Math.round(m + 7.4 * Math.sin(a * 0.5236));
                    c.fill(x, 2, z, x, 8, z, c.p.log() + "[axis=y]");
                }
                disc(c, m, 9, m, 8.2, c.p.stone(), false);
                disc(c, m, 9, m, 7.2, c.p.stone(), false);
                House.dome(c, m, 10, m, 7, c.p.roof(), c.p.roofStairs());
                c.fill(m - 1, 2, m, m + 1, 2, m, "gold_block");
                c.set(m, 3, m, people == 6 ? "beacon" : "bell[attachment=floor]");
                c.set(m - 3, 2, m, "candle[candles=4,lit=true]");
                c.set(m + 3, 2, m, "candle[candles=4,lit=true]");
                for (int x = m - 1; x <= m + 1; x++) c.stair(x, 1, 1, c.p.stoneStairs(), "south");
            }
        }
        c.spawn(m, people == 8 ? 2 : 1, people == 8 ? 13 : 3, Rooms.job(6));
    }

    /** Torre alta y redonda con pisos: atalaya, torre de mago o de campanas. */
    private static void tower(Canvas c, int people) {
        int m = 5, top = 24 + c.random.nextInt(8);
        for (int y = 0; y <= top; y++) disc(c, m, y, m, y < 3 ? 4.4 : 3.6, y < 3 ? c.p.base() : y % 8 == 0 ? c.p.wall() : c.p.stone(), y % 6 == 0);
        disc(c, m, top, m, 4.6, c.p.stone(), true);
        for (int a = 0; a < 16; a += 2) c.set((int) Math.round(m + 4.5 * Math.cos(a * 0.3927)), top + 1, (int) Math.round(m + 4.5 * Math.sin(a * 0.3927)), c.p.stone());
        for (int y = top + 1; y < top + 4; y++) for (int[] q : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) c.set(m + q[0], y, m + q[1], c.p.log() + "[axis=y]");
        if (people == 6 || people == 2 || people == 4) House.dome(c, m, top + 4, m, 3, c.p.roof(), c.p.roofStairs());
        else for (int k = 0; k < 8; k++) disc(c, m, top + 4 + k, m, Math.max(0, 4.2 - k * 0.6), c.p.roof(), k == 0 || k > 4);
        for (int y = 1; y <= top; y++) c.set(m + 2, y, m + 1, "ladder[facing=west]");
        for (int y = 3; y < top; y += 6) {
            c.set(m, y, m - 4, "glass_pane");
            c.set(m, y, m + 4, "glass_pane");
            c.set(m - 4, y, m, "glass_pane");
            c.lantern(m, y + 2, m);
        }
        c.door(m, 1, m - 4, "south", "left");
        c.set(m - 2, 1, m + 1, "bookshelf");
        c.set(m - 2, 7, m, "lectern[facing=east]");
        c.bed(m - 1, 13, m);
        c.chest(m - 2, 7, m + 1, "east", "taller");
        c.spawn(m, top + 1, m - 1, "archer:180");
    }

    private static void arsenal(Canvas c) {
        int x1 = 1, z1 = 1, x2 = 25, z2 = 17;
        c.fill(0, 0, 0, 26, 0, 18, "polished_andesite");
        House.shell(c, House.STONE, x1, z1, x2, z2, 1, 7, c.p.stone(), true, 1);
        c.battlements(x1, z1, x2, z2, 8);
        for (int x : new int[] {1, 21}) for (int z : new int[] {1, 13}) {
            for (int y = 1; y < 13; y++) c.ring(x, y, z, x + 4, z + 4, c.p.stone());
            c.fill(x + 1, 1, z + 1, x + 3, 12, z + 3, "air");
            c.battlements(x, z, x + 4, z + 4, 13);
        }
        c.fill(13, 1, 2, 13, 7, 16, c.p.wall());
        c.fill(13, 1, 8, 13, 3, 10, "air");
        c.fill(6, 1, z1, 9, 4, z1, "air");
        new Rooms(c, 7, 2, 12, 16, 1, 6, 1).keep(7, 2).keep(8, 2).keep(12, 9).furnish("armas");
        new Rooms(c, 14, 2, 20, 16, 1, 6, 1).keep(14, 9).furnish("almacen");
        c.spawn(8, 1, 6, Rooms.job(7));
        c.spawn(8, 1, 0, "guard");
        c.spawn(11, 9, 3, "archer:180");
    }

    /** Campamento militar: tiendas, hoguera, empalizada y pendones. */
    private static void camp(Canvas c) {
        int n = 26;
        for (int k = 0; k <= n; k++) for (int[] q : new int[][] {{k, 0}, {k, n}, {0, k}, {n, k}}) {
            if (k > 10 && k < 16 && q[1] == 0) continue;
            for (int y = -1; y < 3; y++) c.set(q[0], y, q[1], c.p.log().contains("quartz") ? "stripped_birch_log[axis=y]" : "stripped_spruce_log[axis=y]");
            if (k % 2 == 0) c.set(q[0], 3, q[1], "spruce_fence");
        }
        int[][] tents = {{3, 5}, {3, 13}, {19, 5}, {19, 13}, {11, 19}};
        for (int i = 0; i < tents.length; i++) {
            int x = tents[i][0], z = tents[i][1];
            String cloth = i == 4 ? c.p.color() + "_wool" : "white_wool";
            for (int dz = 0; dz < 6; dz++) for (int k = 0; k < 3; k++) {
                c.set(x + k, k + 1, z + dz, cloth);
                c.set(x + 4 - k, k + 1, z + dz, cloth);
            }
            for (int dz = 1; dz < 5; dz += 2) {
                c.bed(x + 1, 1, z + dz);
                if (dz == 1) c.crate(x + 3, 1, z + dz);
            }
            c.set(x + 2, 1, z + 5, "barrel[facing=up]");
            c.set(x + 2, 4, z, c.p.color() + "_banner[rotation=8]");
        }
        c.set(13, 0, 11, "campfire");
        for (int[] q : new int[][] {{11, 11}, {15, 11}, {13, 9}, {13, 13}}) c.set(q[0], 0, q[1], "stripped_spruce_log[axis=x]");
        c.set(9, 0, 4, "grindstone[face=floor]");
        c.set(17, 0, 4, "anvil[facing=north]");
        c.set(10, 0, 16, "target");
        c.set(16, 0, 16, "hay_block");
        c.set(16, 1, 16, "carved_pumpkin[facing=north]");
        c.chest(13, 0, 17, "north", "cuartel");
        for (int k = 0; k < 5; k++) c.spawn(9 + k * 2, 0, 7 + (k & 1) * 7, k == 4 ? "archer:180" : "guard");
    }

    /** Parada de carruajes: cobertizo abierto a la calzada, con banco, equipaje y el cochero esperando. */
    private static void halt(Canvas c) {
        c.fill(0, 0, 0, 10, 0, 5, c.p.plaza());
        for (int x : new int[] {1, 5, 9}) {
            c.fill(x, 1, 4, x, 3, 4, c.p.log() + "[axis=y]");
            c.fill(x, 1, 1, x, 3, 1, c.p.fence());
        }
        c.fill(2, 1, 4, 8, 3, 4, c.p.wall());
        c.set(3, 2, 4, "glass_pane");
        c.set(7, 2, 4, "glass_pane");
        for (int x = 0; x <= 10; x++) {
            c.stair(x, 4, 0, c.p.roofStairs(), "south");
            c.stair(x, 4, 5, c.p.roofStairs(), "north");
            c.stair(x, 5, 1, c.p.roofStairs(), "south");
            c.stair(x, 5, 4, c.p.roofStairs(), "north");
            c.set(x, 4, 1, c.p.planks());
            c.set(x, 4, 4, c.p.planks());
            c.fill(x, 5, 2, x, 5, 3, c.p.planks());
            c.set(x, 6, 2, c.p.roof());
            c.set(x, 6, 3, c.p.roof());
        }
        for (int x = 2; x <= 4; x++) c.stair(x, 1, 3, c.p.stairs(), "south");
        c.crate(7, 1, 3);
        c.crate(8, 1, 3);
        c.set(8, 2, 3, "barrel[facing=up]");
        c.set(6, 1, 3, "cartography_table");
        c.set(0, 1, 4, "hay_block");
        c.set(5, 3, 2, "lantern[hanging=true]");
        c.set(5, 4, 2, c.p.planks());
        c.set(1, 3, 0, c.p.color() + "_wall_banner[facing=north]");
        c.set(9, 3, 0, c.p.color() + "_wall_banner[facing=north]");
        c.spawn(5, 1, 2, "work:COACHMAN");
    }

    /** Un alto de mercaderes: dos toldos, fuego, carro y mercancia. */
    private static void merchants(Canvas c) {
        c.fill(0, 0, 0, 14, 0, 12, "packed_mud");
        for (int k = 0; k < 22; k++) c.set(c.random.nextInt(15), 0, c.random.nextInt(13), k % 2 == 0 ? "coarse_dirt" : "gravel");
        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? 1 : 9;
            String cloth = side == 0 ? c.p.color() + "_wool" : "white_wool";
            for (int q : new int[] {x, x + 4}) for (int z : new int[] {7, 11}) c.fill(q, 1, z, q, z == 7 ? 3 : 2, z, c.p.fence());
            for (int q = x; q <= x + 4; q++) for (int z = 7; z <= 11; z++) c.set(q, z < 9 ? 4 : 3, z, (q - x) % 2 == 0 ? cloth : "white_wool");
            c.bed(x + 1, 1, 9);
            c.crate(x + 3, 1, 10);
            c.set(x + 3, 2, 10, "barrel[facing=up]");
        }
        c.set(7, 1, 4, "campfire");
        for (int[] q : new int[][] {{5, 4}, {9, 4}, {7, 6}}) c.set(q[0], 1, q[1], "stripped_spruce_log[axis=x]");
        c.crate(1, 1, 2);
        c.crate(2, 1, 2);
        c.crate(1, 2, 2);
        c.set(13, 1, 2, "hay_block");
        c.set(12, 1, 2, "hay_block");
        c.set(13, 2, 2, "hay_block");
        c.set(0, 1, 6, c.p.fence());
        c.set(0, 2, 6, "lantern");
        c.set(14, 1, 6, c.p.fence());
        c.set(14, 2, 6, "lantern");
        c.chest(4, 1, 11, "north", "almacen");
        c.spawn(6, 1, 2, "work:CARTOGRAPHER");
        c.spawn(10, 1, 5, "citizen");
    }

    /** Embarcadero de las naves celestes: una plataforma redonda con cuatro faros, sitio de sobra encima y el despacho del piloto. */
    private static void dock(Canvas c) {
        int m = 9;
        for (int y = -3; y <= 0; y++) disc(c, m, y, m, 9, y == 0 ? c.p.plaza() : c.p.base(), true);
        disc(c, m, 0, m, 9, c.p.stone(), false);
        disc(c, m, 0, m, 5.4, c.p.stone(), false);
        disc(c, m, 0, m, 1.5, "gold_block", true);
        for (int a = 0; a < 8; a++) {
            int x = (int) Math.round(m + 8.4 * Math.cos(a * Math.PI / 4 + 0.39)), z = (int) Math.round(m + 8.4 * Math.sin(a * Math.PI / 4 + 0.39));
            boolean tall = a % 2 == 0;
            c.fill(x, 1, z, x, tall ? 5 : 1, z, tall ? "quartz_pillar[axis=y]" : c.p.stoneWall());
            c.set(x, tall ? 6 : 2, z, tall ? "sea_lantern" : "lantern");
            if (tall) c.set(x, 7, z, c.p.color() + "_banner[rotation=" + a * 2 + "]");
        }
        // El mostrador, al borde por donde se entra
        c.set(m - 2, 1, 2, "lectern[facing=north]");
        c.crate(m + 2, 1, 2);
        c.crate(m + 3, 1, 2);
        c.set(m + 2, 2, 2, "barrel[facing=up]");
        c.spawn(m, 1, 2, "work:PILOT");
    }

    /** Arco de paso al cielo: pisarlo lleva arriba, y el de arriba baja. */
    private static void portal(Canvas c) {
        int m = 5;
        disc(c, m, 0, m, 5, "quartz_bricks", true);
        disc(c, m, 1, m, 3.4, "chiseled_quartz_block", true);
        for (int a = 0; a <= 20; a++) {
            double t = Math.PI * a / 20;
            int x = (int) Math.round(m + 3.6 * Math.cos(t)), y = (int) Math.round(2 + 5.6 * Math.sin(t));
            c.set(x, y, m, a % 5 == 0 ? "gold_block" : "quartz_pillar[axis=y]");
            c.set(x, y, m + 1, "smooth_quartz");
        }
        for (int x = m - 3; x <= m + 3; x++) for (int y = 2; y < 8; y++) if (c.empty(x, y, m) && Math.pow((x - m) / 3.6, 2) + Math.pow((y - 2) / 5.6, 2) < 0.95) c.set(x, y, m, "miejercito:portal_celestial[axis=x]");
        for (int[] q : new int[][] {{1, 2}, {9, 2}, {1, 8}, {9, 8}}) {
            c.fill(q[0], 1, q[1], q[0], 3, q[1], "quartz_pillar[axis=y]");
            c.set(q[0], 4, q[1], "sea_lantern");
        }
    }

    private static void rick(Canvas c) {
        for (int y = 0; y < 4; y++) disc(c, 2, y, 2, y < 2 ? 2 : 2.2 - (y - 1) * 0.8, "hay_block", true);
        c.set(2, 4, 2, c.p.fence());
    }

    private static void barricade(Canvas c) {
        for (int x = 0; x < 9; x++) {
            c.set(x, 0, 1, x % 3 == 0 ? "mcwfences:wooden_cheval_de_frise|spruce_fence" : x % 3 == 1 ? "coarse_dirt" : "spruce_log[axis=x]");
            if (x % 3 == 1) c.set(x, 1, 1, "spruce_fence");
        }
    }
}
