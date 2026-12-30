package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Continents.Macro;

import java.util.Arrays;
import java.util.Optional;
import java.util.Random;

import static com.miejercito.mundo.terreno.Noise.*;

/**
 * La geografia completa de un mundo: junta continentes, relieve, rios, emplazamientos de ciudades, clima y
 * cavernas. Todo depende solo de la semilla y de las coordenadas del mundo, asi que un chunk sale igual se
 * genere antes o despues que sus vecinos.
 */
public final class Geography {
    /** Deben coincidir con structure_set/reinos.json. */
    public static final int CITY_SPACING = 40, CITY_SEPARATION = 16, CITY_SALT = 741236589;
    /** Llano de una ciudad: hasta donde es plano segun quepa o no una capital, y lo que tarda en fundirse. */
    private static final int BIG = 134, SMALL = 108, TINY = 76, BLEND = 70;

    public static final byte DRY = 0, WATER = 1, LAVA = 2, ICE = 3;

    public final long worldSeed;
    public final GeoConfig config;
    private final int seed;
    private final Continents continents;
    private final Relief relief;
    private final Drainage drainage;
    private final Rivers rivers;
    private final Caverns caverns;
    private final Cascades cascades;
    private final Forms forms;
    private final Cache<ChunkGeo> chunks = new Cache<>(3000, this::chunk);
    private final Cache<Column> plains = new Cache<>(60000, key -> compute(Cache.x(key), Cache.z(key), new Scratch()));
    private final Cache<Column> columns = new Cache<>(60000, key -> cascade(Cache.x(key), Cache.z(key), plain(Cache.x(key), Cache.z(key))));
    private final Cache<float[]> climates = new Cache<>(30000, key -> {
        int x = Cache.x(key) << 2, z = Cache.z(key) << 2;
        float[] out = new float[5];
        climate(column(x + 2, z + 2), x, z, out, 0);
        return out;
    });
    private final Cache<Optional<Site>> sites = new Cache<>(4000, this::findSite);

    /**
     * Una columna del mundo.
     *
     * @param ground ultimo bloque firme
     * @param top    ultimo bloque de agua, lava o hielo; igual a ground si esta seca
     * @param fluid  que la cubre
     * @param river  si esa agua es de rio o lago
     * @param coast  bloques aproximados hasta la costa (negativo en el mar)
     * @param shore  bloques hasta el rio o lago mas cercano (999 si no hay)
     * @param mountain altura de cordillera
     * @param fall   hasta donde llega el agua que cae sobre la columna, o -999
     * @param crag   cuanto pueden sobresalir las paredes en esa zona
     */
    public record Column(int ground, int top, byte fluid, boolean river, double coast, double shore, double mountain,
                         double range, boolean fungal, int fall, double crag) {
        public boolean wet() { return top > ground; }

        Column falling(int from) {
            return new Column(ground, top, fluid, river, coast, shore, mountain, range, fungal, from, crag);
        }

        Column pond(int bed, int level, int from) {
            return new Column(bed, level, WATER, true, coast, 0, mountain, range, fungal, from, 0);
        }
    }

    /** El sitio de una ciudad: el terreno se allana ahi. "reach" es lo que mide el llano desde el centro. */
    public record Site(int x, int z, int y, int reach) {
        /** Si cabe una capital. */
        public boolean big() { return reach >= BIG; }

        /** Si solo cabe una aldea. */
        public boolean tiny() { return reach < SMALL; }
    }

    private static final class Scratch {
        final Macro macro = new Macro();
        final Rivers.Cut cut = new Rivers.Cut();
        final double[] canyon = new double[2];
        final Cascades.Cut cirque = new Cascades.Cut();
        double ground;
    }

