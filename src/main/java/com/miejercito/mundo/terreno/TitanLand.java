package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Continents.Macro;

import java.util.Optional;

import static com.miejercito.mundo.terreno.Noise.*;

/**
 * La Cordillera de los Titanes: donde esta cada una y que forma tienen sus montanas. Es una region alargada de
 * miles de bloques, siempre tierra adentro, con cordilleras paralelas unidas por ramales, macizos sueltos en
 * forma de cuerno, mesetas, puertos y valles hondos entre medias.
 */
final class TitanLand {
    private final GeoConfig.Titans config;
    private final int seed;
    private final Continents continents;
    private final double cell;
    private final Cache<Optional<Realm>> realms = new Cache<>(1000, this::realm);

    /** Una region: centro, medio largo, medio ancho y hacia donde se extienden sus cordilleras. */
    record Realm(double x, double z, double along, double across, double cos, double sin, int id) {
        /** 0 en el centro, 1 en el borde. */
        double off(double px, double pz) {
            double dx = px - x, dz = pz - z, u = (dx * cos + dz * sin) / along, v = (dz * cos - dx * sin) / across;
            return Math.sqrt(u * u + v * v);
        }
    }

    TitanLand(GeoConfig config, int seed, Continents continents) {
        this.config = config.titans();
        this.seed = seed + 31000;
        this.continents = continents;
        cell = 8000 * Math.max(0.5, this.config.size());
    }

    private Optional<Realm> realm(long key) {
        int i = Cache.x(key), j = Cache.z(key);
        if (rand(seed, i, j, 0) > config.frequency()) return Optional.empty();
        Macro m = new Macro();
        double size = config.size();
        for (int n = 0; n < 24; n++) {
            // Los primeros intentos piden un sitio enorme; los ultimos se conforman con algo menos
            double fit = n < 12 ? 1 : 0.8;
            double x = (i + 0.2 + 0.6 * rand(seed, i, j, 1 + n * 3)) * cell, z = (j + 0.2 + 0.6 * rand(seed, i, j, 2 + n * 3)) * cell;
            double a = rand(seed, i, j, 3 + n * 3) * Math.PI;
            Realm r = new Realm(x, z, (2500 + 1500 * rand(seed, i, j, 90)) * size * fit, (1500 + 700 * rand(seed, i, j, 91)) * size * fit,
                    Math.cos(a), Math.sin(a), mix(seed, i, j));
            int land = 0, all = 0;
            for (int p = -3; p <= 3; p++) {
                for (int q = -2; q <= 2; q++) {
                    double u = p / 3.4, v = q / 2.6;
                    if (u * u + v * v > 1) continue;
                    all++;
                    u *= r.along;
                    v *= r.across;
                    continents.sample(x + u * r.cos - v * r.sin, z + u * r.sin + v * r.cos, m);
                    if (m.c > 260) land++;
                }
            }
            if (land >= all * 0.8) return Optional.of(r);
        }
        return Optional.empty();
    }

