package com.miejercito.mundo.terreno;

import static com.miejercito.mundo.terreno.Noise.*;

/** Calor y lluvia a nivel del mar, y las comarcas de paisaje propio que salen de ellos. */
final class Climate {
    private final int seed;
    private final double scale;

    Climate(int seed, GeoConfig config) {
        this.seed = seed;
        scale = config.continentScale();
    }

    /** De -1 (helado) a 1 (desierto). */
    double heat(double x, double z) {
        return clamp(2.1 * (0.75 * wave(seed + 61, x, z, 4500 * scale) + 0.25 * wave(seed + 62, x, z, 1150))
                + 0.12 * wave(seed + 63, x, z, 260), -1, 1);
    }

    double rain(double x, double z) {
        return clamp(2.2 * (0.6 * wave(seed + 64, x, z, 2700) + 0.4 * wave(seed + 65, x, z, 850))
                + 0.12 * wave(seed + 66, x, z, 220), -1, 1);
    }

    /** Lo desertico que es un punto, de 0 a 1. */
    static double arid(double heat, double rain) { return smooth(0.24, 0.4, heat) * smooth(0.2, 0.02, rain); }

    /** Desiertos barridos por el viento, con crestas paralelas. */
    double windy(double x, double z, double arid) {
        return arid <= 0 ? 0 : arid * smooth(-0.04, 0.12, wave(seed + 74, x, z, 1500));
    }

    /** Costas calidas de caliza a la vista, donde crecen los dragos. "d" son bloques hasta la costa. */
    double limestone(double x, double z, double heat, double rain, double d) {
        if (d < 8 || d > 1100 || heat < 0.02) return 0;
        return smooth(0.02, 0.14, heat) * smooth(0.78, 0.6, heat) * smooth(0.55, 0.3, rain) * smooth(8, 24, d) * smooth(1100, 700, d)
                * smooth(-0.08, 0.06, wave(seed + 75, x, z, 1300));
    }
}
