package com.miejercito;

import com.miejercito.mundo.RoadPlan;
import com.miejercito.mundo.RoadPlan.City;
import com.miejercito.mundo.RoadPlan.Node;
import com.miejercito.mundo.RoadPlan.Way;
import com.miejercito.mundo.Spans;
import com.miejercito.mundo.terreno.GeoConfig;
import com.miejercito.mundo.terreno.Geography;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Las carreteras. Dentro de un reino todas las ciudades quedan unidas, las capitales vecinas tambien
 * entre si, y de cada puerta sale un camino. Van pegadas al terreno, rodean las construcciones, cruzan
 * rios con puentes (nunca el mar) y a veces atraviesan una montana por un tunel. La geometria esta en
 * {@link RoadPlan}; aqui se conecta con el mundo.
 */
public class Roads extends Feature<NoneFeatureConfiguration> {
    public Roads(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    /** Un camino entre dos ciudades. El trazado se calcula la primera vez que hace falta. */
    static final class Road {
        final City from, to;
        final List<City> avoid;
        /** Las anteriores de su territorio: aprovecha su recorrido en vez de abrir otro al lado. */
        final List<Road> before;
        /** Recorrido ya decidido (los caminos de ronda), o null si hay que buscarlo. */
        final List<Way> fixed;
        /** El tramo de la red al que pertenece; null en los mundos anteriores a ella. */
        final com.miejercito.mundo.via.Link link;
        final int minX, minZ, maxX, maxZ;
        private volatile Node[] route;
        private volatile int[] box;
        private Set<Long> cells;
        private List<RoadPlan.Tunnel> tunnels;
        private List<Spans.Span> spans;

        private Road(City from, City to, List<City> avoid, List<Road> before, List<Way> fixed) { this(from, to, avoid, before, fixed, null); }

        Road(City from, City to, List<City> avoid, List<Road> before, List<Way> fixed, com.miejercito.mundo.via.Link link) {
            this.link = link;
            this.from = from;
            this.to = to;
            this.avoid = avoid;
            this.before = before;
            this.fixed = fixed;
            int margin = fixed == null ? RoadPlan.DETOUR + 40 : from.box() + 16;
            minX = Math.min(from.x(), to.x()) - margin;
            minZ = Math.min(from.z(), to.z()) - margin;
            maxX = Math.max(from.x(), to.x()) + margin;
            maxZ = Math.max(from.z(), to.z()) + margin;
        }

        boolean ready() { return route != null; }

        /** Si puede pisar ese cuadro; una vez trazada, con sus medidas de verdad. */
        boolean touches(int x0, int z0, int x1, int z1) {
            int[] b = box;
            return b == null ? minX <= x1 && maxX >= x0 && minZ <= z1 && maxZ >= z0 : b[0] - 12 <= x1 && b[2] + 12 >= x0 && b[1] - 12 <= z1 && b[3] + 12 >= z0;
        }

        /** Si pasa a menos de esa distancia de un punto. */
        boolean near(Structure.GenerationContext context, double x, double z, double reach) {
            Node[] r = route(context);
            for (int i = 0; i + 1 < r.length; i++) {
                Node a = r[i], b = r[i + 1];
                if (Math.min(a.x(), b.x()) - reach > x || Math.max(a.x(), b.x()) + reach < x || Math.min(a.z(), b.z()) - reach > z || Math.max(a.z(), b.z()) + reach < z) continue;
                double dx = b.x() - a.x(), dz = b.z() - a.z(), t = Math.max(0, Math.min(1, ((x - a.x()) * dx + (z - a.z()) * dz) / Math.max(1e-6, dx * dx + dz * dz)));
                if (Math.hypot(x - a.x() - t * dx, z - a.z() - t * dz) <= reach) return true;
            }
            return false;
        }

        private double[] half;

        /** Lo ancha que es en cada punto: se estrecha para entrar en los tuneles y en los puentes especiales. */
        synchronized double[] half(Structure.GenerationContext context) {
            if (half != null) return half;
            Node[] r = route(context);
            double wide = from.equals(to) && link.grade == com.miejercito.mundo.via.Grade.IMPERIAL ? com.miejercito.mundo.via.Grade.MAIN.half : link.grade.half;
            double[] out = new double[r.length];
            double last = -1e9;
            java.util.Arrays.fill(out, wide);
            for (int pass = 0; pass < 2; pass++) {
                last = pass == 0 ? -1e9 : 1e9;
                for (int k = 0; k < r.length; k++) {
                    int i = pass == 0 ? k : r.length - 1 - k;
                    if (r[i].tunnel() || r[i].style() > 4) last = r[i].along();
                    out[i] = Math.min(out[i], Math.max(Math.min(wide, 2.6), 2.6 + (Math.abs(r[i].along() - last) - 6) * 0.2));
                }
            }
            return half = out;
        }

        synchronized List<RoadPlan.Tunnel> tunnels(Structure.GenerationContext context) {
            if (tunnels == null) tunnels = RoadPlan.tunnels(route(context));
            return tunnels;
        }

        synchronized List<Spans.Span> spans(Structure.GenerationContext context) {
            if (spans == null) spans = Spans.of(route(context));
            return spans;
        }

        synchronized Node[] route(Structure.GenerationContext context) {
            if (route == null) {
                Set<Long> used = new HashSet<>();
                for (Road road : before) {
                    road.route(context);
                    used.addAll(road.cells);
                }
                long start = System.currentTimeMillis();
                Set<Long> mine = new HashSet<>(used);
                List<Node[]> earlier = new ArrayList<>();
                for (Road road : before) earlier.add(road.route(context));
                Node[] found = plot(context, this, mine, earlier);
                int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
                for (Node n : found) {
                    b[0] = Math.min(b[0], (int) n.x());
                    b[1] = Math.min(b[1], (int) n.z());
                    b[2] = Math.max(b[2], (int) n.x());
                    b[3] = Math.max(b[3], (int) n.z());
                }
                box = found.length == 0 ? new int[] {1 << 29, 1 << 29, -(1 << 29), -(1 << 29)} : b;
                route = found;
                mine.removeAll(used);
                cells = mine;
                long time = System.currentTimeMillis() - start;
                SPENT.addAndGet(time);
                SLOWEST.accumulateAndGet(time, Math::max);
            }
            return route;
        }
    }

    private record Key(long seed, int x, int z) {}

    private static final Map<Key, List<City>> TERRITORIES = new ConcurrentHashMap<>();
    private static final Map<Key, List<Road>> ROADS = new ConcurrentHashMap<>(), RINGS = new ConcurrentHashMap<>();
    private static final Map<Key, Integer> ROUGH = new ConcurrentHashMap<>(), EXACT = new ConcurrentHashMap<>();
    private static final Map<Key, Integer> BIOMES = new ConcurrentHashMap<>();
    /** El sitio aproximado de las construcciones ajenas que tocan cada cuadro de 64 bloques: solo se calculan las de por donde se busca camino. */
    private static final Map<Key, List<BoundingBox>> NEARBY = new ConcurrentHashMap<>();
    /** Milisegundos gastados trazando, para vigilar que no congele el juego. */
    private static final java.util.concurrent.atomic.AtomicLong SPENT = new java.util.concurrent.atomic.AtomicLong(),
            SLOWEST = new java.util.concurrent.atomic.AtomicLong();

    static void forget() {
        TERRITORIES.clear();
        ROADS.clear();
        RINGS.clear();
        ROUGH.clear();
        EXACT.clear();
        BIOMES.clear();
        NEARBY.clear();
        CORRIDORS.clear();
    }

    /** Las ciudades de un territorio; la capital va la primera. */
    private static List<City> territory(Structure.GenerationContext context, int rx, int rz) {
        Key key = new Key(context.seed(), rx, rz);
        List<City> known = TERRITORIES.get(key);
        if (known != null) return known;
        List<City> found = new ArrayList<>(KingdomStructure.cities(context, rx, rz));
        TERRITORIES.put(key, found);
        return found;
    }

    /** Los caminos que salen de un territorio. */
    static List<Road> roads(Structure.GenerationContext context, int rx, int rz) {
        Key key = new Key(context.seed(), rx, rz);
        List<Road> known = ROADS.get(key);
        if (known != null) return known;
        List<Road> roads = new ArrayList<>();
        List<City> cities = territory(context, rx, rz);
        // Arbol de recorrido minimo: cada ciudad se une a la red por el tramo mas corto
        if (!cities.isEmpty()) {
            List<City> linked = new ArrayList<>(List.of(cities.get(0)));
            List<City> loose = new ArrayList<>(cities.subList(1, cities.size()));
            while (!loose.isEmpty()) {
                City from = null, to = null;
                double best = Double.MAX_VALUE;
                for (City a : linked) {
                    for (City b : loose) {
                        double d = Math.hypot(a.x() - b.x(), a.z() - b.z());
                        if (d < best) {
                            best = d;
                            from = a;
                            to = b;
                        }
                    }
                }
                roads.add(new Road(from, to, cities, List.copyOf(roads), null));
                linked.add(to);
                loose.remove(to);
            }
            // Calzadas reales entre las capitales vecinas, calculadas igual desde los dos lados
            for (int[] n : new int[][] {{1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
                List<City> other = territory(context, rx + n[0], rz + n[1]);
                if (other.isEmpty()) continue;
                boolean forward = n[0] + n[1] > 0;
                List<City> here = forward ? cities : other, there = forward ? other : cities;
                List<City> avoid = new ArrayList<>(here);
                avoid.addAll(there);
                roads.add(new Road(here.get(0), there.get(0), avoid, List.of(), null));
            }
        }
        ROADS.put(key, roads);
        return roads;
    }

    /** Los caminos de ronda de las puertas a las que no llega ninguna carretera. */
    private static List<Road> rings(Structure.GenerationContext context, int rx, int rz) {
        Key key = new Key(context.seed(), rx, rz);
        List<Road> known = RINGS.get(key);
        if (known != null) return known;
        List<Road> rings = new ArrayList<>();
        for (City city : territory(context, rx, rz)) {
            boolean[] served = new boolean[4];
            for (Road road : roads(context, rx, rz)) {
                if (!road.from.equals(city) && !road.to.equals(city) || road.route(context).length == 0) continue;
                served[RoadPlan.side(city, road.from.equals(city) ? road.to : road.from)] = true;
            }
            // Si no llega ninguna, el camino de ronda une al menos las cuatro puertas entre si
            if (!served[0] && !served[1] && !served[2] && !served[3]) served[0] = true;
            for (int pass = 0; pass < 2; pass++) {
                for (int side = 0; side < 4; side++) {
                    if (served[side]) continue;
                    // Primero las vecinas de una puerta servida; en la segunda vuelta, lo que quede
                    int to = served[(side + 1) % 4] ? (side + 1) % 4 : served[(side + 3) % 4] ? (side + 3) % 4 : -1;
                    if (to < 0) continue;
                    served[side] = true;
                    rings.add(new Road(city, city, List.of(city), List.of(), RoadPlan.ring(city, side, to)));
                }
            }
        }
        RINGS.put(key, rings);
        return rings;
    }

    private static Node[] plot(Structure.GenerationContext context, Road road, Set<Long> used,
                              List<Node[]> before) {
        RoadPlan.Terrain terrain = terrain(context, road);
        List<City> ends = road.from.equals(road.to) ? List.of(road.from) : List.of(road.from, road.to);
        if (road.fixed != null) return RoadPlan.plot(terrain, road.fixed, ends, RoadPlan.STYLES, before);
        List<Way> way = RoadPlan.connect(terrain, road.from, road.to, road.avoid, used);
        if (way == null) return new Node[0];
        return RoadPlan.plot(terrain, way, ends, RoadPlan.STYLES, before);
    }

    private static int biome(Structure.GenerationContext context, int x, int z) {
        Key key = new Key(context.seed(), x >> 2, z >> 2);
        Integer known = BIOMES.get(key);
        if (known != null) return known;
        int sea = context.chunkGenerator().getSeaLevel() - 1;
        Holder<Biome> biome = context.chunkGenerator().getBiomeSource().getNoiseBiome(x >> 2, sea >> 2, z >> 2,
                context.randomState().sampler());
        int kind = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) ? 2
                : biome.is(BiomeTags.IS_RIVER) ? 1 : 0;
        BIOMES.put(key, kind);
        return kind;
    }

    /**
     * El terreno visto por el trazado. La altura aproximada es la misma estimacion rapida que usa el
     * juego, mucho mas barata que calcular la columna entera.
     */
    private static RoadPlan.Terrain terrain(Structure.GenerationContext context, Road road) {
        if (context.chunkGenerator() instanceof TerrainGenerator generator) return terrain(context, generator.geography());
        int sea = context.chunkGenerator().getSeaLevel() - 1;
        return new RoadPlan.Terrain() {
            @Override
            public int rough(int x, int z) {
                Key key = new Key(context.seed(), x, z);
                Integer known = ROUGH.get(key);
                if (known != null) return known;
                int height = sea;
                if (biome(context, x, z) == 0) {
                    var density = context.randomState().router().initialDensityWithoutJaggedness();
                    height = context.heightAccessor().getMinBuildHeight();
                    for (int y = 256; y > height; y -= 8) {
                        if (density.compute(new DensityFunction.SinglePointContext(x, y, z)) > 0.390625D) {
                            height = y + 4;
                            break;
                        }
                    }
                }
                ROUGH.put(key, height);
                return height;
            }

            @Override
            public int height(int x, int z) {
                Key key = new Key(context.seed(), x, z);
                Integer known = EXACT.get(key);
                if (known != null) return known;
                int height = context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                                context.heightAccessor(), context.randomState());
                EXACT.put(key, height);
                return height;
            }

            @Override
            public boolean ocean(int x, int z) { return biome(context, x, z) == 2; }

            @Override
            public boolean river(int x, int z) { return biome(context, x, z) == 1; }

            @Override
            public boolean blocked(int x, int z) { return near(nearby(context, x >> 6, z >> 6), x, z); }

            @Override
            public int sea() { return sea; }
        };
    }

    /** Con el terreno propio no hay que estimar nada: se le pregunta a la geografia, que contesta al momento. */
    private static RoadPlan.Terrain terrain(Structure.GenerationContext context, Geography geography) {
        return new RoadPlan.Terrain() {
            @Override
            public int rough(int x, int z) { return geography.column(x, z).top(); }

            @Override
            public int height(int x, int z) { return geography.column(x, z).ground(); }

            @Override
            public boolean ocean(int x, int z) {
                Geography.Column c = geography.column(x, z);
                return c.wet() && !c.river() || c.fluid() == Geography.LAVA;
            }

            @Override
            public boolean river(int x, int z) {
                Geography.Column c = geography.column(x, z);
                return c.wet() && c.river() && c.top() - c.ground() < 18;
            }

            @Override
            public boolean deep(int x, int z) {
                Geography.Column c = geography.column(x, z);
                return c.wet() && c.top() - c.ground() >= 18;
            }

            @Override
            public int water(int x, int z) {
                Geography.Column c = geography.column(x, z);
                return c.wet() ? c.top() : Integer.MIN_VALUE / 2;
            }

            @Override
            public int stride() { return 1; }

            @Override
            public boolean blocked(int x, int z) {
                return geography.scenic(x, z) || near(nearby(context, x >> 6, z >> 6), x, z);
            }

            @Override
            public int sea() { return GeoConfig.WATER; }
        };
    }

    private static boolean near(List<BoundingBox> boxes, int x, int z) {
        for (BoundingBox box : boxes) {
            if (x >= box.minX() - 4 && x <= box.maxX() + 4 && z >= box.minZ() - 4 && z <= box.maxZ() + 4) return true;
        }
        return false;
    }

    /**
     * Las construcciones de superficie (aldeas, templos, las de otros mods...) que van a generarse en un
     * cuadro de 64 bloques. Se calculan antes de que existan, igual que hara el juego.
     */
    private static List<BoundingBox> nearby(Structure.GenerationContext context, int tileX, int tileZ) {
        Key key = new Key(context.seed(), tileX, tileZ);
        List<BoundingBox> known = NEARBY.get(key);
        if (known != null) return known;
        List<BoundingBox> boxes = new ArrayList<>();
        int minX = tileX * 64 - 4, minZ = tileZ * 64 - 4, maxX = minX + 71, maxZ = minZ + 71;
        // Una construccion puede extenderse unos cinco chunks desde donde nace
        int reach = 80;
        for (StructureSet set : context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)) {
            if (!(set.placement() instanceof RandomSpreadStructurePlacement spread)) continue;
            int step = spread.spacing() * 16;
            for (int x = Math.floorDiv(minX - reach, step); x <= Math.floorDiv(maxX + reach, step); x++) {
                for (int z = Math.floorDiv(minZ - reach, step); z <= Math.floorDiv(maxZ + reach, step); z++) {
                    ChunkPos chunk = spread.getPotentialStructureChunk(context.seed(), x * spread.spacing(),
                            z * spread.spacing());
                    if (chunk.getMaxBlockX() < minX - reach || chunk.getMinBlockX() > maxX + reach
                            || chunk.getMaxBlockZ() < minZ - reach || chunk.getMinBlockZ() > maxZ + reach) continue;
                    // En el mar no hay que mirar: por ahi no pasa ninguna carretera
                    if (biome(context, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ()) == 2) continue;
                    for (var entry : set.structures()) {
                        Structure structure = entry.structure().value();
                        if (structure instanceof KingdomStructure || !onSurface(structure.step())) continue;
                        if (!fits(context, structure, chunk)) continue;
                        // Las aldeas y demas estructuras por piezas se extienden bastante; el resto, poco
                        int half = structure instanceof JigsawStructure ? 64 : 20;
                        int cx = chunk.getMiddleBlockX(), cz = chunk.getMiddleBlockZ();
                        if (cx + half >= minX && cx - half <= maxX && cz + half >= minZ && cz - half <= maxZ) {
                            boxes.add(new BoundingBox(cx - half, 0, cz - half, cx + half, 0, cz + half));
                        }
                        break;
                    }
                }
            }
        }
        NEARBY.put(key, boxes);
        return boxes;
    }

