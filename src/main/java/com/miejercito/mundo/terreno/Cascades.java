package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Geography.Column;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static com.miejercito.mundo.terreno.Noise.*;

/**
 * Las cascadas que no son de un rio: los circos (un anfiteatro de paredes escalonadas con varias cascadas
 * sobre una laguna, al pie de una montana) y los saltos (un hilo de agua que se descuelga por cualquier
 * acantilado, de rellano en rellano).
 */
final class Cascades {
    /** Terreno sin contar esto mismo. */
    interface Ground {
        /** Deja en "out" altura, distancia a la costa, montana y distancia al agua. */
        void at(double x, double z, double[] out);
    }

    static final double CIRQUE = 1500;
    private static final int JUMP = 190;
    private static final double[] LEDGE = {7, 24, 42, 61}, RISER = {31, 26, 29, 22};

    private final int seed;
    private final Geography geo;
    private final Ground ground;
    private final Cache<Optional<Cirque>> cirques = new Cache<>(3000, this::cirque);
    private final Cache<Map<Long, Column>> jumps = new Cache<>(8000, this::jump);

    /** "facing" es hacia donde sube la montana. */
    record Cirque(double x, double z, double r, double facing, int level, double tall, int n, int id) {}

    Cascades(int seed, Geography geo, Ground ground) {
        this.seed = seed + 13000;
        this.geo = geo;
        this.ground = ground;
    }

    // ---------- Circos ----------

    private Optional<Cirque> cirque(long key) {
        int i = Cache.x(key), j = Cache.z(key);
        double[] at = new double[4];
        if (rand(seed, i, j, 60) > 0.7) return Optional.empty();
        for (int n = 0; n < 16; n++) {
            double x = (i + 0.2 + 0.6 * rand(seed, i, j, n * 2)) * CIRQUE, z = (j + 0.2 + 0.6 * rand(seed, i, j, n * 2 + 1)) * CIRQUE;
            ground.at(x, z, at);
            if (at[1] < 260 || at[2] < 38 || at[2] > 200 || at[3] < 95 || geo.nearCity(x, z, 330)) continue;
            double r = 38 + 24 * rand(seed, i, j, 50), low = 1e9, high = -1e9, up = 0, sx = 0, sz = 0;
            boolean wet = false;
            for (int k = 0; k < 12; k++) {
                double a = k * Math.PI / 6;
                ground.at(x + Math.cos(a) * r, z + Math.sin(a) * r, at);
                low = Math.min(low, at[0]);
                high = Math.max(high, at[0]);
                ground.at(x + Math.cos(a) * 130, z + Math.sin(a) * 130, at);
                sx += Math.cos(a) * at[0];
                sz += Math.sin(a) * at[0];
                wet |= at[3] < 20 || at[1] < 60;
                up = Math.max(up, at[0]);
            }
            if (wet || high - low > 46 || up - low < 42) continue;
            return Optional.of(new Cirque(x, z, r, Math.atan2(sz, sx), (int) (low + (high - low) * 0.3) - 1,
                    0.8 + 0.5 * rand(seed, i, j, 51), 4 + (int) (rand(seed, i, j, 52) * 3), mix(seed, i, j)));
        }
        return Optional.empty();
    }

    static final class Cut {
        double ground, water, fall;
        boolean hit;
    }

    /** Altura de la pared (sobre la laguna) a esa distancia del centro. */
    private static double lift(Cirque c, double out) {
        double sum = 0;
        for (int k = 0; k < 4; k++) if (out > LEDGE[k]) sum += RISER[k];
        return Math.floor(sum * c.tall);
    }

