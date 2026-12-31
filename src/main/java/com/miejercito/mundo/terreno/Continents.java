package com.miejercito.mundo.terreno;

import java.util.ArrayList;
import java.util.List;

import static com.miejercito.mundo.terreno.Noise.*;

/**
 * La escala planetaria: donde hay tierra y donde mar. Da "c", los bloques aproximados hasta la costa
 * (positivo en tierra), y los limites entre placas de los que salen cordilleras, fosas y arcos de islas.
 */
final class Continents {
    private final GeoConfig config;
    private final int seed;
    private final double cell, plate, k;
    /** Masas de tierra que pueden influir en cada cuadro de 1024 bloques. */
    private final Cache<Blob[]> nearby = new Cache<>(4096, this::gather);

    private static final int TILE = 1024;

    final AbyssLand abyss;

    /** Una masa de tierra eliptica; la costa de verdad la dibuja el ruido. kind: 0 continente, 1 mar interior, 2 isla. */
    record Blob(int kind, double x, double z, double r, double stretch, double cos, double sin, double relief,
                boolean fungal, double spire) {
        double inside(double px, double pz) {
            double dx = px - x, dz = pz - z;
            double u = (dx * cos + dz * sin) / stretch, v = (dz * cos - dx * sin) * stretch;
            return r - Math.sqrt(u * u + v * v);
        }
    }

    Continents(GeoConfig config, int seed) {
        this.config = config;
        this.seed = seed;
        k = config.continentScale();
        cell = 12600 * k;
        plate = 8500 * Math.sqrt(k);
        abyss = new AbyssLand(config, seed, this);
    }

    private Blob blob(int kind, double x, double z, double r, double maxStretch, int s, int i, int j, int n,
                      double relief) {
        double angle = rand(s, i, j, n) * Math.PI, stretch = Math.sqrt(1 + (maxStretch - 1) * rand(s, i, j, n + 1));
        return new Blob(kind, x, z, r, stretch, Math.cos(angle), Math.sin(angle), relief,
                kind == 2 && r < 260 && rand(s, i, j, n + 2) < 0.10,
                // Una de cada tres islas medianas es una torre de caliza escalonada
                kind == 2 && r > 75 && r < 330 && rand(s, i, j, n + 2) > 0.66 ? 85 + r * 0.33 : 0);
    }

