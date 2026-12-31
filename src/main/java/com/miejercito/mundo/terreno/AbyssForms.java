package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Caverns.Result;
import com.miejercito.mundo.terreno.Geography.ChunkGeo;
import com.miejercito.mundo.terreno.Geography.Column;

import java.util.Optional;

import static com.miejercito.mundo.terreno.Caverns.*;
import static com.miejercito.mundo.terreno.Noise.*;

/**
 * Lo que en el Abismo no cabe en un mapa de alturas: cornisas y extraplomos en las paredes, cavernas y tuneles
 * inundados, y arcos y puentes de roca. Todo esta bajo el agua, asi que las cuevas pueden abrirse donde quieran.
 */
final class AbyssForms {
    private static final double SPAN = 430;
    /** Lo mas que una cornisa sube o baja la pared en una columna. */
    private static final int REACH = 46;

    private final int seed;
    private final Geography geo;
    private final double caverns;
    private final Cache<Optional<Arch>> arches = new Cache<>(3000, this::arch);

    AbyssForms(int seed, GeoConfig config, Geography geo) {
        this.seed = seed + 53000;
        this.geo = geo;
        caverns = config.abyss().caverns();
    }

    /** Lo dentro que esta del Abismo el chunk, mirando sus cuatro esquinas y el centro; 0 si no lo toca. */
    static boolean touches(ChunkGeo chunk) {
        for (int i = 0; i < 16; i++) if (chunk.climate[i * Geography.FIELDS + Geography.ABYSS] > 0.02) return true;
        return false;
    }

    static double inside(ChunkGeo chunk, int lx, int lz) {
        return chunk.climate[((lx >> 2) * 4 + (lz >> 2)) * Geography.FIELDS + Geography.ABYSS];
    }

