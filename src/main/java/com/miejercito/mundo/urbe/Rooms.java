package com.miejercito.mundo.urbe;

import com.miejercito.mundo.Architecture;
import com.miejercito.mundo.Canvas;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Amuebla una habitacion para que sirva de algo: cada clase tiene sus muebles, puestos contra las paredes o en el centro,
 * sin tapar puertas, ventanas ni el paso. La misma clase cambia con la riqueza de la casa, de 0 (pobre) a 3 (noble).
 */
final class Rooms {
    private static final String[] SIDES = {"north", "east", "south", "west"};
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};

    private final Canvas c;
    private final Random r;
    private final int x1, z1, x2, z2, y, h, rank;
    private final boolean[][] used;

    /** El interior va de (x1,z1) a (x2,z2); "y" es donde se pisa y "h" los bloques libres hasta el techo. */
    Rooms(Canvas c, int x1, int z1, int x2, int z2, int y, int h, int rank) {
        this.c = c;
        r = c.random;
        this.x1 = x1;
        this.z1 = z1;
        this.x2 = x2;
        this.z2 = z2;
        this.y = y;
        this.h = h;
        this.rank = rank;
        used = new boolean[x2 - x1 + 1][z2 - z1 + 1];
    }

    private boolean in(int x, int z) { return x >= x1 && x <= x2 && z >= z1 && z <= z2; }

    /** Casillas por las que se pasa: delante de las puertas y de las escaleras. */
    Rooms keep(int x, int z) {
        if (in(x, z)) used[x - x1][z - z1] = true;
        return this;
    }

    private boolean free(int x, int z) { return in(x, z) && !used[x - x1][z - z1] && c.empty(x, y, z); }

    private void take(int x, int z) { used[x - x1][z - z1] = true; }

    /** Una fila de casillas libres junto a una pared. */
    private record Run(int x, int z, int side, int length) {
        int ax(int i) { return side % 2 == 0 ? x + i : x; }

        int az(int i) { return side % 2 == 0 ? z : z + i; }

        String wall() { return SIDES[side]; }
    }

    private boolean window(int x, int z, int side) { return c.isWindow(x + DX[side], y + 1, z + DZ[side]); }

    /** Busca sitio contra una pared; "tall" si tapa la ventana y "deep" si ocupa tambien la casilla de delante. */
    private Run run(int length, boolean tall, boolean deep) {
        List<Run> found = new ArrayList<>();
        for (int side = 0; side < 4; side++) {
            int from = side % 2 == 0 ? x1 : z1, to = side % 2 == 0 ? x2 : z2;
            for (int a = from; a + length - 1 <= to; a++) {
                Run run = new Run(side % 2 == 0 ? a : side == 1 ? x2 : x1, side % 2 == 0 ? side == 0 ? z1 : z2 : a, side, length);
                boolean ok = true;
                for (int i = 0; i < length && ok; i++) {
                    int x = run.ax(i), z = run.az(i);
                    ok = free(x, z) && !(tall && window(x, z, side)) && (!deep || free(x - DX[side], z - DZ[side]));
                }
                if (ok) found.add(run);
            }
        }
        if (found.isEmpty()) return null;
        // Mejor en los rincones: deja el centro despejado
        Run best = found.get(r.nextInt(found.size()));
        for (int n = 0; n < 3; n++) {
            Run o = found.get(r.nextInt(found.size()));
            if (corner(o) < corner(best)) best = o;
        }
        for (int i = 0; i < length; i++) {
            take(best.ax(i), best.az(i));
            if (deep) take(best.ax(i) - DX[best.side], best.az(i) - DZ[best.side]);
        }
        return best;
    }

    private int corner(Run o) {
        int a = o.side % 2 == 0 ? Math.min(o.x - x1, x2 - o.x - o.length + 1) : Math.min(o.z - z1, z2 - o.z - o.length + 1);
        return a;
    }

    private interface Item { void put(int x, int z, String wall, int i); }

    private boolean along(int length, boolean tall, Item item) {
        for (int n = length; n >= Math.max(1, length - 1); n--) {
            Run run = run(n, tall, false);
            if (run == null) continue;
            for (int i = 0; i < n; i++) item.put(run.ax(i), run.az(i), run.wall(), i);
            return true;
        }
        return false;
    }

    private void set(int x, int dy, int z, String block) { c.set(x, y + dy, z, block); }

    // ---------- Muebles sueltos ----------

    private void bed(boolean twin) {
        Run run = run(twin ? 2 : 1, false, true);
        if (run == null && twin) run = run(1, false, true);
        if (run == null) return;
        String color = rank == 0 ? r.nextBoolean() ? "brown" : "gray" : c.p.color();
        for (int i = 0; i < run.length; i++) {
            int x = run.ax(i), z = run.az(i);
            set(x, 0, z, color + "_bed[facing=" + run.wall() + ",part=head]");
            set(x - DX[run.side], 0, z - DZ[run.side], color + "_bed[facing=" + run.wall() + ",part=foot]");
        }
        // Mesilla al lado de la cabecera
        int sx = run.side % 2 == 0 ? run.ax(0) + run.length : run.x, sz = run.side % 2 == 0 ? run.z : run.az(0) + run.length;
        if (rank > 0 && free(sx, sz)) {
            take(sx, sz);
            c.drawer(sx, y, sz, run.wall());
            c.candle(sx, y + 1, sz);
        }
    }

    private void tableSet(int cx, int cz, int length, boolean alongX, boolean seats) {
        for (int i = 0; i < length; i++) {
            int x = alongX ? cx + i : cx, z = alongX ? cz : cz + i;
            if (!free(x, z)) continue;
            take(x, z);
            c.table(x, y, z);
            if (rank > 1 && i % 3 == 1) c.candle(x, y + 1, z);
            else if (r.nextInt(3) > 0) c.plate(x, y + 1, z);
            if (!seats) continue;
            for (int s : new int[] {-1, 1}) {
                int a = alongX ? x : x + s, b = alongX ? z + s : z;
                if (!free(a, b)) continue;
                take(a, b);
                if (rank == 0) c.stool(a, y, b);
                else c.chair(a, y, b, alongX ? s < 0 ? "north" : "south" : s < 0 ? "west" : "east");
            }
        }
    }

    private void table(int most) {
        int w = x2 - x1 + 1, d = z2 - z1 + 1;
        boolean alongX = w >= d;
        int length = Math.min(most, Math.max(1, (alongX ? w : d) - 4));
        tableSet(alongX ? x1 + (w - length) / 2 : x1 + w / 2, alongX ? z1 + d / 2 : z1 + (d - length) / 2, length, alongX, true);
    }

    private void rug(int margin) {
        for (int x = x1 + margin; x <= x2 - margin; x++) {
            for (int z = z1 + margin; z <= z2 - margin; z++) if (c.empty(x, y, z)) set(x, 0, z, (rank > 2 && (x == x1 + margin || x == x2 - margin || z == z1 + margin || z == z2 - margin) ? "yellow" : c.p.color()) + "_carpet");
        }
    }

    private void light() {
        int x = (x1 + x2) / 2, z = (z1 + z2) / 2;
        if (!c.empty(x, y + h - 1, z)) return;
        if (rank == 0) set(x, h - 1, z, "lantern[hanging=true]");
        else if (rank == 1) c.lantern(x, y + h - 1, z);
        else {
            c.chandelier(x, y + h, z, h > 4 ? 2 : 1);
            if (x2 - x1 > 9) {
                c.chandelier(x1 + 2, y + h, z, 1);
                c.chandelier(x2 - 2, y + h, z, 1);
            }
            if (z2 - z1 > 9) {
                c.chandelier(x, y + h, z1 + 2, 1);
                c.chandelier(x, y + h, z2 - 2, 1);
            }
        }
    }

    private void hearth() {
        Run run = run(1, true, false);
        if (run == null) return;
        set(run.x, 0, run.z, (rank == 0 ? "campfire" : rank == 1 ? "furnace" : "smoker") + "[facing=" + SIDES[(run.side + 2) % 4] + ",lit=true]");
        for (int dy = 1; dy < h; dy++) if (rank == 0 && dy == 1) set(run.x, dy, run.z, "air");
            else set(run.x, dy, run.z, rank == 0 ? "cobblestone_wall" : "bricks");
    }

    private void kitchen(int length) {
        String[] parts = {"sink", "cabinetry", "drawer", "cabinetry", "drawer"};
        along(length, false, (x, z, wall, i) -> {
            if (rank == 0) set(x, 0, z, i == 0 ? "water_cauldron[level=3]" : i == 1 ? "barrel[facing=up]" : "crafting_table");
            else {
                c.counter(x, y, z, wall, parts[i % 5]);
                if (i % 2 == 1) c.jar(x, y + 1, z);
            }
        });
    }

    private void shelves(int length, String block) {
        along(length, true, (x, z, wall, i) -> {
            for (int dy = 0; dy < Math.min(h - 1, rank > 1 ? 3 : 2); dy++) set(x, dy, z, block.equals("bookshelf") && dy == 1 && r.nextInt(4) == 0 ? "chiseled_bookshelf[facing=" + Canvas.opposite(wall) + ",slot_0_occupied=true,slot_2_occupied=true,slot_4_occupied=true]" : block);
        });
    }

    private void wardrobe() {
        along(1, true, (x, z, wall, i) -> {
            if (rank == 0) set(x, 0, z, "barrel[facing=up]");
            else c.wardrobe(x, y, z, wall);
        });
    }

    private void chest(String loot) {
        along(1, true, (x, z, wall, i) -> c.chest(x, y, z, Canvas.opposite(wall), loot));
    }

    private void sofas() {
        boolean placed = along(3, false, (x, z, wall, i) -> c.sofa(x, y, z, wall));
        if (!placed) along(2, false, (x, z, wall, i) -> c.chair(x, y, z, wall));
    }

    private void plant() {
        along(1, false, (x, z, wall, i) -> set(x, 0, z, new String[] {"potted_fern", "potted_azalea_bush", "potted_flowering_azalea_bush", "potted_bamboo", "potted_red_tulip"}[r.nextInt(5)]));
    }

    private void desk() {
        Run run = run(1, false, true);
        if (run == null) return;
        c.desk(run.x, y, run.z, run.wall());
        c.candle(run.x, y + 1, run.z);
        c.chair(run.x - DX[run.side], y, run.z - DZ[run.side], Canvas.opposite(run.wall()));
    }

    private void crates(int n) {
        for (int k = 0; k < n; k++) along(1, true, (x, z, wall, i) -> {
            c.crate(x, y, z);
            if (r.nextBoolean()) c.crate(x, y + 1, z);
        });
    }

    private void barrels(int n) {
        for (int k = 0; k < n; k++) along(1, true, (x, z, wall, i) -> {
            set(x, 0, z, "barrel[facing=" + Canvas.opposite(wall) + "]");
            if (r.nextBoolean()) set(x, 1, z, "barrel[facing=" + Canvas.opposite(wall) + "]");
        });
    }

    private void block(String block) { along(1, false, (x, z, wall, i) -> set(x, 0, z, block.replace("$in", Canvas.opposite(wall)).replace("$wall", wall))); }

    /** Cuadros, tapices y banderas en las paredes de las casas ricas. */
    private void tapestry(int n) {
        for (int k = 0; k < n; k++) {
            int side = r.nextInt(4), a = side % 2 == 0 ? x1 + r.nextInt(x2 - x1 + 1) : side == 1 ? x2 : x1, b = side % 2 == 0 ? side == 0 ? z1 : z2 : z1 + r.nextInt(z2 - z1 + 1);
            String wall = c.get(a + DX[side], y + 2, b + DZ[side]);
            if (h > 3 && wall != null && !wall.contains("glass") && !wall.contains("window") && !wall.equals("air") && !wall.contains("door") && c.empty(a, y + 2, b) && c.empty(a, y + 1, b)) {
                set(a, 2, b, c.p.color() + "_wall_banner[facing=" + SIDES[(side + 2) % 4] + "]");
            }
        }
    }

    /** Mostrador que cruza la sala, con paso a un lado, y el tendero detras. */
    private int bar(String top, String job) {
        int z = z1 + Math.max(2, (z2 - z1 + 1) / 2), gap = r.nextBoolean() ? x1 : x2;
        for (int x = x1; x <= x2; x++) {
            if (x == gap || !free(x, z)) continue;
            take(x, z);
            if (top.isEmpty()) c.counter(x, y, z, "north", x % 2 == 0 ? "drawer" : "cabinetry");
            else set(x, 0, z, top);
            if (x % 3 == 0) c.jar(x, y + 1, z);
        }
        for (int x = x1; x <= x2; x++) {
            // De la puerta del fondo al mostrador, y por el hueco a la calle, siempre se pasa
            if (used[x - x1][z2 - z1]) for (int b = z + 1; b <= z2; b++) keep(x, b);
            keep(x, z + 1);
        }
        for (int b = z1; b <= z + 1; b++) keep(gap, b);
        if (job != null) c.spawn((x1 + x2) / 2, y, z + 1, job);
        return z;
    }

    // ---------- Clases de habitacion ----------

    static String job(int i) { return "work:" + Architecture.JOBS[i][0]; }

    void furnish(String kind) {
        String arg = kind.indexOf(':') > 0 ? kind.substring(kind.indexOf(':') + 1) : "";
        switch (arg.isEmpty() ? kind : kind.substring(0, kind.indexOf(':'))) {
            case "hogar" -> {
                hearth();
                bed(false);
                if (r.nextBoolean()) bed(false);
                table(1);
                barrels(1);
                if (r.nextInt(3) == 0) chest("casa");
                light();
            }
            case "cocina" -> {
                hearth();
                kitchen(rank == 0 ? 2 : Math.min(5, 2 + rank));
                table(rank == 0 ? 1 : 2);
                if (rank > 0) crates(1);
                light();
            }
            case "comedor" -> {
                table(rank == 0 ? 2 : 3 + rank * 2);
                if (rank > 0) along(2, false, (x, z, wall, i) -> {
                    c.drawer(x, y, z, wall);
                    if (i == 0) c.candle(x, y + 1, z);
                });
                if (rank > 1) {
                    plant();
                    tapestry(3);
                }
                light();
            }
            case "salon" -> {
                sofas();
                if (rank > 1) sofas();
                int x = (x1 + x2) / 2, z = (z1 + z2) / 2;
                if (free(x, z)) {
                    take(x, z);
                    c.table(x, y, z);
                    c.candle(x, y + 1, z);
                }
                if (rank > 0) hearth();
                shelves(2, "bookshelf");
                if (rank > 1) {
                    plant();
                    plant();
                    tapestry(4);
                }
                rug(1);
                light();
            }
            case "dormitorio" -> {
                bed(rank > 1);
                wardrobe();
                if (r.nextInt(3) == 0) chest("casa");
                if (rank > 0) desk();
                if (rank > 1) plant();
                if (rank > 0) rug(1);
                light();
            }
            case "hijos", "servicio", "invitados" -> {
                bed(kind.equals("invitados"));
                bed(false);
                if (kind.equals("servicio")) bed(false);
                wardrobe();
                if (kind.equals("invitados")) {
                    desk();
                    sofas();
                    rug(1);
                } else crates(1);
                light();
            }
            case "principal" -> {
                bed(true);
                wardrobe();
                wardrobe();
                desk();
                sofas();
                chest(rank > 2 ? "noble" : "casa");
                plant();
                tapestry(4);
                rug(1);
                light();
            }
            case "bano" -> {
                Run run = run(1, false, true);
                if (run != null && run.side % 2 == 0) c.bath(run.x, y, Math.min(run.z, run.z - DZ[run.side]));
                else if (run != null) set(run.x, 0, run.z, "water_cauldron[level=3]");
                along(1, false, (x, z, wall, i) -> set(x, 0, z, c.furniture(c.wood() + "_toilet", wall, "air")));
                along(1, false, (x, z, wall, i) -> set(x, 0, z, c.furniture(c.wood() + "_basin", wall, "water_cauldron[level=2]")));
                if (rank > 1) plant();
                for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) if (c.empty(x, y, z)) set(x, 0, z, (x + z) % 2 == 0 ? "white_carpet" : "light_blue_carpet");
                light();
            }
            case "despacho", "mando" -> {
                desk();
                shelves(3, "bookshelf");
                if (kind.equals("mando")) {
                    block("cartography_table");
                    table(3);
                    block("lectern[facing=$in]");
                    barrels(1);
                } else sofas();
                tapestry(3);
                rug(1);
                light();
            }
            case "biblioteca", "archivo" -> {
                int w = x2 - x1, d = z2 - z1;
                for (int n = 0; n < Math.max(2, (w + d) / 5); n++) shelves(3, "bookshelf");
                // Estanterias en medio cuando la sala es grande
                if (w > 7 && d > 6) for (int x = x1 + 3; x <= x2 - 3; x += 3) {
                    for (int z = z1 + 2; z <= z2 - 2; z++) {
                        if (z == (z1 + z2) / 2 || !free(x, z)) continue;
                        take(x, z);
                        c.fill(x, y, z, x, y + Math.min(h - 2, 2), z, kind.equals("archivo") ? z % 2 == 0 ? "barrel[facing=east]" : "bookshelf" : "bookshelf");
                    }
                }
                desk();
                block("lectern[facing=$in]");
                if (w > 5) sofas();
                light();
            }
            case "despensa", "almacen" -> {
                int n = (x2 - x1 + z2 - z1) / 3 + 1;
                crates(n);
                barrels(n);
                if (kind.equals("almacen") && x2 - x1 > 6 && z2 - z1 > 6) {
                    for (int x = x1 + 3; x < x2 - 2; x += 4) for (int z = z1 + 3; z < z2 - 2; z += 4) {
                        for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
                            if (!free(x + a, z + b)) continue;
                            take(x + a, z + b);
                            int top = 1 + r.nextInt(3);
                            for (int dy = 0; dy < top; dy++) {
                                if (r.nextInt(3) == 0) set(x + a, dy, z + b, r.nextBoolean() ? "hay_block" : "barrel[facing=up]");
                                else c.crate(x + a, y + dy, z + b);
                            }
                        }
                    }
                }
                chest("casa");
                light();
            }
            case "vestibulo" -> {
                along(1, false, (x, z, wall, i) -> {
                    c.drawer(x, y, z, wall);
                    c.candle(x, y + 1, z);
                });
                if (rank > 1) {
                    plant();
                    plant();
                    tapestry(5);
                    rug(1);
                }
                light();
            }
            case "capilla" -> {
                int mx = (x1 + x2) / 2;
                for (int x = mx - 1; x <= mx + 1; x++) set(x, 0, z2, c.p.stone());
                set(mx, 1, z2, "gold_block");
                set(mx - 1, 1, z2, "candle[candles=4,lit=true]");
                set(mx + 1, 1, z2, "candle[candles=4,lit=true]");
                for (int z = z1 + 1; z < z2 - 2; z += 2) for (int x = x1; x <= x2; x++) if (x != mx && free(x, z)) c.stair(x, y, z, c.p.stairs(), "north");
                for (int z = z1; z < z2; z++) if (c.empty(mx, y, z)) set(mx, 0, z, c.p.color() + "_carpet");
                light();
            }
            // Comercios
            case "tienda" -> shop(arg);
            case "taberna" -> {
                int z = bar(c.p.log() + "[axis=x]", "citizen");
                along(3, true, (x, zz, wall, i) -> {
                    set(x, 0, zz, "barrel[facing=" + Canvas.opposite(wall) + "]");
                    set(x, 1, zz, "barrel[facing=" + Canvas.opposite(wall) + "]");
                });
                for (int x = x1 + 1; x <= x2 - 1; x += 4) for (int b = z1 + 1; b < z - 1; b += 4) tableSet(x, b, 1, false, true);
                hearth();
                light();
                c.spawn(x1 + 1, y, z1 + 1, "citizen");
            }
            case "cuadra" -> {
                for (int x = x1; x <= x2; x++) for (int z = z2 - 1; z <= z2; z++) if (free(x, z)) {
                    if ((x - x1) % 3 == 2) set(x, 0, z, c.p.fence());
                    else if (z == z2 && r.nextBoolean()) set(x, 0, z, "hay_block");
                }
                block("water_cauldron[level=3]");
                barrels(1);
                light();
            }
            // Milicia
            case "tropa" -> {
                for (int n = 0; n < Math.max(3, (x2 - x1 + z2 - z1) / 3); n++) bed(false);
                crates(3);
                chest("cuartel");
                light();
            }
            case "oficiales" -> {
                bed(false);
                desk();
                wardrobe();
                block("armor_stand_base|grindstone[face=floor,facing=$in]");
                tapestry(2);
                light();
            }
            case "rancho" -> {
                for (int z = z1 + 2; z <= z2 - 2; z += 4) tableSet(x1 + 2, z, Math.max(1, x2 - x1 - 3), true, true);
                kitchen(3);
                light();
            }
            case "armas" -> {
                block("anvil[facing=$in]");
                block("grindstone[face=floor,facing=$in]");
                block("smithing_table");
                crates(3);
                chest("cuartel");
                chest("cuartel");
                along(3, true, (x, z, wall, i) -> set(x, 0, z, c.p.fence()));
                light();
            }
            case "entreno" -> {
                for (int x = x1 + 2; x <= x2 - 2; x += 3) if (free(x, z2 - 1)) {
                    set(x, 0, z2 - 1, "hay_block");
                    set(x, 1, z2 - 1, "carved_pumpkin[facing=north]");
                }
                for (int x = x1 + 2; x <= x2 - 2; x += 4) if (free(x, z1)) set(x, 0, z1, "target");
                crates(2);
                light();
            }
            // Gobierno, saber y dineros
            case "oficina" -> {
                for (int x = x1 + 1; x <= x2 - 1; x += 3) for (int z = z1 + 1; z <= z2 - 2; z += 4) {
                    if (!free(x, z) || !free(x, z + 1)) continue;
                    take(x, z);
                    take(x, z + 1);
                    c.desk(x, y, z, "north");
                    c.candle(x, y + 1, z);
                    c.chair(x, y, z + 1, "south");
                }
                shelves(3, "bookshelf");
                block("lectern[facing=$in]");
                light();
            }
            case "aula" -> {
                set((x1 + x2) / 2, 0, z2 - 1, "lectern[facing=north]");
                for (int z = z1 + 1; z <= z2 - 3; z += 2) for (int x = x1 + 1; x <= x2 - 1; x++) if (x != (x1 + x2) / 2 && free(x, z)) c.stair(x, y, z, c.p.stairs(), "north");
                shelves(4, "bookshelf");
                light();
            }
            case "banco" -> {
                int z = bar("", job(5));
                for (int x = x1; x <= x2; x += 2) if (c.get(x, y, z) != null) set(x, 1, z, "iron_bars");
                sofas();
                plant();
                light();
            }
            case "boveda" -> {
                chest("noble");
                chest("noble");
                for (int n = 0; n < 3; n++) along(1, true, (x, z, wall, i) -> set(x, 0, z, new String[] {"gold_block", "raw_gold_block", "iron_block"}[r.nextInt(3)]));
                barrels(2);
                light();
            }
            case "consejo" -> {
                table(9);
                shelves(3, "bookshelf");
                block("lectern[facing=$in]");
                tapestry(6);
                plant();
                rug(1);
                light();
            }
            case "enfermeria" -> {
                for (int n = 0; n < 4; n++) bed(false);
                block("brewing_stand");
                shelves(2, "barrel[facing=up]");
                kitchen(2);
                light();
            }
            case "termas" -> {
                for (int x = x1 + 2; x <= x2 - 2; x++) for (int z = z1 + 2; z <= z2 - 2; z++) {
                    c.set(x, y - 1, z, x == x1 + 2 || x == x2 - 2 || z == z1 + 2 || z == z2 - 2 ? c.p.plaza() : "water");
                    if (c.get(x, y - 1, z).equals("water")) c.set(x, y - 2, z, c.p.plaza());
                    take(x, z);
                }
                for (int n = 0; n < 4; n++) plant();
                light();
            }
            case "jardin" -> {
                for (int x = x1 + 1; x <= x2 - 1; x++) for (int z = z1 + 1; z <= z2 - 1; z++) {
                    if (x == (x1 + x2) / 2 || z == (z1 + z2) / 2 || !free(x, z)) continue;
                    c.set(x, y - 1, z, "grass_block");
                    int k = r.nextInt(6);
                    set(x, 0, z, k < 2 ? "azalea" : k == 2 ? "flowering_azalea" : new String[] {"allium", "pink_tulip", "lily_of_the_valley"}[k - 3]);
                }
                light();
            }
            default -> light();
        }
    }

    /** Cada comercio con lo suyo a la vista: mostrador, generos en la trastienda y el oficio detras. */
    private void shop(String trade) {
        int job = switch (trade) {
            case "panaderia", "viveres" -> 0;
            case "pescaderia" -> 1;
            case "telas" -> 2;
            case "arcos" -> 3;
            case "libros" -> 4;
            case "mapas" -> 5;
            case "botica" -> 6;
            case "armaduras" -> 7;
            case "herreria" -> 8;
            case "herramientas" -> 9;
            case "carniceria" -> 10;
            case "cueros" -> 11;
            default -> 12;
        };
        bar(trade.equals("herreria") || trade.equals("armaduras") ? "polished_andesite" : "", job(job));
        block(Architecture.JOBS[job][1].replaceAll("facing=north", "facing=\\$in"));
        switch (trade) {
            case "panaderia" -> {
                hearth();
                hearth();
                for (int i = 0; i < 2; i++) block("hay_block");
                kitchen(3);
            }
            case "viveres", "pescaderia" -> {
                barrels(4);
                block(trade.equals("viveres") ? "melon" : "water_cauldron[level=3]");
                block(trade.equals("viveres") ? "pumpkin" : "dried_kelp_block");
                crates(2);
            }
            case "telas" -> {
                String[] wool = {"red_wool", "blue_wool", "yellow_wool", "white_wool", "green_wool", "purple_wool"};
                along(4, true, (x, z, wall, i) -> {
                    set(x, 0, z, wool[r.nextInt(6)]);
                    set(x, 1, z, wool[r.nextInt(6)]);
                });
                sofas();
            }
            case "libros", "mapas" -> {
                shelves(4, "bookshelf");
                shelves(3, "bookshelf");
                desk();
            }
            case "botica" -> {
                block("brewing_stand");
                shelves(3, "bookshelf");
                plant();
                plant();
                block("water_cauldron[level=2]");
            }
            case "herreria", "armaduras", "herramientas" -> {
                block("anvil[facing=$in]");
                block("furnace[facing=$in,lit=true]");
                block("lava_cauldron");
                block("grindstone[face=floor,facing=$in]");
                crates(2);
            }
            case "carniceria" -> {
                block("smoker[facing=$in,lit=true]");
                barrels(3);
                for (int x = x1; x <= x2; x += 2) if (c.empty(x, y + h - 1, z2)) set(x, h - 1, z2, "chain");
            }
            default -> {
                crates(3);
                shelves(2, "barrel[facing=up]");
            }
        }
        if (r.nextInt(3) == 0) chest("taller");
        light();
    }
}
