package com.miejercito;

import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.Names;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Las ciudades de los reinos. El mundo se divide en territorios de 4x4 celdas: cada uno es un
 * reino, con su capital en una de ellas y ciudades, villas y aldeas en las demas.
 */
public class KingdomStructure extends Structure {
    public static final Codec<KingdomStructure> CODEC = simpleCodec(KingdomStructure::new);
    /** Deben coincidir con structure_set/reinos.json. */
    private static final int SPACING = 40, TERRITORY = 4;

    public KingdomStructure(StructureSettings settings) { super(settings); }

    @Override
    public StructureType<?> type() { return ModWorld.KINGDOM.get(); }

    /** Los mismos valores que structure_set/reinos.json y la distribucion vanilla de las aldeas. */
    static final RandomSpreadStructurePlacement CITIES =
            new RandomSpreadStructurePlacement(SPACING, 16, RandomSpreadType.LINEAR, 741236589);
    private static final RandomSpreadStructurePlacement VILLAGES =
            new RandomSpreadStructurePlacement(34, 8, RandomSpreadType.LINEAR, 10387312);

    private record Region(ChunkGenerator generator, long seed, int x, int z) {}

    private static final Map<Region, Optional<ChunkPos>> CAPITALS = new ConcurrentHashMap<>();

    /**
     * La capital de un territorio: el primer sitio valido empezando por el centro. Asi todo reino
     * con algo de tierra firme tiene palacio y reyes.
     */
    public static Optional<ChunkPos> capital(GenerationContext context, int regionX, int regionZ) {
        Region key = new Region(context.chunkGenerator(), context.seed(), regionX, regionZ);
        Optional<ChunkPos> known = CAPITALS.get(key);
        if (known != null) return known;
        Optional<ChunkPos> found = Optional.empty();
        int[][] order = {{1, 1}, {2, 1}, {1, 2}, {2, 2}, {0, 1}, {1, 0}, {3, 1}, {2, 0}, {0, 2}, {1, 3}, {3, 2}, {2, 3},
                {0, 0}, {3, 0}, {0, 3}, {3, 3}};
        for (int[] cell : order) {
            ChunkPos candidate = CITIES.getPotentialStructureChunk(context.seed(),
                    (regionX * TERRITORY + cell[0]) * SPACING, (regionZ * TERRITORY + cell[1]) * SPACING);
            if (ground(context, candidate, CityPlan.Size.CAPITAL).isPresent()) {
                found = Optional.of(candidate);
                break;
            }
        }
        CAPITALS.put(key, found);
        return found;
    }

    private static CityPlan.Size sizeOf(GenerationContext context, ChunkPos chunk, boolean capital) {
        long worldSeed = context.seed();
        // En los llanos pequenos solo cabe una aldea
        if (!capital && context.chunkGenerator() instanceof TerrainGenerator terrain
                && terrain.geography().site(Math.floorDiv(chunk.x, SPACING), Math.floorDiv(chunk.z, SPACING))
                        .filter(com.miejercito.mundo.terreno.Geography.Site::tiny).isPresent()) return CityPlan.Size.VILLAGE;
        int roll = new Random(worldSeed ^ chunk.x * 341873128712L ^ chunk.z * 132897987541L).nextInt(100);
        return capital ? CityPlan.Size.CAPITAL : roll < 40 ? CityPlan.Size.VILLAGE
                : roll < 80 ? CityPlan.Size.TOWN : CityPlan.Size.CITY;
    }

    /** Todas las ciudades que se generaran en un territorio, con la capital la primera. */
    static List<com.miejercito.mundo.RoadPlan.City> cities(GenerationContext context, int regionX, int regionZ) {
        WorldAtlas atlas = WorldAtlas.of(context.chunkGenerator());
        if (atlas != null) return atlas.cities(regionX * TERRITORY, regionZ * TERRITORY, TERRITORY);
        Optional<ChunkPos> capital = capital(context, regionX, regionZ);
        List<com.miejercito.mundo.RoadPlan.City> found = new ArrayList<>();
        for (int i = 0; i < TERRITORY; i++) {
            for (int j = 0; j < TERRITORY; j++) {
                ChunkPos chunk = CITIES.getPotentialStructureChunk(context.seed(),
                        (regionX * TERRITORY + i) * SPACING, (regionZ * TERRITORY + j) * SPACING);
                boolean isCapital = capital.map(chunk::equals).orElse(false);
                CityPlan.Size size = sizeOf(context, chunk, isCapital);
                OptionalInt y = ground(context, chunk, size);
                if (y.isEmpty()) continue;
                found.add(isCapital ? 0 : found.size(), new com.miejercito.mundo.RoadPlan.City(chunk.getMiddleBlockX(),
                        y.getAsInt(), chunk.getMiddleBlockZ(), size.radius,
                        Math.max(size.fields, com.miejercito.mundo.Walls.MARGIN)));
            }
        }
        return found;
    }

    /** El mismo contexto con el que el juego genera las ciudades, para calcularlas desde fuera. */
    static GenerationContext context(ServerLevel level, ChunkPos chunk) {
        var chunks = level.getChunkSource();
        TagKey<Biome> biomes = TagKey.create(Registries.BIOME, new ResourceLocation(MiEjercito.ID, "has_structure/reino"));
        return new GenerationContext(level.registryAccess(), chunks.getGenerator(),
                chunks.getGenerator().getBiomeSource(), chunks.randomState(), level.getStructureManager(),
                level.getSeed(), chunk, level, biome -> biome.is(biomes));
    }

