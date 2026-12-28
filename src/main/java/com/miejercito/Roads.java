package com.miejercito;

import com.miejercito.mundo.CityPlan;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Las carreteras. Cada chunk recalcula que caminos lo cruzan: dentro de un reino todas las
 * ciudades quedan unidas, y las capitales vecinas tambien entre si. Cruzan el agua con puentes.
 */
public class Roads extends Feature<NoneFeatureConfiguration> {
    public Roads(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    record City(int x, int y, int z, int radius) {}

    /** Un camino entre dos puertas: puntos intermedios y alturas de las ciudades de los extremos. */
    record Road(int[][] points, int startY, int endY, int minX, int minZ, int maxX, int maxZ) {}

    private record Key(long seed, int x, int z) {}

    private static final Map<Key, List<City>> TERRITORIES = new ConcurrentHashMap<>();
    private static final Map<Key, List<Road>> ROADS = new ConcurrentHashMap<>();
    /** Distancia desde la puerta en la que el camino baja o sube hasta el terreno. */
    private static final int RAMP = 24;

    static void forget() {
        TERRITORIES.clear();
        ROADS.clear();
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

    /** Los caminos que pueden pasar por un territorio. */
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
                roads.add(road(from, to));
                linked.add(to);
                loose.remove(to);
            }
            // Calzadas reales entre las capitales vecinas, calculadas igual desde los dos lados
            for (int[] n : new int[][] {{1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
                List<City> other = territory(context, rx + n[0], rz + n[1]);
                if (other.isEmpty()) continue;
                boolean forward = n[0] + n[1] > 0;
                roads.add(forward ? road(cities.get(0), other.get(0)) : road(other.get(0), cities.get(0)));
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

    private static Road road(City a, City b) {
        List<int[]> points = new ArrayList<>();
        points.add(gate(a, b, 3));
        int[] from = gate(a, b, 22), to = gate(b, a, 22);
        points.add(from);
        double dx = to[0] - from[0], dz = to[1] - from[1], length = Math.max(1.0D, Math.hypot(dx, dz));
        double phase = new Random(a.x * 31L + a.z * 17L + b.x * 7L + b.z).nextDouble() * Math.PI * 2;
        int steps = (int) (length / 16) + 1;
        for (int i = 1; i < steps; i++) {
            double t = i / (double) steps;
            // Curvas suaves que se apagan junto a las puertas
            double bend = Math.sin(t * Math.PI) * Math.sin(t * length / 55.0D + phase) * 16.0D;
            points.add(new int[] {(int) Math.round(from[0] + dx * t - dz / length * bend),
                    (int) Math.round(from[1] + dz * t + dx / length * bend)});
        }
        points.add(to);
        points.add(gate(b, a, 3));
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int[] p : points) {
            minX = Math.min(minX, p[0]);
            minZ = Math.min(minZ, p[1]);
            maxX = Math.max(maxX, p[0]);
            maxZ = Math.max(maxZ, p[1]);
        }
        return new Road(points.toArray(int[][]::new), a.y, b.y, minX - 5, minZ - 5, maxX + 5, maxZ + 5);
    }

    private static double distance(double x, double z, int[] a, int[] b) {
        double dx = b[0] - a[0], dz = b[1] - a[1], len = dx * dx + dz * dz;
        double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - a[0]) * dx + (z - a[1]) * dz) / len));
        return Math.hypot(x - a[0] - t * dx, z - a[1] - t * dz);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        ChunkPos chunk = new ChunkPos(ctx.origin());
        Structure.GenerationContext context = KingdomStructure.context(level.getLevel(), chunk);
        int rx = KingdomStructure.region(chunk.x), rz = KingdomStructure.region(chunk.z);
        // Tambien los de los territorios vecinos: una calzada puede asomar por una esquina
        Set<Road> all = new LinkedHashSet<>();
        for (int[] n : new int[][] {{0, 0}, {1, 0}, {0, 1}, {-1, 0}, {0, -1}}) all.addAll(roads(context, rx + n[0], rz + n[1]));
        List<Road> near = all.stream()
                .filter(r -> r.minX <= chunk.getMaxBlockX() && r.maxX >= chunk.getMinBlockX()
                        && r.minZ <= chunk.getMaxBlockZ() && r.maxZ >= chunk.getMinBlockZ()).toList();
        if (near.isEmpty()) return false;
        // Nunca se pisa una ciudad
        List<City> cities = new ArrayList<>();
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) cities.addAll(territory(context, rx + i, rz + j));
        }
        boolean placed = false;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                double best = 9.0D;
                Road on = null;
                for (Road road : near) {
                    for (int i = 0; i + 1 < road.points.length; i++) {
                        double d = distance(x, z, road.points[i], road.points[i + 1]);
                        if (d < best) {
                            best = d;
                            on = road;
                        }
                    }
                }
                if (on == null || best > 2.6D || inCity(cities, x, z)) continue;
                column(level, on, x, z, best);
                placed = true;
            }
        }
        for (Road road : near) lamps(level, road, chunk, cities);
        return placed;
    }

    /** Genera los chunks a mitad de la primera carretera del territorio y cuenta el pavimento. */
    static String check(net.minecraft.server.level.ServerLevel level, ChunkPos here) {
        var context = KingdomStructure.context(level, here);
        int rx = KingdomStructure.region(here.x), rz = KingdomStructure.region(here.z);
        List<Road> roads = roads(context, rx, rz);
        if (roads.isEmpty()) return "Sin carreteras en este territorio";
        Road road = roads.get(0);
        int[] mid = road.points[road.points.length / 2];
        int paving = 0;
        for (int x = mid[0] - 8; x <= mid[0] + 8; x++) {
            for (int z = mid[1] - 8; z <= mid[1] + 8; z++) {
                level.getChunk(x >> 4, z >> 4);
                for (int y = level.getMaxBuildHeight() - 1; y > level.getSeaLevel() - 20; y--) {
                    BlockState state = level.getBlockState(new BlockPos(x, y, z));
                    if (state.isAir() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.canBeReplaced()
                            && state.getFluidState().isEmpty()) continue;
                    if (state.is(Blocks.DIRT_PATH) || state.is(Blocks.GRAVEL) || state.is(Blocks.COBBLESTONE)
                            || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.SPRUCE_PLANKS)) paving++;
                    break;
                }
            }
        }
        return "Carreteras en el territorio: " + roads.size() + "; bloques de calzada junto a x=" + mid[0]
                + " z=" + mid[1] + ": " + paving;
    }

    private static boolean inCity(List<City> cities, int x, int z) {
        for (City c : cities) {
            if (Math.abs(x - c.x) <= c.radius + 3 && Math.abs(z - c.z) <= c.radius + 3) return true;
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

    private static void column(WorldGenLevel level, Road road, int x, int z, double fromCentre) {
        int ground = surface(level, x, z), y = ground;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, ground, z);
        boolean water = !level.getBlockState(pos).getFluidState().isEmpty();
        int[] start = road.points[0], end = road.points[road.points.length - 1];
        double d1 = Math.hypot(x - start[0], z - start[1]), d2 = Math.hypot(x - end[0], z - end[1]);
        if (d1 < RAMP) y = (int) Math.round(road.startY + (ground - road.startY) * d1 / RAMP);
        else if (d2 < RAMP) y = (int) Math.round(road.endY + (ground - road.endY) * d2 / RAMP);
        int mix = Math.floorMod(x * 31 + z * 17 + x * z, 11);
        for (int up = 1; up <= Math.max(7, ground - y + 5); up++) {
            pos.set(x, y + up, z);
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        if (water && y == ground) {
            // Puente: tablero sobre el agua con barandilla
            level.setBlock(pos.set(x, y, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            if (fromCentre > 1.7D) {
                level.setBlock(pos.set(x, y + 1, z), Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
                level.getChunk(pos).markPosForPostprocessing(pos);
            }
            return;
        }
        for (int fill = ground + 1; fill < y; fill++) level.setBlock(pos.set(x, fill, z), Blocks.DIRT.defaultBlockState(), 2);
        BlockState paving = fromCentre > 1.7D ? (mix < 5 ? Blocks.COARSE_DIRT : Blocks.COBBLESTONE).defaultBlockState()
                : (mix < 6 ? Blocks.DIRT_PATH : mix < 9 ? Blocks.GRAVEL : Blocks.COBBLESTONE).defaultBlockState();
        // La grava sin apoyo caeria
        if (paving.is(Blocks.GRAVEL) && !level.getBlockState(pos.set(x, y - 1, z)).isCollisionShapeFullBlock(level, pos)) {
            paving = Blocks.COBBLESTONE.defaultBlockState();
        }
        level.setBlock(pos.set(x, y, z), paving, 2);
    }

    /** Un farol cada veintiocho bloques, a un lado del camino. */
    private static void lamps(WorldGenLevel level, Road road, ChunkPos chunk, List<City> cities) {
        double walked = 0;
        for (int i = 0; i + 1 < road.points.length; i++) {
            int[] a = road.points[i], b = road.points[i + 1];
            double dx = b[0] - a[0], dz = b[1] - a[1], length = Math.hypot(dx, dz);
            for (double at = 28 - walked % 28; at < length; at += 28) {
                int x = (int) Math.round(a[0] + dx * at / length - dz / length * 3.6D);
                int z = (int) Math.round(a[1] + dz * at / length + dx / length * 3.6D);
                if ((x >> 4) != chunk.x || (z >> 4) != chunk.z || inCity(cities, x, z)) continue;
                int y = surface(level, x, z);
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
                if (!level.getBlockState(pos).getFluidState().isEmpty()) continue;
                level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), 2);
                level.setBlock(pos.set(x, y + 1, z), Blocks.COBBLESTONE_WALL.defaultBlockState(), 2);
                level.setBlock(pos.set(x, y + 2, z), Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
                level.setBlock(pos.set(x, y + 3, z), Blocks.LANTERN.defaultBlockState(), 2);
            }
            walked += length;
        }
    }
}