    private static boolean onSurface(GenerationStep.Decoration step) {
        return step == GenerationStep.Decoration.SURFACE_STRUCTURES
                || step == GenerationStep.Decoration.TOP_LAYER_MODIFICATION;
    }

    /**
     * Si el bioma admite esa construccion. No se arma pieza a pieza: seria carisimo, y al construir la
     * carretera ya se protegen las piezas de verdad.
     */
    private static boolean fits(Structure.GenerationContext context, Structure structure, ChunkPos chunk) {
        int sea = context.chunkGenerator().getSeaLevel();
        return structure.biomes().contains(context.chunkGenerator().getBiomeSource().getNoiseBiome(
                chunk.getMiddleBlockX() >> 2, sea >> 2, chunk.getMiddleBlockZ() >> 2, context.randomState().sampler()));
    }

    /** Lo que ya se sabe que hay en este chunk: ahi no se toca nada. */
    private static List<BoundingBox> built(WorldGenLevel level, ChunkPos chunk) {
        List<BoundingBox> boxes = new ArrayList<>();
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (int cx = chunk.x - 1; cx <= chunk.x + 1; cx++) {
            for (int cz = chunk.z - 1; cz <= chunk.z + 1; cz++) {
                var access = level.getChunk(cx, cz, ChunkStatus.STRUCTURE_REFERENCES);
                for (var reference : access.getAllReferences().entrySet()) {
                    Structure structure = reference.getKey();
                    if (structure instanceof KingdomStructure || !onSurface(structure.step())
                            || registry.getKey(structure) == null) continue;
                    for (long origin : reference.getValue()) {
                        ChunkPos at = new ChunkPos(origin);
                        // Mas lejos no se puede mirar mientras se genera
                        if (Math.max(Math.abs(at.x - chunk.x), Math.abs(at.z - chunk.z)) > 8) continue;
                        StructureStart start = level.getChunk(at.x, at.z, ChunkStatus.STRUCTURE_STARTS)
                                .getStartForStructure(structure);
                        if (start == null || !start.isValid()) continue;
                        start.getPieces().forEach(piece -> boxes.add(piece.getBoundingBox()));
                    }
                }
            }
        }
        return boxes;
    }

