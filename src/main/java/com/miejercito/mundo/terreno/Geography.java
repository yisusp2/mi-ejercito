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
    /** Lo que se deja entre el llano y el rio que lo rodea, y desde donde empieza a torcer. */
    private static final int BANK = 24, BEND = 140;

    /** Datos que se guardan cada cuatro bloques: los cinco del clima y lo dentro que esta de los Titanes y del Abismo. */
    static final int FIELDS = 7;
    public static final int TITAN = 5, ABYSS = 6;

    public static final byte DRY = 0, WATER = 1, LAVA = 2, ICE = 3;

    public final long worldSeed;
    public final GeoConfig config;
    private final int seed;
    private final Climate climate;
    private final Continents continents;
    private final Relief relief;
    private final Drainage drainage;
    private final Rivers rivers;
    private final Caverns caverns;
    private final Cascades cascades;
    private final Forms forms;
    private final Wonders wonders;
    private final Titans titans;
    private final AbyssForms depths;
    private final Cache<ChunkGeo> chunks = new Cache<>(3000, this::chunk);
    private final Cache<Column> plains = new Cache<>(60000, key -> compute(Cache.x(key), Cache.z(key), new Scratch()));
    private final Cache<Column> columns = new Cache<>(60000, key -> cascade(Cache.x(key), Cache.z(key), plain(Cache.x(key), Cache.z(key))));
    private final Cache<float[]> climates = new Cache<>(30000, key -> {
        int x = Cache.x(key) << 2, z = Cache.z(key) << 2;
        float[] out = new float[FIELDS];
        climate(column(x + 2, z + 2), x, z, out, 0);
        return out;
    });
    private final Cache<Optional<Site>> sites = new Cache<>(4000, this::findSite);
    private final Cache<int[]> spots = new Cache<>(4000, this::spot);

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
        final Rock.Joint joint = new Rock.Joint();
        /** Terreno tallado por los rios, y antes de tallarlo. */
        double ground, raw;
    }

    public Geography(long worldSeed, GeoConfig config) {
        this.worldSeed = worldSeed;
        this.config = config;
        long h = (worldSeed ^ worldSeed >>> 32) * 0x9E3779B97F4A7C15L;
        seed = (int) (h ^ h >>> 32);
        continents = new Continents(config, seed);
        climate = new Climate(seed, config);
        relief = new Relief(config, seed, continents, climate);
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
        rivers.land = this::plain;
        rivers.detour = this::detour;
        forms = new Forms(seed, this, rivers);
        wonders = new Wonders(seed, this, forms);
        titans = new Titans(seed, config.titans(), this, forms);
        depths = new AbyssForms(seed, config, this);
    }

    // ---------- Clima ----------

    double heat(double x, double z) { return climate.heat(x, z); }

    double rain(double x, double z) { return climate.rain(x, z); }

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
                if (!close(i, j, x, z, BIG + BLEND)) continue;
                Optional<Site> found = sites.get(i, j);
                if (found.isEmpty()) continue;
                Site site = found.get();
                double w = seat(site, x, z, ground, s);
                if (w > flat) {
                    flat = w;
                    y = site.y;
                }
            }
        }
        if (flat > 0) ground = lerp(flat, ground, y + 0.5);
        int g = Noise.floor(ground);
        Macro m = s.macro;
        double lava = flat > 0 || m.abyss > 0 ? -999 : relief.lava(x, z);
        byte fluid = DRY;
        int top = g;
        boolean river = false;
        if (water > g && flat < 0.9) {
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

    /**
     * Cuanto manda el llano de la ciudad en ese punto, de 0 a 1. Donde el terreno queda cerca se funde poco a
     * poco; donde hay mucho desnivel se baja (o se sube) en bancales de roca, menos en los cuatro accesos.
     */
    private double seat(Site site, int x, int z, double ground, Scratch s) {
        double off = square(x - site.x, z - site.z) - site.reach();
        if (off <= 0) return 1;
        // El borde no va a escuadra
        off = Math.max(0, off - 17 * smooth(-0.5, 0.6, wave(seed + 78, x, z, 75)));
        if (off >= BLEND) return 0;
        double w = 1 - smooth(0, BLEND, off), rough = smooth(13, 26, Math.abs(ground - site.y))
                * smooth(13, 24, Math.min(Math.abs(x - site.x), Math.abs(z - site.z)));
        if (rough > 0) {
            Rock.joint(seed + 73, x, z, 4.4, s.joint);
            double t = off / BLEND + 0.07 * (s.joint.a - 0.5) + 0.09 * wave(seed + 76, x, z, 42);
            w = lerp(rough, w, 1 - 0.36 * smooth(0.1, 0.13, t) - 0.34 * smooth(0.42, 0.45, t) - 0.3 * smooth(0.76, 0.79, t));
        }
        // El rio que rodea la ciudad corre a su nivel
        return w * smooth(-1, 21, s.cut.shore);
    }

    /** Aparta los rios de las ciudades: un cauce que pasaria por medio la rodea por el lado mas corto. */
    private void detour(double x, double z, double[] out) {
        double px = 0, pz = 0;
        out[2] = 1;
        out[3] = -999;
        int ci = Noise.floor(x / (CITY_SPACING * 16)), cj = Noise.floor(z / (CITY_SPACING * 16));
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (!close(i, j, x, z, BIG + BANK + BEND)) continue;
                Site site = sites.get(i, j).orElse(null);
                if (site == null) continue;
                double dx = x - site.x, dz = z - site.z, rho = square(dx, dz), inner = site.reach() + BANK, outer = inner + BEND;
                if (rho >= outer) continue;
                double t = Math.max(0, (rho - inner) / BEND), a = 2 - BEND / outer;
                double pulled = rho < 1 ? 0 : outer * (a * t + (1 - a) * t * t) / rho;
                px += dx * (pulled - 1);
                pz += dz * (pulled - 1);
                out[2] = Math.min(out[2], 1 / Math.max(1, outer / BEND * (a + 2 * (1 - a) * t)));
                out[3] = Math.max(out[3], inner - rho);
            }
        }
        out[0] = x + px;
        out[1] = z + pz;
    }

    /** El terreno sin contar las ciudades. */
    private void natural(double x, double z, Scratch s) { natural(x, z, s, true); }

    private void natural(double x, double z, Scratch s, boolean detoured) {
        Macro m = s.macro;
        double base = relief.base(x, z, m);
        double ground = Relief.limit(base + relief.detail(x, z, m, s.canyon), m.titan);
        double ice = 185 + 90 * heat(x, z) + 75 * m.titan;
        rivers.cut(x, z, ground, s.canyon[0], ice, m.c, detoured, s.cut);
        s.raw = ground;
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

    private int[] spot(long key) {
        int[] c = cityChunk(worldSeed, Cache.x(key), Cache.z(key));
        return new int[] {c[0] * 16 + 8, c[1] * 16 + 8};
    }

    private boolean close(int i, int j, double x, double z, int margin) {
        int[] c = spots.get(i, j);
        return Math.abs(c[0] - x) < margin && Math.abs(c[1] - z) < margin;
    }

    /** Si el juego podria intentar poner una ciudad cerca de ahi, la haya o no. */
    boolean nearCity(double x, double z, double margin) {
        int ci = Noise.floor(x / (CITY_SPACING * 16)), cj = Noise.floor(z / (CITY_SPACING * 16));
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                int[] c = spots.get(i, j);
                if (Math.abs(c[0] - x) < margin && Math.abs(c[1] - z) < margin && site(i, j).isPresent()) return true;
            }
        }
        return false;
    }

    /** El emplazamiento de una casilla de 40x40 chunks, si el terreno da para una ciudad. */
    public Optional<Site> site(int i, int j) { return sites.get(i, j); }

    private Optional<Site> findSite(long key) {
        int i = Cache.x(key), j = Cache.z(key), most = BIG;
        int[] c = spots.get(i, j);
        // Con otra ciudad muy cerca, las dos pequenas: asi cabe un rio entre ellas
        for (int di = -1; di <= 1; di++) {
            for (int dj = -1; dj <= 1; dj++) {
                if (di == 0 && dj == 0) continue;
                int[] o = spots.get(i + di, j + dj);
                double d = square(o[0] - c[0], o[1] - c[1]);
                if (d < 370) most = Math.min(most, TINY);
                else if (d < 440) most = Math.min(most, SMALL);
            }
        }
        for (int reach : new int[] {BIG, SMALL, TINY}) {
            Site site = reach > most ? null : fit(c[0], c[1], reach);
            if (site != null) return Optional.of(site);
        }
        return Optional.empty();
    }

    /** Mira el terreno sin rios: esos ya se apartaran. Solo estorban el mar, los grandes lagos y la alta montana. */
    private Site fit(int x, int z, int size) {
        int reach = size + 24;
        Scratch s = new Scratch();
        double[] heights = new double[49];
        int n = 0, wet = 0, lake = 0;
        double river = -999;
        for (int i = -3; i <= 3; i++) {
            for (int j = -3; j <= 3; j++) {
                natural(x + i * reach / 3.0, z + j * reach / 3.0, s, false);
                if (s.macro.c < 0) wet++;
                if (s.macro.mountain > (size == BIG ? 100 : 150) || s.macro.cone > 25 || s.macro.titan > 0.25) return null;
                if (s.cut.shore < 12) river = Math.max(river, s.cut.level);
                if (s.cut.shore < 0 && s.cut.wide > 55) lake++;
                heights[n++] = s.raw;
            }
        }
        natural(x, z, s, false);
        if (wet > 5 || lake > 7 || s.macro.c < 40) return null;
        Arrays.sort(heights);
        if (heights[44] - heights[4] > (size == BIG ? 66 : 86)) return null;
        // Nunca por debajo del rio que la vaya a rodear
        int y = (int) Math.round(Math.max(heights[24] * 0.7 + heights[14] * 0.3, river + 3));
        if (y > heights[47] + 8 || y > 300) return null;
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
        public final float[] climate = new float[16 * FIELDS];

        ChunkGeo(int x, int z) {
            this.x = x;
            this.z = z;
        }

        /** Columna por coordenadas locales, de -1 a 16. */
        public Column at(int lx, int lz) { return columns[(lx + 1) * 18 + lz + 1]; }

        /** Lo dentro que esta esa columna del Abismo Eterno, de 0 a 1. */
        public double abyss(int lx, int lz) { return climate[((lx >> 2) * 4 + (lz >> 2)) * FIELDS + ABYSS]; }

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
            for (int j = 0; j < 4; j++) climate(geo.at(i * 4 + 2, j * 4 + 2), x0 + i * 4, z0 + j * 4, geo.climate, (i * 4 + j) * FIELDS);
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
        // Muy hondo no es "isla de setas": ese extremo del clima se lo reserva el juego
        else if (config.abyss().on()) land = Math.max(land, -1.0);
        out[at] = (float) clamp(heat, -1.5, 1);
        out[at + 1] = (float) rain;
        out[at + 2] = (float) clamp(land, -1.2, 1);
        out[at + 3] = (float) clamp(erosion, -1, 1);
        out[at + 4] = (float) weird;
        out[at + TITAN] = (float) titan(x + 2, z + 2, c.coast);
        out[at + ABYSS] = (float) sunk(x + 2, z + 2, c);
    }

    private double sunk(double x, double z, Column c) {
        if (!config.abyss().on() || c.coast > -60) return 0;
        Macro m = new Macro();
        continents.sample(x, z, m);
        return m.abyss;
    }

    private double titan(double x, double z, double coast) {
        return coast <= 0 ? 0 : relief.titans.mask(x, z, new Macro()) * smooth(10, 260, coast);
    }

    /** Un parametro del clima en cualquier punto (0 calor, 1 lluvia, 2 continentalidad, 3 erosion, 4 rareza, 5 Titanes, 6 Abismo). */
    public double climate(int x, int z, int which) {
        ChunkGeo geo = chunks.peek(x >> 4, z >> 4);
        if (geo != null) return geo.climate[((x >> 2 & 3) * 4 + (z >> 2 & 3)) * FIELDS + which];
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
        boolean deep = AbyssForms.touches(chunk);
        Caverns.Result out = caverns.carve(this, chunk, Math.max(Math.max(Math.max(forms.top(chunk), wonders.top(chunk)), titans.top(chunk)),
                deep ? depths.top(chunk) : GeoConfig.MIN_Y), deep);
        forms.apply(chunk, out);
        wonders.apply(chunk, out);
        titans.apply(chunk, out);
        if (deep) depths.apply(chunk, out);
        return out;
    }

    /** Si la hierba que haya bajo tierra ahi es a proposito. */
    public boolean garden(int x, int z) { return forms.garden(x, z); }

    /** Paisajes por los que no debe pasar una carretera. */
    public boolean scenic(int x, int z) { return forms.blocked(x, z) || cascades.near(x, z, 60) || wonders.blocked(x, z)
                || titans.blocked(x, z); }

    /** El nombre del paisaje singular que hay en ese punto (GROVE, DRAGONS, RING...), o vacio. */
    public String wonder(int x, int z) {
        Wonders.Kind kind = wonders.kindAt(x, z);
        return kind == null ? "" : kind.name();
    }

    // ---------- El Abismo Eterno ----------

    /** Lo dentro que esta un punto del Abismo, de 0 (fuera) a 1. */
    public double abyss(double x, double z) { return climate(Noise.floor(x), Noise.floor(z), ABYSS); }

    /** Altura del fondo, sin cornisas ni arcos. */
    int seabed(double x, double z) { return plain(Noise.floor(x), Noise.floor(z)).ground; }

    double abyssPlain(double x, double z) { return continents.abyss.level(x, z); }

    /** El Abismo mas cercano: {x, z, medio largo, medio ancho}, o null si no hay ninguno a mano. */
    public int[] abyssLand(int x, int z) {
        AbyssLand.Realm r = config.abyss().on() ? continents.abyss.nearest(x, z) : null;
        return r == null ? null : new int[] {(int) r.x(), (int) r.z(), (int) r.along(), (int) r.across()};
    }

    /** Un sitio del Abismo que merece la pena: que es, y donde (y es la del fondo o la de la parte alta). */
    public record Depth(String kind, int x, int y, int z) {}

    /** Lo mejor de cada clase alrededor de un punto: la fosa mas honda, la cumbre mas alta, un volcan, un canon, un arco y una llanura. */
    public java.util.List<Depth> depths(int x, int z, int reach) {
        java.util.List<Depth> found = new java.util.ArrayList<>();
        int[][] best = new int[6][];
        double[] score = {-1e9, -1e9, -1e9, -1e9, -1e9, -1e9};
        String[] kinds = {"fosa", "cordillera", "volcan", "canon", "llanura", "borde"};
        AbyssLand.Seabed bed = new AbyssLand.Seabed();
        Macro m = new Macro();
        int step = Math.max(24, reach / 130);
        for (int px = x - reach; px <= x + reach; px += step) {
            for (int pz = z - reach; pz <= z + reach; pz += step) {
                continents.sample(px, pz, m);
                double in = m.abyss;
                if (in < 0.1) continue;
                double y = continents.abyss.seabed(px, pz, in, -45, bed), near = -Math.hypot(px - x, pz - z) / reach;
                double[] value = {-y + 60 * near, bed.range > 0.5 ? y + 60 * near : -1e8, bed.crater ? bed.volcano + near : -1e8,
                        bed.canyon > 0.9 && in > 0.7 && bed.trench < 0.05 ? near : -1e8,
                        in > 0.9 && bed.canyon + bed.range + bed.mesa + bed.trench + bed.volcano < 0.02 ? near : -1e8,
                        in > 0.13 && in < 0.2 ? near : -1e8};
                for (int k = 0; k < 6; k++) {
                    if (value[k] <= score[k] || value[k] < -1e7) continue;
                    score[k] = value[k];
                    best[k] = new int[] {px, (int) y, pz};
                }
            }
        }
        for (int k = 0; k < 6; k++) if (best[k] != null) found.add(new Depth(kinds[k], best[k][0], best[k][1], best[k][2]));
        int ci = AbyssForms.cell(x), cj = AbyssForms.cell(z);
        for (int ring = 0; ring < 7; ring++) {
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j++) {
                    int[] arch = Math.max(Math.abs(i), Math.abs(j)) == ring ? depths.arch(ci + i, cj + j) : null;
                    if (arch == null) continue;
                    found.add(new Depth("arco", arch[0], arch[1], arch[2]));
                    return found;
                }
            }
        }
        return found;
    }

    /** Lo que se posa en los llanos del fondo: sedimento, grava, arcilla o roca desnuda. */
    public static final int SILT = 0, GRAVEL = 1, CLAY = 2, NAKED = 3, ASH = 4;

    public int sediment(int x, int z, int ground, int slope) {
        double n = wave(seed + 90, x, z, 130), fine = wave(seed + 91, x, z, 19), deep = smooth(-150, -420, ground);
        if (slope >= 3 || slope == 2 && fine > -0.1) return NAKED;
        if (volcanic(x, z) > 0.35 + 0.2 * fine) return ASH;
        double v = n + 0.5 * fine;
        if (v > 0.52 - 0.25 * (1 - deep)) return GRAVEL;
        if (v < -0.55) return CLAY;
        return wave(seed + 92, x, z, 44) + 0.4 * fine > 0.66 ? NAKED : SILT;
    }

    /** Lo metido que esta un punto en un volcan submarino, y si es el crater (mas de 1). */
    public double volcanic(int x, int z) {
        AbyssLand.Seabed bed = new AbyssLand.Seabed();
        continents.abyss.volcano(x, z, bed);
        return bed.volcano + (bed.crater ? 1 : 0);
    }

    /** Grietas de los volcanes: cerca de 0 en la propia grieta. */
    public double fissure(int x, int z) { return Math.abs(wave(seed + 93, x, z, 21) + 0.35 * wave(seed + 94, x, z, 7)); }

    /** Lo que cubre el suelo de esa cordillera: hierba, nieve, gravera, roca, tierra pobre o podsol. */
    public static final int TURF = 0, SNOW_CAP = 1, SCREE = 2, BARE = 3, MOOR = 4, WOOD = 5;

    public int titanCover(int x, int z, int ground, int slope) {
        double n = wave(seed + 81, x, z, 190), fine = wave(seed + 82, x, z, 23), line = ground + 34 * n + 9 * fine;
        if (line > 345 - 9 * (3 - slope)) return slope > 2 && fine > 0.1 ? BARE : SNOW_CAP;
        // Por encima del bosque la hierba se va quedando en manchas
        double thin = smooth(185, 300, line) + 0.12 * slope;
        if (fine + 0.35 * n > 0.62 - 1.15 * thin) return slope >= 2 && wave(seed + 83, x, z, 40) > 0 || slope >= 3 ? SCREE : BARE;
        if (slope == 3 && fine > 0.05) return SCREE;
        double patch = wave(seed + 84, x, z, 34) + 0.4 * n;
        return patch > 0.42 ? MOOR : patch < -0.4 && line < 230 ? WOOD : TURF;
    }

    /** La Cordillera de los Titanes mas cercana: {x, z, medio largo, medio ancho}, o null si no hay ninguna a mano. */
    public int[] titanLand(int x, int z) {
        TitanLand.Realm r = relief.titans.nearest(x, z);
        return r == null ? null : new int[] {(int) r.x(), (int) r.z(), (int) r.along(), (int) r.across()};
    }

    /** Los esqueletos de titan a menos de esa distancia, del mas cercano al mas lejano. */
    public java.util.List<Titans.Remains> titanRemains(int x, int z, int distance) { return titans.around(x, z, distance); }

    /** Donde hay prados de flores (positivo) y de que color. */
    public double bloom(int x, int z) { return wave(seed + 71, x, z, 330) + 0.3 * wave(seed + 72, x, z, 80); }

    /** De que roca son las paredes de esa zona. Ver {@link Rock}. */
    public int rock(int x, int z) { return paint(x, z).rock(); }

    private static final Rock.Paint[] PLAIN = {new Rock.Paint(Rock.GREY, 0, 1), new Rock.Paint(Rock.WHITE, 0, 1),
            new Rock.Paint(Rock.CLAY, 0, 1), new Rock.Paint(Rock.MOSSY, 0, 1), new Rock.Paint(Rock.BANDS, 0, 1)};

    private static final Rock.Paint STONES = new Rock.Paint(Rock.TITAN, 0, 1), DEPTHS = new Rock.Paint(Rock.ABYSS, 0, 1);

    /** La roca y sus franjas en un punto. */
    public Rock.Paint paint(int x, int z) {
        if (climate(x, z, TITAN) > 0.4) return STONES;
        if (climate(x, z, ABYSS) > 0.02) return DEPTHS;
        double heat = heat(x, z), rain = rain(x, z), arid = Climate.arid(heat, rain);
        if (arid > 0) {
            Relief.Mesa k = relief.mesaAt(x, z);
            if (k != null && relief.slope(k, x, z) && !built(x, z, 0)) return new Rock.Paint(Rock.RAINBOW, k.base(), (int) k.tall());
            if (climate.windy(x, z, arid) > 0.35) return PLAIN[Rock.BANDS];
        }
        if (bare(x, z, heat, rain)) return PLAIN[Rock.WHITE];
        if (heat > 0.3 && rain < 0.15) return PLAIN[Rock.CLAY];
        if (heat > 0.05 && rain > 0.2) return PLAIN[Rock.MOSSY];
        return PLAIN[wave(seed + 70, x, z, 1500) > 0.02 ? Rock.WHITE : Rock.GREY];
    }

    private boolean bare(int x, int z, double heat, double rain) {
        return heat > 0.02 && heat < 0.8 && climate.limestone(x, z, heat, rain, surfaceCoast(x, z)) > 0.4;
    }

    private double surfaceCoast(int x, int z) {
        ChunkGeo geo = chunks.peek(x >> 4, z >> 4);
        return (geo != null ? geo.at(x & 15, z & 15) : column(x, z)).coast;
    }

    /** Si ahi el suelo es losa de caliza a la vista. */
    public boolean limestone(int x, int z) { return bare(x, z, heat(x, z), rain(x, z)); }

    /** Los tipos de lugar a los que se adaptan las ciudades. */
    public static final int GREEN = 0, DESERT = 1, SNOW = 2, JUNGLE = 3, HIGH = 4, SHORE = 5, RED = 6;

    /** En que clase de lugar esta un punto. */
    public int setting(int x, int z) {
        Column c = plain(x, z);
        double heat = heat(x, z) - Math.max(0, c.ground - 112) / 330.0, rain = rain(x, z);
        if (heat < -0.42) return SNOW;
        if (Climate.arid(heat, rain) > 0.4) return relief.mesaAt(x, z) != null || wave(seed + 77, x, z, 2600) > 0.22 ? RED : DESERT;
        if (heat > 0.12 && rain > 0.25) return JUNGLE;
        if (c.mountain > 45 || c.ground > 150) return HIGH;
        return c.coast < 330 && heat > -0.3 ? SHORE : GREEN;
    }

    /** Un embarcadero: donde pisa tierra, hacia donde sale y cuanto. */
    public record Dock(int x, int z, int dx, int dz, int length, int level) {}

    private final Cache<java.util.List<Dock>> docks = new Cache<>(1000, this::findDocks);

    /** Los embarcaderos de la ciudad de esa casilla, si tiene agua cerca. */
    public java.util.List<Dock> docks(int i, int j) { return docks.get(i, j); }

    private java.util.List<Dock> findDocks(long key) {
        Site site = sites.get(Cache.x(key), Cache.z(key)).orElse(null);
        java.util.List<Dock> found = new java.util.ArrayList<>();
        if (site == null) return found;
        for (int n = 0; n < 16 && found.size() < 3; n++) {
            double a = (mix(seed, site.x, site.z) & 15) * 0.3927 + n * 2.3562;
            boolean along = Math.abs(Math.cos(a)) > Math.abs(Math.sin(a));
            int dx = along ? (int) Math.signum(Math.cos(a)) : 0, dz = along ? 0 : (int) Math.signum(Math.sin(a));
            for (int d = site.reach() - 20; d < site.reach() + 110; d += 2) {
                int x = site.x + (int) (Math.cos(a) * d), z = site.z + (int) (Math.sin(a) * d);
                Column c = plain(x, z);
                if (!c.wet()) continue;
                // Orilla baja, y agua de sobra para un barco
                Column shore = plain(x - dx * 3, z - dz * 3);
                int length = 7 + (mix(seed + 1, x, z) >>> 5 & 3);
                boolean good = c.fluid == WATER && c.fall < -900 && !shore.wet() && shore.ground - c.top < 5;
                for (int k = 2; good && k <= length + 2; k += 2) {
                    Column w = plain(x + dx * k, z + dz * k);
                    good = w.fluid == WATER && w.top == c.top && w.fall < -900;
                }
                final int fx = x, fz = z;
                if (good && found.stream().allMatch(o -> Math.hypot(o.x - fx, o.z - fz) > 45)) found.add(new Dock(x, z, dx, dz, length, c.top));
                break;
            }
        }
        return found;
    }

    boolean built(int x, int z, int margin) {
        int ci = Math.floorDiv(x, CITY_SPACING * 16), cj = Math.floorDiv(z, CITY_SPACING * 16);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                if (!close(i, j, x, z, BIG + margin)) continue;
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
