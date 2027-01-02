package com.miejercito.criatura.dragon;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Optional;
import java.util.Random;

/** Un nido de Dragon Sombrio: uno como mucho por celda, solo en pantano, en un sitio llano, abierto y sin aguas hondas. */
public class NestStructure extends Structure {
    public static final Codec<NestStructure> CODEC = simpleCodec(NestStructure::new);

    public NestStructure(StructureSettings settings) { super(settings); }

    @Override
    public StructureType<?> type() { return DragonContent.NEST.get(); }

    /** Los mismos numeros que structure_set/nidos_sombrios.json. */
    private static final RandomSpreadStructurePlacement CELLS = new RandomSpreadStructurePlacement(8, 4, RandomSpreadType.LINEAR, 586204177);
    /** Distancia minima entre dos nidos, en bloques. */
    private static final int APART = 400;

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!DragonConfig.get(DragonConfig.NESTS)) return Optional.empty();
        ChunkPos chunk = context.chunkPos();
        BlockPos at = site(context, chunk);
        if (at == null) return Optional.empty();
        // Entre dos sitios demasiado juntos se queda uno solo, siempre el mismo
        long mine = rank(context, chunk);
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) {
            ChunkPos other = CELLS.getPotentialStructureChunk(context.seed(), chunk.x + i * 8, chunk.z + j * 8);
            if (other.equals(chunk) || rank(context, other) <= mine) continue;
            BlockPos there = site(context, other);
            if (there != null && there.distSqr(at) < (double) APART * APART) return Optional.empty();
        }
        long seed = mine ^ 0x5B4D01L;
        return Optional.of(new GenerationStub(at, builder -> builder.addPiece(new NestPiece(at, seed))));
    }

    private static long rank(GenerationContext c, ChunkPos chunk) { return new Random(c.seed() ^ chunk.x * 341873128712L ^ chunk.z * 132897987541L ^ 0xD7A60L).nextLong(); }

    /** El sitio para un nido en esa celda, si lo hay: el pantano puede empezar un poco mas alla, asi que mira alrededor. */
    @Nullable
    static BlockPos site(GenerationContext context, ChunkPos chunk) {
        Random random = new Random(rank(context, chunk));
        if (random.nextDouble() >= DragonConfig.get(DragonConfig.NEST_CHANCE)) return null;
        for (int i = 0; i < 10; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = i == 0 ? 0 : 48 * Math.sqrt(i / 9.0);
            int x = chunk.getMiddleBlockX() + (int) (Math.cos(a) * r), z = chunk.getMiddleBlockZ() + (int) (Math.sin(a) * r), y = ground(context, x, z);
            if (y != Integer.MIN_VALUE) return new BlockPos(x, y, z);
        }
        return null;
    }

    /** Para las pruebas: puntos mirados, en pantano, y por que se descartan (aguas hondas, borde del bioma, cuestas, demasiado alto). */
    static final int[] SEEN = new int[6];

    private static boolean swamp(GenerationContext c, int x, int y, int z) {
        return c.validBiome().test(c.chunkGenerator().getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, c.randomState().sampler()));
    }

    /** Altura del suelo del nido, o nada si el sitio no sirve. */
    private static int ground(GenerationContext c, int x, int z) {
        int sea = c.chunkGenerator().getSeaLevel();
        SEEN[0]++;
        // Lejos de las calles y de los sembrados
        com.miejercito.WorldAtlas atlas = com.miejercito.WorldAtlas.of(c.chunkGenerator());
        if (atlas != null && (atlas.urban(x, z, 110) || atlas.settlementAt(x, z) != null)) return Integer.MIN_VALUE;
        if (!swamp(c, x, sea, z)) return Integer.MIN_VALUE;
        SEEN[1]++;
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
        if (deep > 4) SEEN[2]++;
        else if (in < 3) SEEN[3]++;
        else if (tops[15] - tops[1] > 7) SEEN[4]++;
        else if (tops[8] > sea + 14) SEEN[5]++;
        else return Math.max(tops[8], sea + 1);
        return Integer.MIN_VALUE;
    }
}
