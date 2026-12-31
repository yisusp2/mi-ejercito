package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Continents.Macro;

import java.util.Optional;

import static com.miejercito.mundo.terreno.Noise.*;

/**
 * El Abismo Eterno: donde esta cada uno y como es su fondo. Una region ocupa miles de bloques de mar abierto, lejos
 * de los continentes, y su relieve sale de sistemas con forma propia, no de ruido suelto:
 * <ul>
 * <li>un borde que baja en grandes escalones desde el oceano normal;</li>
 * <li>llanuras abisales con sedimento, mesetas y crateres;</li>
 * <li>una red de fosas que sigue los limites de un mosaico, asi que todas acaban uniendose en nudos;</li>
 * <li>cordilleras sobre otro mosaico distinto, canones sinuosos con afluentes, volcanes y campos de columnas.</li>
 * </ul>
 */
final class AbyssLand {
    final GeoConfig.Abyss config;
    private final int seed;
    private final Continents continents;
    private final double cell;
    private final Cache<Optional<Realm>> realms = new Cache<>(1000, this::realm);

    /** Una region: centro, medio largo, medio ancho y orientacion. */
    record Realm(double x, double z, double along, double across, double cos, double sin, int id) {
        /** 0 en el centro, 1 en el borde. */
        double off(double px, double pz) {
            double dx = px - x, dz = pz - z, u = (dx * cos + dz * sin) / along, v = (dz * cos - dx * sin) / across;
            return Math.sqrt(u * u + v * v);
        }
    }

    AbyssLand(GeoConfig config, int seed, Continents continents) {
        this.config = config.abyss();
        this.seed = seed + 47000;
        this.continents = continents;
        cell = 10500 * Math.max(0.6, this.config.size());
    }

    // ---------- Donde ----------

    private Optional<Realm> realm(long key) {
        int i = Cache.x(key), j = Cache.z(key);
        if (rand(seed, i, j, 0) > config.frequency()) return Optional.empty();
        Macro m = new Macro();
        for (int n = 0; n < 30; n++) {
            // Se empieza pidiendo un oceano enorme; si no lo hay, se conforma con uno grande, nunca con una mancha
            double fit = n < 12 ? 1 : n < 22 ? 0.82 : 0.66, size = config.size() * fit;
            double x = (i + 0.12 + 0.76 * rand(seed, i, j, 1 + n * 3)) * cell, z = (j + 0.12 + 0.76 * rand(seed, i, j, 2 + n * 3)) * cell;
            double a = rand(seed, i, j, 3 + n * 3) * Math.PI;
            Realm r = new Realm(x, z, (3700 + 1500 * rand(seed, i, j, 120)) * size, (2500 + 900 * rand(seed, i, j, 121)) * size,
                    Math.cos(a), Math.sin(a), mix(seed, i, j));
            int sea = 0, all = 0;
            for (int p = -4; p <= 4; p++) {
                for (int q = -3; q <= 3; q++) {
                    double u = p / 4.2, v = q / 3.2;
                    if (u * u + v * v > 1) continue;
                    all++;
                    u *= r.along;
                    v *= r.across;
                    continents.mainland(x + u * r.cos - v * r.sin, z + u * r.sin + v * r.cos, m);
                    if (m.open > 900) sea++;
                }
            }
            if (sea >= all * 0.84) return Optional.of(r);
        }
        return Optional.empty();
    }