    /** Talla el circo que haya en esa columna. Devuelve si la ha tocado. */
    boolean shape(double x, double z, double before, Cut out) {
        int ci = floor(x / CIRQUE), cj = floor(z / CIRQUE);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                double bx = (i + 0.5) * CIRQUE, bz = (j + 0.5) * CIRQUE;
                if (Math.abs(x - bx) > CIRQUE * 0.3 + 310 || Math.abs(z - bz) > CIRQUE * 0.3 + 310) continue;
                Optional<Cirque> found = cirques.get(i, j);
                if (found.isEmpty()) continue;
                Cirque c = found.get();
                double dx = x - c.x, dz = z - c.z, rho = Math.sqrt(dx * dx + dz * dz);
                if (rho > c.r + 235) continue;
                shape(c, x, z, rho, before, out);
                return true;
            }
        }
        return false;
    }

    private static double turn(double a) {
        a %= Math.PI * 2;
        return a > Math.PI ? a - Math.PI * 2 : a < -Math.PI ? a + Math.PI * 2 : a;
    }

    private void shape(Cirque c, double x, double z, double rho, double before, Cut out) {
        out.ground = before;
        out.water = out.fall = -999;
        double theta = turn(Math.atan2(z - c.z, x - c.x) - c.facing);
        double bend = 7 * wave(c.id, x, z, 46);
        double edge = rho * (1 + 0.1 * wave(c.id + 1, x, z, 60)) - c.r + 9 * wave(c.id + 3, x, z, 34);
        if (edge < 0) {
            // La laguna
            out.water = c.level;
            out.ground = c.level - 1 - (3 + c.r * 0.22) * smooth(0, -c.r * 0.6, edge) * (1 + 0.4 * wave(c.id + 2, x, z, 19));
            return;
        }
        // Las cascadas: un canal que baja por los rellanos
        for (int k = 0; k < c.n; k++) {
            double a = -0.95 + 1.9 * (k + 0.5 + 0.5 * (rand(c.id, k, 0, 0) - 0.5)) / c.n;
            double off = theta - a;
            if (Math.abs(off) > 1) continue;
            double side = Math.abs(Math.sin(off) * rho), half = 1.4 + 3.2 * rand(c.id, k, 1, 0) * rand(c.id, k, 2, 0) * 1.6;
            if (side > half + 2.6) continue;
            double from = rho - c.r + 4 * (rand(c.id, k, 3, 0) - 0.5);
            // Unas nacen arriba del todo y otras a media altura
            double head = LEDGE[rand(c.id, k, 4, 0) < 0.6 ? 3 : 2] + 11;
            if (from > head) continue;
            int here = c.level + (int) lift(c, from), over = c.level + (int) lift(c, from + 1.3);
            if (side <= half) {
                out.ground = here - 1.5;
                out.water = here;
                out.fall = over > here ? over : -999;
            } else {
                // Los bordes del canal, siempre por encima del agua
                out.ground = Math.max(Math.max(before, here + 1.5), over + 0.5);
            }
            return;
        }
        Rock.Joint j = JOINT.get();
        Rock.joint(c.id, x, z, 4.4, j);
        double turned = Math.abs(turn(Math.atan2(j.z - c.z, j.x - c.x) - c.facing)) + 0.22 * (j.a - 0.5);
        double wing = 1 - smooth(1.35, 1.95, turned);
        double from = Math.hypot(j.x - c.x, j.z - c.z) - c.r + bend * 0.6 + 7 * (j.a - 0.5);
        double fade = 1 - smooth(100, 232, rho - c.r);
        double wall = c.level + 1.5 + (lift(c, from) + (from > LEDGE[0] ? 3.4 * (j.b - 0.5) : 0)) * fade;
        double g = before;
        if (wing > 0 && fade > 0 && wall > before) g = lerp(from > LEDGE[0] ? Math.min(1, wing * 1.15) : wing, before, wall);
        // La orilla baja: ni tapada por la ladera ni por debajo del agua
        double shore = 1 - smooth(4, 34, rho - c.r);
        if (wing < 1) g = lerp(shore * (1 - wing), g, c.level + 1.5 + Math.max(0, edge) * 0.12);
        if (edge < 6) g = Math.max(g, c.level + 1.2);
        out.ground = g;
    }

    private static final ThreadLocal<Rock.Joint> JOINT = ThreadLocal.withInitial(Rock.Joint::new);

    /** Si hay un circo por ahi. */
    boolean near(double x, double z, double margin) {
        int ci = floor(x / CIRQUE), cj = floor(z / CIRQUE);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Optional<Cirque> c = cirques.get(i, j);
                if (c.isPresent() && Math.hypot(x - c.get().x, z - c.get().z) < c.get().r + margin) return true;
            }
        }
        return false;
    }

    // ---------- Saltos ----------

    /** La columna cambiada por un salto, o la misma. */
    Column jump(int x, int z, Column plain) {
        int ci = Math.floorDiv(x, JUMP), cj = Math.floorDiv(z, JUMP);
        Long key = Cache.key(x, z);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                // El salto no se aleja mas de 60 bloques de su casilla
                if (Math.abs(x - (i + 0.5) * JUMP) > JUMP / 2.0 + 60 || Math.abs(z - (j + 0.5) * JUMP) > JUMP / 2.0 + 60) continue;
                Column c = jumps.get(i, j).get(key);
                if (c != null) return c;
            }
        }
        return plain;
    }

    private static final int[][] WAYS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    private Map<Long, Column> jump(long key) {
        int i = Cache.x(key), j = Cache.z(key), s = seed + 77;
        if (rand(s, i, j, 0) > 0.8) return Map.of();
        for (int n = 0; n < 9; n++) {
            int x = (int) ((i + rand(s, i, j, 1 + n * 2)) * JUMP), z = (int) ((j + rand(s, i, j, 2 + n * 2)) * JUMP);
            Column top = geo.plain(x, z);
            if (top.wet() || top.ground() < GeoConfig.WATER + 22 || top.shore() < 9 || top.fall() > -900) continue;
            int best = 0, way = -1;
            for (int w = 0; w < 8; w++) {
                double len = w % 2 == 0 ? 1 : 0.7071;
                Column c = geo.plain(x + (int) (WAYS[w][0] * 13 * len), z + (int) (WAYS[w][1] * 13 * len));
                if (top.ground() - c.ground() > best) {
                    best = top.ground() - c.ground();
                    way = w;
                }
            }
            if (best < 20 || geo.built(x, z, 40)) continue;
            Map<Long, Column> made = trace(x, z, WAYS[way], rand(s, i, j, 30), best);
            if (made != null) return made;
        }
        return Map.of();
    }

    private Map<Long, Column> trace(int x, int z, int[] way, double size, int drop) {
        boolean diagonal = way[0] != 0 && way[1] != 0;
        int half = size < 0.45 ? 0 : size < 0.85 ? 1 : 2, level = Integer.MAX_VALUE, flat = 0, first = 0;
        Map<Long, Column> made = new HashMap<>();
        for (int s = -2; s < 46; s++) {
            int low = Integer.MAX_VALUE;
            boolean water = false;
            for (int l = -half; l <= half; l++) {
                Column c = geo.plain(x + way[0] * s - way[1] * l, z + way[1] * s + way[0] * l);
                low = Math.min(low, c.ground());
                water |= c.wet();
            }
            int over = level;
            level = Math.min(level, low);
            if (s == -2) {
                first = level;
                over = level;
            }
            if (water) {
                // Cae a un rio, a un lago o al mar
                if (first - level < 18) return null;
                for (int l = -half; l <= half; l++) {
                    int px = x + way[0] * s - way[1] * l, pz = z + way[1] * s + way[0] * l;
                    Column c = geo.plain(px, pz);
                    if (c.wet() && c.fluid() == Geography.WATER && over > c.top()) made.put(Cache.key(px, pz), c.falling(over));
                }
                return made;
            }
            flat = over - level > 2 ? 0 : flat + 1;
            for (int l = -half; l <= half; l++) {
                int px = x + way[0] * s - way[1] * l, pz = z + way[1] * s + way[0] * l;
                put(made, px, pz, level, over);
                // En diagonal quedan esquinas sin cubrir
                if (diagonal) put(made, px + way[0], pz, level, over);
            }
            if (flat > 7) {
                if (first - level < 18) return null;
                return pond(made, x + way[0] * (s - 3), z + way[1] * (s - 3), level, 4 + half * 2 + drop / 14);
            }
        }
        return null;
    }

    private void put(Map<Long, Column> made, int x, int z, int level, int over) {
        Column plain = geo.plain(x, z), old = made.get(Cache.key(x, z));
        if (plain.wet()) return;
        int fall = Math.max(over > level ? over : -999, old == null ? -999 : Math.max(old.fall(), old.top() > level ? old.top() : -999));
        made.put(Cache.key(x, z), plain.pond(Math.min(plain.ground(), level - 1), level, fall));
    }

    /** La poza en la que rompe. */
    private Map<Long, Column> pond(Map<Long, Column> made, int x, int z, int level, int r) {
        int low = level;
        for (int dx = -r - 1; dx <= r + 1; dx++) {
            for (int dz = -r - 1; dz <= r + 1; dz++) {
                if (dx * dx + dz * dz > (r + 1) * (r + 1)) continue;
                Column c = geo.plain(x + dx, z + dz);
                if (c.wet()) return null;
                low = Math.min(low, c.ground());
            }
        }
        if (level - low > 5) return null;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.hypot(dx, dz) * (1 + 0.16 * wave(seed + 3, x + dx, z + dz, 9));
                if (d > r) continue;
                Column c = geo.plain(x + dx, z + dz), old = made.get(Cache.key(x + dx, z + dz));
                // Lo que quede mas alto es la pared: no se toca
                if (c.ground() > low + 3 && old == null) continue;
                int fall = old == null ? -999 : Math.max(old.fall(), old.top() > low ? old.top() : -999);
                made.put(Cache.key(x + dx, z + dz), c.pond(low - 1 - (int) (3.5 * (1 - d / r)), low, fall));
            }
        }
        return made;
    }
}
