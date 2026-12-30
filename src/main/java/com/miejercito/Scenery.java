package com.miejercito;

import com.miejercito.mundo.terreno.Geography;
import com.miejercito.mundo.terreno.Geography.ChunkGeo;
import com.miejercito.mundo.terreno.Geography.Column;
import com.miejercito.mundo.terreno.Rock;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/**
 * El remate de los paisajes: enredaderas en las paredes, matas en los rellanos, prados de flores, rocas
 * sueltas, nenufares en las orillas y palmeras en las playas calidas. Solo con el terreno propio.
 */
public class Scenery extends Feature<NoneFeatureConfiguration> {
    public Scenery(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    private static final Block[] LOW = {Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.AZURE_BLUET,
            Blocks.PINK_TULIP, Blocks.WHITE_TULIP, Blocks.DANDELION, Blocks.POPPY, Blocks.LILY_OF_THE_VALLEY};

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        if (!(level.getLevel().getChunkSource().getGenerator() instanceof TerrainGenerator generator)) return false;
        Geography geography = generator.geography();
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        ChunkGeo geo = geography.chunkAt(x0 >> 4, z0 >> 4);
        RandomSource random = ctx.random();
        double heat = geography.climate(x0 + 8, z0 + 8, 0), rain = geography.climate(x0 + 8, z0 + 8, 1);
        int rock = geography.rock(x0 + 8, z0 + 8);
        boolean lush = heat > -0.1 && rain > -0.15 && rock != Rock.CLAY || rock == Rock.MOSSY;
        walls(level, geo, random, x0, z0, heat, lush);
        if (heat < 0.4) meadow(level, geography, random, x0, z0, heat);
        boulders(level, geo, random, x0, z0, rock);
        if (heat > -0.25) shores(level, geo, random, x0, z0, heat);
        if (heat > 0.25) palm(level, geo, random, x0, z0);
        return true;
    }

