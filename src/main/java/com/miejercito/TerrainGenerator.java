package com.miejercito;

import com.miejercito.mundo.terreno.Caverns;
import com.miejercito.mundo.terreno.GeoConfig;
import com.miejercito.mundo.terreno.Geography;
import com.miejercito.mundo.terreno.Geography.ChunkGeo;
import com.miejercito.mundo.terreno.Geography.Column;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.worldgen.SurfaceRuleData;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;

/**
 * El generador del mundo: pone en bloques la geografia de {@link Geography}. Extiende el del juego para que
 * todo lo demas (biomas, tambien los de otros mods; superficie; arboles; estructuras) siga funcionando
 * igual, pero la forma del terreno, el agua y las cuevas son enteramente propias.
 */
public class TerrainGenerator extends NoiseBasedChunkGenerator {
    public static final Codec<TerrainGenerator> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(generator -> generator.biomeSource)
    ).apply(instance, instance.stable(TerrainGenerator::new)));

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(),
            WATER = Blocks.WATER.defaultBlockState(), LAVA = Blocks.LAVA.defaultBlockState(),
            ICE = Blocks.PACKED_ICE.defaultBlockState(), BLUE_ICE = Blocks.BLUE_ICE.defaultBlockState(),
            SNOW = Blocks.SNOW_BLOCK.defaultBlockState(), DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
    /** En el orden de los codigos de {@link Caverns}. */
    private static final BlockState[] ROCKS = {STONE, AIR, WATER, LAVA, Blocks.TUFF.defaultBlockState(),
            Blocks.CALCITE.defaultBlockState(), Blocks.SMOOTH_BASALT.defaultBlockState(),
            Blocks.AMETHYST_BLOCK.defaultBlockState(), Blocks.GLOWSTONE.defaultBlockState(),
            Blocks.DRIPSTONE_BLOCK.defaultBlockState(), Blocks.MAGMA_BLOCK.defaultBlockState(),
            Blocks.BLACKSTONE.defaultBlockState(), Blocks.MOSS_BLOCK.defaultBlockState()};
    /** Lo que la superficie pone y no pega ni en una pared de roca ni en el suelo de una cueva. */
    private static final Set<Block> SOIL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL,
            Blocks.MYCELIUM, Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL, Blocks.MUD, Blocks.SNOW_BLOCK,
            Blocks.POWDER_SNOW);

    /** Chunks rellenados y tiempo gastado, para vigilar el rendimiento. */
    static final AtomicLong CHUNKS = new AtomicLong(), NANOS = new AtomicLong();

    private volatile Geography geography;

    public TerrainGenerator(BiomeSource biomes) { this(biomes, new Link()); }

    private TerrainGenerator(BiomeSource biomes, Link link) {
        super(biomes, Holder.direct(settings(link)));
        link.generator = this;
    }

    /** Une las funciones de clima, que se crean antes, con el generador al que pertenecen. */
    private static final class Link {
        volatile TerrainGenerator generator;
    }

    /** La geografia de este mundo. */
    public Geography geography() {
        Geography known = geography;
        if (known == null) throw new IllegalStateException("El terreno aun no conoce la semilla del mundo");
        return known;
    }

    /** El juego pasa por aqui al abrir el mundo, antes de generar nada: es donde se conoce la semilla. */
    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState random, long seed) {
        if (geography == null || geography.worldSeed != seed) geography = new Geography(seed, TerrainConfig.read());
        return super.createState(structures, random, seed);
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() { return CODEC; }

    // ---------- Biomas ----------

    private static NoiseGeneratorSettings settings(Link link) {
        DensityFunction zero = new Field(link, Field.ZERO);
        NoiseRouter router = new NoiseRouter(zero, zero, zero, zero, new Field(link, 0), new Field(link, 1),
                new Field(link, 2), new Field(link, 3), new Field(link, Field.DEPTH), new Field(link, 4),
                new Field(link, Field.TOP), new Field(link, Field.SOLID), zero, zero, zero);
        return new NoiseGeneratorSettings(NoiseSettings.create(GeoConfig.MIN_Y, GeoConfig.HEIGHT, 1, 2), STONE, WATER,
                router, SurfaceRuleData.overworld(), List.of(), GeoConfig.WATER + 1, false, false, false, false);
    }

    /** Un dato de la geografia en el formato con el que el juego elige biomas y superficie. */
    private record Field(Link link, int kind) implements DensityFunction.SimpleFunction {
        /** De 0 a 4, los parametros de clima de {@link Geography#climate(int, int, int)}. */
        static final int DEPTH = 5, TOP = 6, SOLID = 7, ZERO = 8;

        @Override
        public double compute(FunctionContext at) {
            if (kind == ZERO) return 0;
            TerrainGenerator generator = link.generator;
            if (generator == null || generator.geography == null) return 0;
            Geography geography = generator.geography;
            int x = at.blockX(), y = at.blockY(), z = at.blockZ();
            if (kind < DEPTH) return geography.climate(x, z, kind);
            if (kind == DEPTH) return geography.depth(x, y, z);
            if (kind == SOLID) return net.minecraft.util.Mth.clamp((geography.surface(x, z) - y) / 16.0D, -1, 1);
            // Hasta donde baja la tierra: por debajo del punto mas bajo de los alrededores ya es cueva
            return y <= geography.lowest(x, z) ? 1 : -1;
        }

        @Override
        public double minValue() { return -2; }

        @Override
        public double maxValue() { return 2; }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() {
            throw new UnsupportedOperationException("El terreno se guarda entero, no por funciones");
        }
    }

    // ---------- Relleno ----------

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, RandomState random,
                                                        StructureManager structures, ChunkAccess chunk) {
        return CompletableFuture.supplyAsync(Util.wrapThreadWithTaskName("wgen_fill_noise", () -> {
            long start = System.nanoTime();
            fill(structures, chunk);
            NANOS.addAndGet(System.nanoTime() - start);
            CHUNKS.incrementAndGet();
            return chunk;
        }), Util.backgroundExecutor());
    }

    private void fill(StructureManager structures, ChunkAccess chunk) {
        ChunkPos pos = chunk.getPos();
        ChunkGeo geo = geography().chunkAt(pos.x, pos.z);
        Caverns.Result caves = geography().caves(pos.x, pos.z);
        // Las estructuras que piden adaptar el terreno (ciudades, aldeas...)
        Beardifier beard = structures.startsForStructure(pos, s -> s.terrainAdaptation() != TerrainAdjustment.NONE).isEmpty()
                ? null : Beardifier.forStructuresInChunk(structures, pos);
        int bottom = chunk.getMinBuildHeight(), limit = chunk.getMaxBuildHeight() - 1;
        Heightmap floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        LevelChunkSection[] sections = chunk.getSections();
        for (LevelChunkSection section : sections) section.acquire();
        try {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    Column c = geo.at(x, z);
                    int top = Math.min(limit, Math.max(c.top(), beard == null ? c.ground() : c.ground() + 24));
                    boolean seen = false, landed = false;
                    for (int y = top; y >= bottom; y--) {
                        BlockState state = natural(c, caves, x, y, z);
                        if (beard != null) state = adapt(beard, c, pos, x, y, z, state);
                        if (state == AIR) continue;
                        int index = y - bottom;
                        sections[index >> 4].setBlockState(x, index & 15, z, state, false);
                        if (!seen) {
                            surface.update(x, y, z, state);
                            seen = true;
                        }
                        if (!landed && state != WATER && state != LAVA) {
                            floor.update(x, y, z, state);
                            landed = true;
                        }
                    }
                }
            }
        } finally {
            for (LevelChunkSection section : sections) section.release();
        }
        flow(chunk, geo, caves);
    }

    private static BlockState natural(Column c, Caverns.Result caves, int x, int y, int z) {
        if (y > c.top()) return AIR;
        if (y > c.ground()) {
            if (c.fluid() == Geography.WATER) return WATER;
            if (c.fluid() == Geography.LAVA) return LAVA;
            // Glaciar: nieve encima y hielo cada vez mas azul
            return y == c.top() ? SNOW : c.top() - y > 7 ? BLUE_ICE : ICE;
        }
        return ROCKS[caves.at(x, y, z)];
    }

    /** Rellena o vacia junto a las estructuras, con el mismo criterio que el juego. */
    private static BlockState adapt(Beardifier beard, Column c, ChunkPos pos, int x, int y, int z, BlockState state) {
        double change = beard.compute(new DensityFunction.SinglePointContext(pos.getMinBlockX() + x, y, pos.getMinBlockZ() + z));
        if (change == 0) return state;
        boolean open = state == AIR || state == WATER || state == LAVA;
        double density = !open ? Math.min(0.6, 0.03 + (c.ground() - y) * 0.05)
                : y > c.ground() ? Math.max(-0.6, (c.ground() - y) * 0.05) : -0.12;
        if (density + change > 0) return open ? STONE : state;
        return open ? state : y <= c.top() && c.fluid() == Geography.WATER ? WATER : AIR;
    }

    /** Deja listos para correr los bloques de agua de las cascadas. */
    private static void flow(ChunkAccess chunk, ChunkGeo geo, Caverns.Result caves) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        for (int[] spring : caves.springs) {
            chunk.markPosForPostprocessing(pos.set(x0 + spring[0], spring[1], z0 + spring[2]));
        }
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                Column c = geo.at(x, z);
                if (!c.wet() || !c.river() || c.fluid() != Geography.WATER) continue;
                int low = Math.min(Math.min(geo.at(x + 1, z).top(), geo.at(x - 1, z).top()),
                        Math.min(geo.at(x, z + 1).top(), geo.at(x, z - 1).top()));
                for (int y = Math.max(low, c.ground()) + 1; y <= c.top(); y++) {
                    chunk.markPosForPostprocessing(pos.set(x0 + x, y, z0 + z));
                }
            }
        }
    }

    // ---------- Superficie ----------

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
        super.buildSurface(region, structures, random, chunk);
        ChunkGeo geo = geography().chunkAt(chunk.getPos().x, chunk.getPos().z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int from = geography().lowest(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ()) - 12;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                Column c = geo.at(x, z);
                int slope = geo.slope(x, z), ground = c.ground();
                // Dentro de las cuevas no crece hierba
                for (int y = Math.max(from, chunk.getMinBuildHeight()); y < ground - 9; y++) {
                    BlockState state = chunk.getBlockState(pos.set(x, y, z));
                    if (SOIL.contains(state.getBlock())) chunk.setBlockState(pos, y < 0 ? DEEPSLATE : STONE, false);
                }
                // Los acantilados y paredes son de roca, con sus estratos
                if (slope < 4 || c.wet()) continue;
                for (int y = ground; y > ground - Math.min(slope + 2, 14); y--) {
                    BlockState state = chunk.getBlockState(pos.set(x, y, z));
                    if (state != STONE && !SOIL.contains(state.getBlock())) continue;
                    chunk.setBlockState(pos, stratum(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z), false);
                }
            }
        }
    }

    private static BlockState stratum(int x, int y, int z) {
        double wave = y + 3 * Math.sin(x * 0.021) + 3 * Math.cos(z * 0.017) + Math.sin((x + z) * 0.09);
        int band = Math.floorMod((int) Math.floor(wave), 23);
        return band < 2 ? Blocks.ANDESITE.defaultBlockState() : band == 9 ? Blocks.TUFF.defaultBlockState()
                : band == 15 || band == 16 ? Blocks.COBBLESTONE.defaultBlockState() : STONE;
    }

    /** Las cuevas ya van en el relleno: las del juego romperian lagos y mares subterraneos. */
    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes,
                             StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step) {}

    // ---------- Alturas ----------

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        Column c = geography().column(x, z);
        return (type.isOpaque().test(WATER) ? c.top() : c.ground()) + 1;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        Column c = geography().column(x, z);
        int bottom = level.getMinBuildHeight();
        BlockState[] states = new BlockState[Math.max(0, c.top() - bottom + 1)];
        for (int i = 0; i < states.length; i++) {
            states[i] = i + bottom <= c.ground() ? STONE : c.fluid() == Geography.LAVA ? LAVA
                    : c.fluid() == Geography.ICE ? ICE : WATER;
        }
        return new NoiseColumn(bottom, states);
    }
}
