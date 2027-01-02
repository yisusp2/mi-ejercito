package com.miejercito.criatura.voragine;

import com.miejercito.MiEjercito;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Lo que el animal sabe del terreno. Solo lee, nunca carga chunks ni cambia un bloque. */
public final class Ground {
    private Ground() {}

    /** Los desiertos en los que puede vivir: para anadir otro basta con ponerlo en la etiqueta. */
    public static final TagKey<Biome> HABITAT = TagKey.create(Registries.BIOME, new ResourceLocation(MiEjercito.ID, "habitat_gran_voragine"));
    /** Terreno natural por el que se mueve y por el que puede salir. Todo lo demas lo ha puesto alguien: lo rodea. */
    public static final TagKey<Block> SOIL = TagKey.create(Registries.BLOCK, new ResourceLocation(MiEjercito.ID, "terreno_gran_voragine"));

    static final int NONE = Integer.MIN_VALUE;

    static boolean loaded(Level level, double x, double z) { return level.hasChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4); }

    private static boolean litter(BlockState s) { return s.isAir() || s.is(Blocks.CACTUS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.canBeReplaced() && s.getFluidState().isEmpty() || !s.blocksMotion() && s.getFluidState().isEmpty(); }

    /** Altura del suelo (el primer hueco por encima), sin contar cactus ni arboles; NONE si no esta cargado. */
    public static int top(Level level, double x, double z) {
        if (!loaded(level, x, z)) return NONE;
        int bx = Mth.floor(x), bz = Mth.floor(z), y = level.getHeight(level.isClientSide ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(bx, y - 1, bz);
        for (int i = 0; i < 24 && y > level.getMinBuildHeight() + 1 && litter(level.getBlockState(at)); i++) at.setY(--y - 1);
        return y;
    }

    /** Lo mismo aunque no este cargado: entonces lo calcula el generador del mundo. */
    static int guess(ServerLevel level, double x, double z) {
        int y = top(level, x, z);
        if (y != NONE) return y;
        var source = level.getChunkSource();
        return source.getGenerator().getBaseHeight(Mth.floor(x), Mth.floor(z), Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState());
    }

    static boolean habitat(ServerLevel level, double x, double y, double z) {
        // Las poblaciones las rodea de lejos
        return level.getUncachedNoiseBiome(Mth.floor(x) >> 2, Mth.floor(y) >> 2, Mth.floor(z) >> 2).is(HABITAT) && !near(level, x, z, 30);
    }

    static boolean near(ServerLevel level, double x, double z, int margin) {
        com.miejercito.WorldAtlas atlas = com.miejercito.WorldAtlas.of(level);
        return atlas != null && atlas.settled(x, z, margin);
    }

    static final int EARTH = 0, VOID = 1, FLUID = 2, BUILT = 3, HARD = 4, UNKNOWN = 5;

    /** De que esta hecho un punto bajo tierra. */
    static int kind(Level level, BlockPos.MutableBlockPos at, double x, double y, double z) {
        at.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        if (!level.hasChunk(at.getX() >> 4, at.getZ() >> 4)) return UNKNOWN;
        BlockState s = level.getBlockState(at);
        if (!s.getFluidState().isEmpty()) return FLUID;
        if (litter(s)) return VOID;
        if (s.is(Blocks.BEDROCK)) return HARD;
        return s.is(SOIL) ? EARTH : BUILT;
    }

    /** Si ese suelo es natural y no hay nada construido encima. */
    static boolean natural(Level level, double x, double z) {
        int y = top(level, x, z);
        if (y == NONE) return false;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        if (kind(level, at, x, y - 1, z) != EARTH || kind(level, at, x, y - 3, z) == BUILT) return false;
        for (int i = 0; i < 4; i++) if (kind(level, at, x, y + i * 2, z) == BUILT) return false;
        return true;
    }

    /** Un claro natural, sin obras ni grandes desniveles, por el que pueda salir el cuerpo entero. */
    static boolean opening(Level level, double x, double z, double reach, int step) {
        int y = top(level, x, z);
        if (y == NONE || !natural(level, x, z)) return false;
        for (int i = 0; i < 8; i++) for (int ring = 1; ring <= 2; ring++) {
            double a = i * Math.PI / 4 + ring * 0.4, px = x + Math.cos(a) * reach * ring / 2, pz = z + Math.sin(a) * reach * ring / 2;
            int py = top(level, px, pz);
            if (py == NONE || Math.abs(py - y) > step || !natural(level, px, pz)) return false;
        }
        return true;
    }

    /** Cuanta tierra hay entre el cielo y ese punto; negativa si asoma. */
    static double cover(Level level, Vec3 p, double radius) {
        int y = top(level, p.x, p.z);
        return y == NONE ? 40 : y - (p.y + radius);
    }
}
