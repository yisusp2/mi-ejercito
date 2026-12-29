package com.miejercito;

import com.miejercito.mundo.Walls;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Las carreteras. Dentro de un reino todas las ciudades quedan unidas, y las capitales vecinas
 * tambien entre si. El trazado busca el camino mas comodo sobre el terreno: rodea montanas y
 * ciudades, suaviza las cuestas con losas y solo cruza rios (con puentes), nunca el oceano.
 */
public class Roads extends Feature<NoneFeatureConfiguration> {
    public Roads(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    record City(int x, int y, int z, int radius) {}

    /** Un punto del trazado: altura de la calzada, si es puente y la distancia recorrida. */
    record Node(double x, double z, double y, boolean bridge, int style, double along) {}

    /** Un camino entre dos ciudades. El trazado se calcula la primera vez que hace falta. */
    static final class Road {
        final City from, to;
        final List<City> avoid;
        final int minX, minZ, maxX, maxZ;
        private Node[] route;

        Road(City from, City to, List<City> avoid) {
            this.from = from;
            this.to = to;
            this.avoid = avoid;
            minX = Math.min(from.x, to.x) - DETOUR - 8;
            minZ = Math.min(from.z, to.z) - DETOUR - 8;
            maxX = Math.max(from.x, to.x) + DETOUR + 8;
            maxZ = Math.max(from.z, to.z) + DETOUR + 8;
        }

        synchronized Node[] route(Structure.GenerationContext context) {
            if (route == null) {
                long start = System.currentTimeMillis();
                route = plot(context, this);
                long time = System.currentTimeMillis() - start;
                SPENT.addAndGet(time);
                SLOWEST.accumulateAndGet(time, Math::max);
            }
            return route;
        }
    }

    private record Key(long seed, int x, int z) {}

    /** Terreno en un punto: suelo firme, superficie (agua incluida) y clase de agua. */
    private record Land(int floor, int surface, boolean ocean, boolean river) {}

    private static final Map<Key, List<City>> TERRITORIES = new ConcurrentHashMap<>();
    private static final Map<Key, List<Road>> ROADS = new ConcurrentHashMap<>();
    private static final Map<Key, Land> LAND = new ConcurrentHashMap<>(), ROUGH = new ConcurrentHashMap<>();
    /** Lo que puede desviarse un camino de la linea entre sus extremos. */
    private static final int DETOUR = 160, CELL = 32;
    /** Milisegundos gastados trazando, para vigilar que no congele el juego. */
    private static final java.util.concurrent.atomic.AtomicLong SPENT = new java.util.concurrent.atomic.AtomicLong(),
            SLOWEST = new java.util.concurrent.atomic.AtomicLong();

    static void forget() {
        TERRITORIES.clear();
        ROADS.clear();
        LAND.clear();
        ROUGH.clear();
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
                        double d = Math.hypot(a.x - b.x, a.z - b.z);
                        if (d < best) {
                            best = d;
                            from = a;
                            to = b;
                        }
                    }
                }
                roads.add(new Road(from, to, cities));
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
                roads.add(new Road(here.get(0), there.get(0), avoid));
            }
        }
        ROADS.put(key, roads);
        return roads;
    }

    private static int[] gate(City city, City towards, int out) {
        int dx = towards.x - city.x, dz = towards.z - city.z, d = city.radius + out;
        return Math.abs(dx) > Math.abs(dz) ? new int[] {city.x + Integer.signum(dx) * d, city.z}
                : new int[] {city.x, city.z + Integer.signum(dz) * d};
    }

    /**
     * Altura aproximada para elegir por donde pasar: la misma estimacion rapida que usa el juego, mucho
     * mas barata que calcular la columna entera. El trazado elegido se mide luego con precision.
     */
    private static Land rough(Structure.GenerationContext context, int x, int z) {
        Key key = new Key(context.seed(), x, z);
        Land known = ROUGH.get(key);
        if (known != null) return known;
        int sea = context.chunkGenerator().getSeaLevel() - 1;
        Holder<Biome> biome = context.chunkGenerator().getBiomeSource().getNoiseBiome(x >> 2, sea >> 2, z >> 2,
                context.randomState().sampler());
        boolean ocean = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN);
        boolean river = biome.is(BiomeTags.IS_RIVER);
        int height = sea;
        if (!ocean && !river) {
            var density = context.randomState().router().initialDensityWithoutJaggedness();
            height = context.heightAccessor().getMinBuildHeight();
            for (int y = 256; y > height; y -= 8) {
                if (density.compute(new DensityFunction.SinglePointContext(x, y, z)) > 0.390625D) {
                    height = y + 4;
                    break;
                }
            }
        }
        Land land = new Land(height, Math.max(height, sea), ocean, river);
        ROUGH.put(key, land);
        return land;
    }

    /** La altura exacta, para el perfil de la calzada. */
    private static Land land(Structure.GenerationContext context, int x, int z) {
        Key key = new Key(context.seed(), x, z);
        Land known = LAND.get(key);
        if (known != null) return known;
        var generator = context.chunkGenerator();
        int sea = generator.getSeaLevel() - 1;
        Holder<Biome> biome = generator.getBiomeSource().getNoiseBiome(x >> 2, sea >> 2, z >> 2,
                context.randomState().sampler());
        boolean ocean = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN);
        int floor = ocean ? sea : generator.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                context.heightAccessor(), context.randomState());
        Land land = new Land(floor, Math.max(floor, sea), ocean, biome.is(BiomeTags.IS_RIVER));
        LAND.put(key, land);
        return land;
    }

    private static long cell(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    private record Step(long cell, double cost, double estimate) {}

    /** Busqueda del camino mas comodo en una rejilla de 32 bloques. Null si no hay forma por tierra. */
    private static List<int[]> search(Structure.GenerationContext context, Road road, int[] start, int[] goal) {
        int sx = Math.floorDiv(start[0], CELL), sz = Math.floorDiv(start[1], CELL);
        int gx = Math.floorDiv(goal[0], CELL), gz = Math.floorDiv(goal[1], CELL);
        int lowX = Math.floorDiv(road.minX, CELL), highX = Math.floorDiv(road.maxX, CELL);
        int lowZ = Math.floorDiv(road.minZ, CELL), highZ = Math.floorDiv(road.maxZ, CELL);
        PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingDouble(Step::estimate));
        Map<Long, Double> costs = new HashMap<>();
        Map<Long, Long> parents = new HashMap<>();
        Set<Long> closed = new HashSet<>();
        costs.put(cell(sx, sz), 0.0D);
        open.add(new Step(cell(sx, sz), 0, 0));
        while (!open.isEmpty() && closed.size() < 4000) {
            Step step = open.poll();
            if (!closed.add(step.cell)) continue;
            int cx = (int) (step.cell >> 32), cz = (int) step.cell;
            if (cx == gx && cz == gz) {
                LinkedList<int[]> path = new LinkedList<>();
                for (Long at = step.cell; at != null; at = parents.get(at)) {
                    path.addFirst(new int[] {(int) (at >> 32) * CELL + CELL / 2, at.intValue() * CELL + CELL / 2});
                }
                return path;
            }
            Land here = rough(context, cx * CELL + CELL / 2, cz * CELL + CELL / 2);
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    int nx = cx + i, nz = cz + j;
                    if (i == 0 && j == 0 || nx < lowX || nx > highX || nz < lowZ || nz > highZ) continue;
                    long next = cell(nx, nz);
                    if (closed.contains(next)) continue;
                    int px = nx * CELL + CELL / 2, pz = nz * CELL + CELL / 2;
                    if (inCity(road.avoid, px, pz, Walls.MARGIN + 10)) continue;
                    Land there = rough(context, px, pz);
                    if (there.ocean) continue;
                    boolean water = there.river || there.floor < context.chunkGenerator().getSeaLevel() - 14;
                    double length = Math.hypot(i, j) * CELL;
                    double climb = Math.abs(there.surface - here.surface);
                    // Subir cuesta mucho mas cuanto mas empinado; el agua solo se cruza por lo estrecho
                    double weight = 1.0D + climb * climb / 40.0D + (water ? there.river ? 3.0D : 9.0D : 0.0D);
                    double cost = step.cost + length * weight;
                    if (cost >= costs.getOrDefault(next, Double.MAX_VALUE)) continue;
                    costs.put(next, cost);
                    parents.put(next, step.cell);
                    open.add(new Step(next, cost, cost + Math.hypot(gx - nx, gz - nz) * CELL * 1.4D));
                }
            }
        }
        return null;
    }

    private static double spline(double a, double b, double c, double d, double t) {
        return 0.5D * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - 3 * c + d - a) * t * t * t);
    }

    /** El trazado definitivo: curvas suaves, perfil de alturas sin escalones y puentes sobre el agua. */
    private static Node[] plot(Structure.GenerationContext context, Road road) {
        City a = road.from, b = road.to;
        int[] out = gate(a, b, 24), in = gate(b, a, 24);
        List<int[]> found = search(context, road, out, in);
        if (found == null) return new Node[0];
        List<int[]> control = new ArrayList<>();
        control.add(gate(a, b, 3));
        control.add(out);
        if (found.size() > 2) control.addAll(found.subList(1, found.size() - 1));
        control.add(in);
        control.add(gate(b, a, 3));
        List<double[]> points = new ArrayList<>();
        for (int i = 0; i + 1 < control.size(); i++) {
            int[] p0 = control.get(Math.max(0, i - 1)), p1 = control.get(i), p2 = control.get(i + 1),
                    p3 = control.get(Math.min(control.size() - 1, i + 2));
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(p2[0] - p1[0], p2[1] - p1[1]) / 3.0D));
            for (int s = 0; s < steps; s++) {
                double t = s / (double) steps;
                points.add(new double[] {spline(p0[0], p1[0], p2[0], p3[0], t), spline(p0[1], p1[1], p2[1], p3[1], t)});
            }
        }
        points.add(new double[] {control.get(control.size() - 1)[0], control.get(control.size() - 1)[1]});

        int n = points.size();
        double[] y = new double[n], along = new double[n];
        boolean[] water = new boolean[n];
        // Se mide uno de cada tres puntos (unos 9 bloques) y el resto se interpola
        int sea = context.chunkGenerator().getSeaLevel() - 1;
        for (int i = 0; i < n; i++) {
            int low = i - i % 3, high = Math.min(n - 1, low + 3);
            double[] p = points.get(i), l = points.get(low), h = points.get(high);
            double t = high == low ? 0 : (i - low) / (double) (high - low);
            double floor = land(context, (int) Math.round(l[0]), (int) Math.round(l[1])).floor * (1 - t)
                    + land(context, (int) Math.round(h[0]), (int) Math.round(h[1])).floor * t;
            water[i] = floor < sea - 0.5D;
            y[i] = water[i] ? sea + 2 : floor;
            if (i > 0) along[i] = along[i - 1] + Math.hypot(p[0] - points.get(i - 1)[0], p[1] - points.get(i - 1)[1]);
        }
        // Dos brazos de agua muy juntos se cruzan con un solo puente
        for (int i = 0, last = -100; i < n; i++) {
            if (!water[i]) continue;
            if (i - last > 1 && i - last <= 8) {
                for (int j = last + 1; j < i; j++) {
                    water[j] = true;
                    y[j] = Math.max(y[j], sea + 2);
                }
            }
            last = i;
        }
        // Media movil para quitar baches
        double[] smooth = y.clone();
        for (int i = 0; i < n; i++) {
            double sum = 0;
            int count = 0;
            for (int j = Math.max(0, i - 3); j <= Math.min(n - 1, i + 3); j++, count++) sum += y[j];
            smooth[i] = water[i] ? Math.max(y[i], sum / count) : sum / count;
        }
        smooth[0] = a.y;
        smooth[n - 1] = b.y;
        // Nunca mas de medio bloque por bloque avanzado: se sube andando, sin saltar
        for (int i = 1; i < n; i++) {
            double max = (along[i] - along[i - 1]) * 0.45D;
            smooth[i] = Math.max(smooth[i - 1] - max, Math.min(smooth[i - 1] + max, smooth[i]));
        }
        smooth[n - 1] = b.y;
        for (int i = n - 2; i >= 0; i--) {
            double max = (along[i + 1] - along[i]) * 0.45D;
            smooth[i] = Math.max(smooth[i + 1] - max, Math.min(smooth[i + 1] + max, smooth[i]));
        }
        Node[] nodes = new Node[n];
        int style = 0;
        boolean onBridge = false;
        for (int i = 0; i < n; i++) {
            boolean bridge = water[i] || i > 0 && water[i - 1] || i + 1 < n && water[i + 1];
            if (bridge && !onBridge) {
                style = Math.floorMod((int) points.get(i)[0] * 31 + (int) points.get(i)[1], BRIDGES.length);
            }
            onBridge = bridge;
            nodes[i] = new Node(points.get(i)[0], points.get(i)[1], smooth[i], bridge, style, along[i]);
        }
        return nodes;
    }

    /** Materiales de un puente: tablero, losa, barandilla, pilar y techo (o nada). */
    private record Bridge(Block deck, Block slab, Block rail, Block pier, Block roof, boolean arches) {}

    private static final Bridge[] BRIDGES = {
            // Piedra con arcos
            new Bridge(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICK_WALL, Blocks.STONE_BRICKS, null, true),
            // Madera sobre pilotes
            new Bridge(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_LOG, null, false),
            // Puente cubierto
            new Bridge(Blocks.OAK_PLANKS, Blocks.OAK_SLAB, Blocks.OAK_FENCE, Blocks.STRIPPED_OAK_LOG, Blocks.DARK_OAK_SLAB, false),
            // Sillar viejo cubierto de musgo
            new Bridge(Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_STONE_BRICK_SLAB, Blocks.MOSSY_COBBLESTONE_WALL,
                    Blocks.MOSSY_COBBLESTONE, null, true),
            // Ladrillo
            new Bridge(Blocks.BRICKS, Blocks.BRICK_SLAB, Blocks.BRICK_WALL, Blocks.BRICKS, null, true),
    };

    /** El punto del trazado mas cercano a una columna. */
    private record Hit(double distance, double y, double along, boolean bridge, int style) {}

    private static Hit nearest(List<Node[]> segments, double x, double z) {
        Hit best = null;
        double limit = 2.6D;
        for (Node[] segment : segments) {
            Node a = segment[0], b = segment[1];
            double dx = b.x - a.x, dz = b.z - a.z, len = dx * dx + dz * dz;
            double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - a.x) * dx + (z - a.z) * dz) / len));
            double d = Math.hypot(x - a.x - t * dx, z - a.z - t * dz);
            if (d <= limit) {
                limit = d;
                Node close = t < 0.5D ? a : b;
                best = new Hit(d, a.y + (b.y - a.y) * t, a.along + (b.along - a.along) * t, close.bridge, close.style);
            }
        }
        return best;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        ChunkPos chunk = new ChunkPos(ctx.origin());
        Structure.GenerationContext context = KingdomStructure.context(level.getLevel(), chunk);
        int rx = KingdomStructure.region(chunk.x), rz = KingdomStructure.region(chunk.z);
        // Tambien los de los territorios vecinos: una calzada puede asomar por una esquina
        Map<String, Road> all = new LinkedHashMap<>();
        for (int[] n : new int[][] {{0, 0}, {1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
            for (Road r : roads(context, rx + n[0], rz + n[1])) all.put(r.from + " " + r.to, r);
        }
        List<Node[]> segments = new ArrayList<>();
        for (Road road : all.values()) {
            if (road.minX > chunk.getMaxBlockX() || road.maxX < chunk.getMinBlockX()
                    || road.minZ > chunk.getMaxBlockZ() || road.maxZ < chunk.getMinBlockZ()) continue;
            Node[] route = road.route(context);
            for (int i = 0; i + 1 < route.length; i++) {
                Node a = route[i], b = route[i + 1];
                if (Math.min(a.x, b.x) - 6 <= chunk.getMaxBlockX() && Math.max(a.x, b.x) + 6 >= chunk.getMinBlockX()
                        && Math.min(a.z, b.z) - 6 <= chunk.getMaxBlockZ()
                        && Math.max(a.z, b.z) + 6 >= chunk.getMinBlockZ()) segments.add(new Node[] {a, b});
            }
        }
        if (segments.isEmpty()) return false;
        // Nunca se pisa una ciudad
        List<City> cities = new ArrayList<>();
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) cities.addAll(territory(context, rx + i, rz + j));
        }
        boolean placed = false;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                Hit hit = nearest(segments, x, z);
                if (hit == null || inCity(cities, x, z, 3)) continue;
                column(level, hit, x, z);
                placed = true;
            }
        }
        for (Node[] segment : segments) lamp(level, segment[0], segment[1], chunk, cities, segments);
        return placed;
    }

    private static boolean inCity(List<City> cities, int x, int z, int margin) {
        for (City c : cities) {
            if (Math.abs(x - c.x) <= c.radius + margin && Math.abs(z - c.z) <= c.radius + margin) return true;
        }
        return false;
    }

    /** El suelo firme bajo arboles, hierba y nieve; o la superficie del agua. */
    private static int surface(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x,
                level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
        while (pos.getY() > level.getMinBuildHeight() + 1) {
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) break;
            if (!state.isAir() && !state.canBeReplaced() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)
                    && state.isCollisionShapeFullBlock(level, pos)) break;
            pos.move(0, -1, 0);
        }
        return pos.getY();
    }

    private static void set(WorldGenLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), 2);
        if (block instanceof net.minecraft.world.level.block.FenceBlock
                || block instanceof net.minecraft.world.level.block.WallBlock) {
            level.getChunk(pos).markPosForPostprocessing(pos);
        }
    }

    private static void column(WorldGenLevel level, Hit hit, int x, int z) {
        int ground = surface(level, x, z), y = (int) Math.floor(hit.y);
        boolean half = hit.y - y >= 0.5D, edge = hit.distance > 1.7D;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, ground, z);
        boolean water = !level.getBlockState(pos).getFluidState().isEmpty();
        boolean bridge = water || hit.bridge && ground < y - 1;
        for (int up = y + 1; up <= Math.max(y + 7, ground + 5); up++) {
            pos.set(x, up, z);
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && state.getFluidState().isEmpty()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        int mix = Math.floorMod(x * 31 + z * 17 + x * z, 11);
        if (bridge) {
            Bridge kind = BRIDGES[hit.style];
            set(level, pos.set(x, y, z), kind.deck);
            if (half && !edge) set(level, pos.set(x, y + 1, z), kind.slab);
            double pier = hit.along % 9.0D;
            boolean onPier = pier < 1.6D;
            // Pilares hasta el lecho y arcos que arrancan de ellos
            if (onPier) {
                for (int down = y - 1; down > y - 24; down--) {
                    pos.set(x, down, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.getFluidState().isEmpty() && !state.canBeReplaced()) break;
                    set(level, pos, kind.pier);
                }
            } else if (kind.arches && (pier < 2.8D || pier > 7.8D) && level.getBlockState(pos.set(x, y - 1, z)).canBeReplaced()) {
                set(level, pos, kind.pier);
            }
            if (edge) {
                set(level, pos.set(x, y + 1, z), half ? kind.deck : kind.rail);
                if (half) set(level, pos.set(x, y + 2, z), kind.rail);
                int top = half ? y + 2 : y + 1;
                if (kind.roof != null && hit.along % 4.0D < 1.4D) {
                    for (int up = top + 1; up <= y + 4; up++) set(level, pos.set(x, up, z), kind.rail);
                } else if (kind.roof == null && onPier) {
                    set(level, pos.set(x, top + 1, z), Blocks.LANTERN);
                }
            }
            if (kind.roof != null) {
                set(level, pos.set(x, y + 5, z), kind.roof);
                if (hit.distance < 1.0D) {
                    set(level, pos.set(x, y + 5, z), kind.deck);
                    set(level, pos.set(x, y + 6, z), kind.roof);
                    if (hit.along % 8.0D < 1.4D && hit.distance < 0.6D) {
                        level.setBlock(pos.set(x, y + 4, z), Blocks.LANTERN.defaultBlockState()
                                .setValue(BlockStateProperties.HANGING, true), 2);
                    }
                }
            }
            return;
        }
        // Terraplen donde el terreno queda por debajo
        for (int fill = ground + 1; fill < y; fill++) set(level, pos.set(x, fill, z), edge ? Blocks.COBBLESTONE : Blocks.DIRT);
        Block paving = edge ? mix < 5 ? Blocks.COARSE_DIRT : Blocks.COBBLESTONE
                : mix < 6 ? Blocks.DIRT_PATH : mix < 9 ? Blocks.GRAVEL : Blocks.COBBLESTONE;
        // La grava sin apoyo caeria, y el sendero bajo una losa se volveria tierra
        if (paving == Blocks.GRAVEL && !level.getBlockState(pos.set(x, y - 1, z)).isCollisionShapeFullBlock(level, pos)
                || half && paving == Blocks.DIRT_PATH) paving = Blocks.COBBLESTONE;
        set(level, pos.set(x, y, z), paving);
        if (half) set(level, pos.set(x, y + 1, z), mix < 3 ? Blocks.MOSSY_COBBLESTONE_SLAB : Blocks.COBBLESTONE_SLAB);
    }

    /** Un farol cada veintiocho bloques, a un lado del camino. */
    private static void lamp(WorldGenLevel level, Node a, Node b, ChunkPos chunk, List<City> cities, List<Node[]> segments) {
        if (a.bridge || b.bridge || Math.floor(a.along / 28.0D) == Math.floor(b.along / 28.0D)) return;
        double dx = b.x - a.x, dz = b.z - a.z, length = Math.max(0.1D, Math.hypot(dx, dz));
        int x = (int) Math.round(a.x - dz / length * 3.6D), z = (int) Math.round(a.z + dx / length * 3.6D);
        if ((x >> 4) != chunk.x || (z >> 4) != chunk.z || inCity(cities, x, z, 3) || nearest(segments, x, z) != null) return;
        int y = surface(level, x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        if (!level.getBlockState(pos).getFluidState().isEmpty() || Math.abs(y - a.y) > 3) return;
        set(level, pos, Blocks.COBBLESTONE);
        set(level, pos.set(x, y + 1, z), Blocks.COBBLESTONE_WALL);
        set(level, pos.set(x, y + 2, z), Blocks.SPRUCE_FENCE);
        set(level, pos.set(x, y + 3, z), Blocks.LANTERN);
    }

    /** Traza las carreteras del territorio, genera los chunks de una y de un puente, y cuenta el resultado. */
    static String check(net.minecraft.server.level.ServerLevel level, ChunkPos here) {
        var context = KingdomStructure.context(level, here);
        int rx = KingdomStructure.region(here.x), rz = KingdomStructure.region(here.z);
        List<Road> roads = roads(context, rx, rz);
        long start = System.currentTimeMillis();
        int traced = 0, bridges = 0;
        double steepest = 0;
        Node land = null, water = null;
        for (Road road : roads) {
            Node[] route = road.route(context);
            if (route.length == 0) continue;
            traced++;
            if (land == null) land = route[route.length / 2];
            for (int i = 1; i < route.length; i++) {
                if (route[i].bridge && !route[i - 1].bridge) {
                    bridges++;
                    if (water == null) water = route[Math.min(route.length - 1, i + 1)];
                }
                steepest = Math.max(steepest, Math.abs(route[i].y - route[i - 1].y)
                        / Math.max(0.5D, route[i].along - route[i - 1].along));
            }
        }
        long time = System.currentTimeMillis() - start;
        String text = "Carreteras en el territorio: " + traced + " de " + roads.size() + "; puentes " + bridges
                + "; pendiente maxima " + Math.round(steepest * 100) + "%; trazadas en " + time + " ms; total de trazados " + SPENT.get() + " ms, el peor " + SLOWEST.get() + " ms";
        if (land != null) text += "; calzada en tierra: " + paving(level, land);
        if (water != null) text += "; calzada en el puente x=" + (int) water.x + " z=" + (int) water.z + ": " + paving(level, water);
        return text;
    }

    private static int paving(net.minecraft.server.level.ServerLevel level, Node node) {
        int count = 0;
        for (int x = (int) node.x - 3; x <= (int) node.x + 3; x++) {
            for (int z = (int) node.z - 3; z <= (int) node.z + 3; z++) {
                level.getChunk(x >> 4, z >> 4);
                BlockState state = level.getBlockState(new BlockPos(x, (int) Math.floor(node.y), z));
                if (!state.isAir() && state.getFluidState().isEmpty()) count++;
            }
        }
        return count;
    }
}
