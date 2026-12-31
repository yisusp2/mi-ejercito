package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Geography.ChunkGeo;
import com.miejercito.mundo.terreno.Geography.Column;

import java.util.ArrayList;
import java.util.List;

import static com.miejercito.mundo.terreno.Noise.*;

/**
 * El mundo subterraneo. Dos cosas a la vez:
 * <ul>
 * <li>Grandes salas ("halls"): cuatro familias a profundidades distintas, cada una con su suelo, su techo,
 * sus columnas y, si es honda, su mar. Son paisajes: el suelo tiene llanuras, valles y montanas.</li>
 * <li>Galerias, pasajes y pozos en tres dimensiones que las unen entre si y con la superficie.</li>
 * </ul>
 * La altura media de cada familia sube y baja decenas de bloques, de modo que no son pisos.
 */
public final class Caverns {
    /** Lo que hay en un bloque. ROCK es la piedra normal; el resto de rocas son formaciones. */
    public static final byte ROCK = 0, AIR = 1, WATER = 2, LAVA = 3, TUFF = 4, CALCITE = 5, BASALT = 6, CRYSTAL = 7,
            GLOW = 8, DRIPSTONE = 9, MAGMA = 10, BLACKSTONE = 11, MOSS = 12, SOLID = 13, GRASS = 14, DIRT = 15,
            PLANT = 16, FLOWER = 17, VINE = 18, VINE_LIT = 19, VINE_TIP = 20, COBBLE = 21,
            /** Agua y lava cayendo, y los materiales de las formas grandes. */
            FALL = 22, LAVA_FALL = 23, BONE = 24, BARK = 25, BARK_DARK = 26, LEAF = 27, DRAGON = 28, DRAGON_RED = 29,
            DRAGON_LEAF = 30, EMBER = 31, SANDSTONE = 32,
            /** Huesos de titan: colosal, ancestral y fosilizado. */
            TITAN_BONE = 33, OLD_BONE = 34, FOSSIL_BONE = 35;

    public static final class Result {
        /** Primer bloque del relleno y cuantos hay por columna. Indice (x * 16 + z) * height + y - bottom. */
        public final int bottom, height;
        public final byte[] blocks;
        /** Cascadas: {x, y, z} locales de bloques de agua que tienen que echar a correr. */
        public final List<int[]> springs = new ArrayList<>();
        /** Por columna, el tramo que han cambiado las formas en tres dimensiones (0 y 0 si ninguno). */
        public final short[] from = new short[256], to = new short[256];

        Result(int bottom, int height) {
            this.bottom = bottom;
            this.height = height;
            blocks = new byte[256 * height];
        }

        public byte at(int x, int y, int z) {
            int dy = y - bottom;
            return dy < 0 || dy >= height ? ROCK : blocks[(x * 16 + z) * height + dy];
        }
    }

    /**
     * Una familia de salas.
     *
     * @param middle altura media y vary lo que sube y baja, tall la altura de las salas
     * @param spread tamano horizontal de las redes; rare cuanto escasean
     * @param level  nivel de su mar (o -999), de agua o de lava
     */
    private record Hall(double middle, double vary, double tall, double spread, double rare, int level, byte liquid,
                        double pillars) {}

    private static final Hall[] HALLS = {
            // Nivel 2, intermedio: grandes camaras
            new Hall(-8, 24, 30, 620, 0.17, -999, AIR, 60),
            // Nivel 3, profundo: cavidades enormes con lagos
            new Hall(-80, 26, 62, 1250, 0.10, -106, WATER, 85),
            // Nivel 4, abisal: cavernas colosales con mares interiores
            new Hall(-154, 20, 104, 2400, -0.03, -181, WATER, 120),
            // Nivel 5, regiones primordiales: lava, basalto y agujas
            new Hall(-226, 7, 36, 1500, 0.05, -238, LAVA, 48),
    };

    private final GeoConfig config;
    private final int seed;

    Caverns(GeoConfig config, int seed) {
        this.config = config;
        this.seed = seed + 11000;
    }

    /** El suelo y el techo de cada sala en una columna. */
    private static final class Slice {
        final double[] open = new double[4], floor = new double[4], roof = new double[4], pillar = new double[4],
                roof0 = new double[4], floor0 = new double[4];
        final int[] kind = new int[4];
        boolean[] has = new boolean[4];
    }

