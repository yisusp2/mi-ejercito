package com.miejercito.mundo.urbe;

import com.miejercito.mundo.Architecture;
import com.miejercito.mundo.Canvas;

/**
 * El palacio de un soberano: patio de honor entre dos alas, cuerpo central de tres plantas con portada y cupula, salon del
 * trono detras y torres en las esquinas. La entrada mira al norte.
 */
final class Palace {
    private Palace() {}

    static final int WIDTH = 89, DEPTH = 79;
    private static final int H = 7;

    static void build(Canvas c, int people, int style) {
        String wall = c.p.wall(), stone = c.p.stone();
        boolean spires = people == 0 && style % 2 == 0 || people == 1 || people == 3 || people == 5 || people == 7;
        int mx = WIDTH / 2;
        c.fill(0, 0, 0, WIDTH - 1, 0, DEPTH - 1, c.p.plaza());
        // Verja, jardines y fuente del patio de honor
        for (int x = 0; x < WIDTH; x++) {
            if (Math.abs(x - mx) < 4) continue;
            c.set(x, 1, 0, stone);
            if (x % 6 == 2) {
                c.fill(x, 2, 0, x, 3, 0, stone);
                c.set(x, 4, 0, "lantern");
            } else c.fill(x, 2, 0, x, 3, 0, Canvas.ironFence());
        }
        for (int s : new int[] {-1, 1}) {
            for (int a = 7; a < 26; a++) for (int z = 5; z < 24; z++) {
                int x = mx + s * a, u = a - 7, v = z - 5;
                if (u % 9 == 0 || v % 9 == 0) c.set(x, 1, z, c.hedge());
                else {
                    c.set(x, 0, z, "grass_block");
                    if ((u * 7 + v * 5) % 4 == 0) c.set(x, 1, z, new String[] {"allium", "red_tulip", "white_tulip", "oxeye_daisy"}[(u / 9 * 2 + v / 9) % 4]);
                }
            }
            for (int z = 3; z < 26; z += 7) {
                c.set(mx + s * 5, 1, z, c.p.stoneWall());
                c.streetLamp(mx + s * 5, 2, z);
            }
        }
        Works.disc(c, mx, 1, 14, 4.2, stone, false);
        Works.disc(c, mx, 0, 14, 3.4, "water", true);
        Works.disc(c, mx, 1, 14, 3.1, "water", true);
        c.fill(mx, 1, 14, mx, 4, 14, stone);
        c.set(mx, 5, 14, "water");

        // Cuerpo central
        int x1 = 18, x2 = WIDTH - 19, z1 = 28, z2 = 52;
        block(c, x1, z1, x2, z2, 3, people);
        // Alas
        for (int s = 0; s < 2; s++) {
            int a = s == 0 ? 3 : x2, b = s == 0 ? x1 : WIDTH - 4;
            block(c, a, 6, b, DEPTH - 16, 2, people);
            // Paso del ala al cuerpo central
            for (int f = 0; f < 2; f++) c.fill(s == 0 ? x1 : x2, f * H + 1, 39, s == 0 ? x1 : x2, f * H + 3, 41, "air");
        }
        // Salon del trono, alto de dos plantas
        int t1 = mx - 11, t2 = mx + 11, b2 = DEPTH - 4;
        c.fill(t1, 0, z2, t2, 0, b2, c.p.plaza());
        House.shell(c, House.MARBLE, t1, z2, t2, b2, 1, 15, wall, true, 3);
        for (int x = t1 + 2; x < t2; x += 4) c.fill(x, 4, b2, x, 11, b2, c.stainedGlass());
        for (int z = z2 + 2; z < b2; z += 4) {
            c.fill(t1, 4, z, t1, 11, z, c.stainedGlass());
            c.fill(t2, 4, z, t2, 11, z, c.stainedGlass());
        }
        c.fill(t1, 16, z2, t2, 16, b2, c.p.planks());
        c.hip(t1, z2, t2, b2, 17);

        facade(c, mx, z1, people);
        rooms(c, x1, x2, z1, z2, mx, t1, t2, b2);

        // Torres de las esquinas
        for (int[] q : new int[][] {{5, 8}, {WIDTH - 6, 8}, {5, DEPTH - 18}, {WIDTH - 6, DEPTH - 18}, {t1 - 1, b2 - 2}, {t2 + 1, b2 - 2}}) tower(c, q[0], q[1], q[1] > 50 && q[0] > 20 && q[0] < WIDTH - 20 ? 24 : 27, spires);
        // Cupula o torre central
        if (!spires) {
            for (int y = 21; y < 31; y++) Works.disc(c, mx, y, 40, 9.3, y == 21 || y == 30 ? stone : y % 3 == 0 ? wall : stone, y == 21);
            for (int a = 0; a < 16; a++) c.fill((int) Math.round(mx + 9.3 * Math.cos(a * 0.3927)), 24, (int) Math.round(40 + 9.3 * Math.sin(a * 0.3927)), (int) Math.round(mx + 9.3 * Math.cos(a * 0.3927)), 28, (int) Math.round(40 + 9.3 * Math.sin(a * 0.3927)), "glass");
            House.dome(c, mx, 31, 40, 9, c.p.roof(), c.p.roofStairs());
        } else {
            for (int s : new int[] {-1, 1}) tower(c, mx + s * 9, z1 + 1, 36, true);
        }
    }

