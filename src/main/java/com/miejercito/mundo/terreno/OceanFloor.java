package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Continents.Macro;

import static com.miejercito.mundo.terreno.Noise.*;

/** El fondo del mar: plataforma, talud, llanura abisal, dorsales, fosas, montes y mesetas submarinos. */
final class OceanFloor {
    private final GeoConfig config;
    private final int seed;

    OceanFloor(GeoConfig config, int seed) {
        this.config = config;
        this.seed = seed;
    }

    /** Bloques bajo el nivel del agua en un punto de mar (m.c negativo). */
    double depth(double x, double z, Macro m) {
        double e = -m.c, abyss = config.oceanDepth();
        double shelf = 380 + 260 * wave(seed + 1, x, z, 2600);
        double deep = smooth(shelf, shelf + 1100, e);
        double depth = 15 * smooth(0, shelf * 0.7, e) + 2.5 * smooth(0, 14, e)
                + (abyss - 17) * deep * (0.86 + 0.3 * fbm(seed + 2, x, z, 3300, 2));
        // Canones que bajan por el talud, y colinas abisales
        double slope = 4 * deep * (1 - deep);
        if (slope > 0) depth += 26 * slope * ridged(seed + 3, x, z, 620, 2);
        depth += (1.5 + 10 * deep) * fbm(seed + 4, x, z, 260, 4) * smooth(0, 90, e) + 3 * deep * wave(seed + 5, x, z, 60);
        double open = smooth(300, 1200, e);
        if (open > 0) {
            // Mesetas submarinas
            depth -= 34 * open * smooth(0.28, 0.4, fbm(seed + 6, x, z, 2700, 2));
            // Dorsal con su valle central
            if (m.rift > 0) {
                depth -= open * (62 * m.rift * (0.6 + 0.6 * ridged(seed + 7, x, z, 500, 3))
                        - 44 * smooth(0.86, 1.0, m.rift));
            }
            depth += open * 125 * m.trench * (0.85 + 0.3 * wave(seed + 8, x, z, 900));
            depth -= mounts(x, z, open);
        }
        // Lagunas someras y claras junto a algunas costas
        double lagoon = smooth(0.08, 0.3, wave(seed + 14, x, z, 1900)) * (1 - smooth(210, 420, e)) * smooth(4, 40, e);
        if (lagoon > 0) depth = lerp(lagoon, depth, Math.min(depth, 5.5 + 5 * wave(seed + 15, x, z, 75)
                + 2 * wave(seed + 16, x, z, 24)));
        // Arrecifes: un anillo casi a flor de agua a cierta distancia de la costa
        double reef = smooth(0.18, 0.42, wave(seed + 9, x, z, 2100));
        if (reef > 0 && e < 190) {
            double ring = smooth(48, 74, e) * (1 - smooth(96, 135, e)) * reef
                    * smooth(-0.32, -0.05, wave(seed + 10, x, z, 95));
            depth = lerp(ring, depth, Math.min(depth, 2.6 + 1.5 * wave(seed + 11, x, z, 22)));
        }
        return clamp(depth, 0.6, GeoConfig.WATER + 172);
    }

    /** Montes y volcanes submarinos; algunos con la cima plana. */
    private double mounts(double x, double z, double open) {
        double best = 0;
        int ci = floor(x / 1900), cj = floor(z / 1900);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (rand(seed + 12, i, j, 0) > 0.5) continue;
                double r = 150 + 430 * rand(seed + 12, i, j, 1), tall = r * (0.13 + 0.12 * rand(seed + 12, i, j, 2));
                double d = Math.hypot(x - (i + 0.2 + 0.6 * rand(seed + 12, i, j, 3)) * 1900,
                        z - (j + 0.2 + 0.6 * rand(seed + 12, i, j, 4)) * 1900);
                d *= 1 + 0.22 * wave(seed + 13, x, z, 170);
                if (d >= r) continue;
                double t = 1 - d / r, up = tall * Math.pow(t, 1.5);
                double style = rand(seed + 12, i, j, 5);
                if (style < 0.35) up = Math.min(up, tall * 0.5);
                else if (style < 0.6 && t > 0.86) up -= tall * 2.2 * (t - 0.86);
                best = Math.max(best, up);
            }
        }
        return best * open;
    }
}
