package com.miejercito.criatura.dragon;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Arrays;
import java.util.Optional;

/** Un nido de Dragon Sombrio: uno como mucho por celda, solo en pantano, en un sitio llano, abierto y sin aguas hondas. */
public class NestStructure extends Structure {
    public static final Codec<NestStructure> CODEC = simpleCodec(NestStructure::new);

    public NestStructure(StructureSettings settings) { super(settings); }

    @Override
    public StructureType<?> type() { return DragonContent.NEST.get(); }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!DragonConfig.get(DragonConfig.NESTS)) return Optional.empty();
        WorldgenRandom random = context.random();
        if (random.nextDouble() >= DragonConfig.get(DragonConfig.NEST_CHANCE)) return Optional.empty();
        ChunkPos chunk = context.chunkPos();
        // El pantano puede empezar un poco mas alla: mira alrededor antes de renunciar
        for (int i = 0; i < 18; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = i == 0 ? 0 : 84 * Math.sqrt(i / 17.0);
            int x = chunk.getMiddleBlockX() + (int) (Math.cos(a) * r), z = chunk.getMiddleBlockZ() + (int) (Math.sin(a) * r);
            int y = ground(context, x, z);
            if (y == Integer.MIN_VALUE) continue;
            BlockPos at = new BlockPos(x, y, z);
            long seed = random.nextLong();
            return Optional.of(new GenerationStub(at, builder -> builder.addPiece(new NestPiece(at, seed))));
        }
        return Optional.empty();
    }

    private static boolean swamp(GenerationContext c, int x, int y, int z) {
        return c.validBiome().test(c.chunkGenerator().getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, c.randomState().sampler()));
    }

    /** Altura del suelo del nido, o nada si el sitio no sirve. */
    private static int ground(GenerationContext c, int x, int z) {
        int sea = c.chunkGenerator().getSeaLevel();
        if (!swamp(c, x, sea, z)) return Integer.MIN_VALUE;
        int[] tops = new int[17];
        int deep = 0, in = 0;
        for (int i = 0; i < 17; i++) {
            double a = i * Math.PI / 4, r = i == 0 ? 0 : i < 9 ? 8 : 15;
            int px = x + (int) Math.round(Math.cos(a) * r), pz = z + (int) Math.round(Math.sin(a) * r);
            tops[i] = c.chunkGenerator().getBaseHeight(px, pz, Heightmap.Types.WORLD_SURFACE_WG, c.heightAccessor(), c.randomState());
            if (tops[i] - c.chunkGenerator().getBaseHeight(px, pz, Heightmap.Types.OCEAN_FLOOR_WG, c.heightAccessor(), c.randomState()) > 5) deep++;
            if (i > 8 && swamp(c, px, tops[i], pz)) in++;
        }
        Arrays.sort(tops);
        if (deep > 3 || in < 6 || tops[15] - tops[1] > 6) return Integer.MIN_VALUE;
        return Math.max(tops[8], sea + 1);
    }
}