    /** Lo dentro que esta un punto, de 0 a 1. "open" son los bloques que hay hasta el continente mas cercano. */
    double mask(double x, double z, double open) {
        if (!config.on() || open < 420) return 0;
        double best = 0;
        int ci = floor(x / cell), cj = floor(z / cell);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Realm r = realms.get(i, j).orElse(null);
                if (r == null) continue;
                double off = r.off(x, z);
                if (off > 1.35) continue;
                off *= 1 + 0.22 * wave(seed + 1, x, z, 1900) + 0.10 * wave(seed + 2, x, z, 560) + 0.03 * wave(seed + 3, x, z, 170);
                best = Math.max(best, clamp((1 - off) / 0.42, 0, 1));
            }
        }
        // Nunca se arrima a una costa: ahi manda el oceano de siempre
        return best * smooth(420, 1250, open);
    }

    /** La region mas cercana a un punto. */
    Realm nearest(double x, double z) {
        int ci = floor(x / cell), cj = floor(z / cell);
        Realm best = null;
        for (int ring = 0; ring <= 6; ring++) {
            for (int i = ci - ring; i <= ci + ring; i++) {
                for (int j = cj - ring; j <= cj + ring; j++) {
                    if (Math.max(Math.abs(i - ci), Math.abs(j - cj)) != ring) continue;
                    Realm r = realms.get(i, j).orElse(null);
                    if (r != null && (best == null || Math.hypot(r.x - x, r.z - z) < Math.hypot(best.x - x, best.z - z))) best = r;
                }
            }
            if (best != null && ring > 0) return best;
        }
        return best;
    }

    // ---------- El fondo ----------

    /** Lo que se sabe de un punto del fondo, para elegir materiales y buscar sitios. */
    static final class Seabed {
        /** Lo metido que esta en una fosa, en un canon, en una cordillera, en una meseta y en un volcan, de 0 a 1. */
        double trench, canyon, range, mesa, volcano;
        /** Dentro del crater. */
        boolean crater;
    }

    private static final ThreadLocal<Rock.Joint> JOINT = ThreadLocal.withInitial(Rock.Joint::new);
    private static final ThreadLocal<Seabed> SEABED = ThreadLocal.withInitial(Seabed::new);

    /** Altura (y) del fondo. "above" es la que tendria el oceano normal ahi. */
    double seabed(double x, double z, double in, double above) { return seabed(x, z, in, above, SEABED.get()); }

    double seabed(double x, double z, double in, double above, Seabed bed) {
        bed.trench = bed.canyon = bed.range = bed.mesa = bed.volcano = 0;
        bed.crater = false;
        Rock.Joint j = JOINT.get();
        Rock.joint(seed + 4, x, z, 8.5, j);
        // El borde: cuatro o cinco grandes escalones, cada uno partido en contrafuertes
        double buttress = ridged(seed + 5, x, z, 105, 2) - 0.45;
        double fall = clamp((in - 0.03) / 0.62 + 0.10 * wave(seed + 6, x, z, 760) + 0.035 * buttress + 0.012 * (j.a - 0.5), 0, 1);
        double drop = steps(fall, 4.6, 0.20);
        double plain = level(x, z) + 48 * fbm(seed + 44, x, z, 1150, 3) + 17 * fbm(seed + 8, x, z, 480, 4) + 2.2 * wave(seed + 9, x, z, 58);

        double wx = x + 300 * wave(seed + 10, x, z, 1500) + 85 * wave(seed + 11, x, z, 420), wz = z + 300 * wave(seed + 12, x, z, 1500) + 85 * wave(seed + 13, x, z, 420);
        double h = plain;
        h += mesa(x, z, j, bed);
        h += range(x, z, wx, wz, j, bed);
        h += volcano(x, z, j, bed);
        h = Math.min(h, -34 + 0.12 * (h + 34));                             // ninguna cumbre asoma cerca de la superficie
        h -= canyon(x, z, wx, wz, j, bed);
        h = lerp(drop, above, h);
        h = trench(x, z, wx, wz, in, h, j, buttress, bed);
        h += drop * columns(x, z, bed);
        // Roca viva: las paredes van partidas en bloques
        double rough = drop * (0.35 + 0.65 * Math.max(bed.trench, Math.max(bed.range, bed.canyon)));
        h += rough * (7 * (j.b - 0.5) + 6 * fbm(seed + 14, x, z, 64, 3));
        return Math.max(h, GeoConfig.DEEP_Y + 14 + 5 * wave(seed + 15, x, z, 40));
    }

    /** Altura general de la llanura abisal, sin detalle. */
    double level(double x, double z) { return -config.plain() + 85 * wave(seed + 7, x, z, 3400); }

    /** De 0 a 1 en escalones: una pared (que ocupa "wall" de cada tramo) y un rellano en rampa. */
    private static double steps(double t, double count, double wall) {
        double q = clamp(t, 0, 1) * count, s = Math.floor(q);
        return Math.min(1, (s + 0.74 * smooth(0, wall, q - s) + 0.26 * (q - s)) / count);
    }

    /** Lo que recibe cada limite cercano de un mosaico irregular. */
    private interface Edge {
        /** @param off distancia en bloques al limite, pair su sorteo, fade cuanto manda ahi (los nudos los comparten tres) */
        void at(double off, int pair, double fade);
    }

    /** Recorre los limites entre las celdas mas cercanas. Como son lineas que se juntan de tres en tres, la red es continua. */
    private void edges(int s, double size, double x, double z, double blend, Edge edge) {
        int ci = floor(x / size), cj = floor(z / size);
        double[] d = {1e18, 1e18, 1e18, 1e18};
        int[] k = new int[4];
        for (int i = ci - 2; i <= ci + 2; i++) {
            for (int j = cj - 2; j <= cj + 2; j++) {
                double dx = (i + 0.1 + 0.8 * rand(s, i, j, 0)) * size - x, dz = (j + 0.1 + 0.8 * rand(s, i, j, 1)) * size - z, q = dx * dx + dz * dz;
                int at = 4;
                while (at > 0 && q < d[at - 1]) at--;
                if (at == 4) continue;
                for (int n = 3; n > at; n--) {
                    d[n] = d[n - 1];
                    k[n] = k[n - 1];
                }
                d[at] = q;
                k[at] = (i - ci + 2) * 5 + j - cj + 2;
            }
        }
        double near = Math.sqrt(d[0]);
        for (int a = 0; a < 4; a++) {
            for (int b = a + 1; b < 4; b++) {
                double fade = 1 - smooth(blend * 0.25, blend, Math.sqrt(d[b]) - near);
                if (fade <= 0) continue;
                int ai = ci - 2 + k[a] / 5, aj = cj - 2 + k[a] % 5, bi = ci - 2 + k[b] / 5, bj = cj - 2 + k[b] % 5;
                boolean swap = ai > bi || ai == bi && aj > bj;
                int pair = swap ? mix(mix(s, bi, bj), ai, aj) : mix(mix(s, ai, aj), bi, bj);
                double ax = (ai + 0.1 + 0.8 * rand(s, ai, aj, 0)) * size, az = (aj + 0.1 + 0.8 * rand(s, ai, aj, 1)) * size;
                double bx = (bi + 0.1 + 0.8 * rand(s, bi, bj, 0)) * size, bz = (bj + 0.1 + 0.8 * rand(s, bi, bj, 1)) * size;
                edge.at((d[b] - d[a]) / (2 * Math.hypot(ax - bx, az - bz)), pair, fade);
            }
        }
    }

    /** Las fosas: hendiduras de paredes escalonadas que bajan hasta el fondo del mundo. */
    private double trench(double x, double z, double wx, double wz, double in, double h, Rock.Joint j, double buttress, Seabed bed) {
        double[] out = {h};
        double open = smooth(0.12, 0.42, in), size = 2500 / Math.sqrt(Math.max(0.2, config.trenches()));
        if (open <= 0) return h;
        // Contrafuertes: la pared avanza y retrocede, y los bloques se parten en columnas
        double rib = 46 * buttress + 15 * wave(seed + 16, x, z, 47) + 7 * (j.a - 0.5);
        edges(seed + 17, size, wx, wz, 420, (off, pair, fade) -> {
            double kind = rand(pair, 0, 0, 0);
            if (kind > 0.8) return;
            double strength = (0.62 + 0.38 * rand(pair, 0, 0, 1)) * open;
            double half = (16 + 46 * rand(pair, 0, 0, 2)) * (1 + 0.45 * wave(seed + 18, x, z, 620));
            double wall = (105 + 150 * rand(pair, 0, 0, 3)) * (1 + 0.35 * wave(seed + 19, x, z, 900));
            double d = off + rib;
            if (d >= half + wall) return;
            double t = clamp((d - half) / wall, 0, 1);
            // Mas a plomo abajo que arriba
            double up = steps(Math.pow(t, 0.8), 3.4 + 2.6 * rand(pair, 0, 0, 4), 0.42);
            double bottom = lerp(strength, -config.plain() - 90, -config.deepest()) + 70 * wave(seed + 20, x, z, 1100) + 12 * fbm(seed + 21, x, z, 120, 3);
            double cut = fade * (1 - up) * smooth(0, 0.3, strength);
            double y = lerp(cut, h, Math.min(h, bottom));
            if (y < out[0]) out[0] = y;
            bed.trench = Math.max(bed.trench, cut);
        });
        return out[0];
    }

    /** Canones: gargantas sinuosas que se ramifican, con afluentes mas cortos y menos hondos. */
    private double canyon(double x, double z, double wx, double wz, Rock.Joint j, Seabed bed) {
        double[] out = {0, 9999};
        double qx = wx + 95 * wave(seed + 22, x, z, 330) + 24 * wave(seed + 23, x, z, 110), qz = wz + 95 * wave(seed + 41, x, z, 330) + 24 * wave(seed + 42, x, z, 110);
        double jag = 5 * (j.a - 0.5) + 7 * wave(seed + 43, x, z, 52);
        edges(seed + 24, 1350, qx, qz, 230, (off, pair, fade) -> {
            if (rand(pair, 0, 0, 0) > 0.56) return;
            double half = 5 + 13 * rand(pair, 0, 0, 1), wide = half + 30 + 46 * rand(pair, 0, 0, 2), d = off + jag;
            out[1] = Math.min(out[1], off + 900 * (1 - fade));
            if (d >= wide) return;
            double deep = (80 + 115 * rand(pair, 0, 0, 3)) * (0.8 + 0.4 * wave(seed + 26, x, z, 700));
            out[0] = Math.max(out[0], fade * deep * (1 - steps(clamp((d - half) / (wide - half), 0, 1), 3, 0.4)));
        });
        double side = Math.abs(wave(seed + 27, qx, qz, 560)) * 300 + jag, near = smooth(430, 60, out[1]);
        if (near > 0 && side < 30) out[0] = Math.max(out[0], near * 72 * (1 - steps(clamp((side - 4) / 26, 0, 1), 2, 0.4)));
        bed.canyon = Math.min(1, out[0] / 90);
        return out[0];
    }

    /** Cordilleras sumergidas: cadenas con crestas, espolones y puertos. */
    private double range(double x, double z, double wx, double wz, Rock.Joint j, Seabed bed) {
        double[] out = {0};
        edges(seed + 28, 4300, wx + 1900, wz - 900, 900, (off, pair, fade) -> {
            if (rand(pair, 0, 0, 0) > config.ranges()) return;
            double width = 480 + 420 * rand(pair, 0, 0, 1), e = off / width;
            if (e >= 1) return;
            out[0] = Math.max(out[0], fade * (0.7 + 0.3 * rand(pair, 0, 0, 2)) * (1 - e * e) * Math.sqrt(1 - e * e));
        });
        if (out[0] <= 0) return 0;
        double crest = ridged(seed + 29, wx, wz, 640, 5), tall = config.rangeHeight() * (0.8 + 0.4 * wave(seed + 30, x, z, 1500));
        double pass = lerp(smooth(0.03, 0.16, Math.abs(wave(seed + 31, x, z, 1300))), 0.5, 1);
        bed.range = out[0];
        return out[0] * tall * pass * (0.18 + 1.15 * crest) + 5 * (j.b - 0.5) * out[0];
    }

    /** Mesetas sumergidas, en uno o dos cuerpos. */
    private double mesa(double x, double z, Rock.Joint j, Seabed bed) {
        double n = fbm(seed + 32, x, z, 1900, 3) + 0.018 * (j.a - 0.5) + 0.03 * (ridged(seed + 33, x, z, 120, 2) - 0.4);
        if (n < 0.12) return 0;
        double tall = 80 + 95 * smooth(-0.5, 0.5, wave(seed + 34, x, z, 2100));
        double up = 0.12 * smooth(0.12, 0.17, n) + 0.48 * smooth(0.17, 0.182, n) + 0.40 * smooth(0.25, 0.262, n);
        bed.mesa = up;
        return tall * up + (up > 0.1 ? 3 * (j.b - 0.5) : 0);
    }

    /** Volcanes con crater, y grandes hoyos de hundimiento. */
    void volcano(double x, double z, Seabed bed) {
        bed.volcano = 0;
        bed.crater = false;
        volcano(x, z, JOINT.get(), bed);
    }

    private double volcano(double x, double z, Rock.Joint j, Seabed bed) {
        double size = 1900, best = 0;
        int ci = floor(x / size), cj = floor(z / size), s = seed + 35;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int k = cj - 1; k <= cj + 1; k++) {
                double kind = rand(s, i, k, 0);
                if (kind > 0.62) continue;
                double r = 190 + 260 * rand(s, i, k, 1), dx = x - (i + 0.2 + 0.6 * rand(s, i, k, 2)) * size, dz = z - (k + 0.2 + 0.6 * rand(s, i, k, 3)) * size;
                double d = Math.hypot(dx, dz) / r;
                if (d > 1.3) continue;
                double a = Math.atan2(dz, dx);
                d *= 1 + 0.13 * at(s + 1, Math.cos(a) * 2.6 + i * 7, Math.sin(a) * 2.6 + k * 7) + 0.09 * wave(s + 2, x, z, 110);
                if (d >= 1) continue;
                if (kind < 0.44) {
                    double tall = r * (0.5 + 0.35 * rand(s, i, k, 4)), mouth = 0.13 + 0.09 * rand(s, i, k, 5), t = 1 - d;
                    double up = tall * (0.3 * t + 0.7 * Math.pow(t, 1.7)) * (1 + 0.10 * ridged(s + 3, x, z, 70, 2));
                    double rim = tall * (0.3 * (1 - mouth) + 0.7 * Math.pow(1 - mouth, 1.7));
                    if (d < mouth) {
                        up = rim - (rim * 0.34) * smooth(mouth, mouth * 0.55, d);
                        bed.crater = d < mouth * 0.62;
                    }
                    if (up > best) best = up;
                    bed.volcano = Math.max(bed.volcano, smooth(1, 0.7, d));
                } else {
                    // Crater de impacto o de hundimiento: borde levantado y fondo llano
                    double ring = 34 * smooth(1, 0.78, d) * smooth(0.6, 0.76, d), bowl = 62 * smooth(0.74, 0.5, d);
                    if (best == 0) best = ring - bowl + 2 * (j.b - 0.5);
                }
            }
        }
        return best;
    }

    /** Campos de columnas de roca, como los pilares de un templo hundido. */
    private double columns(double x, double z, Seabed bed) {
        double field = smooth(0.12, 0.34, wave(seed + 36, x, z, 1250)) * (1 - 0.8 * bed.range);
        if (field <= 0) return 0;
        double wx = x + 7 * wave(seed + 37, x, z, 34), wz = z + 7 * wave(seed + 38, x, z, 34), best = 0, size = 74;
        int ci = floor(wx / size), cj = floor(wz / size), s = seed + 39;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (rand(s, i, j, 0) > 0.6) continue;
                double r = 7 + 17 * rand(s, i, j, 1) * rand(s, i, j, 5), tall = r * (3.2 + 5.5 * rand(s, i, j, 2));
                double d = Math.hypot(wx - (i + 0.2 + 0.6 * rand(s, i, j, 3)) * size, wz - (j + 0.2 + 0.6 * rand(s, i, j, 4)) * size) / r;
                if (d >= 1.5) continue;
                best = Math.max(best, tall * (0.14 * smooth(1.5, 1, d) + 0.5 * smooth(1, 0.84, d) + 0.36 * smooth(0.7, 0.5, d)));
            }
        }
        return best * field;
    }
}