    public Geography(long worldSeed, GeoConfig config) {
        this.worldSeed = worldSeed;
        this.config = config;
        long h = (worldSeed ^ worldSeed >>> 32) * 0x9E3779B97F4A7C15L;
        seed = (int) (h ^ h >>> 32);
        continents = new Continents(config, seed);
        relief = new Relief(config, seed, continents);
        drainage = new Drainage(seed, relief);
        rivers = new Rivers(seed, drainage);
        caverns = new Caverns(config, seed);
        cascades = new Cascades(seed, this, (x, z, out) -> {
            Scratch s = new Scratch();
            natural(x, z, s);
            out[0] = s.ground;
            out[1] = s.macro.c * 0.6;
            out[2] = s.macro.mountain + s.macro.cone * 4;
            out[3] = s.cut.shore;
        });
        rivers.height = (x, z) -> plain(x, z).ground;
        forms = new Forms(seed, this, rivers);
    }

    // ---------- Clima ----------

    /** De -1 (helado) a 1 (desierto), a nivel del mar. */
    double heat(double x, double z) {
        return clamp(2.1 * (0.75 * wave(seed + 61, x, z, 4500 * config.continentScale()) + 0.25 * wave(seed + 62, x, z, 1150))
                + 0.12 * wave(seed + 63, x, z, 260), -1, 1);
    }

    double rain(double x, double z) {
        return clamp(2.2 * (0.6 * wave(seed + 64, x, z, 2700) + 0.4 * wave(seed + 65, x, z, 850))
                + 0.12 * wave(seed + 66, x, z, 220), -1, 1);
    }

    // ---------- Columnas ----------

    /** Una columna suelta. Barato si se repite: queda guardada. */
    public Column column(int x, int z) {
        return columns.get(x, z);
    }

    /** La columna sin los saltos de agua. */
    Column plain(int x, int z) { return plains.get(x, z); }

    private Column cascade(int x, int z, Column plain) { return cascades.jump(x, z, plain); }