    /** Lo dentro que esta un punto de una cordillera, de 0 a 1. Deja en "m" cual es. */
    double mask(double x, double z, Macro m) {
        m.titan = 0;
        m.realm = null;
        int ci = floor(x / cell), cj = floor(z / cell);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Realm r = realms.get(i, j).orElse(null);
                if (r == null) continue;
                double off = r.off(x, z);
                if (off > 1.35) continue;
                off *= 1 + 0.24 * wave(seed + 1, x, z, 1500) + 0.09 * wave(seed + 2, x, z, 430);
                double in = smooth(1, 0.7, off);
                if (in > m.titan) {
                    m.titan = in;
                    m.realm = r;
                }
            }
        }
        return m.titan;
    }

    /** La region mas cercana a un punto, buscando hasta unas cuantas casillas. */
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

    /** Calcula cordilleras, macizos y valle en un punto de la region; "base" y "detail" los usan. */
    private void survey(double x, double z, Macro m) {
        Realm r = m.realm;
        double wx = x + 270 * wave(seed + 3, x, z, 1700) + 75 * wave(seed + 4, x, z, 430);
        double wz = z + 270 * wave(seed + 5, x, z, 1700) + 75 * wave(seed + 6, x, z, 430);
        double u = wx * r.cos + wz * r.sin, v = wz * r.cos - wx * r.sin, wide = config.width() / Math.sqrt(config.density());
        // Las cordilleras van a lo largo; los ramales, en diagonal, las unen
        double main = 1 - Math.min(1, Math.abs(at(seed + 7, u / (wide * 2.9), v / wide)) * 2.15);
        double spur = 1 - Math.min(1, Math.abs(at(seed + 8, (u * 0.8 + v * 0.6) / (wide * 1.5), (v * 0.8 - u * 0.6) / (wide * 0.8))) * 2.4);
        double ridge = Math.max(main, 0.7 * spur) + 0.12 * Math.min(main, spur);
        // Unas partes son altisimas y otras no; y de vez en cuando se abre un puerto
        double tall = 0.6 + 0.82 * smooth(-0.55, 0.6, wave(seed + 9, x, z, 1900));
        tall *= lerp(smooth(0.02, 0.15, Math.abs(wave(seed + 10, x, z, 1500))), 0.42, 1);
        double chain = config.average() * tall * Math.pow(smooth(0.2, 1, ridge), 1.15);
        double horn = horns(wx, wz);
        m.crown = Math.max(chain, horn) + 0.28 * Math.min(chain, horn);
        m.valley = smooth(0.42, 0.05, ridge) * smooth(110, 20, horn);
    }

    /** Macizos sueltos: piramides de varias aristas, cada una con su altura. */
    private double horns(double x, double z) {
        double size = 1450 / Math.sqrt(config.density()), best = 0;
        int ci = floor(x / size), cj = floor(z / size), s = seed + 11;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (rand(s, i, j, 0) > 0.62) continue;
                double dx = x - (i + 0.15 + 0.7 * rand(s, i, j, 1)) * size, dz = z - (j + 0.15 + 0.7 * rand(s, i, j, 2)) * size;
                double r = 330 + 380 * rand(s, i, j, 3), d = Math.sqrt(dx * dx + dz * dz) / r;
                if (d >= 1.25) continue;
                // De tres a cinco aristas que bajan de la cumbre
                int arms = 3 + (int) (rand(s, i, j, 4) * 2.99);
                double edge = Math.cos((Math.atan2(dz, dx) + rand(s, i, j, 5) * 6.283) * arms);
                double t = 1 - d * (1 - 0.2 * edge * smooth(0, 0.35, d));
                if (t <= 0) continue;
                best = Math.max(best, config.average() * (0.95 + 0.75 * rand(s, i, j, 6)) * (0.35 * t + 0.65 * Math.pow(t, 1.9)));
            }
        }
        return best;
    }

    /** La forma general, la que siguen los rios. */
    double base(double x, double z, Macro m, double sea) {
        survey(x, z, m);
        // Los valles no estan todos a la misma altura: hay cuencas elevadas
        double floor = sea + 34 + 78 * smooth(-0.5, 0.6, wave(seed + 12, x, z, 3300)) + 14 * wave(seed + 13, x, z, 800);
        return Math.max(sea + 5, floor - config.valleys() * m.valley * 0.7) + 0.52 * m.crown;
    }

    /** Lo que se levanta encima: crestas, mesetas y paredes. Devuelve la altura total. */
    double detail(double x, double z, Macro m, Rock.Joint j, double[] canyon) {
        double crown = m.crown, rx = x + 46 * wave(seed + 14, x, z, 210), rz = z + 46 * wave(seed + 15, x, z, 210);
        double crest = ridged(seed + 16, rx, rz, 640, 5), h = m.base;
        h += crown * (0.14 + 0.58 * crest) + Math.min(75, crown * 0.3) * (ridged(seed + 28, rx, rz, 270, 4) - 0.2)
                + Math.min(38, 5 + crown * 0.13) * fbm(seed + 17, rx, rz, 120, 3);
        // Mesetas: la montana cortada a una altura
        double flat = smooth(0.14, 0.24, fbm(seed + 18, x, z, 2500, 2));
        if (flat > 0) {
            double top = m.base + 95 + 75 * smooth(-0.4, 0.4, wave(seed + 19, x, z, 1300)) - 0.3 * crown;
            double lift = smooth(-0.1, -0.075, fbm(seed + 20, x, z, 950, 3) + (j.a - 0.5) * 0.02);
            double mesa = lerp(lift, h, Math.max(h * 0.12 + top * 0.88, m.base)) + 4 * wave(seed + 21, x, z, 60);
            h = lerp(flat * smooth(260, 150, crown), h, mesa);
        }
        // Paredes: a ciertas alturas la ladera se pone vertical, y encima deja una terraza
        double wall = smooth(-0.3, 0.2, wave(seed + 22, x, z, 800)) * smooth(12, 60, h - m.base);
        if (wall > 0) {
            double band = 84 + 30 * wave(seed + 23, x, z, 2100), warp = 16 * wave(seed + 24, x, z, 330), q = (h + warp) / band;
            double t = q - Math.floor(q), sheer = smooth(0.64, 0.76, t) * smooth(1, 0.92, t);
            // Solo la pared va partida en columnas; la terraza queda lisa
            q += sheer * 7 * (j.a - 0.5) / band;
            double step = Math.floor(q);
            t = q - step;
            double stair = t < 0.78 ? 0.42 * t / 0.78 : 0.42 + 0.58 * smooth(0.78, 0.9, t);
            h = lerp(wall * 0.92, h, (step + stair) * band - warp + sheer * 5 * (j.b - 0.5));
        }
        h += 2.2 * wave(seed + 25, x, z, 33) * smooth(0, 40, crown) + 2.6 * wave(seed + 26, x, z, 90);
        // En unas comarcas los rios van por gargantas; en otras, por valles abiertos
        canyon[0] = Math.max(canyon[0], smooth(-0.15, 0.25, wave(seed + 27, x, z, 2300)));
        canyon[1] = Math.max(canyon[1] * (1 - m.titan), 5 * smooth(40, 120, crown));
        double knee = config.highest() - 120;
        return h <= knee ? h : knee + 120 * (1 - Math.exp(-(h - knee) / 120));
    }
}
