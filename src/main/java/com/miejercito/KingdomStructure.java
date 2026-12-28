package com.miejercito;

import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.Names;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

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

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int cellX = Math.floorDiv(chunk.x, SPACING), cellZ = Math.floorDiv(chunk.z, SPACING);
        int regionX = Math.floorDiv(cellX, TERRITORY), regionZ = Math.floorDiv(cellZ, TERRITORY);
        boolean capital = Math.floorMod(cellX, TERRITORY) == 1 && Math.floorMod(cellZ, TERRITORY) == 1;

        long seed = context.seed() ^ chunk.x * 341873128712L ^ chunk.z * 132897987541L;
        Random random = new Random(seed);
        int roll = random.nextInt(100);
        CityPlan.Size size = capital ? CityPlan.Size.CAPITAL : roll < 40 ? CityPlan.Size.VILLAGE
                : roll < 80 ? CityPlan.Size.TOWN : CityPlan.Size.CITY;

        // Terreno: se descartan el mar y las montanas muy abruptas
        int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ(), r = size.radius;
        int[] heights = new int[25];
        int water = 0, n = 0;
        for (int i = -2; i <= 2; i++) {
            for (int j = -2; j <= 2; j++) {
                int px = x + i * r / 2, pz = z + j * r / 2;
                int surface = context.chunkGenerator().getFirstOccupiedHeight(px, pz,
                        Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
                int ground = context.chunkGenerator().getFirstOccupiedHeight(px, pz,
                        Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
                if (surface - ground > 1) water++;
                heights[n++] = surface;
            }
        }
        Arrays.sort(heights);
        // Se ignoran las dos muestras mas extremas de cada lado
        if (water > (capital ? 7 : 4) || heights[22] - heights[2] > (capital ? 34 : 22)) return Optional.empty();
        int y = Math.max(heights[12], context.chunkGenerator().getSeaLevel());
        if (y > context.heightAccessor().getMaxBuildHeight() - 80) return Optional.empty();

        // Identidad del reino: igual para todas las ciudades del territorio
        Random kingdom = new Random(context.seed() ^ regionX * 92821L ^ regionZ * 68917L ^ 0x5EED);
        kingdom.nextInt();
        int race = kingdom.nextBoolean() ? kingdom.nextInt(6) : -1;
        int culture = race >= 0 ? race : kingdom.nextInt(6);
        CompoundTag info = new CompoundTag();
        info.putUUID("Nation", UUID.nameUUIDFromBytes(("miejercito:npc:" + regionX + ":" + regionZ)
                .getBytes(StandardCharsets.UTF_8)));
        info.putString("NationName", Names.kingdom(culture, kingdom));
        info.putString("House", Names.house(culture, kingdom));
        info.putInt("Race", race);
        info.putInt("Culture", culture);
        info.putString("City", Names.city(culture, random));
        info.putInt("Size", size.ordinal());
        info.putLong("Seed", seed);
        info.putLong("Center", new BlockPos(x, y, z).asLong());

        return Optional.of(new GenerationStub(new BlockPos(x, y, z),
                builder -> builder.addPiece(new CityPiece(info))));
    }
}