    private static void walls(WorldGenLevel level, ChunkGeo geo, RandomSource random, int x0, int z0, double heat, boolean lush) {
        BlockState leaves = (heat < -0.2 ? Blocks.SPRUCE_LEAVES : lush ? Blocks.AZALEA_LEAVES : Blocks.OAK_LEAVES)
                .defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        BlockState bloom = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int n = 0; n < 130; n++) {
            int x = random.nextInt(16), z = random.nextInt(16), slope = geo.slope(x, z);
            if (slope < 5) continue;
            Column c = geo.at(x, z);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                Column o = geo.at(x + side.getStepX(), z + side.getStepZ());
                int drop = c.ground() - Math.max(o.ground(), o.top());
                if (drop < 5 || o.fall() > -900 || c.wet()) continue;
                if (lush && random.nextInt(3) > 0) {
                    vine(level, random, new BlockPos(x0 + x + side.getStepX(), c.ground() - random.nextInt(1 + drop / 2),
                            z0 + z + side.getStepZ()), side.getOpposite(), 4 + random.nextInt(Math.min(18, drop)));
                } else if (random.nextInt(4) == 0) {
                    bush(level, random, x0 + x, z0 + z, lush && random.nextInt(3) == 0 ? bloom : leaves);
                }
                break;
            }
        }
    }

    private static void vine(WorldGenLevel level, RandomSource random, BlockPos from, Direction wall, int length) {
        BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(wall), true);
        BlockPos.MutableBlockPos pos = from.mutable();
        // Se cuelga del primer bloque firme que encuentre
        int tries = 0;
        while (tries++ < 6 && !(level.isEmptyBlock(pos) && level.getBlockState(pos.relative(wall)).isFaceSturdy(level,
                pos.relative(wall), wall.getOpposite()))) pos.move(Direction.DOWN);
        if (tries > 6) return;
        for (int k = 0; k < length && level.isEmptyBlock(pos); k++) {
            level.setBlock(pos, vine, 2);
            pos.move(Direction.DOWN);
        }
    }

    private static BlockPos top(WorldGenLevel level, int x, int z) {
        return new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
    }

    private static boolean soil(WorldGenLevel level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return below.is(BlockTags.DIRT) && level.isEmptyBlock(pos);
    }

    private static void bush(WorldGenLevel level, RandomSource random, int x, int z, BlockState leaves) {
        BlockPos at = top(level, x, z);
        if (!level.isEmptyBlock(at) || !level.getBlockState(at.below()).isSolidRender(level, at.below())) return;
        level.setBlock(at, leaves, 2);
        for (Direction side : Direction.values()) {
            BlockPos next = at.relative(side);
            if (random.nextInt(5) < 2 && level.isEmptyBlock(next)) level.setBlock(next, leaves, 2);
        }
    }

    /** Prados: manchas de flores de pocos colores a la vez. */
    private static void meadow(WorldGenLevel level, Geography geography, RandomSource random, int x0, int z0, double heat) {
        double field = geography.bloom(x0 + 8, z0 + 8);
        if (field < 0.05 || heat < -0.4) return;
        int tries = (int) (150 * Math.min(1, field * 2.2));
        for (int n = 0; n < tries; n++) {
            int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
            BlockPos at = top(level, x, z);
            if (!level.getBlockState(at.below()).is(Blocks.GRASS_BLOCK) || !level.isEmptyBlock(at)) continue;
            if (random.nextInt(3) > 0) {
                level.setBlock(at, Blocks.GRASS.defaultBlockState(), 2);
                continue;
            }
            // El color cambia despacio de un sitio a otro
            int kind = (int) (geography.bloom(x * 7, z * 7) * 4.5 + 4.5) + random.nextInt(3);
            level.setBlock(at, LOW[Math.floorMod(kind, LOW.length)].defaultBlockState(), 2);
        }
    }

    private static void boulders(WorldGenLevel level, ChunkGeo geo, RandomSource random, int x0, int z0, int rock) {
        Column c = geo.at(8, 8);
        if (c.wet() || c.ground() > 230 || random.nextInt(c.mountain() > 5 || c.crag() > 1 ? 3 : 14) > 0) return;
        int count = 1 + random.nextInt(3);
        for (int n = 0; n < count; n++) {
            int x = random.nextInt(16), z = random.nextInt(16);
            BlockPos at = top(level, x0 + x, z0 + z);
            if (!soil(level, at) || geo.slope(x, z) > 2) continue;
            double r = 0.8 + random.nextDouble() * 1.6;
            int reach = (int) Math.ceil(r);
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-reach, -1, -reach), at.offset(reach, reach, reach))) {
                double d = p.distSqr(at) + random.nextDouble() * 0.9;
                if (d > r * r || !level.getBlockState(p).canBeReplaced() && !level.getBlockState(p).is(BlockTags.DIRT)) continue;
                level.setBlock(p, random.nextInt(4) == 0 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState()
                        : TerrainGenerator.face(rock, p.getX(), p.getY(), p.getZ()), 2);
            }
        }
    }

    private static void shores(WorldGenLevel level, ChunkGeo geo, RandomSource random, int x0, int z0, double heat) {
        for (int n = 0; n < 26; n++) {
            int x = random.nextInt(16), z = random.nextInt(16);
            Column c = geo.at(x, z);
            if (!c.wet() || !c.river() || c.fluid() != Geography.WATER || c.shore() < -11 || c.fall() > -900) continue;
            int depth = c.top() - c.ground();
            BlockPos water = new BlockPos(x0 + x, c.top(), z0 + z);
            if (level.getFluidState(water).getType() != Fluids.WATER) continue;
            if (depth <= 6 && level.isEmptyBlock(water.above()) && random.nextInt(3) == 0) {
                level.setBlock(water.above(), Blocks.LILY_PAD.defaultBlockState(), 2);
            } else if (depth > 1 && level.getBlockState(water.below(depth - 1)).is(Blocks.WATER)
                    && level.getBlockState(water.below(depth)).isSolidRender(level, water.below(depth))) {
                level.setBlock(water.below(depth - 1), Blocks.SEAGRASS.defaultBlockState(), 2);
            }
        }
    }

    private static void palm(WorldGenLevel level, ChunkGeo geo, RandomSource random, int x0, int z0) {
        for (int n = 0; n < 3; n++) {
            int x = 3 + random.nextInt(10), z = 3 + random.nextInt(10);
            Column c = geo.at(x, z);
            if (c.coast() < -160 || c.coast() > 42 || random.nextInt(3) > 0) continue;
            BlockPos at = top(level, x0 + x, z0 + z);
            BlockState below = level.getBlockState(at.below());
            if (!level.isEmptyBlock(at) || !below.is(BlockTags.SAND) && !below.is(BlockTags.DIRT)) continue;
            int tall = 5 + random.nextInt(4);
            Direction lean = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            BlockPos.MutableBlockPos pos = at.mutable();
            for (int y = 0; y < tall; y++) {
                if (y == tall / 2 || y == tall - 1 && tall > 6) pos.move(lean);
                if (!level.getBlockState(pos).canBeReplaced()) break;
                level.setBlock(pos, Blocks.JUNGLE_LOG.defaultBlockState(), 2);
                pos.move(Direction.UP);
            }
            BlockState leaf = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            leaf(level, pos, leaf);
            // Ocho hojas largas que caen en la punta
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    int reach = dx != 0 && dz != 0 ? 2 : 3;
                    for (int k = 1; k <= reach; k++) leaf(level, pos.offset(dx * k, k == reach ? -1 : 0, dz * k), leaf);
                }
            }
        }
    }

    private static void leaf(WorldGenLevel level, BlockPos pos, BlockState leaf) {
        if (level.getBlockState(pos).canBeReplaced()) level.setBlock(pos.immutable(), leaf, 2);
    }
}