    /** Los caminos que pueden pasar por ese chunk; de paso apunta las ciudades de alrededor. */
    private static List<Road> gather(Structure.GenerationContext context, ChunkPos chunk, List<City> cities) {
        WorldAtlas atlas = WorldAtlas.of(context.chunkGenerator());
        if (atlas != null && atlas.ways().woven) {
            int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
            for (com.miejercito.mundo.atlas.Settlement s : atlas.atlas.near(x, z, 400)) if (s.parent < 0 && s.realm >= 0) cities.add(atlas.ways().city(s));
            return atlas.ways().crossing(chunk.getMinBlockX() - 17, chunk.getMinBlockZ() - 17, chunk.getMaxBlockX() + 17, chunk.getMaxBlockZ() + 17);
        }
        int rx = KingdomStructure.region(chunk.x), rz = KingdomStructure.region(chunk.z);
        // Tambien los de los territorios vecinos: una calzada puede asomar por una esquina
        Map<String, Road> all = new LinkedHashMap<>();
        for (int[] n : new int[][] {{0, 0}, {1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
            for (Road r : roads(context, rx + n[0], rz + n[1])) all.putIfAbsent(r.from + " " + r.to, r);
        }
        List<Road> near = new ArrayList<>(all.values());
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                for (City city : territory(context, rx + i, rz + j)) {
                    cities.add(city);
                    // Con las poblaciones del atlas, las puertas ya se unen por sus calles
                    if (WorldAtlas.of(context.chunkGenerator()) != null) continue;
                    // Solo hace falta calcular los caminos de ronda al pasar junto a la ciudad
                    if (Math.abs(chunk.getMiddleBlockX() - city.x()) <= city.box() + 48
                            && Math.abs(chunk.getMiddleBlockZ() - city.z()) <= city.box() + 48) {
                        for (Road ring : rings(context, rx + i, rz + j)) {
                            if (ring.from.equals(city)) near.add(ring);
                        }
                    }
                }
            }
        }
        return near;
    }