    /** Todas las masas cuyo efecto alcanza el cuadro. */
    private Blob[] gather(long key) {
        double cx = Cache.x(key) * (double) TILE + TILE / 2.0, cz = Cache.z(key) * (double) TILE + TILE / 2.0;
        List<Blob> found = new ArrayList<>();
        // Continentes, cada uno con dos subcontinentes pegados
        int ci = (int) Math.round(cx / cell), cj = (int) Math.round(cz / cell);
        int s = seed + 11;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                boolean home = i == 0 && j == 0;
                if (!home && rand(s, i, j, 0) > config.continentChance()) continue;
                double wander = home ? 0.12 : 0.27;
                double x = (i + (rand(s, i, j, 1) - 0.5) * 2 * wander) * cell;
                double z = (j + (rand(s, i, j, 2) - 0.5) * 2 * wander) * cell;
                double r = cell * (home ? 0.33 + 0.09 * rand(s, i, j, 3) : 0.21 + 0.21 * rand(s, i, j, 3))
                        * config.continentSize();
                add(found, blob(0, x, z, r, 1.9, s, i, j, 4, 0), cx, cz);
                for (int n = 0; n < 2; n++) {
                    double a = rand(s, i, j, 10 + n) * Math.PI * 2, d = r * (0.75 + 0.45 * rand(s, i, j, 12 + n));
                    add(found, blob(0, x + Math.cos(a) * d, z + Math.sin(a) * d,
                            r * (0.3 + 0.28 * rand(s, i, j, 14 + n)), 2.2, s, i, j, 16 + n * 4, 0), cx, cz);
                }
                // Mares interiores y lagos gigantescos
                for (int n = 0; n < 3; n++) {
                    if (rand(s, i, j, 30 + n) > 0.55) continue;
                    double a = rand(s, i, j, 33 + n) * Math.PI * 2, d = r * (0.25 + 0.5 * rand(s, i, j, 36 + n));
                    add(found, blob(1, x + Math.cos(a) * d, z + Math.sin(a) * d,
                            (420 + 1300 * rand(s, i, j, 39 + n)) * Math.sqrt(k), 2.4, s, i, j, 42 + n * 4, 0), cx, cz);
                }
            }
        }
        islands(found, cx, cz, 3900, 0.55, 1);
        islands(found, cx, cz, 4700, 0.72, 2);
        islands(found, cx, cz, 1700, 0.42, 3);
        return found.toArray(new Blob[0]);
    }

    /** Islas grandes sueltas (1), archipielagos (2) e islotes remotos (3). */
    private void islands(List<Blob> found, double cx, double cz, double spacing, double chance, int layer) {
        int s = seed + 100 * layer, ci = floor(cx / spacing), cj = floor(cz / spacing);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (rand(s, i, j, 0) > chance * config.islandChance()) continue;
                double x = (i + 0.15 + 0.7 * rand(s, i, j, 1)) * spacing, z = (j + 0.15 + 0.7 * rand(s, i, j, 2)) * spacing;
                double size = rand(s, i, j, 3), relief = rand(s, i, j, 4);
                if (layer != 2) {
                    double r = layer == 1 ? 280 + 1250 * size * size : 45 + 190 * size;
                    add(found, blob(2, x, z, r, 2.3, s, i, j, 5, relief), cx, cz);
                    continue;
                }
                // Un archipielago: en cadena o apinado, con islas de tamanos muy distintos
                int n = 6 + (int) (size * 13);
                boolean chain = rand(s, i, j, 8) < 0.5;
                double angle = rand(s, i, j, 9) * Math.PI * 2, bend = (rand(s, i, j, 10) - 0.5) * 2.4;
                double spread = 500 + 1500 * rand(s, i, j, 11);
                for (int m = 0; m < n; m++) {
                    double big = rand(s, i, j, 20 + m), a, d;
                    double px, pz;
                    if (chain) {
                        double t = (m + 0.5) / n * 2 - 1;
                        a = angle + bend * t;
                        px = x + Math.cos(a) * t * spread * 1.3 + (rand(s, i, j, 50 + m) - 0.5) * 260;
                        pz = z + Math.sin(a) * t * spread * 1.3 + (rand(s, i, j, 80 + m) - 0.5) * 260;
                    } else {
                        a = rand(s, i, j, 50 + m) * Math.PI * 2;
                        d = Math.sqrt(rand(s, i, j, 80 + m)) * spread;
                        px = x + Math.cos(a) * d;
                        pz = z + Math.sin(a) * d;
                    }
                    add(found, blob(2, px, pz, 40 + 380 * big * big * big, 1.8, s, i, j, 110 + m * 3,
                            rand(s, i, j, 170 + m)), cx, cz);
                }
            }
        }
    }

    private static void add(List<Blob> found, Blob blob, double cx, double cz) {
        double reach = blob.kind == 2 ? 1100 : blob.kind == 1 ? 1600 : 6500;
        // Cuadro, mas lo que puede desplazar la deformacion de las costas
        if (Math.hypot(cx - blob.x, cz - blob.z) < blob.r * 2.6 + reach + 2600) found.add(blob);
    }

    /** Tierra o mar en un punto, y la tectonica que le toca. */
    void sample(double x, double z, Macro out) { sample(x, z, out, true); }

    /** Lo mismo sin contar islas ni el Abismo: solo hace falta saber a cuanto queda el continente ("open"). */
    void mainland(double x, double z, Macro out) { sample(x, z, out, false); }

    private void sample(double x, double z, Macro out, boolean whole) {
        plates(x, z, out);
        out.spire = 0;
        out.spireTall = 0;
        double wx = x + 1300 * k * fbm(seed + 1, x, z, 7000 * k, 2) + 210 * wave(seed + 2, x, z, 1500);
        double wz = z + 1300 * k * fbm(seed + 3, x, z, 7000 * k, 2) + 210 * wave(seed + 4, x, z, 1500);
        double land = -3400, sea = -9999, isle = -1100, relief = 0, fungal = 0;
        double fine = 150 * wave(seed + 7, x, z, 760) + 72 * wave(seed + 8, x, z, 310) + 27 * wave(seed + 9, x, z, 120)
                + 9 * wave(seed + 10, x, z, 47);
        double rough = Double.NaN;
        for (Blob blob : nearby.get(floor(x / TILE), floor(z / TILE))) {
            double in = blob.inside(wx, wz);
            if (blob.kind == 0) {
                land = Math.max(land, in);
            } else if (blob.kind == 1) {
                sea = Math.max(sea, in);
            } else if (whole && in > -900) {
                if (Double.isNaN(rough)) rough = fbm(seed + 12, x, z, 520, 3);
                double coast = in + rough * Math.min(blob.r * 0.9, 420) + fine * Math.min(0.8, blob.r / 400);
                if (coast > 0) {
                    if (blob.spire > 0) {
                        double t = Math.min(1, coast / (blob.r * 0.85));
                        if (blob.spire * t > out.spireTall * out.spire) {
                            out.spire = t;
                            out.spireTall = blob.spire;
                        }
                    } else relief += blob.relief * Math.min(230, 20 + blob.r * 0.5) * smooth(0, blob.r * 0.95, coast);
                    if (blob.fungal) fungal = 1;
                } else {
                    coast *= 1.7;
                }
                isle = Math.max(isle, coast);
            }
        }
        double broad = 1900 * k * fbm(seed + 5, x, z, 5600 * k, 2) + 900 * wave(seed + 14, x, z, 2500)
                + 430 * wave(seed + 6, x, z, 1250) + fine;
        double c = land + broad;
        if (sea > -1500) c = Math.min(c, -(sea + 0.45 * broad) * 1.2);
        out.open = -c;
        out.abyss = whole ? abyss.mask(x, z, out.open) : 0;
        // Junto al borde, una isla aparta el Abismo en vez de quedar cortada por el
        if (out.abyss > 0 && isle > -420) out.abyss *= 1 - smooth(-420, -120, isle) * (1 - smooth(0.16, 0.36, out.abyss));
        double sunk = smooth(0, 0.12, out.abyss);
        if (sunk > 0) {
            // En el Abismo no hay islas: el fondo se hunde de verdad
            isle = lerp(sunk, isle, Math.min(isle, -1100));
            relief *= 1 - sunk;
            if (isle < 0) out.spire = out.spireTall = 0;
        }
        // Arcos de islas donde una placa se hunde bajo otra
        if (out.range > 0.05 && sunk < 1) {
            double arc = -520 + 1150 * out.range * ridged(seed + 13, x, z, 1500, 2) + fine;
            if (sunk > 0) arc = lerp(sunk, arc, Math.min(arc, -500));
            if (arc > c && arc > isle && arc > 0) relief += smooth(0, 260, Math.min(arc - c, arc)) * 60 * out.range;
            c = Math.max(c, arc > 0 ? arc : arc * 3.2);
        }
        c = Math.max(c, isle);
        out.c = c;
        out.islandRelief = relief;
        out.fungal = fungal > 0;
        out.warpX = wx;
        out.warpZ = wz;
    }

    /**
     * Placas: un mosaico irregular. En unos limites chocan (cordillera en tierra; fosa y arco en el mar), en
     * otros se separan (valle de rift; dorsal en el mar) y en los demas no pasa nada.
     */
    private void plates(double x, double z, Macro out) {
        double px = x + 850 * wave(seed + 21, x, z, 3400) + 190 * wave(seed + 22, x, z, 1000);
        double pz = z + 850 * wave(seed + 23, x, z, 3400) + 190 * wave(seed + 24, x, z, 1000);
        int ci = floor(px / plate), cj = floor(pz / plate), s = seed + 25;
        // Los cuatro centros mas cercanos
        double d0 = 1e18, d1 = 1e18, d2 = 1e18, d3 = 1e18;
        int k0 = 0, k1 = 0, k2 = 0, k3 = 0;
        for (int i = ci - 2; i <= ci + 2; i++) {
            for (int j = cj - 2; j <= cj + 2; j++) {
                double dx = (i + 0.1 + 0.8 * rand(s, i, j, 0)) * plate - px, dz = (j + 0.1 + 0.8 * rand(s, i, j, 1)) * plate - pz;
                double d = dx * dx + dz * dz;
                int key = (i - ci + 2) * 5 + j - cj + 2;
                if (d < d0) {
                    d3 = d2; k3 = k2; d2 = d1; k2 = k1; d1 = d0; k1 = k0; d0 = d; k0 = key;
                } else if (d < d1) {
                    d3 = d2; k3 = k2; d2 = d1; k2 = k1; d1 = d; k1 = key;
                } else if (d < d2) {
                    d3 = d2; k3 = k2; d2 = d; k2 = key;
                } else if (d < d3) {
                    d3 = d; k3 = key;
                }
            }
        }
        double[] d = {d0, d1, d2, d3};
        int[] key = {k0, k1, k2, k3};
        double near = Math.sqrt(d0), range = 0, rift = 0, trench = 0;
        double wide = 1 + 0.45 * wave(seed + 26, x, z, 2300);
        for (int a = 0; a < 4; a++) {
            for (int b = a + 1; b < 4; b++) {
                double fade = 1 - smooth(0, 1700, Math.sqrt(d[b]) - near);
                if (fade <= 0) continue;
                int ai = ci - 2 + key[a] / 5, aj = cj - 2 + key[a] % 5, bi = ci - 2 + key[b] / 5, bj = cj - 2 + key[b] % 5;
                // El mismo sorteo se mire desde la placa que se mire
                boolean swap = ai > bi || ai == bi && aj > bj;
                int pair = swap ? mix(mix(s, bi, bj), ai, aj) : mix(mix(s, ai, aj), bi, bj);
                double kind = rand(pair, 0, 0, 0), strength = 0.55 + 0.45 * rand(pair, 0, 0, 1);
                boolean crash = kind < config.mountainChance(), split = !crash && kind < config.mountainChance() + 0.2;
                if (!crash && !split) continue;
                double ax = (ai + 0.1 + 0.8 * rand(s, ai, aj, 0)) * plate, az = (aj + 0.1 + 0.8 * rand(s, ai, aj, 1)) * plate;
                double bx = (bi + 0.1 + 0.8 * rand(s, bi, bj, 0)) * plate, bz = (bj + 0.1 + 0.8 * rand(s, bi, bj, 1)) * plate;
                double off = (d[b] - d[a]) / (2 * Math.hypot(ax - bx, az - bz)) * (swap ? -1 : 1);
                double width = (crash ? 800 + 900 * rand(pair, 0, 0, 2) : 420 + 350 * rand(pair, 0, 0, 2)) * wide;
                double e = off / width, bell = Math.max(0, 1 - e * e);
                if (crash) {
                    range = Math.max(range, strength * fade * bell * Math.sqrt(bell));
                    double t = (off - width * 1.05) / (330 * wide);
                    trench = Math.max(trench, strength * fade * Math.max(0, 1 - t * t));
                } else {
                    rift = Math.max(rift, strength * fade * bell);
                }
            }
        }
        out.range = range;
        out.rift = rift;
        out.trench = trench;
    }

    /** Lo que se sabe de un punto a gran escala. Se reutiliza para no crear basura. */
    static final class Macro {
        double c, range, rift, trench, islandRelief, warpX, warpZ;
        boolean fungal;
        /** Altura que siguen los rios, sin lo que se anade encima. */
        double base;
        /** Altura de cordillera en ese punto. */
        double mountain;
        /** Altura de cono volcanico. */
        double cone;
        /** Isla de caliza: de 0 en la orilla a 1 en la cima, y su altura. */
        double spire, spireTall;
        /** Cordillera de los Titanes: lo dentro que esta, cual es, lo alta que va alli la montana y lo hondo del valle. */
        double titan, crown, valley;
        TitanLand.Realm realm;
        /** Altura de las cordilleras normales, sin contar la de los Titanes. */
        double alp;
        /** Bloques hasta el continente mas cercano, sin contar islas, y lo dentro que esta del Abismo Eterno. */
        double open, abyss;
    }
}
