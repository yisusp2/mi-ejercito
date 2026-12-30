package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Continents.Macro;

import static com.miejercito.mundo.terreno.Noise.*;

/** Volcanes de tierra e isla, con su crater de lava, y crateres de impacto. */
final class Volcanoes {
    interface Ground {
        double at(double x, double z, Macro out);
    }

    private static final double SPACING = 2900;

    private final int seed;
    private final Ground ground;
    private final Cache<Cone> cones = new Cache<>(4096, this::cone);

    /** kind: 0 nada, 1 volcan, 2 impacto. "top" es la altura del borde del crater. */
    private record Cone(int kind, double x, double z, double r, double tall, double mouth, double top, boolean lava) {}

    Volcanoes(int seed, Ground ground) {
        this.seed = seed;
        this.ground = ground;
    }

    private Cone cone(long key) {
        int i = Cache.x(key), j = Cache.z(key);
        double x = (i + 0.2 + 0.6 * rand(seed, i, j, 1)) * SPACING, z = (j + 0.2 + 0.6 * rand(seed, i, j, 2)) * SPACING;
        Macro m = new Macro();
        double base = ground.at(x, z, m), roll = rand(seed, i, j, 0);
        // Mas volcanes donde chocan placas y en las islas
        double chance = m.c < 60 ? 0 : 0.09 + 0.3 * m.range + (m.islandRelief > 25 ? 0.4 : 0);
        double size = rand(seed, i, j, 3);
        if (roll < chance && m.mountain < 190) {
            double tall = 70 + 130 * size, r = tall * 2.5;
            // En una isla el cono no puede ser mayor que ella
            if (m.c < r) {
                r = Math.max(110, m.c * 1.15);
                tall = Math.min(tall, r / 2.1);
            }
            double mouth = 13 + tall * 0.16, top = base + tall * Math.pow(1 - mouth / r, 1.55);
            return new Cone(1, x, z, r, tall, mouth, top, rand(seed, i, j, 4) < 0.65);
        }
        if (roll > 0.93 && m.c > 900 && m.mountain < 25) {
            double r = 70 + 170 * size;
            return new Cone(2, x, z, r, 0, r, base, false);
        }
        return new Cone(0, 0, 0, 0, 0, 0, 0, false);
    }

    double cone(double x, double z) {
        double best = 0;
        int ci = floor(x / SPACING), cj = floor(z / SPACING);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Cone v = cones.get(i, j);
                if (v.kind != 1) continue;
                double d = Math.hypot(x - v.x, z - v.z);
                if (d >= v.r) continue;
                double a = Math.atan2(z - v.z, x - v.x);
                // Barrancos que bajan por las laderas
                double gully = 1 + 0.10 * wave(seed + 5, Math.cos(a) * 420, Math.sin(a) * 420, 60) * smooth(v.mouth, v.mouth * 3, d);
                best = Math.max(best, v.tall * Math.pow(1 - d / v.r, 1.55) * gully);
            }
        }
        return best;
    }

    /** Lo que quita (o el borde que pone) un crater. */
    double crater(double x, double z) {
        int ci = floor(x / SPACING), cj = floor(z / SPACING);
        double sum = 0;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Cone v = cones.get(i, j);
                if (v.kind == 0) continue;
                double d = Math.hypot(x - v.x, z - v.z) * (1 + 0.07 * wave(seed + 6, x, z, 26));
                if (v.kind == 1) {
                    if (d < v.mouth) sum -= v.tall * (Math.pow(1 - d / v.r, 1.55) - Math.pow(1 - v.mouth / v.r, 1.55))
                            + v.mouth * 0.95 * smooth(v.mouth, v.mouth * 0.35, d);
                } else if (d < v.r * 1.6) {
                    double t = d / v.r;
                    double rim = v.r * 0.13 * Math.exp(-(t - 1) * (t - 1) * 22) * (1 - smooth(1.3, 1.6, t));
                    sum += rim - v.r * 0.2 * smooth(1.0, 0.55, t) + v.r * 0.07 * smooth(0.18, 0, t);
                }
            }
        }
        return sum;
    }

    double lava(double x, double z) {
        int ci = floor(x / SPACING), cj = floor(z / SPACING);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Cone v = cones.get(i, j);
                if (v.kind == 1 && v.lava && Math.hypot(x - v.x, z - v.z) < v.mouth) return v.top - v.mouth * 0.66;
            }
        }
        return -999;
    }
}
