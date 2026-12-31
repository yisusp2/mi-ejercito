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
    private final Climate climate;
    private final double windX, windZ;
    final TitanLand titans;
    private final Cache<java.util.Optional<Mesa>> mesas = new Cache<>(2000, this::mesa);

    /** Una montana escalonada de franjas de colores. */
    record Mesa(double x, double z, double r, double tall, int base, int id) {}

    static final double MESA = 1300;

    Relief(GeoConfig config, int seed, Continents continents, Climate climate) {
        this.config = config;
        this.seed = seed + 5000;
        this.continents = continents;
        floor = new OceanFloor(config, seed + 9000);
        volcanoes = new Volcanoes(seed + 9500, this::ground);
        titans = new TitanLand(config, seed, continents);
        this.climate = climate;
        double wind = rand(seed, 5, 9, 1) * Math.PI;
        windX = Math.cos(wind);
        windZ = Math.sin(wind);
    }

    private java.util.Optional<Mesa> mesa(long key) {
        int i = Cache.x(key), j = Cache.z(key), s = seed + 60;
        if (rand(s, i, j, 0) > 0.85) return java.util.Optional.empty();
        Macro m = new Macro();
        for (int n = 0; n < 8; n++) {
            double x = (i + 0.2 + 0.6 * rand(s, i, j, 1 + n * 2)) * MESA, z = (j + 0.2 + 0.6 * rand(s, i, j, 2 + n * 2)) * MESA;
            if (Climate.arid(climate.heat(x, z), climate.rain(x, z)) < 0.5) continue;
            double h = base(x, z, m);
            if (m.c < 420 || m.mountain > 90 || m.cone > 10) continue;
            double tall = 95 + 75 * rand(s, i, j, 30);
            return java.util.Optional.of(new Mesa(x, z, 120 + tall * (0.55 + 0.35 * rand(s, i, j, 31)), tall, (int) h, mix(s, i, j)));
        }
        return java.util.Optional.empty();
    }

    /** La montana de colores que haya ahi, o null. */
    Mesa mesaAt(double x, double z) {
        int ci = floor(x / MESA), cj = floor(z / MESA);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (Math.abs(x - (i + 0.5) * MESA) > MESA * 0.3 + 330 || Math.abs(z - (j + 0.5) * MESA) > MESA * 0.3 + 330) continue;
                Mesa k = mesas.get(i, j).orElse(null);
                if (k != null && Math.hypot(x - k.x, z - k.z) < k.r * 1.25) return k;
            }
        }
        return null;
    }

    /** Si ese punto es ya ladera de la montana. */
    boolean slope(Mesa k, double x, double z) {
        Rock.Joint j = JOINT.get();
        Rock.joint(seed + 30, x, z, 4.6, j);
        return mesa(k, x, z, j) > 5 + 6 * (j.b - 0.5);
    }

    /** Lo que levanta: rellanos cortados en columnas, con barrancos que bajan de la cima. */
    private static double mesa(Mesa k, double x, double z, Rock.Joint j) {
        double dx = j.x - k.x, dz = j.z - k.z, d = Math.sqrt(dx * dx + dz * dz), a = Math.atan2(dz, dx);
        double gully = Math.abs(at(k.id + 1, Math.cos(a) * 3.4 + 9, Math.sin(a) * 3.4)) * 0.34;
        double t = d / k.r * (1 + 0.24 * wave(k.id, x, z, 130)) + (0.17 - gully) * smooth(0.12, 0.5, d / k.r);
        if (t >= 1) return 0;
        double q = Math.pow(1 - t, 1.12) * 13 + (j.a - 0.5) * 0.5, step = Math.floor(q);
        // Cada cuerpo, una pared y un rellano en rampa
        double rise = (step + 0.72 * smooth(0, 0.16, q - step) + 0.28 * smooth(0.16, 1, q - step)) / 13;
        return Math.min(k.tall, k.tall * 1.12 * rise) + 3.2 * (j.b - 0.5);
    }

    /** Altura general en un punto; deja en "m" todo lo planetario. */
    double base(double x, double z, Macro m) {
        double h = ground(x, z, m);
        m.cone = volcanoes.cone(x, z) * (1 - m.titan) * (1 - smooth(0, 0.1, m.abyss));
        return m.base = h + m.cone;
    }

    private double ground(double x, double z, Macro m) {
        continents.sample(x, z, m);
        m.mountain = 0;
        double sea = GeoConfig.WATER + 0.5;
        m.titan = m.crown = m.alp = 0;
        if (m.c <= 0) {
            double bed = sea - floor.depth(x, z, m);
            return m.abyss > 0 ? continents.abyss.seabed(x, z, m.abyss, bed) : bed;
        }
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
        m.alp = mountain;
        double titan = titans.mask(x, z, m) * smooth(10, 260, d);
        m.titan = titan;
        if (titan > 0) {
            h = lerp(titan, h, titans.base(x, z, m, sea));
            m.mountain = Math.max(m.mountain * (1 - titan), 140 * titan);
        }
        return h;
    }

    /** Lo que se levanta sobre la forma general. "canyon" (0 a 1) dice si los rios van ahi encajonados. */
    double detail(double x, double z, Macro m, double[] canyon) {
        double up = m.titan < 1 ? common(x, z, m, canyon) : 0;
        if (m.titan <= 0) return up;
        if (m.titan >= 1) canyon[0] = canyon[1] = 0;
        Rock.Joint j = JOINT.get();
        Rock.joint(seed + 30, x, z, 4.6, j);
        return lerp(m.titan, up, titans.detail(x, z, m, j, canyon) - m.base);
    }

    private double common(double x, double z, Macro m, double[] canyon) {
        canyon[0] = 0;
        // "canyon[1]": cuanto pueden sobresalir aqui las paredes
        canyon[1] = 0;
        if (m.c <= 0) return m.abyss > 0.02 ? 0 : volcanoes.crater(x, z) + (m.c > -95 ? foot(x, z, m) : 0);
        double d = m.c * 0.6, rough = config.roughness(), up = 0;
        Rock.Joint j = JOINT.get();
        Rock.joint(seed + 30, x, z, 4.6, j);
        double heat = climate.heat(x, z), rain = climate.rain(x, z), arid = Climate.arid(heat, rain);
        if (arid > 0) {
            Mesa k = d > 120 ? mesaAt(x, z) : null;
            double rise = k == null ? 0 : mesa(k, x, z, j) * smooth(120, 250, d);
            up += rise;
            if (rise > 1) canyon[0] = 1;
            double windy = climate.windy(x, z, arid) * smooth(60, 200, d) * (1 - smooth(20, 70, m.alp))
                    * (1 - smooth(0, 8, rise));
            if (windy > 0) up += windy * ridges(x, z, j);
        }
        // Caliza desnuda: losas a distinta altura, con grietas entre ellas
        double slabs = climate.limestone(x, z, heat, rain, d);
        if (slabs > 0) {
            double crack = Math.abs(wave(seed + 45, x, z, 26));
            up += slabs * (3.4 * (j.b - 0.5) + 6 * smooth(-0.2, 0.5, wave(seed + 46, j.x, j.z, 48)) - 3 * smooth(0.07, 0.0, crack));
        }
        // Mesetas de bordes abruptos, en dos escalones
        double plateau = smooth(0.12, 0.3, fbm(seed + 11, x, z, 3100, 2)) * smooth(350, 900, d)
                * (1 - smooth(60, 150, m.alp));
        if (plateau > 0) {
            double edge = fbm(seed + 12, x, z, 900, 3) + (j.a - 0.5) * 0.026;
            double tall = 34 + 46 * (0.5 + 0.5 * wave(seed + 13, x, z, 1500));
            double steps = 0.6 * smooth(-0.15, -0.135, edge) + 0.4 * smooth(0.12, 0.135, edge);
            canyon[1] = Math.max(canyon[1], 7 * plateau);
            up += plateau * tall * steps;
            canyon[0] = plateau * smooth(-0.3, -0.1, edge);
        }
        // Costas: unas bajan en playa y otras se cortan en acantilado
        double cliff = smooth(-0.02, 0.2, fbm(seed + 14, x, z, 1500, 2)) * (m.spire > 0 ? 0 : 1);
        if (cliff > 0) {
            // En dos o tres cuerpos, partidos en columnas, con una cala al pie
            double in = d + 9 * (j.a - 0.5) + 7 * wave(seed + 31, x, z, 70);
            double tall = 20 + 62 * smooth(-0.6, 0.6, wave(seed + 15, x, z, 800));
            double steps = 0.5 * smooth(13, 16, in) + 0.32 * smooth(25, 28, in) + 0.18 * smooth(44, 48, in);
            // Otros caen a plomo de una sola vez, con nervios de arriba abajo
            double sheer = sheer(x, z);
            if (sheer > 0) {
                double rib = 9 * ridged(seed + 38, x, z, 44, 2) + 3.5 * (j.a - 0.5);
                double face = d + rib - 7 + 5 * wave(seed + 31, x, z, 120);
                steps = lerp(sheer, steps, 0.2 * smooth(2, 5, face) + 0.8 * smooth(8, 10.5, face));
                tall = lerp(sheer, tall, 58 + 52 * smooth(-0.5, 0.5, wave(seed + 15, x, z, 800)));
            }
            up += cliff * (tall * steps + (steps > 0 ? 5 * (j.b - 0.5) : 0)) * (1 - 0.8 * smooth(130, 900, d));
            canyon[1] = Math.max(canyon[1], 8 * cliff * (1 - smooth(60, 110, d)) * (1 - 0.75 * sheer));
        }
        // Farallones: murallas de columnas al pie de la montana, con su pedrera
        double wall = smooth(0.0, 0.16, fbm(seed + 32, x, z, 2100, 2)) * smooth(300, 800, d)
                * smooth(6, 30, m.alp) * (1 - smooth(120, 200, m.alp));
        if (wall > 0) {
            double n = fbm(seed + 33, x, z, 1050, 3) + (j.a - 0.5) * 0.02;
            double tall = 52 + 62 * smooth(-0.5, 0.5, wave(seed + 34, x, z, 900));
            up += wall * (tall * (0.24 * smooth(-0.085, 0, n) + 0.5 * smooth(0, 0.007, n) + 0.26 * smooth(0.022, 0.029, n))
                    + (n > 0 ? 7 * (j.b - 0.5) : 0)) * (1 - 0.8 * smooth(0.07, 0.42, n));
            canyon[1] = Math.max(canyon[1], 5 * wall);
        }
        if (m.spire > 0) up += spire(x, z, m, j, canyon);
        // Colinas; en las llanuras quedan en suaves ondulaciones
        double hilly = smooth(-0.2, 0.5, fbm(seed + 16, x, z, 2300, 2));
        double hills = (8 + 46 * hilly) * smooth(8, 260, d) * (1 - smooth(4, 40, m.cone)) * (1 - smooth(0, 0.2, m.spire));
        up += rough * hills * (0.5 + 0.62 * fbm(seed + 17, x, z, 270, 3));
        // Crestas de la alta montana
        if (m.alp > 4) {
            double wx = x + 38 * wave(seed + 18, x, z, 190), wz = z + 38 * wave(seed + 19, x, z, 190);
            double crest = ridged(seed + 20, wx, wz, 520, 5);
            up += rough * (m.alp * 1.05 * crest * (0.45 + 0.55 * smooth(20, 150, m.alp))
                    + Math.min(26, m.alp * 0.22) * fbm(seed + 27, wx, wz, 120, 3));
        }
        // Torres de roca, como agujas de caliza
        double karst = smooth(0.24, 0.36, fbm(seed + 21, x, z, 2500, 2)) * smooth(60, 300, d)
                * (1 - smooth(40, 120, m.alp));
        if (karst > 0) {
            double tower = tower(j.x, j.z);
            up += karst * (tower + (tower > 4 ? 7 * (j.b - 0.5) : 0));
            canyon[1] = Math.max(canyon[1], 5.5 * karst);
        }
        up += rough * (2.6 + 3 * hilly) * wave(seed + 26, x, z, 88) * smooth(8, 120, d);
        up += rough * (1.1 + m.alp * 0.012) * wave(seed + 22, x, z, 31);
        return up + volcanoes.crater(x, z);
    }

    /** Donde el acantilado es un solo paredon. */
    private double sheer(double x, double z) { return smooth(-0.1, 0.02, wave(seed + 37, x, z, 1700)); }

    /** Rocas y bajios al pie de los acantilados. */
    private double foot(double x, double z, Macro m) {
        double cliff = smooth(-0.02, 0.2, fbm(seed + 14, x, z, 1500, 2));
        if (cliff <= 0 || m.spire > 0) return 0;
        double best = 0, size = 19;
        int ci = floor(x / size), cj = floor(z / size), s = seed + 39;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (rand(s, i, j, 0) > 0.42 * (1 + m.c / 95)) continue;
                double r = 3 + 7 * rand(s, i, j, 1) * rand(s, i, j, 4) + 2;
                double t = Math.hypot(x - (i + rand(s, i, j, 2)) * size, z - (j + rand(s, i, j, 3)) * size) / r;
                if (t < 1) best = Math.max(best, (0.35 + rand(s, i, j, 5)) * r * smooth(1, 0.35, t) + 1);
            }
        }
        if (best <= 0) return 0;
        double top = GeoConfig.WATER - 1 + best * cliff;
        return top > m.base ? Math.min(top - m.base, 26) : 0;
    }

    /** Crestas talladas por el viento: paralelas, de lados rectos y lomo casi plano. */
    private double ridges(double x, double z, Rock.Joint j) {
        double u = j.x * windX + j.z * windZ, v = j.z * windX - j.x * windZ + 14 * wave(seed + 41, x, z, 260);
        double n = at(seed + 42, u / 210, v / 33) + 0.3 * at(seed + 43, u / 80, v / 16);
        if (n < 0.1) return 0;
        double tall = 15 + 22 * smooth(-0.5, 0.5, wave(seed + 44, x, z, 420));
        return tall * (0.16 * smooth(0.1, 0.17, n) + 0.62 * smooth(0.17, 0.2, n) + 0.22 * smooth(0.27, 0.3, n)) + (n > 0.19 ? 3.5 * (j.b - 0.5) : 0);
    }

    private static final ThreadLocal<Rock.Joint> JOINT = ThreadLocal.withInitial(Rock.Joint::new);

    /** Una isla de caliza: rellanos verdes separados por paredes, hasta una aguja. */
    private double spire(double x, double z, Macro m, Rock.Joint j, double[] canyon) {
        double t = m.spire * (0.86 + 0.3 * wave(seed + 35, x, z, 85)) + (j.a - 0.5) * 0.07;
        double q = clamp(t, 0, 1) * 5, step = Math.floor(q), rise = (step + smooth(0.02, 0.16, q - step)) / 6;
        canyon[1] = 7;
        // Mas alto por un lado que por el otro
        double lean = 0.72 + 0.42 * smooth(-0.5, 0.5, wave(seed + 36, x, z, 230));
        return m.spireTall * rise * lean + (q > 0.1 ? 3.5 * (j.b - 0.5) : 0) + 9 * Math.max(0, t - 0.8) * 9;
    }

    private double tower(double x, double z) {
        double wx = x + 9 * wave(seed + 23, x, z, 40), wz = z + 9 * wave(seed + 24, x, z, 40), best = 0;
        int ci = floor(wx / 90), cj = floor(wz / 90);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                double r = 13 + 20 * rand(seed + 25, i, j, 0), tall = 26 + 74 * rand(seed + 25, i, j, 1);
                if (rand(seed + 25, i, j, 4) < 0.25) continue;
                double d = Math.hypot(wx - (i + 0.2 + 0.6 * rand(seed + 25, i, j, 2)) * 90,
                        wz - (j + 0.2 + 0.6 * rand(seed + 25, i, j, 3)) * 90);
                best = Math.max(best, tall * (0.55 * smooth(r, r * 0.86, d) + 0.45 * smooth(r * 0.72, r * 0.56, d)));
            }
        }
        return best;
    }

    /** Nivel de la lava de un crater en ese punto, o -999. */
    double lava(double x, double z) { return volcanoes.lava(x, z); }

    /** Nada pasa del techo del mundo: las cumbres se comprimen antes de llegar. */
    static double limit(double h, double titan) {
        // En la Cordillera de los Titanes el tope es otro, y ya lo pone ella
        double knee = GeoConfig.TOP - 90 + titan * (GeoConfig.MAX_Y - GeoConfig.TOP);
        return h <= knee ? h : knee + 90 * (1 - Math.exp(-(h - knee) / 90));
    }
}