    /** Hasta que altura puede haber algo por encima del fondo. */
    int top(ChunkGeo chunk) {
        if (!touches(chunk)) return GeoConfig.DEEP_Y;
        int high = GeoConfig.DEEP_Y;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) high = Math.max(high, chunk.at(x, z).ground());
        double top = high + REACH;
        int ci = floor((chunk.x * 16 + 8) / SPAN), cj = floor((chunk.z * 16 + 8) / SPAN);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Arch arch = arches.get(i, j).orElse(null);
                if (arch != null) top = Math.max(top, arch.limbs.top + 2);
            }
        }
        return (int) Math.min(GeoConfig.WATER - 4, top);
    }

    void apply(ChunkGeo chunk, Result out) {
        if (!touches(chunk)) return;
        int x0 = chunk.x * 16, z0 = chunk.z * 16;
        Forms.Edit edit = new Forms.Edit(out, x0, z0);
        Field field = new Field(x0, z0, out.bottom, out.height);
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                double in = inside(chunk, lx, lz);
                if (in <= 0.05) continue;
                Column c = chunk.at(lx, lz);
                if (!c.wet()) continue;
                int x = x0 + lx, z = z0 + lz, ground = c.ground();
                double slope = Math.min(7, slope(chunk, lx, lz));
                caves(out, field, x, z, lx, lz, ground, slope, in);
                if (slope > 1.1) ledges(edit, chunk, x, z, lx, lz, ground, slope * smooth(0.05, 0.12, in));
            }
        }
        int ci = floor((x0 + 8) / SPAN), cj = floor((z0 + 8) / SPAN);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) arches.get(i, j).ifPresent(a -> a.limbs.write(edit, chunk));
        }
    }

    /** Pendiente de la pared, en bloques de altura por bloque de avance. */
    private static double slope(ChunkGeo chunk, int lx, int lz) {
        double sx = chunk.at(lx + 1, lz).ground() - chunk.at(lx - 1, lz).ground(), sz = chunk.at(lx, lz + 1).ground() - chunk.at(lx, lz - 1).ground();
        return Math.sqrt(sx * sx + sz * sz) / 2;
    }

    // ---------- Cornisas ----------

    /**
     * La pared avanza y retrocede con la altura, por estratos: donde sobresale queda una cornisa con hueco debajo.
     * Mover una pared de pendiente s un bloque hacia fuera equivale a subirla s bloques, y asi se calcula.
     */
    private void ledges(Forms.Edit edit, ChunkGeo chunk, int x, int z, int lx, int lz, int ground, double slope) {
        // Solo cuenta lo que tiene pared detras: en un canto o un pilar suelto la cornisa quedaria flotando
        double gx = chunk.at(lx + 1, lz).ground() - chunk.at(lx - 1, lz).ground(), gz = chunk.at(lx, lz + 1).ground() - chunk.at(lx, lz - 1).ground();
        double len = Math.max(1e-6, Math.sqrt(gx * gx + gz * gz));
        int behind = geo.seabed(x + gx / len * 4, z + gz / len * 4), wall = Math.max(behind, geo.seabed(x + gx / len * 8, z + gz / len * 8));
        slope = Math.min(slope, (wall - ground) / 5.0) * smooth(1, 3.5, behind - ground);
        if (slope < 0.8) return;
        double push = 4.6 + 5.0 * smooth(-0.5, 0.5, wave(seed + 1, x, z, 340)), reach = Math.min(REACH, slope * push * 1.1);
        if (reach < 3) return;
        double tilt = 9 * wave(seed + 2, x, z, 260) + 0.10 * x * wave(seed + 3, x, z, 2400);
        for (int y = Math.min(wall - 1, ground + (int) reach); y > ground - reach; y--) {
            double layer = at3(seed + 4, x / 52.0, (y + tilt) / 12.0, z / 52.0) * 1.9 + 0.5 * at3(seed + 5, x / 13.0, y / 6.0, z / 13.0);
            boolean rock = y <= ground + clamp(layer, -1, 1) * slope * push;
            if (y > ground) {
                if (rock) edit.set(lx, y, lz, SOLID);
            } else if (!rock) edit.set(lx, y, lz, WATER);
        }
    }

    // ---------- Cavernas ----------

    private void caves(Result out, Field f, int x, int z, int lx, int lz, int ground, double slope, double in) {
        if (caverns <= 0 || in < 0.1) return;
        double mouth = smooth(0.12, 0.34, wave(seed + 10, x, z, 170));
        // En las paredes las cuevas dan al mar; bajo la llanura solo hay bocas aqui y alla
        int roof = ground - (int) lerp(mouth, slope > 1.6 ? 7 : 10, -1), low = GeoConfig.DEEP_Y + 9;
        double rich = (0.45 + 0.75 * smooth(-0.4, 0.5, wave(seed + 11, x, z, 900))) * caverns * smooth(0.1, 0.2, in);
        // Una planta de grandes salas a unas decenas de bloques bajo el fondo
        double open = wave(seed + 12, x, z, 760) + 0.35 * wave(seed + 13, x, z, 210) - 0.30 / Math.max(0.2, caverns), hallLow = 0, hallHigh = -1;
        if (open > 0) {
            double tall = 74 * Math.sqrt(smooth(0, 0.35, open)), middle = f.level(lx, lz) - 78 - 46 * wave(seed + 14, x, z, 640);
            hallLow = middle - tall * (0.5 - 0.42 * ridged(seed + 15, x, z, 150, 3));
            hallHigh = middle + tall * (0.5 + 0.22 * wave(seed + 16, x, z, 120));
            double pillar = pillar(x, z);
            if (pillar < 1.7) {
                // Pilares de cintura estrecha
                double k = Math.max(0, pillar - 0.8) * 0.5;
                double mid = (hallLow + hallHigh) / 2, half = (hallHigh - hallLow) / 2 * Math.sqrt(clamp(k / 0.45, 0, 1));
                hallLow = mid - half;
                hallHigh = mid + half;
            }
        }
        int base = (lx * 16 + lz) * out.height - out.bottom;
        f.column(lx, lz);
        for (int y = low; y <= roof; y++) {
            boolean hollow = y > hallLow && y < hallHigh || f.hollow(y, rich);
            if (hollow) out.blocks[base + y] = WATER;
        }
    }

    private double pillar(int x, int z) {
        double best = 99, size = 58;
        int ci = floor(x / size), cj = floor(z / size), s = seed + 17;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                double r = 3 + 8 * rand(s, i, j, 0) * rand(s, i, j, 1);
                best = Math.min(best, Math.hypot(x - (i + 0.2 + 0.6 * rand(s, i, j, 2)) * size, z - (j + 0.2 + 0.6 * rand(s, i, j, 3)) * size) / r);
            }
        }
        return best * (1 + 0.25 * wave(s + 1, x, z, 7));
    }

    /** Los ruidos de las cuevas, medidos cada 4x8x4 bloques e interpolados. Depende solo del sitio, no del chunk. */
    private final class Field {
        private static final int N = 5, KINDS = 6;
        final int bottom, ny;
        final double[] v, line;
        final double[] levels = new double[N * N];

        Field(int x0, int z0, int bottom, int height) {
            this.bottom = bottom;
            ny = height / 8 + 2;
            v = new double[N * N * ny * KINDS];
            line = new double[ny * KINDS];
            for (int i = 0; i < N; i++) {
                for (int j = 0; j < N; j++) {
                    double x = x0 + i * 4, z = z0 + j * 4;
                    levels[i * N + j] = geo.abyssPlain(x, z);
                    for (int k = 0; k < ny; k++) {
                        double y = bottom + k * 8;
                        int at = ((i * N + j) * ny + k) * KINDS;
                        // Tuneles: donde se cruzan dos superficies
                        v[at] = at3(seed + 20, x / 92, y / 66, z / 92);
                        v[at + 1] = at3(seed + 21, x / 92, y / 66, z / 92);
                        v[at + 2] = at3(seed + 22, x / 190, y / 40, z / 190);
                        v[at + 3] = at3(seed + 23, x / 150, y / 110, z / 150);
                        // Camaras, y simas verticales
                        v[at + 4] = at3(seed + 24, x / 118, y / 70, z / 118);
                        v[at + 5] = at3(seed + 25, x / 44, y / 330, z / 44);
                    }
                }
            }
        }

        double level(int lx, int lz) {
            int i = lx >> 2, j = lz >> 2;
            double u = (lx & 3) / 4.0, w = (lz & 3) / 4.0;
            return lerp(w, lerp(u, levels[i * N + j], levels[(i + 1) * N + j]), lerp(u, levels[i * N + j + 1], levels[(i + 1) * N + j + 1]));
        }

        void column(int lx, int lz) {
            int i = lx >> 2, j = lz >> 2, one = ny * KINDS, p = (i * N + j) * one, q = ((i + 1) * N + j) * one;
            double u = (lx & 3) / 4.0, w = (lz & 3) / 4.0;
            for (int k = 0; k < line.length; k++) {
                double near = v[p + k] + (v[q + k] - v[p + k]) * u, far = v[p + one + k] + (v[q + one + k] - v[p + one + k]) * u;
                line[k] = near + (far - near) * w;
            }
        }

        boolean hollow(int y, double rich) {
            int dy = y - bottom, k = (dy >> 3) * KINDS;
            double t = (dy & 7) / 8.0;
            double a = line[k] + (line[k + 6] - line[k]) * t, b = line[k + 1] + (line[k + 7] - line[k + 1]) * t;
            if (a * a + b * b < 0.0095 * rich) return true;
            double c = line[k + 2] + (line[k + 8] - line[k + 2]) * t, d = line[k + 3] + (line[k + 9] - line[k + 3]) * t;
            if (c * c + d * d < 0.0062 * rich) return true;
            double e = line[k + 4] + (line[k + 10] - line[k + 4]) * t;
            if (e > 0.60 - 0.13 * rich) return true;
            return line[k + 5] + (line[k + 11] - line[k + 5]) * t > 0.70 - 0.08 * rich;
        }
    }

    // ---------- Arcos ----------

    /** Un arco y su punto mas alto. */
    private record Arch(Limbs limbs, double x, double y, double z) {}

    /** Un puente de una pared a otra de una fosa o canon; si no hay, un arco (o varios) sobre la llanura. */
    private Optional<Arch> arch(long key) {
        int i = Cache.x(key), j = Cache.z(key), s = seed + 30;
        double cx = (i + 0.5) * SPAN, cz = (j + 0.5) * SPAN;
        if (geo.abyss(cx, cz) < 0.2 || rand(s, i, j, 0) > 0.72) return Optional.empty();
        Limbs limbs = new Limbs(mix(s, i, j)).style(4.5, 9);
        limbs.embed = 8;
        for (int n = 0; n < 12; n++) {
            double x = (i + 0.15 + 0.7 * rand(s, i, j, 1 + n * 2)) * SPAN, z = (j + 0.15 + 0.7 * rand(s, i, j, 2 + n * 2)) * SPAN, a = rand(s, i, j, 40 + n) * Math.PI;
            int low = geo.seabed(x, z);
            for (int turn = 0; turn < 4; turn++, a += Math.PI / 4) {
                double dx = Math.cos(a), dz = Math.sin(a);
                double[] side = new double[2];
                for (int k = 0; k < 2; k++) {
                    double sign = k == 0 ? 1 : -1;
                    for (double d = 12; d <= 96; d += 7) {
                        if (geo.seabed(x + dx * d * sign, z + dz * d * sign) - low < 62) continue;
                        side[k] = d;
                        break;
                    }
                }
                if (side[0] == 0 || side[1] == 0) continue;
                // El tablero entra en las dos paredes, y se comba hacia arriba
                double deck = low + 34 + 24 * rand(s, i, j, 60 + n), span = side[0] + side[1] + 14, x0 = x - dx * (side[1] + 7), z0 = z - dz * (side[1] + 7);
                double r = 5.5 + 5 * rand(s, i, j, 80 + n), px = x0, py = deck, pz = z0;
                int parts = 7;
                for (int k = 1; k <= parts; k++) {
                    double t = k / (double) parts, up = Math.sin(Math.PI * t) * span * 0.13, qx = x0 + dx * span * t, qz = z0 + dz * span * t, qy = deck + up;
                    limbs.add(px, py, pz, r * waist(t - 1.0 / parts), qx, qy, qz, r * waist(t), SOLID);
                    px = qx;
                    py = qy;
                    pz = qz;
                }
                return Optional.of(new Arch(limbs, x0 + dx * span / 2, deck + span * 0.13, z0 + dz * span / 2));
            }
        }
        double x = (i + 0.3 + 0.4 * rand(s, i, j, 100)) * SPAN, z = (j + 0.3 + 0.4 * rand(s, i, j, 101)) * SPAN, a = rand(s, i, j, 102) * Math.PI * 2;
        double[] peak = null;
        int count = 1 + (int) (rand(s, i, j, 103) * 2.6);
        for (int n = 0; n < count; n++) {
            double half = 20 + 30 * rand(s, i, j, 104 + n), tall = half * (0.9 + 0.8 * rand(s, i, j, 108 + n)), dx = Math.cos(a), dz = Math.sin(a), r = 5 + half * 0.13;
            int g0 = geo.seabed(x, z), g1 = geo.seabed(x + dx * half * 2, z + dz * half * 2);
            if (Math.abs(g0 - g1) > 30) break;
            if (peak == null) peak = new double[] {x + dx * half, (g0 + g1) / 2.0 - 6 + tall, z + dz * half};
            double px = x, py = g0 - 6, pz = z;
            int parts = 10;
            for (int k = 1; k <= parts; k++) {
                double t = k / (double) parts, w = Math.PI * t, qx = x + dx * half * (1 - Math.cos(w)), qz = z + dz * half * (1 - Math.cos(w));
                double qy = lerp(t, g0 - 6, g1 - 6) + Math.sin(w) * tall;
                limbs.add(px, py, pz, r * waist(t - 1.0 / parts), qx, qy, qz, r * waist(t), SOLID);
                px = qx;
                py = qy;
                pz = qz;
            }
            x += dx * half * 2;
            z += dz * half * 2;
            a += 1.1 * (rand(s, i, j, 112 + n) - 0.5);
        }
        return peak == null ? Optional.empty() : Optional.of(new Arch(limbs, peak[0], peak[1], peak[2]));
    }

    /** Grueso en los apoyos y mas fino en el centro. */
    private static double waist(double t) { return 1.55 - 0.75 * Math.sin(Math.PI * clamp(t, 0, 1)); }

    /** El arco o puente de esa casilla: {x, y, z} de su parte mas alta, o null. Para buscar sitios que ver. */
    int[] arch(int i, int j) {
        Arch a = arches.get(i, j).orElse(null);
        return a == null ? null : new int[] {(int) a.x, (int) a.y, (int) a.z};
    }

    static int cell(double v) { return floor(v / SPAN); }
}