    /** Un cuerpo de edificio con cornisas y cubierta amansardada. */
    private static void block(Canvas c, int x1, int z1, int x2, int z2, int floors, int people) {
        for (int f = 0; f < floors; f++) {
            c.fill(x1, f * H, z1, x2, f * H, z2, f == 0 ? c.p.plaza() : c.p.planks());
            c.ring(x1, f * H, z1, x2, z2, c.p.stone());
            House.shell(c, people == 7 ? House.GOTHIC : House.MARBLE, x1, z1, x2, z2, f * H + 1, H - 1, f == 0 ? c.p.stone() : c.p.wall(), f == 0, 3);
            for (int x = x1 + 2; x < x2; x += 4) for (int z : new int[] {z1, z2}) c.set(x, f * H + 4, z, c.stainedGlass());
            for (int z = z1 + 2; z < z2; z += 4) for (int x : new int[] {x1, x2}) c.set(x, f * H + 4, z, c.stainedGlass());
        }
        int y = floors * H;
        c.fill(x1, y, z1, x2, y, z2, c.p.planks());
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            c.set(x, y, z1 - 1, c.p.stoneStairs() + "[facing=south,half=top]");
            c.set(x, y, z2 + 1, c.p.stoneStairs() + "[facing=north,half=top]");
        }
        for (int z = z1; z <= z2; z++) {
            c.set(x1 - 1, y, z, c.p.stoneStairs() + "[facing=east,half=top]");
            c.set(x2 + 1, y, z, c.p.stoneStairs() + "[facing=west,half=top]");
        }
        for (int k = 0; k < 4; k++) {
            int i = k / 2;
            c.ring(x1 + i, y + 1 + k, z1 + i, x2 - i, z2 - i, c.p.roof());
            if (k == 1) for (int x = x1 + 4; x < x2 - 2; x += 8) for (int z : new int[] {z1, z2}) {
                c.set(x, y + 2, z, "glass");
                c.set(x, y + 3, z + (z == z1 ? 1 : -1), c.p.stone());
            }
        }
        c.fill(x1 + 2, y + 5, z1 + 2, x2 - 2, y + 5, z2 - 2, c.p.roofStairs().replace("_stairs", "_slab"));
    }

    private static void tower(Canvas c, int mx, int mz, int top, boolean spire) {
        for (int y = 0; y <= top; y++) Works.disc(c, mx, y, mz, 4.4, y % H == 0 ? c.p.base() : c.p.stone(), y % H == 0);
        for (int y = 1; y < top; y++) if (y % H != 0) Works.disc(c, mx, y, mz, 3.2, "air", true);
        for (int y = 4; y < top; y += H) for (int[] q : new int[][] {{0, -4}, {0, 4}, {-4, 0}, {4, 0}}) {
            c.set(mx + q[0], y, mz + q[1], c.stainedGlass());
            c.set(mx + q[0], y - 1, mz + q[1], c.stainedGlass());
        }
        Works.disc(c, mx, top + 1, mz, 5.2, c.p.stone(), true);
        for (int a = 0; a < 18; a += 2) c.set((int) Math.round(mx + 5 * Math.cos(a * 0.349)), top + 2, (int) Math.round(mz + 5 * Math.sin(a * 0.349)), c.p.stone());
        if (spire) for (int k = 0; k < 13; k++) Works.disc(c, mx, top + 2 + k, mz, Math.max(0, 4.4 - k * 0.37), c.p.roof(), k == 0 || k > 8);
        else {
            for (int y = top + 2; y < top + 5; y++) Works.disc(c, mx, y, mz, 3.6, y == top + 3 ? "glass" : c.p.stone(), false);
            House.dome(c, mx, top + 5, mz, 4, c.p.roof(), c.p.roofStairs());
        }
        if (spire) {
            c.set(mx, top + 15, mz, "gold_block");
            c.set(mx, top + 16, mz, c.p.color() + "_banner[rotation=8]");
        }
    }

    /** Portada: arco de tres plantas entre columnas, con el vestibulo iluminado al fondo. */
    private static void facade(Canvas c, int mx, int z1, int people) {
        c.fill(mx - 8, 0, z1 - 3, mx + 8, 0, z1, c.p.plaza());
        for (int y = 1; y < 23; y++) for (int x = mx - 8; x <= mx + 8; x++) for (int z = z1 - 2; z <= z1; z++) {
            double ax = Math.abs(x - mx), arch = y <= 10 ? 4.6 : Math.sqrt(Math.max(0, 4.6 * 4.6 - (y - 10) * (y - 10)));
            boolean hole = ax < arch && y < 15;
            if (hole) c.set(x, y, z, "air");
            else c.set(x, y, z, ax == 8 || ax == 5 ? c.p.log() + "[axis=y]" : y % H == 0 || y == 22 ? c.p.stone() : y == 18 && z == z1 - 2 && ax % 2 == 0 ? "gold_block" : c.p.wall());
        }
        for (int k = 0; k <= 8; k++) for (int z = z1 - 3; z <= z1; z++) {
            // Fronton
            for (int x = mx - 9 + k; x <= mx + 9 - k; x++) if (k < 6) c.set(x, 23 + k, z, x == mx - 9 + k ? c.p.roofStairs() + "[facing=east]" : x == mx + 9 - k ? c.p.roofStairs() + "[facing=west]" : z < z1 - 1 && z > z1 - 3 ? k == 2 && Math.abs(x - mx) < 2 ? "gold_block" : c.p.stone() : c.p.stone());
        }
        for (int x : new int[] {mx - 7, mx + 7}) {
            c.set(x, 12, z1 - 3, c.p.color() + "_wall_banner[facing=north]");
            c.set(x, 6, z1 - 3, c.p.color() + "_wall_banner[facing=north]");
            c.set(x, 1, z1 - 3, c.p.stoneWall());
            c.set(x, 2, z1 - 3, "lantern");
        }
        for (int k = 0; k < 2; k++) for (int x = mx - 5 - k; x <= mx + 5 + k; x++) c.stair(x, 0, z1 - 4, c.p.stoneStairs(), "south");
    }

    private static void rooms(Canvas c, int x1, int x2, int z1, int z2, int mx, int t1, int t2, int b2) {
        String wall = c.p.wall();
        // Planta noble: vestibulo en el centro, banquetes a un lado y audiencias al otro
        int v1 = mx - 9, v2 = mx + 9;
        for (int f = 0; f < 3; f++) {
            int y = f * H + 1;
            c.fill(v1, y, z1 + 1, v1, y + H - 2, z2 - 1, wall);
            c.fill(v2, y, z1 + 1, v2, y + H - 2, z2 - 1, wall);
            for (int x : new int[] {v1, v2}) c.fill(x, y, 39, x, y + 3, 41, "air");
        }
        // El vestibulo ocupa dos alturas, con escalera doble
        c.fill(v1 + 1, H, z1 + 1, v2 - 1, H, 44, "air");
        for (int s : new int[] {-1, 1}) for (int i = 0; i < H; i++) for (int w = 0; w < 3; w++) {
            int x = mx + s * (6 + w - 1), z = 38 + i;
            c.fill(x, 1, z, x, i, z, c.p.stone());
            c.stair(x, 1 + i, z, c.p.stoneStairs(), "south");
            if (w == 0) c.set(x - s, 1 + i, z, c.p.stone());
            if (w == 0) c.set(x - s, 2 + i, z, c.p.stoneWall());
        }
        for (int x = v1 + 1; x < v2; x++) if (Math.abs(x - mx) < 5) c.set(x, H + 1, 44, c.p.stoneWall());
        for (int z = z1 - 2; z < b2 - 8; z++) for (int x = mx - 1; x <= mx + 1; x++) c.set(x, 1, z, x == mx ? c.p.color() + "_carpet" : "yellow_carpet");
        c.chandelier(mx, H * 2, 34, 4);
        for (int x : new int[] {mx - 5, mx + 5}) c.chandelier(x, H * 2, 34, 3);
        for (int x : new int[] {v1 + 2, v2 - 2}) for (int z = z1 + 3; z < 37; z += 4) c.fill(x, 1, z, x, H * 2 - 1, z, c.p.log() + "[axis=y]");
        // Puertas al salon del trono
        c.fill(mx - 2, 1, z2, mx + 2, 6, z2, "air");
        new Rooms(c, x1 + 1, z1 + 1, v1 - 1, z2 - 1, 1, H - 1, 3).keep(v1 - 1, 40).keep(x1 + 1, 40).keep(v1 - 2, 40).furnish("consejo");
        banquet(c, x1 + 1, z1 + 1, v1 - 1, z2 - 1);
        audience(c, v2 + 1, z1 + 1, x2 - 1, z2 - 1);
        // Plantas altas: una sala grande y las habitaciones privadas
        String[][] high = {{"biblioteca", "consejo", "despacho", "salon"}, {"principal", "invitados", "bano", "biblioteca"}};
        for (int f = 1; f < 3; f++) {
            int y = f * H + 1;
            for (int s = 0; s < 2; s++) {
                int a = s == 0 ? x1 + 1 : v2 + 1, b = s == 0 ? v1 - 1 : x2 - 1;
                c.fill(a, y, 42, b, y + H - 2, 42, wall);
                c.fill(a, y, 38, b, y + H - 2, 38, wall);
                int door = (a + b) / 2;
                c.door(door, y, 38, "north", "left");
                c.door(door, y, 42, "south", "left");
                new Rooms(c, a, z1 + 1, b, 37, y, H - 1, 3).keep(door, 37).keep(door, 36).furnish(high[f - 1][s * 2]);
                new Rooms(c, a, 43, b, z2 - 1, y, H - 1, 3).keep(door, 43).keep(door, 44).furnish(high[f - 1][s * 2 + 1]);
                // Galeria
                for (int x = a; x <= b; x++) for (int z = 39; z < 42; z++) if (c.empty(x, y, z)) c.set(x, y, z, z == 40 ? c.p.color() + "_carpet" : "yellow_carpet");
                c.chandelier(door, y + H - 1, 40, 1);
            }
            if (f == 2) {
                new Rooms(c, v1 + 1, z1 + 1, v2 - 1, z2 - 1, y, H - 1, 3).keep(v1 + 1, 40).keep(v2 - 1, 40).keep(mx, 40).furnish("jardin");
                for (int k = 0; k < H; k++) {
                    int x = v1 + 2, z = 45 - k;
                    c.stair(x, H + 1 + k, z, c.p.stoneStairs(), "north");
                    for (int up = H + 2 + k; up <= 2 * H + 2; up++) c.clear(x, up, z);
                    c.fill(x, H + 1, z, x, H + k, z, c.p.stone());
                    if (k == H - 1) c.clear(x, H * 2, z);
                }
            }
        }
        for (int z = 45; z < z2; z++) for (int x = v1 + 1; x < v2; x++) if (c.empty(x, H + 1, z)) c.set(x, H + 1, z, c.p.color() + "_carpet");
        // Alas: cocinas, servicio, capilla, oficinas, cuartel de la guardia e invitados
        String[][][] wing = {{{"cocina", "rancho", "capilla", "despensa", "servicio"}, {"invitados", "bano", "salon", "invitados", "hijos"}},
                {{"oficina", "mando", "archivo", "tropa", "armas"}, {"despacho", "invitados", "biblioteca", "principal", "bano"}}};
        for (int s = 0; s < 2; s++) {
            int a = s == 0 ? 4 : x2 + 1, b = s == 0 ? x1 - 1 : WIDTH - 5, hall = s == 0 ? b - 2 : a + 2, r1 = s == 0 ? a : hall + 1, r2 = s == 0 ? hall - 1 : b;
            for (int f = 0; f < 2; f++) {
                int y = f * H + 1, from = 7, to = DEPTH - 17;
                c.fill(hall, y, from, hall, y + H - 2, to, wall);
                int n = 5, len = to - from + 1;
                for (int i = 0; i < n; i++) {
                    int q1 = from + i * (len + 1) / n, q2 = from + (i + 1) * (len + 1) / n - 2, door = (q1 + q2) / 2;
                    if (i < n - 1) c.fill(r1, y, q2 + 1, r2, y + H - 2, q2 + 1, wall);
                    c.door(hall, y, door, s == 0 ? "west" : "east", "left");
                    new Rooms(c, r1, q1, r2, q2, y, H - 1, wing[s][f][i].equals("servicio") || wing[s][f][i].equals("tropa") || wing[s][f][i].equals("despensa") ? 1 : 3)
                            .keep(s == 0 ? r2 : r1, door).keep(s == 0 ? r2 - 1 : r1 + 1, door).furnish(wing[s][f][i]);
                }
                int w1 = s == 0 ? hall + 1 : a, w2 = s == 0 ? b : hall - 1;
                for (int z = from; z <= to; z++) for (int x = w1; x <= w2; x++) if (c.empty(x, y, z)) c.set(x, y, z, c.p.color() + "_carpet");
                for (int z = from + 4; z < to; z += 9) c.chandelier(w1, y + H - 1, z, 1);
                if (f == 0) for (int k = 0; k < H; k++) {
                    int z = from + 4 + k, x = s == 0 ? w1 : w2;
                    c.fill(x, 1, z, x, k, z, c.p.stone());
                    c.stair(x, 1 + k, z, c.p.stoneStairs(), "south");
                    for (int up = 2 + k; up < H + 1; up++) c.clear(x, up, z);
                }
            }
            // Puerta de servicio al patio
            c.door(s == 0 ? x1 : x2, 1, 16, s == 0 ? "west" : "east", "left");
            for (int k = 0; k < H - 1; k++) for (int f = 0; f < 1; f++) c.clear(s == 0 ? hall + 1 : hall - 1, H, 11 + k);
        }
        throne(c, mx, t1, t2, z2, b2);
    }

    private static void banquet(Canvas c, int x1, int z1, int x2, int z2) {
        c.fill(x1, 1, z1, x2, H - 1, z2, "air");
        int mx = (x1 + x2) / 2;
        for (int z = z1 + 3; z <= z2 - 3; z++) {
            for (int x = mx - 1; x <= mx + 1; x++) {
                c.table(x, 1, z);
                if (x == mx) c.candle(x, 2, z);
                else c.plate(x, 2, z);
            }
            c.chair(mx - 2, 1, z, "west");
            c.chair(mx + 2, 1, z, "east");
        }
        for (int z = z1 + 3; z < z2; z += 6) c.chandelier(mx, H, z, 2);
        for (int z = z1 + 1; z < z2; z += 4) {
            c.set(x1, 4, z + 1, c.p.color() + "_wall_banner[facing=east]");
            c.set(x1, 1, z, "barrel[facing=east]");
        }
        c.fill(mx - 1, 1, z2, mx + 1, 1, z2, "bricks");
        c.set(mx, 1, z2, "campfire[facing=north,lit=true]");
        c.fill(mx - 1, 2, z2, mx - 1, 4, z2, "bricks");
        c.fill(mx + 1, 2, z2, mx + 1, 4, z2, "bricks");
        c.fill(mx - 1, 5, z2, mx + 1, H - 1, z2, "bricks");
        c.spawn(mx + 3, 1, z1 + 8, "noble");
        c.spawn(mx - 3, 1, z1 + 14, "noble");
    }

    private static void audience(Canvas c, int x1, int z1, int x2, int z2) {
        int mx = (x1 + x2) / 2;
        c.fill(mx - 3, 1, z2 - 3, mx + 3, 1, z2, c.p.stone());
        for (int x = mx - 3; x <= mx + 3; x++) c.stair(x, 1, z2 - 4, c.p.stoneStairs(), "south");
        c.sofa(mx, 2, z2 - 1, "south");
        c.set(mx - 2, 2, z2 - 1, "lectern[facing=north]");
        c.fill(mx - 1, 4, z2, mx + 1, 5, z2, c.p.color() + "_wool");
        for (int z = z1 + 2; z < z2 - 6; z += 3) for (int s : new int[] {-1, 1}) for (int k = 3; k < 6; k++) c.chair(mx + s * k, 1, z, "north");
        for (int z = z1; z < z2 - 4; z++) for (int x = mx - 1; x <= mx + 1; x++) c.set(x, 1, z, c.p.color() + "_carpet");
        for (int z = z1 + 4; z < z2; z += 7) c.chandelier(mx, H, z, 2);
        for (int z = z1 + 2; z < z2; z += 5) c.set(x2, 1, z, "potted_flowering_azalea_bush");
        c.spawn(mx - 2, 1, z2 - 6, "duke");
        c.spawn(mx + 2, 1, z1 + 5, "noble");
        c.spawn(mx - 1, 1, z1 + 1, "guard");
    }

    private static void throne(Canvas c, int mx, int t1, int t2, int z1, int z2) {
        for (int z = z1 + 3; z < z2 - 3; z += 4) for (int x : new int[] {t1 + 4, t2 - 4}) {
            c.fill(x, 1, z, x, 15, z, c.p.log() + "[axis=y]");
            c.set(x, 2, z - 1, Canvas.LIGHTS + "golden_wall_candle_holder[facing=north]|lantern");
            c.set(x, 9, z + 1, c.p.color() + "_wall_banner[facing=south]");
        }
        // Estrado de tres gradas
        for (int k = 0; k < 3; k++) {
            c.fill(mx - 6 + k, 1 + k, z2 - 7 + k, mx + 6 - k, 1 + k, z2 - 1, c.p.stone());
            for (int x = mx - 6 + k; x <= mx + 6 - k; x++) c.stair(x, 1 + k, z2 - 8 + k, c.p.stoneStairs(), "south");
            for (int x = mx - 1; x <= mx + 1; x++) c.set(x, 2 + k, z2 - 7 + k, c.p.color() + "_carpet");
        }
        for (int x : new int[] {mx, mx + 2}) {
            c.set(x, 4, z2 - 2, c.p.color() + "_wool");
            c.set(x, 5, z2 - 1, "gold_block");
            c.set(x, 4, z2 - 1, "gold_block");
            c.set(x, 6, z2 - 1, "gold_block");
            c.stair(x, 4, z2 - 2, c.p.stoneStairs(), "south");
        }
        c.fill(mx - 3, 5, z2 - 1, mx - 3, 12, z2 - 1, c.p.color() + "_wool");
        c.fill(mx + 5, 5, z2 - 1, mx + 5, 12, z2 - 1, c.p.color() + "_wool");
        c.fill(mx - 3, 13, z2 - 2, mx + 5, 13, z2 - 1, c.p.color() + "_wool");
        c.chandelier(mx, 16, z1 + 7, 5);
        c.chandelier(mx, 16, z1 + 14, 5);
        c.spawn(mx, 4, z2 - 3, "king");
        c.spawn(mx + 2, 4, z2 - 3, "queen");
        c.spawn(mx - 4, 1, z2 - 9, "prince");
        c.spawn(mx + 4, 1, z2 - 9, "prince");
        for (int z = z1 + 4; z < z2 - 8; z += 5) {
            c.spawn(mx - 3, 1, z, "guard");
            c.spawn(mx + 3, 1, z, "guard");
        }
        c.spawn(mx - 8, 1, z1 + 9, "duke");
        c.spawn(mx + 8, 1, z1 + 9, "noble");
        c.spawn(mx - 6, 1, 3, "guard");
        c.spawn(mx + 6, 1, 3, "guard");
    }
}