    private static final Map<Key, long[]> CORRIDORS = new ConcurrentHashMap<>();

    /** Si por ese bloque pasa una carretera, con sus cunetas. Las casas se apartan. */
    static boolean corridor(Structure.GenerationContext context, int x, int z) {
        if (CORRIDORS.size() > 60000) CORRIDORS.clear();
        Key key = new Key(context.seed(), x >> 4, z >> 4);
        long[] known = CORRIDORS.get(key);
        if (known == null) CORRIDORS.put(key, known = corridors(context, new ChunkPos(x >> 4, z >> 4)));
        int at = (x & 15) << 4 | z & 15;
        return known.length > 0 && (known[at >> 6] >>> (at & 63) & 1) != 0;
    }

    private static long[] corridors(Structure.GenerationContext context, ChunkPos chunk) {
        int x0 = chunk.getMinBlockX(), z0 = chunk.getMinBlockZ();
        long[] out = new long[4];
        boolean any = false;
        WorldAtlas atlas = WorldAtlas.of(context.chunkGenerator());
        if (atlas != null) for (com.miejercito.mundo.via.Wayside.Post p : atlas.ways().posts(x0, z0, x0 + 15, z0 + 15)) {
            var l = p.house().lot();
            for (int k = 0; k < 256; k++) {
                int x = x0 + (k >> 4), z = z0 + (k & 15);
                if (x < l.x() - 2 || z < l.z() - 2 || x > l.x() + l.sizeX() + 1 || z > l.z() + l.sizeZ() + 1) continue;
                out[k >> 6] |= 1L << (k & 63);
                any = true;
            }
        }
        for (Road road : gather(context, chunk, new ArrayList<>())) {
            double reach = road.link == null ? 46 : (road.link.grade.half + 4.2) * (road.link.grade.half + 4.2);
            if (road.minX > x0 + 24 || road.maxX < x0 - 8 || road.minZ > z0 + 24 || road.maxZ < z0 - 8) continue;
            Node[] route = road.route(context);
            for (int i = 0; i + 1 < route.length; i++) {
                Node a = route[i], b = route[i + 1];
                if (a.tunnel() && b.tunnel() || Math.min(a.x(), b.x()) > x0 + 23 || Math.max(a.x(), b.x()) < x0 - 8 || Math.min(a.z(), b.z()) > z0 + 23 || Math.max(a.z(), b.z()) < z0 - 8) continue;
                double dx = b.x() - a.x(), dz = b.z() - a.z(), len = Math.max(1e-6, dx * dx + dz * dz);
                for (int k = 0; k < 256; k++) {
                    double px = x0 + (k >> 4) + 0.5 - a.x(), pz = z0 + (k & 15) + 0.5 - a.z(), t = Math.max(0, Math.min(1, (px * dx + pz * dz) / len));
                    double ox = px - t * dx, oz = pz - t * dz;
                    if (ox * ox + oz * oz > reach) continue;
                    out[k >> 6] |= 1L << (k & 63);
                    any = true;
                }
            }
        }
        return any ? out : new long[0];
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        ChunkPos chunk = new ChunkPos(ctx.origin());
        Structure.GenerationContext context = KingdomStructure.context(level.getLevel(), chunk);
        List<City> cities = new ArrayList<>();
        List<Road> near = gather(context, chunk, cities);
        int x0 = chunk.getMinBlockX(), z0 = chunk.getMinBlockZ();
        List<RoadPlan.Segment> segments = new ArrayList<>();
        List<RoadPlan.Tunnel> tunnels = new ArrayList<>();
        List<Spans.Span> spans = new ArrayList<>();
        List<RoadPlan.Arch> arches = new ArrayList<>();
        List<BoundingBox> built = built(level, chunk);
        WorldAtlas atlas = WorldAtlas.of(context.chunkGenerator());
        boolean woven = atlas != null && atlas.ways().woven;
        if (woven) for (com.miejercito.mundo.via.Wayside.Post p : atlas.ways().posts(x0 - 16, z0 - 16, x0 + 31, z0 + 31)) {
            var l = p.house().lot();
            built.add(new BoundingBox(l.x(), 0, l.z(), l.x() + l.sizeX() - 1, 0, l.z() + l.sizeZ() - 1));
        }
        int id = 0;
        for (Road road : near) {
            id++;
            if (road.minX > x0 + 31 || road.maxX < x0 - 16 || road.minZ > z0 + 31 || road.maxZ < z0 - 16) continue;
            Node[] route = road.route(context);
            double[] half = woven ? road.half(context) : null;
            List<RoadPlan.Look> looks = woven ? atlas.ways().looks(road) : null;
            if (woven && !road.from.equals(road.to) && road.touches(x0 - 8, z0 - 8, x0 + 23, z0 + 23) && road.near(context, x0 + 8, z0 + 8, 24)) {
                for (RoadPlan.Arch a : atlas.ways().furniture(road.link).arches()) if (a.near(x0, z0, x0 + 15, z0 + 15)) arches.add(a);
            }
            for (RoadPlan.Tunnel t : road.tunnels(context)) {
                int ex = t.x() + t.dx() * t.length(), ez = t.z() + t.dz() * t.length();
                if (!tunnels.contains(t) && Math.min(t.x(), ex) - 7 <= x0 + 15 && Math.max(t.x(), ex) + 7 >= x0
                        && Math.min(t.z(), ez) - 7 <= z0 + 15 && Math.max(t.z(), ez) + 7 >= z0) {
                    tunnels.add(t);
                }
            }
            for (Spans.Span s : road.spans(context)) if (!spans.contains(s) && s.near(x0 - 16, z0 - 16, x0 + 31, z0 + 31)) spans.add(s);
            for (int i = 0; i + 1 < route.length; i++) {
                Node a = route[i], b = route[i + 1];
                if (Math.min(a.x(), b.x()) - 7 <= x0 + 31 && Math.max(a.x(), b.x()) + 7 >= x0 - 16
                        && Math.min(a.z(), b.z()) - 7 <= z0 + 31 && Math.max(a.z(), b.z()) + 7 >= z0 - 16) {
                    segments.add(woven ? new RoadPlan.Segment(id, a, b, Math.min(half[i], half[i + 1]), looks.get(i * 2 < route.length ? 0 : 1)) : new RoadPlan.Segment(id, a, b));
                }
            }
        }
        if (segments.isEmpty() && tunnels.isEmpty()) return false;
        return RoadPlan.build(world(level, chunk, cities, built), segments, tunnels, spans, arches, x0, z0);
    }