    /** @param deep si el chunk toca el Abismo: entonces los bloques van desde el fondo de verdad del mundo */
    Result carve(Geography geo, ChunkGeo chunk, int top, boolean deep) {
        int x0 = chunk.x * 16, z0 = chunk.z * 16, highest = Math.max(GeoConfig.MIN_Y + 16, top);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) highest = Math.max(highest, chunk.at(x, z).ground() + 1);
        int bottom = deep ? GeoConfig.DEEP_Y : GeoConfig.MIN_Y;
        Result out = new Result(bottom, highest - bottom);
        Grid grid = new Grid(x0, z0, GeoConfig.MIN_Y, highest - GeoConfig.MIN_Y);
        double[] shafts = shafts(x0, z0);
        boolean built = geo.built(x0 + 8, z0 + 8, 24);
        Slice s = new Slice();
        for (int x = 0; x < 16; x++) {
            // Cerca del Abismo no hay cuevas secas: la roca es maciza, y mas adentro ya van inundadas
            for (int z = 0; z < 16; z++) if (!deep || AbyssForms.inside(chunk, x, z) <= 0.02) column(out, grid, shafts, s, chunk.at(x, z), x0 + x, z0 + z, x, z, built);
        }
        falls(out, x0, z0);
        return out;
    }

    private void column(Result out, Grid grid, double[] shafts, Slice s, Column c, int x, int z, int lx, int lz,
                        boolean built) {
        int ground = c.ground();
        boolean sea = c.wet() && !c.river();
        // Techo que se respeta bajo la superficie: mucho bajo el agua y las ciudades, nada en las bocas
        double mouth = smooth(0.2, 0.42, wave(seed + 1, x, z, 210));
        double crust = c.wet() || c.shore() < 14 ? 13 : built ? 18 : lerp(mouth, 7, -2);
        halls(s, x, z, ground, sea);
        int base = (lx * 16 + lz) * out.height, low = Math.max(config.deepest(), GeoConfig.MIN_Y + 6);
        double region = smooth(-0.45, 0.5, wave(seed + 2, x, z, 1000));
        double strata = 7 * wave(seed + 3, x, z, 90) + 34 * wave(seed + 4, x, z, 620);
        boolean layered = wave(seed + 5, x, z, 480) > 0.1;
        grid.column(lx, lz);
        for (int y = GeoConfig.MIN_Y; y <= ground; y++) {
            int at = base + y - out.bottom;
            byte block = ROCK;
            boolean open = false, sealed = false;
            if (y >= low) {
                for (int h = 0; h < 4; h++) {
                    Hall hall = HALLS[h];
                    if (s.has[h] && y > s.floor[h] && y < s.roof[h]) {
                        // Columnas: se ensanchan al tocar suelo y techo
                        double t = Math.abs((y - s.floor[h]) / (s.roof[h] - s.floor[h]) * 2 - 1);
                        if (s.pillar[h] < 1 + 1.5 * t * t * t * t) {
                            block = s.kind[h] == 0 ? DRIPSTONE : s.kind[h] == 1 ? CRYSTAL : s.kind[h] == 2 ? CALCITE
                                    : s.kind[h] == 3 ? BASALT : ROCK;
                            if (s.kind[h] == 1 && (mix(seed, x + y * 31, z) & 7) == 0) block = GLOW;
                            sealed = true;
                        } else {
                            open = true;
                            block = hall.level != -999 && y <= hall.level ? hall.liquid : AIR;
                        }
                        break;
                    }
                    // Los mares no se vacian por las galerias: orilla y lecho macizos
                    if (hall.level != -999 && s.open[h] > -0.09 && y <= hall.level + 2 && y > s.floor[h] - 11
                            && y <= Math.max(s.floor[h], hall.level + 2)) sealed = true;
                }
                if (!open && !sealed && y < ground - crust && tunnel(grid, shafts, x, y, z, ground, region)) {
                    block = AIR;
                }
            }
            for (int h = 0; h < 3 && block == ROCK && !open; h++) {
                if (s.open[h] > 0.02 && (y >= s.roof[h] && y < s.roof0[h] || y <= s.floor[h] && y > s.floor0[h])) {
                    block = (mix(seed + 6, floor(x / 26.0), floor(z / 26.0)) >>> 7 & 3) == 0 ? CALCITE : DRIPSTONE;
                }
            }
            if (block == ROCK && y < 24) {
                grid.vein(y);
                block = rock(s, x, y, z, strata, layered, grid.f);
            }
            out.blocks[at] = block;
        }
    }

    private void halls(Slice s, int x, int z, int ground, boolean sea) {
        for (int h = 0; h < 4; h++) {
            Hall hall = HALLS[h];
            int n = seed + 20 + h * 40;
            s.has[h] = false;
            double rare = hall.rare - 0.16 * (config.cavernChance() - 1);
            double open = 0.8 * wave(n, x, z, hall.spread) + 0.3 * wave(n + 1, x, z, hall.spread * 0.3)
                    + 0.05 * wave(n + 2, x, z, 45) - rare;
            s.open[h] = open;
            s.floor[h] = hall.middle;
            s.roof[h] = hall.middle;
            if (open <= -0.09) continue;
            double tall = hall.tall * config.cavernSize() * Math.sqrt(smooth(0, 0.3, open))
                    * (0.78 + 0.6 * wave(n + 3, x, z, 420));
            double middle = hall.middle + hall.vary * wave(n + 4, x, z, hall.spread * 0.6);
            // El suelo es un paisaje: llanuras, crestas y rios excavados
            double ridge = ridged(n + 5, x, z, 230, 3), plain = smooth(-0.2, 0.3, wave(n + 6, x, z, 700));
            double floor = middle - tall * 0.5 + tall * (0.95 * ridge * plain + 0.10 * fbm(n + 7, x, z, 70, 2));
            double stream = Math.abs(wave(n + 8, x, z, 340));
            if (hall.level != -999 && hall.liquid == WATER) {
                floor -= 7 * smooth(0.05, 0.01, stream) * smooth(0, 0.2, open);
            }
            double roof = middle + tall * (0.5 + 0.2 * wave(n + 9, x, z, 260) + 0.08 * wave(n + 13, x, z, 60));
            // Estalactitas del tamano de casas, y sus agujas en el suelo
            s.roof0[h] = roof;
            s.floor0[h] = floor;
            if (h < 3 && open > 0.02) {
                roof -= spikes(n + 14, x, z, 21, 2.2, 6.4, tall * 0.62, 5.2);
                floor += spikes(n + 15, x, z, 17, 1.6, 4.6, tall * 0.34, 3.6);
            }
            // Que no hunda el fondo del mar ni asome a la superficie
            roof = Math.min(roof, ground - (sea ? 16 : 11));
            s.roof0[h] = Math.min(s.roof0[h], ground - (sea ? 16 : 11));
            floor = Math.max(floor, Math.max(config.deepest(), GeoConfig.MIN_Y + 7) + 1);
            s.floor[h] = floor;
            s.roof[h] = roof;
            s.has[h] = open > 0 && roof - floor > 2;
            if (s.has[h]) pillar(s, h, hall, n, x, z);
        }
        // Un mar no puede quedar colgado sobre otra sala
        for (int h = 0; h < 3; h++) {
            for (int below = h + 1; below < 4; below++) {
                if (HALLS[h].level == -999 || s.open[h] <= -0.09 || s.floor[h] > HALLS[h].level + 1) continue;
                s.roof[below] = Math.min(s.roof[below], s.floor[h] - 7);
                if (s.roof[below] - s.floor[below] <= 2) s.has[below] = false;
            }
        }
    }

    /** Lo que asoma ahi una aguja de roca: conos de tamanos distintos repartidos en casillas. */
    private static double spikes(int n, int x, int z, double size, double small, double large, double limit, double slim) {
        double best = 0;
        int ci = floor(x / size), cj = floor(z / size);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                double roll = rand(n, i, j, 0);
                if (roll > 0.72) continue;
                double r = small + (large - small) * rand(n, i, j, 1) * rand(n, i, j, 4) * 1.6;
                double d = Math.hypot(x - (i + rand(n, i, j, 2)) * size, z - (j + rand(n, i, j, 3)) * size) / r;
                if (d < 1) best = Math.max(best, Math.min(limit, r * slim) * Math.pow(1 - d, 1.15));
            }
        }
        return best;
    }

    /** Distancia a la columna natural mas cercana, en radios suyos. */
    private void pillar(Slice s, int h, Hall hall, int n, int x, int z) {
        double best = 99, size = hall.pillars;
        int ci = floor(x / size), cj = floor(z / size);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                double r = size * (0.035 + 0.12 * rand(n + 11, i, j, 0) * rand(n + 11, i, j, 3));
                double d = Math.hypot(x - (i + 0.2 + 0.6 * rand(n + 11, i, j, 1)) * size,
                        z - (j + 0.2 + 0.6 * rand(n + 11, i, j, 2)) * size) / r;
                if (d < best) {
                    best = d;
                    double roll = rand(n + 11, i, j, 4);
                    s.kind[h] = h == 3 ? roll < 0.7 ? 3 : 1 : roll < 0.36 ? 0 : roll < 0.54 ? 1 : roll < 0.66 ? 2 : 4;
                }
            }
        }
        s.pillar[h] = best * (1 + 0.25 * wave(n + 12, x, z, 7));
    }

    // ---------- Galerias ----------

    private boolean tunnel(Grid g, double[] shafts, int x, int y, int z, int ground, double region) {
        double deep = clamp((40 - y) / 240.0, 0, 1);
        g.at(y);
        // Galerias sinuosas, mas anchas cuanto mas hondas
        double wide = (0.0030 + 0.0085 * deep) * (0.35 + region);
        if (g.a * g.a + g.b * g.b < wide) return true;
        // Galerias horizontales largas
        if (g.c * g.c + g.d * g.d < 0.0035 + 0.006 * deep * region) return true;
        // Camaras sueltas
        if (g.e > 0.60 - 0.10 * deep) return true;
        // Pozos y abismos
        for (int i = 0; i < shafts.length; i += 6) {
            if (y < shafts[i + 3] || y > shafts[i + 4]) continue;
            double wobble = 5 * Math.sin(y * 0.045 + shafts[i + 5]), dx = x - shafts[i] - wobble,
                    dz = z - shafts[i + 1] - 5 * Math.cos(y * 0.037 + shafts[i + 5]);
            double r = shafts[i + 2] * (1 + 0.8 * g.c) * smooth(shafts[i + 3], shafts[i + 3] + 10, y);
            if (dx * dx + dz * dz < r * r) return true;
        }
        return false;
    }

    /** Los pozos que alcanzan este chunk: x, z, radio, fondo, boca y giro. */
    private double[] shafts(int x0, int z0) {
        double size = 380;
        List<double[]> found = new ArrayList<>();
        int ci = floor((x0 + 8) / size), cj = floor((z0 + 8) / size), n = seed + 300;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (rand(n, i, j, 0) > 0.6 * config.cavernChance()) continue;
                double x = (i + rand(n, i, j, 1)) * size, z = (j + rand(n, i, j, 2)) * size;
                double r = 4 + 13 * rand(n, i, j, 3) * rand(n, i, j, 3);
                if (Math.abs(x - x0 - 8) > r * 1.8 + 16 || Math.abs(z - z0 - 8) > r * 1.8 + 16) continue;
                double top = rand(n, i, j, 4) < 0.3 ? 999 : 45 - 70 * rand(n, i, j, 5);
                double low = -20 - 200 * rand(n, i, j, 6);
                if (top - low < 30) continue;
                found.add(new double[] {x, z, r, low, top, rand(n, i, j, 7) * 6.28});
            }
        }
        double[] out = new double[found.size() * 6];
        for (int i = 0; i < found.size(); i++) System.arraycopy(found.get(i), 0, out, i * 6, 6);
        return out;
    }

    /** Los ruidos de las galerias, medidos cada 4x8x4 bloques e interpolados. */
    private final class Grid {
        private static final int N = 5, FIELDS = 6;
        final int bottom, ny;
        final double[] v;
        double a, b, c, d, e, f;
        /** Los campos a lo largo de la columna actual. */
        final double[] line;

        Grid(int x0, int z0, int bottom, int height) {
            this.bottom = bottom;
            ny = height / 8 + 2;
            v = new double[N * N * ny * FIELDS];
            line = new double[ny * FIELDS];
            for (int i = 0; i < N; i++) {
                for (int j = 0; j < N; j++) {
                    double x = x0 + i * 4, z = z0 + j * 4;
                    for (int k = 0; k < ny; k++) {
                        double y = bottom + k * 8;
                        int at = ((i * N + j) * ny + k) * FIELDS;
                        v[at] = at3(seed + 201, x / 88, y / 62, z / 88);
                        v[at + 1] = at3(seed + 202, x / 88, y / 62, z / 88);
                        v[at + 2] = at3(seed + 203, x / 170, y / 34, z / 170);
                        v[at + 3] = at3(seed + 204, x / 130, y / 90, z / 130);
                        v[at + 4] = at3(seed + 205, x / 105, y / 60, z / 105);
                        if (y < 40) v[at + 5] = at3(seed + 206, x / 50, y / 38, z / 50);
                    }
                }
            }
        }

        void column(int lx, int lz) {
            int i = lx >> 2, j = lz >> 2;
            double u = (lx & 3) / 4.0, w = (lz & 3) / 4.0;
            int p = (i * N + j) * ny * FIELDS, q = ((i + 1) * N + j) * ny * FIELDS, one = ny * FIELDS;
            for (int k = 0; k < line.length; k++) {
                double near = v[p + k] + (v[q + k] - v[p + k]) * u, far = v[p + one + k] + (v[q + one + k] - v[p + one + k]) * u;
                line[k] = near + (far - near) * w;
            }
        }

        void at(int y) {
            int dy = y - bottom, k = (dy >> 3) * FIELDS;
            double t = (dy & 7) / 8.0;
            a = line[k] + (line[k + 6] - line[k]) * t;
            b = line[k + 1] + (line[k + 7] - line[k + 1]) * t;
            c = line[k + 2] + (line[k + 8] - line[k + 2]) * t;
            d = line[k + 3] + (line[k + 9] - line[k + 3]) * t;
            e = line[k + 4] + (line[k + 10] - line[k + 4]) * t;
        }

        void vein(int y) {
            int dy = y - bottom, k = (dy >> 3) * FIELDS + 5;
            f = line[k] + (line[k + 6] - line[k]) * ((dy & 7) / 8.0);
        }
    }

    // ---------- Rocas ----------

    /** Vetas y capas: la roca cambia con la profundidad y cerca de las grandes salas. */
    private byte rock(Slice s, int x, int y, int z, double strata, boolean layered, double vein) {
        if (y < -200 + strata * 0.4) {
            // Regiones primordiales: basalto y piedra negra, con magma junto a la lava
            if (s.has[3] && y <= s.floor[3] && y > s.floor[3] - 2 && y <= -236 && (mix(seed, x, z) & 3) == 0) return MAGMA;
            return vein > 0.10 ? BASALT : vein < -0.16 ? BLACKSTONE : ROCK;
        }
        for (int h = 1; h < 3; h++) {
            // Musgo en las orillas de los mares subterraneos
            if (s.has[h] && y <= s.floor[h] && y > s.floor[h] - 1.01 && y > HALLS[h].level && y < HALLS[h].level + 9
                    && wave(seed + 402, x, z, 55) > 0.08) return MOSS;
        }
        if (y < 8) {
            if (layered) {
                double band = (y + strata) / 52.0, t = band - Math.floor(band);
                if (t < 0.07) return y < -60 ? CALCITE : TUFF;
            }
            if (y < -10 && vein > 0.38) return TUFF;
        }
        return ROCK;
    }

    /** Cascadas que caen del techo de las grandes salas a sus mares. */
    private void falls(Result out, int x0, int z0) {
        int size = 11, n = seed + 500;
        // Casillas de 11x11 chunks con unas cuantas cascadas juntas
        int cx = x0 >> 4, cz = z0 >> 4;
        if (rand(n, Math.floorDiv(cx, size), Math.floorDiv(cz, size), 0) > 0.6 || rand(n, cx, cz, 1) > 0.10) return;
        int x = 3 + (int) (rand(n, cx, cz, 2) * 10), z = 3 + (int) (rand(n, cx, cz, 3) * 10);
        for (int h = 1; h < 3; h++) {
            int level = HALLS[h].level, y = level + 1;
            if (out.at(x, level, z) != WATER) continue;
            while (y < level + 110 && out.at(x, y, z) == AIR) y++;
            if (y - level < 14 || out.at(x, y, z) == AIR || y - out.bottom >= out.height) continue;
            out.blocks[(x * 16 + z) * out.height + y - out.bottom] = WATER;
            out.springs.add(new int[] {x, y, z});
        }
    }
}
