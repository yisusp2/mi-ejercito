package com.miejercito;

import com.miejercito.mundo.terreno.Caverns;
import com.miejercito.mundo.terreno.GeoConfig;
import com.miejercito.mundo.terreno.Geography;
import com.miejercito.mundo.terreno.Geography.ChunkGeo;
import com.miejercito.mundo.terreno.Geography.Column;
import com.miejercito.mundo.terreno.Rock;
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
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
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
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(generator -> generator.original),
            RegistryOps.retrieveElement(ModWorld.TITANS),
            RegistryOps.retrieveElement(ModWorld.ABYSS),
            // Los mundos de versiones anteriores no lo llevan: siguen siendo tal como eran
            Codec.BOOL.optionalFieldOf("abismo", false).forGetter(generator -> generator.deep),
            Codec.BOOL.optionalFieldOf("reinos", false).forGetter(generator -> generator.political),
            Codec.BOOL.optionalFieldOf("red", false).forGetter(generator -> generator.woven)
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
            Blocks.BLACKSTONE.defaultBlockState(), Blocks.MOSS_BLOCK.defaultBlockState(), STONE,
            Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.GRASS.defaultBlockState(), null,
            Blocks.CAVE_VINES_PLANT.defaultBlockState(),
            Blocks.CAVE_VINES_PLANT.defaultBlockState().setValue(CaveVines.BERRIES, true),
            Blocks.CAVE_VINES.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
            Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8), Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 8),
            Blocks.BONE_BLOCK.defaultBlockState(), Blocks.OAK_WOOD.defaultBlockState(), Blocks.SPRUCE_WOOD.defaultBlockState(),
            leaves(Blocks.OAK_LEAVES), Blocks.ACACIA_WOOD.defaultBlockState(), Blocks.MANGROVE_WOOD.defaultBlockState(),
            leaves(Blocks.DARK_OAK_LEAVES), Blocks.BLACKSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState()};
    /** Las paredes de las simas de lava. */
    private static final BlockState[] EMBERS = states(Blocks.BLACKSTONE, Blocks.BASALT, Blocks.SMOOTH_BASALT, Blocks.BLACKSTONE,
            Blocks.SMOOTH_BASALT, Blocks.DEEPSLATE, Blocks.BLACKSTONE, Blocks.BASALT);
    /** La roca de las catedrales del desierto. */
    private static final BlockState[] SANDS = states(Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE,
            Blocks.ORANGE_TERRACOTTA, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.WHITE_TERRACOTTA, Blocks.SMOOTH_SANDSTONE);

    private static BlockState leaves(Block block) {
        return block.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
    }

    /** Flores del jardin de las cuevas con claraboya. */
    private static final BlockState[] FLOWERS = {Blocks.AZALEA.defaultBlockState(), Blocks.PINK_TULIP.defaultBlockState(),
            Blocks.FLOWERING_AZALEA.defaultBlockState(), Blocks.LILY_OF_THE_VALLEY.defaultBlockState(),
            Blocks.FERN.defaultBlockState(), Blocks.ALLIUM.defaultBlockState()};
    private static final BlockState FALLING = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8);

    /** Las rocas de los acantilados, por zonas: gris, blanca, terracota y caliza con musgo. */
    private static final BlockState[][] FACES = {
            states(Blocks.STONE, Blocks.ANDESITE, Blocks.STONE, Blocks.TUFF, Blocks.COBBLESTONE, Blocks.ANDESITE,
                    Blocks.BASALT, Blocks.STONE),
            states(Blocks.CALCITE, Blocks.CALCITE, Blocks.DIORITE, Blocks.CALCITE, Blocks.STONE, Blocks.DIORITE,
                    Blocks.CALCITE, Blocks.ANDESITE),
            states(Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA,
                    Blocks.ORANGE_TERRACOTTA, Blocks.SMOOTH_SANDSTONE, Blocks.BROWN_TERRACOTTA, Blocks.ORANGE_TERRACOTTA),
            states(Blocks.STONE, Blocks.ANDESITE, Blocks.STONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE, Blocks.COBBLESTONE,
                    Blocks.TUFF, Blocks.STONE),
            // Arenisca a franjas, de abajo arriba
            states(Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA,
                    Blocks.ORANGE_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA),
            // La montana de colores, de abajo arriba
            states(Blocks.RED_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA,
                    Blocks.RED_TERRACOTTA, Blocks.SMOOTH_RED_SANDSTONE, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.ORANGE_TERRACOTTA,
                    Blocks.WHITE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.CALCITE, Blocks.OXIDIZED_COPPER,
                    Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.CYAN_TERRACOTTA, Blocks.RED_TERRACOTTA),
            // La Cordillera de los Titanes: cuatro rocas por cada piso de altura
            states(Blocks.GRANITE, Blocks.STONE, Blocks.TUFF, Blocks.GRANITE,
                    Blocks.STONE, Blocks.ANDESITE, Blocks.STONE, Blocks.TUFF,
                    Blocks.ANDESITE, Blocks.STONE, Blocks.DIORITE, Blocks.ANDESITE,
                    Blocks.DIORITE, Blocks.CALCITE, Blocks.DIORITE, Blocks.STONE),
            // El Abismo se pinta aparte (AbyssRocks); esto es para lo que asome por su borde
            states(Blocks.STONE, Blocks.TUFF, Blocks.ANDESITE, Blocks.DEEPSLATE, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.DEEPSLATE, Blocks.TUFF,
                    Blocks.DEEPSLATE, Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.TUFF, Blocks.BLACKSTONE, Blocks.DEEPSLATE, Blocks.BASALT, Blocks.SMOOTH_BASALT)};

    /** El hueso de titan de ese codigo de {@link Caverns}. */
    private static BlockState bone(int code) {
        return (code == Caverns.OLD_BONE ? ModBlocks.ANCESTRAL_BONE : code == Caverns.FOSSIL_BONE ? ModBlocks.FOSSIL_BONE
                : ModBlocks.COLOSSAL_BONE).get().defaultBlockState();
    }

    private static BlockState[] states(Block... blocks) {
        BlockState[] out = new BlockState[blocks.length];
        for (int i = 0; i < out.length; i++) out[i] = blocks[i].defaultBlockState();
        return out;
    }

    /** El bloque de una pared de esa zona. */
    static BlockState face(Rock.Paint paint, int x, int y, int z) {
        return FACES[paint.rock()][paint.rock() >= Rock.BANDS ? Rock.band(paint, x, y, z) : Rock.face(x, y, z)];
    }

    /** Lo que la superficie pone y no pega ni en una pared de roca ni en el suelo de una cueva. */
    private static final Set<Block> SOIL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL,
            Blocks.MYCELIUM, Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL, Blocks.MUD, Blocks.SNOW_BLOCK,
            Blocks.POWDER_SNOW);

    /** Chunks rellenados y tiempo gastado, para vigilar el rendimiento. */
    static final AtomicLong CHUNKS = new AtomicLong(), NANOS = new AtomicLong();

    private volatile Geography geography;
    /** Lo que han tocado las formas de cada chunk, desde que se rellena hasta que se le pone la superficie. */
    private final java.util.concurrent.ConcurrentHashMap<Long, short[][]> spans = new java.util.concurrent.ConcurrentHashMap<>();

    /** El reparto de biomas tal como venia, que es lo que se guarda con el mundo. */
    private final BiomeSource original;

    /** Si el mundo tiene Abismo Eterno, y por tanto baja hasta y=-1024. */
    private final boolean deep;

    /** Si el mundo nacio con la geografia politica: los anteriores conservan los reinos que tenian. */
    final boolean political;

    /** Si sus carreteras son las de la red de transporte; los mundos anteriores conservan las suyas. */
    final boolean woven;

    public TerrainGenerator(BiomeSource biomes, Holder<Biome> titans, Holder<Biome> abyss, boolean deep, boolean political, boolean woven) {
        this(biomes, titans, abyss, deep, political, woven, new Link());
    }

    private TerrainGenerator(BiomeSource biomes, Holder<Biome> titans, Holder<Biome> abyss, boolean deep, boolean political, boolean woven, Link link) {
        super(TitanBiomes.with(biomes, titans, abyss, () -> link.generator == null ? null : link.generator.geography),
                Holder.direct(settings(link)));
        original = biomes;
        this.deep = deep;
        this.political = political;
        this.woven = woven;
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
        if (geography == null || geography.worldSeed != seed) {
            GeoConfig config = TerrainConfig.read();
            geography = new Geography(seed, deep ? config : config.shallow());
        }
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

    /** Dentro de una poblacion no nacen aldeas ni templos del juego: chocarian con sus calles. */
    @Override
    public void createStructures(net.minecraft.core.RegistryAccess registries, ChunkGeneratorStructureState state, StructureManager structures,
                                 ChunkAccess chunk, net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates) {
        super.createStructures(registries, state, structures, chunk, templates);
        if (!chunk.hasAnyStructureReferences() && chunk.getAllStarts().isEmpty()) return;
        WorldAtlas atlas = WorldAtlas.of(this);
        if (atlas == null || !atlas.urban(chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ(), 70)) return;
        java.util.Map<net.minecraft.world.level.levelgen.structure.Structure, net.minecraft.world.level.levelgen.structure.StructureStart> kept = new java.util.HashMap<>(chunk.getAllStarts());
        if (kept.keySet().removeIf(s -> !(s instanceof KingdomStructure) && (s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES
                || s.step() == GenerationStep.Decoration.TOP_LAYER_MODIFICATION))) chunk.setAllStarts(kept);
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
        boolean[] whole = bulk(chunk, geo, caves);
        for (LevelChunkSection section : sections) section.acquire();
        try {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    Column c = geo.at(x, z);
                    int fall = geo.fall(x, z);
                    int top = Math.min(limit, Math.max(Math.max(c.top(), beard == null ? c.ground() : c.ground() + 24),
                            Math.max(fall, caves.to[x * 16 + z])));
                    boolean seen = false, landed = false;
                    boolean abyss = AbyssRocks.covers(geo, x, z);
                    AbyssRocks.Bed bed = abyss ? AbyssRocks.bed(geography(), geo, x, z) : null;
                    for (int y = top; y >= bottom; y--) {
                        if (whole[y - bottom >> 4]) {
                            // Ese tramo ya esta puesto entero, de agua o de roca
                            if (!abyss && y < GeoConfig.MIN_Y) break;
                            y = (y - bottom >> 4 << 4) + bottom;
                            continue;
                        }
                        BlockState state = abyss ? AbyssRocks.block(bed, c, caves.at(x, y, z), pos.getMinBlockX() + x, y, pos.getMinBlockZ() + z)
                                : natural(c, caves, fall, pos.getMinBlockX(), pos.getMinBlockZ(), x, y, z);
                        if (beard != null) state = adapt(beard, c, pos, x, y, z, state);
                        if (state == AIR) continue;
                        int index = y - bottom;
                        sections[index >> 4].setBlockState(x, index & 15, z, state, false);
                        if (!seen) {
                            surface.update(x, y, z, state);
                            seen = true;
                        }
                        if (!landed && state.blocksMotion()) {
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
        spans.put(pos.toLong(), new short[][] {caves.from, caves.to});
    }

    /**
     * Rellena de golpe las secciones de 16x16x16 que son de un solo bloque: el agua del Abismo por encima del fondo, y la roca
     * maciza que hay bajo el resto del mundo. Sin esto, tanta altura saldria cara. Devuelve cuales son.
     */
    private static boolean[] bulk(ChunkAccess chunk, ChunkGeo geo, Caverns.Result caves) {
        LevelChunkSection[] sections = chunk.getSections();
        boolean[] whole = new boolean[sections.length];
        int bottom = chunk.getMinBuildHeight();
        if (bottom >= GeoConfig.MIN_Y) return whole;
        if (caves.bottom >= GeoConfig.MIN_Y) {
            for (int i = 0; bottom + i * 16 < GeoConfig.MIN_Y; i++) whole[i] = put(sections, i, i == 0 ? Blocks.BEDROCK.defaultBlockState() : DEEPSLATE);
            return whole;
        }
        int high = bottom;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (!AbyssRocks.covers(geo, x, z)) return whole;
                high = Math.max(high, Math.max(geo.at(x, z).ground(), caves.to[x * 16 + z] == 0 && caves.from[x * 16 + z] == 0 ? bottom : caves.to[x * 16 + z]));
            }
        }
        for (int i = 0; i < whole.length; i++) {
            int low = bottom + i * 16;
            if (low > high + 1 && low + 15 <= GeoConfig.WATER) whole[i] = put(sections, i, WATER);
        }
        return whole;
    }

    private static boolean put(LevelChunkSection[] sections, int i, BlockState state) {
        sections[i] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, state, PalettedContainer.Strategy.SECTION_STATES), sections[i].getBiomes());
        return true;
    }

    private static BlockState natural(Column c, Caverns.Result caves, int fall, int x0, int z0, int x, int y, int z) {
        int code = caves.at(x, y, z);
        if (code >= Caverns.TITAN_BONE) return bone(code);
        if (code == Caverns.EMBER) return EMBERS[(x * 7349 ^ y * 9151 ^ z * 6521) >>> 4 & 7];
        if (code == Caverns.SANDSTONE) return SANDS[Rock.face(x0 + x, y, z0 + z)];
        if (code == Caverns.FLOWER) return FLOWERS[Math.floorMod(x * 31 + z * 17 + y, FLOWERS.length)];
        // Por encima del suelo solo cuentan los arcos, salientes y demas
        if (y > c.ground() && code != Caverns.ROCK) return ROCKS[code];
        if (y > c.top()) return y <= fall ? FALLING : AIR;
        if (y > c.ground()) {
            if (c.fluid() == Geography.WATER) return WATER;
            if (c.fluid() == Geography.LAVA) return LAVA;
            // Glaciar: nieve encima y hielo cada vez mas azul
            return y == c.top() ? SNOW : c.top() - y > 7 ? BLUE_ICE : ICE;
        }
        return ROCKS[code];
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
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        short[][] span = spans.remove(chunk.getPos().toLong());
        if (span == null) {
            // Se relleno en otra sesion: se vuelve a calcular
            Caverns.Result caves = geography().caves(chunk.getPos().x, chunk.getPos().z);
            span = new short[][] {caves.from, caves.to};
        }
        int from = geography().lowest(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ()) - 12;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                // El fondo del Abismo ya sale pintado del relleno
                if (AbyssRocks.covers(geo, x, z)) continue;
                Column c = geo.at(x, z);
                int slope = geo.slope(x, z), ground = c.ground(), wx = x0 + x, wz = z0 + z;
                // Dentro de las cuevas no crece hierba, salvo en las que tienen claraboya
                if (!geography().garden(wx, wz)) {
                    for (int y = Math.max(from, chunk.getMinBuildHeight()); y < ground - 9; y++) {
                        BlockState state = chunk.getBlockState(pos.set(x, y, z));
                        if (SOIL.contains(state.getBlock())) chunk.setBlockState(pos, y < 0 ? DEEPSLATE : STONE, false);
                    }
                }
                int column = x * 16 + z;
                Rock.Paint rock = geography().paint(wx, wz);
                // Arcos, salientes y agujas: por fuera, de la roca de la zona
                if (span[1][column] != 0) {
                    for (int y = Math.max(span[0][column], 0) - 1; y <= span[1][column] + 1; y++) {
                        if (chunk.getBlockState(pos.set(x, y, z)) == STONE) chunk.setBlockState(pos, face(rock, wx, y, wz), false);
                    }
                }
                if (c.wet() && c.fall() < -900) continue;
                if (slope == 3 && c.mountain() > 12 && Math.floorMod(wx * 31 + wz * 17 + wx * wz, 5) < 2) {
                    // Pedreras
                    if (SOIL.contains(chunk.getBlockState(pos.set(x, ground, z)).getBlock())) {
                        chunk.setBlockState(pos, face(rock, wx, ground, wz), false);
                    }
                }
                boolean soft = SOIL.contains(chunk.getBlockState(pos.set(x, ground, z)).getBlock());
                if (soft && slope < 5 && rock.rock() == Rock.TITAN) {
                    cover(chunk, pos, rock, x, ground, z, wx, wz, slope);
                    if (slope < 4) continue;
                }
                if (soft && slope < 4 && rock.rock() == Rock.RAINBOW && Rock.face(wx, 1, wz) != 3) {
                    // La montana de colores va pintada tambien en los rellanos
                    for (int y = ground; y > ground - 5; y--) {
                        BlockState state = chunk.getBlockState(pos.set(x, y, z));
                        if (state == STONE || SOIL.contains(state.getBlock())) chunk.setBlockState(pos, face(rock, wx, y, wz), false);
                    }
                    continue;
                }
                if (soft && slope < 4 && rock.rock() == Rock.WHITE && Rock.face(wx, 1, wz) < 5 && geography().limestone(wx, wz)) {
                    // Losas de caliza, con tierra en las grietas
                    chunk.setBlockState(pos.set(x, ground, z), face(rock, wx, ground, wz), false);
                }
                if (slope < 4) continue;
                // Los acantilados son de roca, pero en los rellanos queda hierba y crecen arboles
                int level = 0;
                if (Math.abs(geo.at(x + 1, z).ground() - ground) <= 1) level++;
                if (Math.abs(geo.at(x - 1, z).ground() - ground) <= 1) level++;
                if (Math.abs(geo.at(x, z + 1).ground() - ground) <= 1) level++;
                if (Math.abs(geo.at(x, z - 1).ground() - ground) <= 1) level++;
                for (int y = level >= 2 ? ground - 1 : ground; y > ground - Math.min(slope + 3, 120); y--) {
                    BlockState state = chunk.getBlockState(pos.set(x, y, z));
                    if (state != STONE && !SOIL.contains(state.getBlock())) continue;
                    chunk.setBlockState(pos, face(rock, wx, y, wz), false);
                }
            }
        }
    }

    /** El suelo de la Cordillera de los Titanes, segun la altura y la pendiente. */
    private void cover(ChunkAccess chunk, BlockPos.MutableBlockPos pos, Rock.Paint rock, int x, int ground, int z, int wx, int wz, int slope) {
        int kind = geography().titanCover(wx, wz, ground, slope);
        if (kind == Geography.TURF) return;
        for (int y = ground; y > ground - 4; y--) {
            BlockState old = chunk.getBlockState(pos.set(x, y, z));
            if (old != STONE && !SOIL.contains(old.getBlock())) continue;
            boolean top = y == ground;
            chunk.setBlockState(pos, switch (kind) {
                case Geography.SNOW_CAP -> y > ground - 3 ? SNOW : face(rock, wx, y, wz);
                case Geography.SCREE -> y > ground - 2 ? Blocks.GRAVEL.defaultBlockState() : face(rock, wx, y, wz);
                case Geography.BARE -> face(rock, wx, y, wz);
                case Geography.MOOR -> (top ? Blocks.COARSE_DIRT : Blocks.DIRT).defaultBlockState();
                default -> (top ? Blocks.PODZOL : Blocks.DIRT).defaultBlockState();
            }, false);
        }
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