    private static RoadPlan.World world(WorldGenLevel level, ChunkPos chunk, List<City> cities,
                                        List<BoundingBox> built) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        return new RoadPlan.World() {
            private BlockState state(int x, int y, int z) { return level.getBlockState(pos.set(x, y, z)); }

            @Override
            public boolean writable(int x, int z) {
                return Math.abs((x >> 4) - chunk.x) <= 1 && Math.abs((z >> 4) - chunk.z) <= 1;
            }

            @Override
            public boolean protect(int x, int z) {
                // Nunca se pisa una ciudad: ni dentro de sus muros ni sus huertas (los ejes quedan libres)
                for (City c : cities) {
                    int dx = Math.abs(x - c.x()), dz = Math.abs(z - c.z());
                    if (dx <= c.radius() + 3 && dz <= c.radius() + 3) return true;
                }
                for (BoundingBox box : built) {
                    if (x >= box.minX() - 1 && x <= box.maxX() + 1 && z >= box.minZ() - 1 && z <= box.maxZ() + 1) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public int surface(int x, int z) {
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                while (y > level.getMinBuildHeight() + 1) {
                    BlockState state = state(x, y, z);
                    if (!state.getFluidState().isEmpty()) break;
                    if (!state.isAir() && !state.canBeReplaced() && !state.is(BlockTags.LEAVES)
                            && !state.is(BlockTags.LOGS) && !state.is(Blocks.MUSHROOM_STEM)
                            && !state.is(Blocks.BROWN_MUSHROOM_BLOCK) && !state.is(Blocks.RED_MUSHROOM_BLOCK)
                            && state.isCollisionShapeFullBlock(level, pos)) break;
                    y--;
                }
                return y;
            }

            @Override
            public boolean water(int x, int y, int z) { return !state(x, y, z).getFluidState().isEmpty(); }

            @Override
            public boolean air(int x, int y, int z) { return state(x, y, z).isAir(); }

            @Override
            public boolean firm(int x, int y, int z) {
                BlockState state = state(x, y, z);
                return state.isCollisionShapeFullBlock(level, pos);
            }

            @Override
            public boolean soil(int x, int y, int z) { return state(x, y, z).is(BlockTags.DIRT); }

            @Override
            public boolean log(int x, int y, int z) {
                BlockState state = state(x, y, z);
                return state.is(BlockTags.LOGS) || state.is(Blocks.MUSHROOM_STEM)
                        || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.RED_MUSHROOM_BLOCK)
                        || state.is(Blocks.MANGROVE_ROOTS);
            }

            @Override
            public boolean leaves(int x, int y, int z) {
                BlockState state = state(x, y, z);
                return state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)
                        || state.is(Blocks.NETHER_WART_BLOCK);
            }

            @Override
            public int leafDistance(int x, int y, int z) {
                BlockState state = state(x, y, z);
                return state.getBlock() instanceof LeavesBlock ? state.getValue(LeavesBlock.DISTANCE) : 0;
            }

            @Override
            public void lower(int x, int z, int from, int to) {
                BlockState top = state(x, from, z);
                boolean snow = state(x, from + 1, z).is(Blocks.SNOW);
                BlockState layer = state(x, from + 1, z);
                for (int y = from + 6; y > to; y--) {
                    if (!state(x, y, z).isAir()) level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(pos.set(x, to, z), top, 2);
                if (snow) level.setBlock(pos.set(x, to + 1, z), layer, 2);
            }

            @Override
            public boolean loose(int x, int y, int z) {
                BlockState state = state(x, y, z);
                if (state.isAir() || !state.getFluidState().isEmpty()) return false;
                return state.canBeReplaced() || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)
                        || state.is(Blocks.SNOW) || state.is(Blocks.VINE) || state.is(Blocks.BEE_NEST)
                        || state.is(Blocks.COCOA) || state.is(Blocks.MOSS_CARPET) || state.is(Blocks.SUGAR_CANE)
                        || state.is(Blocks.BAMBOO) || state.is(Blocks.CACTUS);
            }

            @Override
            public void set(int x, int y, int z, String id) {
                BlockState state = CityPiece.parse(id);
                if (state == null) return;
                BlockPos at = new BlockPos(x, y, z);
                level.setBlock(at, state, 2);
                Block block = state.getBlock();
                if (block instanceof net.minecraft.world.level.block.FenceBlock
                        || block instanceof net.minecraft.world.level.block.WallBlock) {
                    level.getChunk(at).markPosForPostprocessing(at);
                }
            }
        };
    }

    /** Traza las carreteras del territorio, genera los chunks de una y de un puente, y cuenta el resultado. */
    static String check(net.minecraft.server.level.ServerLevel level, ChunkPos here) {
        var context = KingdomStructure.context(level, here);
        int rx = KingdomStructure.region(here.x), rz = KingdomStructure.region(here.z);
        List<Road> roads = roads(context, rx, rz);
        long start = System.currentTimeMillis();
        int traced = 0, bridges = 0, tunnels = 0;
        double steepest = 0;
        Node land = null, water = null, bore = null;
        StringBuilder failed = new StringBuilder();
        List<Road> all = new ArrayList<>(roads);
        List<Road> rings = rings(context, rx, rz);
        all.addAll(rings);
        for (Road road : all) {
            Node[] route = road.route(context);
            if (route.length == 0) {
                if (road.fixed == null) failed.append(why(context, road));
                continue;
            }
            if (road.fixed == null) traced++;
            if (land == null) land = route[route.length / 2];
            for (int i = 1; i < route.length; i++) {
                if (route[i].bridge() && !route[i - 1].bridge()) {
                    bridges++;
                    if (water == null) water = route[Math.min(route.length - 1, i + 1)];
                }
                if (route[i].tunnel() && !route[i - 1].tunnel()) {
                    tunnels++;
                    if (bore == null) bore = route[Math.min(route.length - 1, i + 8)];
                }
                steepest = Math.max(steepest, Math.abs(route[i].y() - route[i - 1].y())
                        / Math.max(0.5D, route[i].along() - route[i - 1].along()));
            }
        }
        long time = System.currentTimeMillis() - start;
        String text = "Carreteras en el territorio: " + traced + " de " + roads.size() + "; rondas " + rings.size()
                + "; puentes " + bridges + "; tuneles " + tunnels + "; pendiente maxima " + Math.round(steepest * 100)
                + "%; trazadas en " + time + " ms; total de trazados " + SPENT.get() + " ms, el peor " + SLOWEST.get()
                + " ms; construcciones ajenas previstas " + NEARBY.values().stream().flatMap(List::stream)
                .distinct().count();
        text += failed;
        if (land != null) text += "; calzada en tierra: " + paving(level, land);
        if (water != null) text += "; calzada en el puente x=" + (int) water.x() + " z=" + (int) water.z() + ": " + paving(level, water);
        if (bore != null) text += "; suelo del tunel x=" + (int) bore.x() + " z=" + (int) bore.z() + ": " + paving(level, bore);
        return text;
    }

    /** El puente especial mas cercano de cada clase en los territorios de alrededor, para ir a verlos: florido y de madera. */
    public static Spans.Span[] showy(net.minecraft.server.level.ServerLevel level, ChunkPos here) {
        var context = KingdomStructure.context(level, here);
        int rx = KingdomStructure.region(here.x), rz = KingdomStructure.region(here.z);
        Spans.Span[] best = new Spans.Span[2];
        for (int ring = 0; ring <= 3 && (best[0] == null || best[1] == null); ring++) {
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring) continue;
                    for (Road road : roads(context, rx + i, rz + j)) {
                        for (Spans.Span s : road.spans(context)) {
                            int kind = s.timber() ? 1 : 0;
                            if (best[kind] == null) best[kind] = s;
                        }
                    }
                }
            }
        }
        return best;
    }

    /** Cuanta agua hay en linea recta entre dos ciudades que no se han podido unir. */
    private static String why(Structure.GenerationContext context, Road road) {
        RoadPlan.Terrain terrain = terrain(context, road);
        City a = road.from, b = road.to;
        double length = Math.hypot(a.x() - b.x(), a.z() - b.z()), run = 0, longest = 0;
        int steps = (int) (length / 16), wet = 0;
        for (int i = 0; i <= steps; i++) {
            int x = a.x() + (b.x() - a.x()) * i / Math.max(1, steps), z = a.z() + (b.z() - a.z()) * i / Math.max(1, steps);
            boolean water = terrain.ocean(x, z) || terrain.height(x, z) < terrain.sea();
            if (water) wet++;
            run = water ? run + 16 : 0;
            longest = Math.max(longest, run);
        }
        return " [sin unir: " + (int) length + " bloques, agua " + wet * 100 / (steps + 1) + "%, seguida " + (int) longest
                + "]";
    }

    private static int paving(net.minecraft.server.level.ServerLevel level, Node node) {
        int count = 0;
        for (int x = (int) node.x() - 3; x <= (int) node.x() + 3; x++) {
            for (int z = (int) node.z() - 3; z <= (int) node.z() + 3; z++) {
                level.getChunk(x >> 4, z >> 4);
                BlockState state = level.getBlockState(new BlockPos(x, (int) Math.floor(node.y()), z));
                if (!state.isAir() && state.getFluidState().isEmpty()) count++;
            }
        }
        return count;
    }
}
