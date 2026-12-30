package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Continents.Macro;

import static com.miejercito.mundo.terreno.Noise.*;

/**
 * El relieve. Va en dos partes: "base" es la forma general, la que mandan las aguas (llanuras, macizos,
 * conos, fondo del mar); "detail" es lo que se levanta encima (mesetas, crestas, colinas, acantilados), y
 * por eso los rios lo cortan en canones y desfiladeros en vez de subirlo.
 */
final class Relief {
    private final GeoConfig config;
    private final int seed;
    private final Continents continents;
    private final OceanFloor floor;
    private final Volcanoes volcanoes;

    Relief(GeoConfig config, int seed, Continents continents) {
        this.config = config;
        this.seed = seed + 5000;
        this.continents = continents;
        floor = new OceanFloor(config, seed + 9000);
        volcanoes = new Volcanoes(seed + 9500, this::ground);
    }

    /** Altura general en un punto; deja en "m" todo lo planetario. */
    double base(double x, double z, Macro m) {
        double h = ground(x, z, m);
        m.cone = volcanoes.cone(x, z);
        return m.base = h + m.cone;
    }

    private double ground(double x, double z, Macro m) {
        continents.sample(x, z, m);
        m.mountain = 0;
        double sea = GeoConfig.WATER + 0.5;
        if (m.c <= 0) return sea - floor.depth(x, z, m);
        double d = m.c * 0.6;
        double h = sea + 1.2 * smooth(0, 25, d) + 27 * (1 - Math.exp(-d / 1900));
        // Tierras altas y tierras bajas, y ondulaciones que deciden por donde corre el agua
        double high = smooth(-0.05, 0.75, fbm(seed + 1, x, z, 4300, 2));
        h += 62 * high * smooth(150, 2400, d);
        h += 9 * (0.5 + 0.5 * wave(seed + 2, x, z, 640)) * smooth(20, 420, d);
        // Cordilleras de choque, macizos sueltos e islas montanosas
        double massif = 0.5 * smooth(0.34, 0.8, fbm(seed + 3, x, z, 3900, 2)) * smooth(250, 1500, d);
        double range = Math.max(m.range * (0.75 + 0.45 * wave(seed + 4, x, z, 2700)), massif) * smooth(-30, 520, d);
        double mountain = config.mountainHeight() * range + m.islandRelief;
        m.mountain = mountain;
        if (mountain > 1) {
            double wx = x + 130 * wave(seed + 5, x, z, 600), wz = z + 130 * wave(seed + 6, x, z, 600);
            h += mountain * (0.16 + 0.85 * ridged(seed + 7, wx, wz, 1350, 3));
        }
        // Valles de rift: grandes depresiones alargadas
        if (m.rift > 0) h -= Math.min(h - sea + 9, 62 * m.rift) * smooth(500, 2000, d);
        return h;
    }

    /** Lo que se levanta sobre la forma general. "canyon" (0 a 1) dice si los rios van ahi encajonados. */
    double detail(double x, double z, Macro m, double[] canyon) {
        canyon[0] = 0;
        if (m.c <= 0) return volcanoes.crater(x, z);
        double d = m.c * 0.6, rough = config.roughness(), up = 0;
        // Mesetas de bordes abruptos, en dos escalones
        double plateau = smooth(0.12, 0.3, fbm(seed + 11, x, z, 3100, 2)) * smooth(350, 900, d)
                * (1 - smooth(60, 150, m.mountain));
        if (plateau > 0) {
            double edge = fbm(seed + 12, x, z, 900, 3), tall = 26 + 26 * (0.5 + 0.5 * wave(seed + 13, x, z, 1700));
            double steps = 0.62 * smooth(-0.16, -0.11, edge) + 0.38 * smooth(0.12, 0.17, edge);
            up += plateau * tall * steps;
            canyon[0] = plateau * smooth(-0.3, -0.1, edge);
        }
        // Costas: unas bajan en playa y otras se cortan en acantilado
        double cliff = smooth(0.08, 0.38, fbm(seed + 14, x, z, 1700, 2));
        if (cliff > 0) {
            up += cliff * (12 + 40 * (0.5 + 0.5 * wave(seed + 15, x, z, 900))) * smooth(5, 24, d)
                    * (1 - 0.85 * smooth(150, 1100, d));
        }
        // Colinas; en las llanuras quedan en suaves ondulaciones
        double hilly = smooth(-0.2, 0.5, fbm(seed + 16, x, z, 2300, 2));
        double hills = (8 + 46 * hilly) * smooth(8, 260, d) * (1 - smooth(4, 40, m.cone));
        up += rough * hills * (0.5 + 0.62 * fbm(seed + 17, x, z, 270, 3));
        // Crestas de la alta montana
        if (m.mountain > 4) {
            double wx = x + 38 * wave(seed + 18, x, z, 190), wz = z + 38 * wave(seed + 19, x, z, 190);
            double crest = ridged(seed + 20, wx, wz, 520, 5);
            up += rough * (m.mountain * 1.05 * crest * (0.45 + 0.55 * smooth(20, 150, m.mountain))
                    + Math.min(26, m.mountain * 0.22) * fbm(seed + 27, wx, wz, 120, 3));
        }
        // Torres de roca, como agujas de caliza
        double karst = smooth(0.42, 0.55, fbm(seed + 21, x, z, 2900, 2)) * smooth(60, 300, d)
                * (1 - smooth(40, 120, m.mountain));
        if (karst > 0) up += karst * tower(x, z);
        up += rough * (2.6 + 3 * hilly) * wave(seed + 26, x, z, 88) * smooth(8, 120, d);
        up += rough * (1.1 + m.mountain * 0.012) * wave(seed + 22, x, z, 31);
        return up + volcanoes.crater(x, z);
    }

    private double tower(double x, double z) {
        double wx = x + 9 * wave(seed + 23, x, z, 40), wz = z + 9 * wave(seed + 24, x, z, 40), best = 0;
        int ci = floor(wx / 90), cj = floor(wz / 90);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                double r = 13 + 20 * rand(seed + 25, i, j, 0), tall = 22 + 58 * rand(seed + 25, i, j, 1);
                if (rand(seed + 25, i, j, 4) < 0.25) continue;
                double d = Math.hypot(wx - (i + 0.2 + 0.6 * rand(seed + 25, i, j, 2)) * 90,
                        wz - (j + 0.2 + 0.6 * rand(seed + 25, i, j, 3)) * 90);
                best = Math.max(best, tall * smooth(r, r * 0.62, d));
            }
        }
        return best;
    }

    /** Nivel de la lava de un crater en ese punto, o -999. */
    double lava(double x, double z) { return volcanoes.lava(x, z); }

    /** Nada pasa del techo del mundo: las cumbres se comprimen antes de llegar. */
    static double limit(double h) {
        double knee = GeoConfig.TOP - 90;
        return h <= knee ? h : knee + 90 * (1 - Math.exp(-(h - knee) / 90));
    }
}
