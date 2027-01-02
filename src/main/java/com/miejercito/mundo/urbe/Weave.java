package com.miejercito.mundo.urbe;

import com.miejercito.mundo.Canvas;
import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.Palette;
import com.miejercito.mundo.atlas.Dice;
import com.miejercito.mundo.urbe.Town.Building;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pone en bloques el trozo de poblacion que cae en un chunk. */
public final class Weave {
    private Weave() {}

    /** El mundo, visto desde las obras. Solo se escribe dentro del chunk. */
    public interface Out {
        void set(int x, int y, int z, String block);

        /** Deja la columna a esa altura: cimiento hasta tierra firme, el bloque de arriba y aire encima. */
        void column(int x, int z, int y, String top, String under, int clear);

        void loot(int x, int y, int z, String kind);

        void spawn(int x, int y, int z, String role, Town town, District district);
    }

    /** Los ultimos edificios dibujados: cada uno cae en varios chunks. */
    private static final Map<String, Canvas> DRAWN = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Canvas> eldest) { return size() > 260; }
    });

    static Canvas draw(Building b) {
        CityPlan.Lot l = b.lot();
        String key = l.type() + ":" + l.x() + ":" + l.z() + ":" + l.seed();
        Canvas known = DRAWN.get(key);
        if (known != null) return known;
        Canvas c = b.spec() != null ? House.build(b.spec(), l.w(), l.d(), l.seed(), b.palette()) : Works.build(l.type(), b.people(), l.seed(), b.palette());
        DRAWN.put(key, c);
        return c;
    }

    public static void build(Town t, int x0, int z0, Out out) {
        int x1 = x0 + 15, z1 = z0 + 15;
        if (x1 < t.x - t.radius - 60 || x0 > t.x + t.radius + 60 || z1 < t.z - t.radius - 60 || z0 > t.z + t.radius + 60) return;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) column(t, x, z, out);
        for (int[] q : t.towers) if (q[0] + 7 >= x0 && q[0] - 7 <= x1 && q[1] + 7 >= z0 && q[1] - 7 <= z1) tower(t, q, x0, z0, out);
        for (Town.Tile tile : t.near(x0 - 72, z0 - 72, x1 + 72, z1 + 72)) {
            for (Town.Pier p : tile.piers) pier(t, p, x0, z0, out);
            for (Building b : tile.buildings) if (b.touches(x0, z0, x1, z1)) place(t, b, x0, z0, out);
        }
        for (Building b : t.works) if (b.touches(x0, z0, x1, z1)) place(t, b, x0, z0, out);
        for (Building b : t.stands) if (b.touches(x0, z0, x1, z1)) place(t, b, x0, z0, out);
    }

    /** Un edificio suelto, fuera de cualquier ciudad. */
    public static void stamp(Building b, int x0, int z0, Out out) { if (b.touches(x0, z0, x0 + 15, z0 + 15)) place(null, b, x0, z0, out); }

    public interface Folk { void spawn(int x, int y, int z, String role); }

    /** La gente de un edificio suelto que aparece en ese chunk. */
    public static void people(Building b, int x0, int z0, Folk folk) {
        if (!b.touches(x0, z0, x0 + 15, z0 + 15)) return;
        for (Canvas.Spawn s : draw(b).spawns) {
            int[] at = CityPlan.turn(b.lot(), s.pos().x(), s.pos().z());
            if (at[0] >= x0 && at[1] >= z0 && at[0] <= x0 + 15 && at[1] <= z0 + 15) folk.spawn(at[0], b.y() + s.pos().y(), at[1], turnRole(s.role(), b.lot().side()));
        }
    }

    private static void place(Town t, Building b, int x0, int z0, Out out) {
        Canvas c = draw(b);
        CityPlan.Lot l = b.lot();
        for (Map.Entry<Canvas.Pos, String> e : c.blocks.entrySet()) {
            Canvas.Pos p = e.getKey();
            int[] at = CityPlan.turn(l, p.x(), p.z());
            if (at[0] < x0 || at[1] < z0 || at[0] > x0 + 15 || at[1] > z0 + 15) continue;
            out.set(at[0], b.y() + p.y(), at[1], turned(e.getValue(), l.side()));
            String loot = c.loot.get(p);
            if (loot != null) out.loot(at[0], b.y() + p.y(), at[1], loot);
        }
        for (Canvas.Spawn s : c.spawns) {
            int[] at = CityPlan.turn(l, s.pos().x(), s.pos().z());
            if (t != null && at[0] >= x0 && at[1] >= z0 && at[0] <= x0 + 15 && at[1] <= z0 + 15) out.spawn(at[0], b.y() + s.pos().y(), at[1], turnRole(s.role(), l.side()), t, b.district());
        }
    }

    private static String turnRole(String role, int side) { return role.startsWith("archer:") ? "archer:" + ((int) Float.parseFloat(role.substring(7)) + side * 90) % 360 : role; }

    @SuppressWarnings("unchecked")
    private static final Map<String, String>[] TURNED = new Map[] {null, new java.util.concurrent.ConcurrentHashMap<>(), new java.util.concurrent.ConcurrentHashMap<>(), new java.util.concurrent.ConcurrentHashMap<>()};

    private static String turned(String block, int side) {
        if (side == 0 || block.indexOf('[') < 0) return block;
        return TURNED[side].computeIfAbsent(block, b -> CityPlan.turn(b, side));
    }

    private static int hash(int x, int z) { return Math.floorMod(x * 31 + z * 17 + x * z * 7 + (x >> 3) * 5, 97); }

    public static String slab(String block) {
        return switch (block) {
            case "stone_bricks", "mossy_stone_bricks", "polished_blackstone_bricks", "quartz_bricks", "mud_bricks", "bricks" -> block.equals("quartz_bricks") ? "smooth_quartz_slab" : block.substring(0, block.length() - 1) + "_slab";
            case "smooth_stone", "cobblestone", "andesite", "polished_andesite", "polished_diorite", "smooth_sandstone", "smooth_quartz", "cobbled_deepslate", "polished_blackstone", "smooth_red_sandstone", "cut_sandstone", "blackstone" -> block + "_slab";
            case "cut_red_sandstone" -> "cut_red_sandstone_slab";
            case "calcite" -> "diorite_slab";
            default -> "cobblestone_slab";
        };
    }

    private static String paving(Town t, District d, Palette p, int kind, int x, int z) {
        int h = hash(x, z);
        boolean mud = d.rank() == 0 || t.hamlet;
        if (kind == Town.AVENUE && !t.hamlet) return h < 12 ? p.base() : h < 20 ? p.plaza() : p.stone();
        if (kind == Town.STREET && !t.hamlet) return mud ? h < 40 ? "coarse_dirt" : h < 70 ? "gravel" : "packed_mud" : h < 18 ? "cobblestone" : h < 32 ? "andesite" : h < 40 ? "gravel" : p.stone().equals("quartz_bricks") ? "polished_diorite" : "stone_bricks";
        return mud ? h < 55 ? "dirt_path" : h < 80 ? "coarse_dirt" : "gravel" : h < 30 ? "cobblestone" : h < 52 ? "andesite" : h < 62 ? "mossy_cobblestone" : p.lane().equals("gravel") || p.lane().equals("moss_block") ? "cobblestone" : p.lane();
    }

    private static boolean hard(String block) { return !block.endsWith("dirt") && !block.equals("gravel") && !block.equals("dirt_path") && !block.equals("packed_mud") && !block.equals("moss_block"); }

    private static boolean street(byte m) { return m < 0 || m == Town.LANE || m == Town.STREET || m == Town.AVENUE || m == Town.PLAZA; }

    private static byte mask(Town t, int x, int z) { return t.tile(x, z).at(x, z); }

    private static void column(Town t, int x, int z, Out out) {
        if (Math.abs(x - t.x) > t.radius + 40 || Math.abs(z - t.z) > t.radius + 40) return;
        Town.Tile tile = t.tile(x, z);
        byte m = tile.at(x, z);
        if (m == Town.NONE || m == Town.CORE || t.ground.busy(x, z)) return;
        District d = tile.district;
        Palette p = t.palettes[d.community >= 0 ? d.community : t.s.people()];
        boolean wet = t.ground.water(x, z) > -900;
        double level = t.level(x, z);
        int y = (int) Math.floor(level + 0.5);
        switch (m) {
            case Town.WALL -> wall(t, p, x, z, y, 0, out);
            // De momento, un suelo en el que no agarra ningun arbol: el jardin se pone al final
            case Town.YARD, Town.GREEN -> {
                if (!wet) out.column(x, z, y, BARE, Math.abs(t.ground.height(x, z) - y) > 2 && hash(x * 3 + 1, z * 5 + 2) % 3 == 0 ? "stone" : "dirt", 10);
            }
            case Town.FIELD -> field(t, tile, x, z, out);
            case Town.PLAZA -> {
                for (int[] q : t.plazas) if (Math.abs(x - q[0]) <= q[2] && Math.abs(z - q[1]) <= q[2]) {
                    int a = Math.abs(x - q[0]), b = Math.abs(z - q[1]), edge = Math.max(a, b);
                    String top = edge == q[2] || edge == q[2] - 6 ? p.stone() : a == b ? p.base() : hash(x, z) < 20 ? p.base() : hash(x, z) < 34 ? "andesite" : p.plaza();
                    out.column(x, z, q[3], top, edge == q[2] ? p.stone() : "dirt", 12);
                    if (edge == q[2] && a == b) {
                        lamp(x, q[3] + 1, z, p, out);
                    }
                    return;
                }
            }
            case Town.HOUSE -> {
                Building b = owner(t, tile, x, z);
                if (b == null) return;
                CityPlan.Lot l = b.lot();
                boolean edge = x == l.x() || z == l.z() || x == l.x() + l.sizeX() - 1 || z == l.z() + l.sizeZ() - 1;
                out.column(x, z, b.y(), b.spec() != null ? paving(t, d, p, Town.LANE, x, z) : p.stone(), edge ? hash(x, z) < 30 ? p.base() : p.stone() : "dirt", 26);
            }
            default -> road(t, d, p, x, z, m, y, level, wet, out);
        }
    }

    private static Building owner(Town t, Town.Tile tile, int x, int z) {
        for (Building b : tile.buildings) if (b.touches(x, z, x, z)) return b;
        for (Building b : t.works) if (b.touches(x, z, x, z)) return b;
        return null;
    }

    private static void lamp(int x, int y, int z, Palette p, Out out) {
        String lamp = Canvas.LIGHTS + "classic_street_lamp[lit=true,part=";
        out.set(x, y, z, lamp + "bottom]|" + p.stoneWall());
        out.set(x, y + 1, z, lamp + "middle]|" + p.fence());
        out.set(x, y + 2, z, lamp + "top]|lantern");
    }

    private static void road(Town t, District d, Palette p, int x, int z, byte m, int y, double level, boolean wet, Out out) {
        int kind = m < 0 ? -m : m;
        boolean major = kind != Town.LANE;
        if (wet) {
            if (!spans(t, x, z, kind == Town.AVENUE ? 110 : major ? 64 : 24)) return;
            // Puente: tablero, pretil y pilares
            int water = t.ground.water(x, z), deck = Math.max(y, water + 2);
            out.set(x, deck, z, major ? p.stone() : p.planks());
            for (int k = 1; k < 7; k++) out.set(x, deck + k, z, "air");
            boolean edge = false;
            for (int[] q : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) edge |= !street(mask(t, x + q[0], z + q[1])) || t.ground.water(x + q[0], z + q[1]) > -900 && !spans(t, x + q[0], z + q[1], kind == Town.AVENUE ? 110 : major ? 64 : 24);
            if (edge) {
                out.set(x, deck + 1, z, major ? p.stoneWall() : p.fence());
                if (Math.floorMod(x + z, 9) == 0) out.set(x, deck + 2, z, "lantern");
            }
            boolean pillar = edge ? Math.floorMod(x + z, 7) < 2 : false;
            if (pillar) for (int k = deck - 1; k > t.ground.height(x, z); k--) out.set(x, k, z, major ? p.base() : p.log());
            else if (major && edge && Math.floorMod(x + z, 7) % 4 == 2) out.set(x, deck - 1, z, p.stone());
            return;
        }
        String top = paving(t, d, p, kind, x, z);
        double f = level - Math.floor(level);
        boolean half = hard(top) && f >= 0.25 && f < 0.75;
        int base = half ? (int) Math.floor(level) : y;
        out.column(x, z, base, top, hash(x, z) % 3 == 0 ? p.base() : "dirt", m < 0 ? 0 : 14);
        if (half) out.set(x, base + 1, z, slab(top));
        if (m < 0) {
            wall(t, p, x, z, y, 6, out);
            return;
        }
        if (major && !half) {
            boolean kerb = false;
            for (int[] q : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                byte o = mask(t, x + q[0], z + q[1]);
                kerb |= o == Town.YARD || o == Town.HOUSE;
            }
            if (kerb && Math.floorMod(x * 5 + z * 3, 23) == 0) lamp(x, base + 1, z, p, out);
        }
    }

    /** Si hay tierra a los dos lados a distancia de puente. */
    private static boolean spans(Town t, int x0, int z0, int most) {
        int x = x0, z = z0;
        // Se mide siempre por el eje de la calle: asi el tablero no sale a trozos
        Town.Tile tile = t.tile(x, z);
        for (int[] q : new int[][] {{1, 0}, {0, 1}}) {
            x = q[0] == 1 ? x0 : axis(x0, tile.x1, tile.x2 + 1);
            z = q[0] == 1 ? axis(z0, tile.z1, tile.z2 + 1) : z0;
            // Solo a lo largo de la calle
            if (!street(mask(t, x + q[0] * 5, z + q[1] * 5)) || !street(mask(t, x - q[0] * 5, z - q[1] * 5))) continue;
            int a = bank(t, x, z, q[0], q[1]), b = bank(t, x, z, -q[0], -q[1]);
            if (a > 0 && b > 0 && a + b < most) return true;
        }
        return false;
    }

    private static int axis(int v, int a, int b) { return Math.abs(v - a) <= 6 ? a : Math.abs(v - b) <= 6 ? b : v; }

    private static int bank(Town t, int x, int z, int dx, int dz) {
        for (int k = 1; k < 108; k++) if (t.ground.water(x + dx * k, z + dz * k) < -900) return k;
        return -1;
    }

    private static final String BARE = "packed_mud";

    /** La segunda pasada, cuando la vegetacion del mundo ya ha crecido: jardines, huertos y patios. */
    public static void garden(Town t, int x0, int z0, Out out) {
        if (x0 > t.x + t.radius + 60 || x0 + 15 < t.x - t.radius - 60 || z0 > t.z + t.radius + 60 || z0 + 15 < t.z - t.radius - 60) return;
        for (int x = x0; x <= x0 + 15; x++) for (int z = z0; z <= z0 + 15; z++) {
            if (Math.abs(x - t.x) > t.radius + 40 || Math.abs(z - t.z) > t.radius + 40) continue;
            Town.Tile tile = t.tile(x, z);
            byte m = tile.at(x, z);
            if (m != Town.YARD && m != Town.GREEN || t.ground.busy(x, z) || t.ground.water(x, z) > -900) continue;
            District d = tile.district;
            yard(t, d, t.palettes[d.community >= 0 ? d.community : t.s.people()], x, z, (int) Math.floor(t.level(x, z) + 0.5), m == Town.GREEN, out);
        }
    }

    private static void yard(Town t, District d, Palette p, int x, int z, int y, boolean green, Out out) {
        int h = hash(x * 3 + 1, z * 5 + 2), rank = d.rank();
        String top = rank == 0 && !green ? h < 45 ? "coarse_dirt" : h < 60 ? "gravel" : "grass_block" : t.s.setting == 1 && h < 60 ? "sand" : "grass_block";
        out.set(x, y, z, top);
        if (!top.equals("grass_block")) {
            if (rank == 0 && h == 7) out.set(x, y + 1, z, "barrel[facing=up]");
            if (rank == 0 && h == 11) out.set(x, y + 1, z, "hay_block");
            return;
        }
        if (green) {
            if (h < 14) out.set(x, y + 1, z, "grass");
            else if (h == 50 && z % 3 == 0) tree(p, x, y + 1, z, out);
            return;
        }
        // Huertos en los patios humildes, jardines en los de quien puede
        if (rank == 1 && Dice.roll(t.seed, x >> 3, z >> 3, 90) < 0.3) {
            if (Math.floorMod(x, 4) == 0) return;
            out.set(x, y, z, "farmland[moisture=7]");
            out.set(x, y + 1, z, new String[] {"carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]", "wheat[age=7]"}[Math.floorMod((x >> 3) + (z >> 3), 4)]);
        } else if (h < 9) out.set(x, y + 1, z, Canvas.FENCES + wood(p) + "_hedge|" + p.leaves() + "[persistent=true]");
        else if (h < 40) out.set(x, y + 1, z, new String[] {"grass", "grass", "poppy", "dandelion", "oxeye_daisy", "cornflower", "fern", "azure_bluet"}[h % 8]);
        else if (h == 50) tree(p, x, y + 1, z, out);
    }

    private static String wood(Palette p) { return p.door().replace("_door", ""); }

    private static void tree(Palette p, int x, int y, int z, Out out) {
        String log = p.leaves().replace("flowering_azalea_leaves", "oak_leaves").replace("_leaves", "_log[axis=y]");
        for (int k = 0; k < 5; k++) out.set(x, y + k, z, log);
        for (int dy = 3; dy < 7; dy++) {
            int r = dy < 5 ? 2 : 1;
            for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
                if (Math.abs(a) == r && Math.abs(b) == r && (dy + a + b) % 2 == 0 || a == 0 && b == 0 && dy < 5) continue;
                // Solo dentro del chunk: lo que se sale lo recorta quien escribe
                out.set(x + a, y + dy, z + b, p.leaves() + "[persistent=true]");
            }
        }
    }

    // ---------- Campos ----------

    private static void field(Town t, Town.Tile tile, int x, int z, Out out) {
        if (t.ground.water(x, z) > -900) return;
        int y = t.ground.height(x, z);
        int e = t.ground.height(x + 1, z), w = t.ground.height(x - 1, z), s = t.ground.height(x, z + 1), n = t.ground.height(x, z - 1);
        if (Math.max(Math.max(e, w), Math.max(s, n)) - Math.min(Math.min(e, w), Math.min(s, n)) > 3) return;
        int u = Math.floorMod(x - tile.x1 - 4, 27), v = Math.floorMod(z - tile.z1 - 4, 21), a = Math.floorDiv(x - tile.x1 - 4, 27), b = Math.floorDiv(z - tile.z1 - 4, 21);
        double kind = Dice.roll(t.seed, tile.x1 + a, tile.z1 + b, 91);
        Palette p = t.palettes[t.s.people()];
        boolean cold = t.s.setting == 2, dry = t.s.setting == 1 || t.s.setting == 6;
        if (kind > 0.86) return;
        if (u == 0 || v == 0) {
            // Linde: senda, muro bajo o valla
            if (kind < 0.35) out.column(x, z, y, "dirt_path", "dirt", 4);
            else if ((u == 13 || v == 10) || (u + v) % 19 == 0) out.column(x, z, y, "dirt_path", "dirt", 4);
            else {
                out.column(x, z, y, "grass_block", "dirt", 4);
                out.set(x, y + 1, z, kind < 0.6 ? Canvas.FENCES + wood(p) + "_picket_fence|" + p.fence() : "cobblestone_wall");
            }
            return;
        }
        if (kind > 0.72) {
            // Prado con pacas y abrevadero
            int h = hash(x, z);
            if (h == 3) out.set(x, y + 1, z, "hay_block");
            else if (h == 5) out.set(x, y + 1, z, "water_cauldron[level=3]");
            return;
        }
        if (kind > 0.6) {
            // Frutales en hilera
            if (u % 6 == 3 && v % 6 == 3) {
                out.column(x, z, y, "grass_block", "dirt", 8);
                tree(p, x, y + 1, z, out);
            }
            return;
        }
        boolean ditch = v == 10 || u == 13;
        if (ditch && e >= y && w >= y && s >= y && n >= y) {
            out.column(x, z, y, "water", "dirt", 3);
            return;
        }
        if (cold) {
            out.column(x, z, y, "grass_block", "dirt", 3);
            if ((u + v) % 2 == 0) out.set(x, y + 1, z, kind < 0.3 ? "sweet_berry_bush[age=3]" : hash(x, z) < 12 ? "pumpkin" : "fern");
            return;
        }
        out.column(x, z, y, "farmland[moisture=7]", "dirt", 3);
        out.set(x, y + 1, z, kind < 0.3 ? "wheat[age=7]" : kind < 0.38 ? "wheat[age=5]" : kind < 0.45 ? "carrots[age=7]" : kind < 0.52 ? "potatoes[age=7]" : dry ? "wheat[age=6]" : "beetroots[age=3]");
    }

    // ---------- Muralla ----------

    private static String stone(Palette p, int x, int y, int z, int base) {
        int h = Math.floorMod(x * 7 + y * 13 + z * 5 + x * z, 29);
        return y < base + 3 ? p.base() : h == 0 ? p.base() : h == 1 ? "cobblestone" : h == 2 && p.stone().equals("stone_bricks") ? "cracked_stone_bricks" : p.stone();
    }

    /** Un pano de muralla. "gap" es lo que deja libre por abajo donde pasa una calle. */
    private static void wall(Town t, Palette p, int x, int z, int y, int gap, Out out) {
        int floor = t.ground.height(x, z), water = t.ground.water(x, z);
        if (water > -900 && water - floor > 14) return;
        double w = t.toWall(x, z);
        int top = (int) Math.round(t.crest(x, z)) + t.wallHeight();
        int from = gap > 0 ? y + gap + 1 : Math.min(floor, y) - 2;
        if (gap == 0) for (int k = y; k > floor; k--) out.set(x, k, z, p.base());
        for (int k = from; k <= top; k++) out.set(x, k, z, stone(p, x, k, z, y));
        if (gap > 0) {
            for (int k = y + 1; k <= y + gap; k++) out.set(x, k, z, "air");
            if (Math.abs(w) < 0.6) out.set(x, y + gap, z, "iron_bars");
        }
        int clear = Math.max(floor, top) + 6;
        for (int k = top + 1; k <= clear; k++) out.set(x, k, z, "air");
        int step = Math.floorMod(x + z, 2);
        if (w > 1.5) {
            out.set(x, top + 1, z, p.stone());
            out.set(x, top + 2, z, step == 0 ? p.stone() : p.stoneWall());
        } else if (w < -1.7) {
            out.set(x, top + 1, z, p.stoneWall());
            if (Math.floorMod(x * 3 + z, 13) == 0) out.set(x, top + 2, z, "lantern");
        } else if (Math.floorMod(x * 5 + z * 3, 211) == 0 && t.districts.get(0).kind != District.Kind.SLUM) out.spawn(x, top + 1, z, "archer:" + Math.floorMod((int) Math.toDegrees(Math.atan2(-(x - t.x), z - t.z)), 360), t, t.district(x, z));
    }

    private static void tower(Town t, int[] q, int x0, int z0, Out out) {
        Palette p = t.palettes[t.s.people()];
        int top = q[2] + 6;
        boolean spire = t.s.wealth >= 6 && t.s.extent >= 1300;
        for (int x = Math.max(x0, q[0] - 7); x <= Math.min(x0 + 15, q[0] + 7); x++) {
            for (int z = Math.max(z0, q[1] - 7); z <= Math.min(z0 + 15, q[1] + 7); z++) {
                double r = Math.hypot(x - q[0], z - q[1]);
                if (r > 6.4) continue;
                byte m = mask(t, x, z);
                if (t.ground.busy(x, z)) continue;
                int floor = t.ground.height(x, z), y = (int) Math.round(t.level(x, z)), from = m == Town.STREET || m == Town.AVENUE || m < 0 ? y + 7 : Math.min(floor, y) - 2;
                if (r <= 5.4) {
                    for (int k = from; k <= top; k++) {
                        boolean shell = r > 4.1;
                        boolean deck = k == q[2] || k == top;
                        boolean way = k > q[2] && k < q[2] + 3 && Math.abs(t.toWall(x, z)) < 1.3;
                        out.set(x, k, z, way ? "air" : shell ? k % 6 == 3 && (x == q[0] || z == q[1]) ? "iron_bars" : stone(p, x, k, z, y) : deck || k < q[2] - 8 ? p.stone() : k > q[2] ? "air" : p.stone());
                    }
                    for (int k = top + 1; k < top + 4; k++) out.set(x, k, z, "air");
                }
                if (r > 4.9) {
                    out.set(x, top, z, p.stone());
                    if (r > 5.4) out.set(x, top - 1, z, p.base());
                    out.set(x, top + 1, z, p.stone());
                    if (Math.floorMod(x + z, 2) == 0) out.set(x, top + 2, z, p.stone());
                }
                if (spire) for (int k = 0; k < 11; k++) {
                    double rr = 5.4 - k * 0.5;
                    if (r <= rr + 0.3 && (r > rr - 0.9 || k == 10)) out.set(x, top + 3 + k, z, p.roof());
                    if (k < 3 && r > 4.9 && r <= 5.5 && Math.floorMod(x * 3 + z, 4) == 0 && k == 0) out.set(x, top + 2, z, p.log() + "[axis=y]");
                }
                if (r < 0.5) {
                    out.set(x, q[2] + 1, z, "air");
                    if (spire) {
                        out.set(x, top + 14, z, "gold_block");
                        out.set(x, top + 15, z, p.color() + "_banner[rotation=8]");
                    } else {
                        out.set(x, top + 1, z, "campfire");
                        out.set(x, top + 2, z, "air");
                    }
                    out.set(x, top - 1, z, "lantern[hanging=true]");
                }
            }
        }
    }

    // ---------- Muelles ----------

    private static void pier(Town t, Town.Pier q, int x0, int z0, Out out) {
        for (int k = -2; k <= q.length(); k++) for (int w = -2; w <= 2; w++) {
            int x = q.x() + q.dx() * k + q.dz() * w, z = q.z() + q.dz() * k + q.dx() * w;
            if (x < x0 || z < z0 || x > x0 + 15 || z > z0 + 15) continue;
            int y = q.level() + 1;
            if (k < 0 && t.ground.height(x, z) >= y) continue;
            out.set(x, y, z, k % 5 == 0 ? "spruce_log[axis=" + (q.dx() != 0 ? "z" : "x") + "]" : "spruce_planks");
            for (int h = 1; h < 4; h++) out.set(x, y + h, z, "air");
            if (Math.abs(w) == 2 && k % 5 == 0) {
                for (int h = y; h > t.ground.height(x, z) && h > y - 24; h--) out.set(x, h, z, "spruce_log[axis=y]");
                out.set(x, y + 1, z, "spruce_fence");
                if (k % 10 == 0) out.set(x, y + 2, z, "lantern");
            }
            int h = hash(x, z);
            if (Math.abs(w) == 1 && k > 2 && h < 9) out.set(x, y + 1, z, h < 5 ? "barrel[facing=up]" : Canvas.FURNITURE + "spruce_crate|spruce_planks");
        }
    }
}