    public static int region(int chunk) { return Math.floorDiv(chunk, SPACING * TERRITORY); }

    /** Altura a la que se asienta una ciudad en ese chunk, o vacio si el sitio no sirve. */
    private static OptionalInt ground(GenerationContext context, ChunkPos chunk, CityPlan.Size size) {
        boolean capital = size == CityPlan.Size.CAPITAL;
        // Lejos de las aldeas vanilla
        int near = capital ? 7 : 9;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                ChunkPos village = VILLAGES.getPotentialStructureChunk(context.seed(), chunk.x + i * 34, chunk.z + j * 34);
                if (Math.abs(village.x - chunk.x) <= near && Math.abs(village.z - chunk.z) <= near) return OptionalInt.empty();
            }
        }
        int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ(), r = size.radius;
        if (context.chunkGenerator() instanceof TerrainGenerator terrain) {
            // El terreno propio ya trae un llano preparado para la ciudad
            var site = terrain.geography().site(Math.floorDiv(chunk.x, SPACING), Math.floorDiv(chunk.z, SPACING));
            if (site.isEmpty() || site.get().x() != x || site.get().z() != z || capital && !site.get().big()) {
                return OptionalInt.empty();
            }
            int y = site.get().y();
            return context.validBiome().test(context.chunkGenerator().getBiomeSource().getNoiseBiome(x >> 2, y >> 2,
                    z >> 2, context.randomState().sampler())) ? OptionalInt.of(y) : OptionalInt.empty();
        }
        // Terreno: se descartan el mar y las montanas muy abruptas
        int[] heights = new int[25];
        int water = 0, n = 0;
        for (int i = -2; i <= 2; i++) {
            for (int j = -2; j <= 2; j++) {
                int px = x + i * r / 2, pz = z + j * r / 2;
                int surface = context.chunkGenerator().getFirstOccupiedHeight(px, pz,
                        Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
                int floor = context.chunkGenerator().getFirstOccupiedHeight(px, pz,
                        Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
                if (surface - floor > 1) water++;
                heights[n++] = surface;
            }
        }
        Arrays.sort(heights);
        // Se ignoran las dos muestras mas extremas de cada lado
        if (water > (capital ? 8 : 4) || heights[22] - heights[2] > (capital ? 40 : 22)) return OptionalInt.empty();
        int y = Math.max(heights[12], context.chunkGenerator().getSeaLevel());
        if (y > context.heightAccessor().getMaxBuildHeight() - 100) return OptionalInt.empty();
        boolean biome = context.validBiome().test(context.chunkGenerator().getBiomeSource()
                .getNoiseBiome(x >> 2, y >> 2, z >> 2, context.randomState().sampler()));
        return biome ? OptionalInt.of(y) : OptionalInt.empty();
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        WorldAtlas atlas = WorldAtlas.of(context.chunkGenerator());
        if (atlas != null) {
            atlas.meet(context);
            CompoundTag info = atlas.oldTown(Math.floorDiv(chunk.x, SPACING), Math.floorDiv(chunk.z, SPACING), chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
            return info == null ? Optional.empty() : Optional.of(new GenerationStub(BlockPos.of(info.getLong("Center")), builder -> builder.addPiece(new CityPiece(info))));
        }
        int regionX = region(chunk.x), regionZ = region(chunk.z);
        boolean capital = capital(context, regionX, regionZ).map(chunk::equals).orElse(false);

        long seed = context.seed() ^ chunk.x * 341873128712L ^ chunk.z * 132897987541L;
        Random random = new Random(seed);
        random.nextInt(100);
        CityPlan.Size size = sizeOf(context, chunk, capital);

        OptionalInt height = ground(context, chunk, size);
        if (height.isEmpty()) return Optional.empty();
        int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ(), y = height.getAsInt();

        // Identidad del reino: igual para todas las ciudades del territorio
        Random kingdom = new Random(context.seed() ^ regionX * 92821L ^ regionZ * 68917L ^ 0x5EED);
        kingdom.nextInt();
        int race = kingdom.nextBoolean() ? kingdom.nextInt(6) : -1;
        int culture = race >= 0 ? race : kingdom.nextInt(6);
        // Los reinos de angeles, demonios y kitsune salen de un sorteo aparte: asi no cambian los nombres de los que ya existian
        Random newer = new Random(context.seed() ^ regionX * 73856093L ^ regionZ * 19349663L ^ 0xA11CE);
        if (race >= 0 && newer.nextInt(100) < 33) race = 6 + newer.nextInt(3);
        CompoundTag info = new CompoundTag();
        info.putUUID("Nation", UUID.nameUUIDFromBytes(("miejercito:npc:" + regionX + ":" + regionZ)
                .getBytes(StandardCharsets.UTF_8)));
        info.putString("NationName", Names.kingdom(culture, kingdom));
        info.putString("House", Names.house(culture, kingdom));
        info.putInt("Race", race);
        info.putInt("Culture", culture);
        info.putInt("Place", context.chunkGenerator() instanceof TerrainGenerator terrain ? terrain.geography().setting(x, z) : 0);
        info.putString("City", Names.city(culture, random));
        info.putInt("Size", size.ordinal());
        info.putLong("Seed", seed);
        info.putLong("Center", new BlockPos(x, y, z).asLong());

        return Optional.of(new GenerationStub(new BlockPos(x, y, z),
                builder -> builder.addPiece(new CityPiece(info))));
    }
}