    private Column compute(int x, int z, Scratch s) {
        natural(x, z, s);
        double ground = s.ground, water = s.cut.water, flat = 0, fall = -999;
        if (cascades.shape(x, z, ground, s.cirque)) {
            ground = s.cirque.ground;
            fall = s.cirque.fall;
            water = s.cirque.water;
            if (water > -900) s.cut.shore = 0;
            s.cut.ice = false;
            s.canyon[1] *= 0.5;
        }
        int y = 0;
        // Llanos para las ciudades
        int ci = Math.floorDiv(x, CITY_SPACING * 16), cj = Math.floorDiv(z, CITY_SPACING * 16);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (!close(i, j, x, z)) continue;
                Optional<Site> found = sites.get(i, j);
                if (found.isEmpty()) continue;
                Site site = found.get();
                double w = 1 - smooth(site.reach(), site.reach() + BLEND, square(x - site.x, z - site.z));
                if (w > flat) {
                    flat = w;
                    y = site.y;
                }
            }
        }
        if (flat > 0) ground = lerp(flat, ground, y + 0.5);
        int g = Noise.floor(ground);
        Macro m = s.macro;
        double lava = flat > 0 ? -999 : relief.lava(x, z);
        byte fluid = DRY;
        int top = g;
        boolean river = false;
        if (water > g && flat < 0.5) {
            top = (int) water;
            fluid = s.cut.ice ? ICE : WATER;
            river = true;
        } else if (lava > g) {
            top = (int) lava;
            fluid = LAVA;
        } else if (g < GeoConfig.WATER) {
            top = GeoConfig.WATER;
            fluid = WATER;
            river = m.c > 0;
        }
        return new Column(g, top, fluid, river, m.c * 0.6, s.cut.shore, m.mountain, m.range, m.fungal,
                (int) fall, flat > 0 || top > g && river ? 0 : s.canyon[1]);
    }

    /** El terreno sin contar las ciudades. */
    private void natural(double x, double z, Scratch s) {
        Macro m = s.macro;
        double base = relief.base(x, z, m);
        double ground = Relief.limit(base + relief.detail(x, z, m, s.canyon));
        double ice = 185 + 90 * heat(x, z);
        rivers.cut(x, z, ground, s.canyon[0], ice, m.c, s.cut);
        s.ground = s.cut.ground;
    }

    // ---------- Ciudades ----------

    /** Distancia "cuadrada" de esquinas redondeadas, como la planta de las ciudades. */
    private static double square(double dx, double dz) {
        dx *= dx;
        dz *= dz;
        return Math.sqrt(Math.sqrt(dx * dx + dz * dz));
    }

    /** Chunk en el que el juego intentara poner la ciudad de esa casilla: el mismo sorteo que hace el. */
    public static int[] cityChunk(long worldSeed, int i, int j) {
        Random random = new Random(i * 341873128712L + j * 132897987541L + worldSeed + CITY_SALT);
        int range = CITY_SPACING - CITY_SEPARATION;
        int dx = random.nextInt(range), dz = random.nextInt(range);
        return new int[] {i * CITY_SPACING + dx, j * CITY_SPACING + dz};
    }

    private boolean close(int i, int j, int x, int z) {
        int[] c = cityChunk(worldSeed, i, j);
        return Math.abs(c[0] * 16 + 8 - x) < BIG + BLEND && Math.abs(c[1] * 16 + 8 - z) < BIG + BLEND;
    }

    /** Si el juego podria intentar poner una ciudad cerca de ahi, la haya o no. */
    boolean nearCity(double x, double z, double margin) {
        int ci = Noise.floor(x / (CITY_SPACING * 16)), cj = Noise.floor(z / (CITY_SPACING * 16));
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                int[] c = cityChunk(worldSeed, i, j);
                if (Math.abs(c[0] * 16 + 8 - x) < margin && Math.abs(c[1] * 16 + 8 - z) < margin && site(i, j).isPresent()) return true;
            }
        }
        return false;
    }

    /** El emplazamiento de una casilla de 40x40 chunks, si el terreno da para una ciudad. */
    public Optional<Site> site(int i, int j) { return sites.get(i, j); }

    private Optional<Site> findSite(long key) {
        int[] c = cityChunk(worldSeed, Cache.x(key), Cache.z(key));
        int x = c[0] * 16 + 8, z = c[1] * 16 + 8;
        for (int reach : new int[] {BIG, SMALL, TINY}) {
            Site site = fit(x, z, reach);
            if (site != null) return Optional.of(site);
        }
        return Optional.empty();
    }

    private Site fit(int x, int z, int size) {
        int reach = size + 24;
        Scratch s = new Scratch();
        double[] heights = new double[49];
        int n = 0, wet = 0;
        for (int i = -3; i <= 3; i++) {
            for (int j = -3; j <= 3; j++) {
                natural(x + i * reach / 3.0, z + j * reach / 3.0, s);
                // Ni rios ni lagos dentro, ni un trozo grande de mar
                if (s.cut.shore < 28) return null;
                if (s.macro.c < 0) wet++;
                if (s.macro.mountain > 95 || s.macro.cone > 25) return null;
                heights[n++] = s.ground;
            }
        }
        natural(x, z, s);
        if (wet > 5 || s.macro.c < 40) return null;
        Arrays.sort(heights);
        if (heights[44] - heights[4] > 62) return null;
        int y = (int) Math.round(heights[24] * 0.7 + heights[14] * 0.3);
        return new Site(x, z, Math.max(y, GeoConfig.WATER + 2), size);
    }

    // ---------- Chunks ----------

    /** Todo lo de un chunk ya calculado. */
    public static final class ChunkGeo {
        public final int x, z;
        /** Indice x * 18 + z, con una columna de margen por cada lado. */
        final Column[] columns = new Column[18 * 18];
        int low = Integer.MAX_VALUE;
        /** Clima cada cuatro bloques: calor, lluvia, continentalidad, erosion y rareza. */
        public final float[] climate = new float[16 * 5];

        ChunkGeo(int x, int z) {
            this.x = x;
            this.z = z;
        }

        /** Columna por coordenadas locales, de -1 a 16. */
        public Column at(int lx, int lz) { return columns[(lx + 1) * 18 + lz + 1]; }

        /** Hasta donde cae agua sobre esa columna (de un salto o del tramo de rio de arriba), o -999. */
        public int fall(int lx, int lz) {
            Column c = at(lx, lz);
            int from = c.fall;
            if (c.wet() && c.river && c.fluid == WATER) {
                for (int k = 0; k < 4; k++) {
                    Column o = at(lx + (k == 0 ? 1 : k == 1 ? -1 : 0), lz + (k == 2 ? 1 : k == 3 ? -1 : 0));
                    if (o.wet() && o.river && o.fluid == WATER && o.top > c.top + 1) from = Math.max(from, o.top);
                }
            }
            return from > c.top ? from : -999;
        }

        /** Desnivel con el vecino mas distinto. */
        public int slope(int lx, int lz) {
            int g = at(lx, lz).ground;
            return Math.max(Math.max(Math.abs(at(lx + 1, lz).ground - g), Math.abs(at(lx - 1, lz).ground - g)),
                    Math.max(Math.abs(at(lx, lz + 1).ground - g), Math.abs(at(lx, lz - 1).ground - g)));
        }
    }

    public ChunkGeo chunkAt(int x, int z) { return chunks.get(x, z); }

    private ChunkGeo chunk(long key) {
        ChunkGeo geo = new ChunkGeo(Cache.x(key), Cache.z(key));
        Scratch s = new Scratch();
        int x0 = geo.x * 16, z0 = geo.z * 16;
        for (int lx = -1; lx <= 16; lx++) {
            for (int lz = -1; lz <= 16; lz++) {
                Column c = cascade(x0 + lx, z0 + lz, compute(x0 + lx, z0 + lz, s));
                geo.columns[(lx + 1) * 18 + lz + 1] = c;
                geo.low = Math.min(geo.low, c.ground);
            }
        }
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) climate(geo.at(i * 4 + 2, j * 4 + 2), x0 + i * 4, z0 + j * 4, geo.climate, (i * 4 + j) * 5);
        }
        return geo;
    }

    /**
     * Traduce la geografia a los parametros con los que el juego (y los mods de biomas) reparten los biomas,
     * para que cada bioma caiga donde le toca: playas en la costa, picos en las cumbres...
     */
    private void climate(Column c, int x, int z, float[] out, int at) {
        double heat = heat(x, z), rain = rain(x, z);
        double height = c.ground - GeoConfig.WATER, odd = wave(seed + 67, x, z, 950) + 0.25 * wave(seed + 68, x, z, 240);
        double land, erosion, weird;
        double wild = wave(seed + 69, x, z, 540);
        if (c.wet() && c.fluid != LAVA && c.fluid != ICE && !c.river) {
            land = -0.195 - 0.007 * -height;
            erosion = 0.1;
            weird = odd * 0.6;
        } else if (c.fluid == WATER) {
            land = 0.05;
            erosion = 0.0;
            weird = 0;
        } else {
            heat -= Math.max(0, height - 50) / 330;
            land = -0.08 + 1.0 * Math.min(1, c.coast / 3600);
            erosion = 0.42 - 1.15 * smooth(25, 175, height + c.mountain * 0.25) + 0.16 * wild;
            double fold = 0.09 + 0.36 * smooth(-0.5, 0.5, wild);
            fold = Math.max(fold, 0.66 * smooth(95, 185, height));
            if (c.coast < 24 && height <= 3) {
                land = -0.15;
                erosion = 0.2;
                fold = 0.16;
            } else if (height < 6 && c.mountain < 5 && rain > 0.25 && c.coast > 90) {
                // Tierras bajas y humedas: pantanos
                erosion = 0.75;
                fold = 0.2;
            }
            weird = odd >= 0 ? fold : -fold;
        }
        if (c.fungal && !c.wet()) land = -1.12;
        out[at] = (float) clamp(heat, -1.5, 1);
        out[at + 1] = (float) rain;
        out[at + 2] = (float) clamp(land, -1.2, 1);
        out[at + 3] = (float) clamp(erosion, -1, 1);
        out[at + 4] = (float) weird;
    }

    /** Un parametro del clima en cualquier punto (0 calor, 1 lluvia, 2 continentalidad, 3 erosion, 4 rareza). */
    public double climate(int x, int z, int which) {
        ChunkGeo geo = chunks.peek(x >> 4, z >> 4);
        if (geo != null) return geo.climate[((x >> 2 & 3) * 4 + (z >> 2 & 3)) * 5 + which];
        // Lejos de lo que se esta generando (buscar estructuras, trazar caminos) basta con el punto
        return climates.get(x >> 2, z >> 2)[which];
    }

    /**
     * Profundidad para los biomas: 0 en la superficie y creciendo hacia abajo. En lo mas hondo se queda en 1
     * para que el bioma oscuro no ocupe todo el mundo subterraneo.
     */
    public double depth(int x, int y, int z) {
        double down = (surface(x, z) - y) / 128.0;
        return y < -70 ? Math.min(down, 1.0) : clamp(down, -1, 1.1);
    }

    public int surface(int x, int z) {
        ChunkGeo geo = chunks.peek(x >> 4, z >> 4);
        return geo != null ? geo.at(x & 15, z & 15).ground : column(x, z).ground;
    }

    /** Lo mas bajo del terreno en ese chunk y sus vecinos. */
    public int lowest(int x, int z) {
        int cx = x >> 4, cz = z >> 4, low = Integer.MAX_VALUE;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) low = Math.min(low, chunkAt(cx + i, cz + j).low);
        return low;
    }

    // ---------- Subsuelo ----------

    /** Que hay en cada bloque de un chunk por debajo de la superficie. Ver {@link Caverns}. */
    public Caverns.Result caves(int x, int z) {
        ChunkGeo chunk = chunkAt(x, z);
        Caverns.Result out = caverns.carve(this, chunk, forms.top(chunk));
        forms.apply(chunk, out);
        return out;
    }

    /** Si la hierba que haya bajo tierra ahi es a proposito. */
    public boolean garden(int x, int z) { return forms.garden(x, z); }

    /** Paisajes por los que no debe pasar una carretera. */
    public boolean scenic(int x, int z) { return forms.blocked(x, z) || cascades.near(x, z, 60); }

    /** Donde hay prados de flores (positivo) y de que color. */
    public double bloom(int x, int z) { return wave(seed + 71, x, z, 330) + 0.3 * wave(seed + 72, x, z, 80); }

    /** De que roca son las paredes de esa zona. Ver {@link Rock}. */
    public int rock(int x, int z) {
        double heat = heat(x, z), rain = rain(x, z), n = wave(seed + 70, x, z, 1500);
        if (heat > 0.3 && rain < 0.15) return Rock.CLAY;
        if (heat > 0.05 && rain > 0.2) return Rock.MOSSY;
        return n > 0.02 ? Rock.WHITE : Rock.GREY;
    }

    boolean built(int x, int z, int margin) {
        int ci = Math.floorDiv(x, CITY_SPACING * 16), cj = Math.floorDiv(z, CITY_SPACING * 16);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (!close(i, j, x, z)) continue;
                Optional<Site> site = sites.get(i, j);
                if (site.isPresent() && square(x - site.get().x, z - site.get().z) < site.get().reach() + margin) return true;
            }
        }
        return false;
    }

    /** Un buen sitio para empezar cerca del origen: tierra firme, seca y sin pendientes. */
    public int[] spawn() {
        for (int r = 0; r < 6000; r += 48) {
            int steps = Math.max(1, r / 12);
            for (int n = 0; n < steps; n++) {
                double a = Math.PI * 2 * n / steps;
                int x = (int) (Math.cos(a) * r), z = (int) (Math.sin(a) * r);
                Column c = compute(x, z, new Scratch());
                if (c.wet() || c.coast < 30 || c.mountain > 40 || c.fluid != DRY || c.ground > 130) continue;
                Column e = compute(x + 6, z, new Scratch()), s = compute(x, z + 6, new Scratch());
                if (Math.abs(e.ground - c.ground) + Math.abs(s.ground - c.ground) > 5 || heat(x, z) < -0.35) continue;
                return new int[] {x, c.ground + 1, z};
            }
        }
        return new int[] {0, column(0, 0).top + 1, 0};
    }
}
