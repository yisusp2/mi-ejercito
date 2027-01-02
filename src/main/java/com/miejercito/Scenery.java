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
        if (geography.climate(x0 + 8, z0 + 8, Geography.ABYSS) > 0.02) return false;
        WorldAtlas atlas = WorldAtlas.of(generator);
        if (atlas != null && atlas.urban(x0 + 8, z0 + 8, 0)) return false;
        RandomSource random = ctx.random();
        double heat = geography.climate(x0 + 8, z0 + 8, 0), rain = geography.climate(x0 + 8, z0 + 8, 1);
        Rock.Paint paint = geography.paint(x0 + 8, z0 + 8);
        int rock = paint.rock();
        boolean lush = heat > -0.1 && rain > -0.15 && rock != Rock.CLAY || rock == Rock.MOSSY;
        walls(level, geo, random, x0, z0, heat, lush);
        if (heat < 0.4) meadow(level, geography, random, x0, z0, heat);
        boulders(level, geo, random, x0, z0, paint);
        if (heat > -0.25) shores(level, geo, random, x0, z0, heat);
        if (heat > 0.25) palm(level, geo, random, x0, z0);
        if (rock == Rock.BANDS || rock == Rock.RAINBOW || rock == Rock.CLAY && heat > 0.3) dry(level, random, x0, z0);
        if (rock == Rock.WHITE && geography.limestone(x0 + 8, z0 + 8)) scrub(level, random, x0, z0);
        String wonder = geography.wonder(x0 + 8, z0 + 8);
        if (wonder.equals("GROVE")) {
            pool(level, geo, random, x0, z0);
            under(level, geo, random, x0, z0);
            drape(level, geo, random, x0, z0, 260, 6);
        } else if (heat > -0.3 && rock != Rock.BANDS && (wonder.equals("RING") || wonder.equals("SPAN") || wonder.equals("ARCH")
                || wonder.equals("WEB"))) {
            drape(level, geo, random, x0, z0, wonder.equals("ARCH") ? 60 : 170, 4);
        }
        docks(level, geography, x0, z0, heat);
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

    private static void boulders(WorldGenLevel level, ChunkGeo geo, RandomSource random, int x0, int z0, Rock.Paint paint) {
        Column c = geo.at(8, 8);
        if (c.wet() || c.ground() > (paint.rock() == Rock.TITAN ? 420 : 230) || random.nextInt(paint.rock() == Rock.BANDS ? 2 : c.mountain() > 5 || c.crag() > 1 ? 3 : 14) > 0) return;
        int count = 1 + random.nextInt(3);
        for (int n = 0; n < count; n++) {
            int x = random.nextInt(16), z = random.nextInt(16);
            BlockPos at = top(level, x0 + x, z0 + z);
            if (!soil(level, at) && !(level.getBlockState(at.below()).is(BlockTags.SAND) && level.isEmptyBlock(at)) || geo.slope(x, z) > 2) continue;
            double r = 0.8 + random.nextDouble() * 1.6;
            int reach = (int) Math.ceil(r);
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-reach, -1, -reach), at.offset(reach, reach, reach))) {
                double d = p.distSqr(at) + random.nextDouble() * 0.9;
                if (d > r * r || !level.getBlockState(p).canBeReplaced() && !level.getBlockState(p).is(BlockTags.DIRT)) continue;
                level.setBlock(p, paint.rock() < Rock.BANDS && paint.rock() != Rock.CLAY && random.nextInt(4) == 0
                        ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : TerrainGenerator.face(paint, p.getX(), p.getY(), p.getZ()), 2);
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

    // ---------- Paisajes singulares ----------

    /** Plantas de secano en los rellanos: arbustos secos, matas bajas y algun cactus. */
    private static void dry(WorldGenLevel level, RandomSource random, int x0, int z0) {
        for (int n = 0; n < 9; n++) {
            BlockPos at = top(level, x0 + random.nextInt(16), z0 + random.nextInt(16));
            BlockState below = level.getBlockState(at.below());
            if (!level.isEmptyBlock(at) || !below.isSolidRender(level, at.below())) continue;
            int roll = random.nextInt(10);
            if (roll < 6) {
                BlockState bush = Blocks.DEAD_BUSH.defaultBlockState();
                if (bush.canSurvive(level, at)) level.setBlock(at, bush, 2);
            } else if (roll < 8 && !below.is(BlockTags.LEAVES)) {
                level.setBlock(at, Blocks.ACACIA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2);
            } else {
                BlockState cactus = Blocks.CACTUS.defaultBlockState();
                for (int k = 0; k < 1 + random.nextInt(3) && level.isEmptyBlock(at.above(k)) && cactus.canSurvive(level, at.above(k)); k++) {
                    level.setBlock(at.above(k), cactus, 2);
                }
            }
        }
    }

    /** Matorral mediterraneo sobre la caliza. */
    private static void scrub(WorldGenLevel level, RandomSource random, int x0, int z0) {
        BlockState[] kinds = {Blocks.OAK_LEAVES.defaultBlockState(), Blocks.ACACIA_LEAVES.defaultBlockState(),
                Blocks.AZALEA_LEAVES.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState()};
        for (int n = 0; n < 7; n++) {
            int x = 2 + random.nextInt(12), z = 2 + random.nextInt(12);
            BlockPos at = top(level, x0 + x, z0 + z);
            BlockState below = level.getBlockState(at.below());
            if (below.is(BlockTags.LEAVES) || !level.isEmptyBlock(at) || !below.isSolidRender(level, at.below())) continue;
            BlockState leaf = kinds[random.nextInt(kinds.length)].setValue(LeavesBlock.PERSISTENT, true);
            level.setBlock(at, leaf, 2);
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (side != Direction.DOWN && random.nextInt(5) < 3 && level.isEmptyBlock(next)) level.setBlock(next, leaf, 2);
            }
        }
    }

    /** El suelo bajo los arboles gigantes: musgo, helechos y losas de piedra. */
    private static void under(WorldGenLevel level, ChunkGeo geo, RandomSource random, int x0, int z0) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                Column c = geo.at(x, z);
                BlockPos ground = new BlockPos(x0 + x, c.ground(), z0 + z), above = ground.above();
                if (c.wet() || !level.getBlockState(ground).is(BlockTags.DIRT) || !level.getBlockState(above).canBeReplaced()
                        || !level.getFluidState(above).isEmpty()) continue;
                double patch = Math.sin((x0 + x) * 0.31 + Math.sin((z0 + z) * 0.17) * 2) + Math.sin((z0 + z) * 0.27);
                if (patch > 0.4) level.setBlock(ground, Blocks.MOSS_BLOCK.defaultBlockState(), 2);
                int roll = random.nextInt(100);
                if (roll < 7) {
                    level.setBlock(above, Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 2);
                    if (random.nextInt(3) == 0) level.setBlock(above.above(), Blocks.MOSS_CARPET.defaultBlockState(), 2);
                } else if (roll < 30) {
                    level.setBlock(above, Blocks.FERN.defaultBlockState(), 2);
                } else if (roll < 42 && level.isEmptyBlock(above.above())) {
                    net.minecraft.world.level.block.DoublePlantBlock.placeAt(level, Blocks.LARGE_FERN.defaultBlockState(), above, 2);
                } else if (roll < 52) {
                    level.setBlock(above, Blocks.GRASS.defaultBlockState(), 2);
                } else if (roll < 60 && patch > 0.2) {
                    level.setBlock(above, Blocks.MOSS_CARPET.defaultBlockState(), 2);
                } else if (roll < 63) {
                    level.setBlock(above, (random.nextInt(3) == 0 ? Blocks.FLOWERING_AZALEA : Blocks.AZALEA).defaultBlockState(), 2);
                }
            }
        }
    }

    /** Una charca somera donde el suelo es llano. */
    private static void pool(WorldGenLevel level, ChunkGeo geo, RandomSource random, int x0, int z0) {
        if (random.nextInt(4) > 0) return;
        int r = 3 + random.nextInt(3), cx = 7 + random.nextInt(2), cz = 7 + random.nextInt(2), low = 999, high = -999;
        for (int x = cx - r - 1; x <= cx + r + 1; x++) {
            for (int z = cz - r - 1; z <= cz + r + 1; z++) {
                Column c = geo.at(x, z);
                if (c.wet() || !level.getBlockState(new BlockPos(x0 + x, c.ground(), z0 + z)).is(BlockTags.DIRT)) return;
                low = Math.min(low, c.ground());
                high = Math.max(high, c.ground());
            }
        }
        if (high - low > 3) return;
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                double d = Math.hypot(x - cx, z - cz) + random.nextDouble() * 0.7;
                if (d > r) continue;
                int g = geo.at(x, z).ground();
                for (int y = g + 1; y > low; y--) level.setBlock(new BlockPos(x0 + x, y, z0 + z), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(new BlockPos(x0 + x, low, z0 + z), Blocks.WATER.defaultBlockState(), 2);
                BlockPos bed = new BlockPos(x0 + x, low - 1, z0 + z);
                if (d < r - 1.6) {
                    level.setBlock(bed, Blocks.WATER.defaultBlockState(), 2);
                    bed = bed.below();
                }
                level.setBlock(bed, (random.nextInt(3) == 0 ? Blocks.CLAY : Blocks.MOSSY_COBBLESTONE).defaultBlockState(), 2);
                if (random.nextInt(9) == 0) level.setBlock(new BlockPos(x0 + x, low + 1, z0 + z), Blocks.LILY_PAD.defaultBlockState(), 2);
            }
        }
    }

    /** Enredaderas que cuelgan de copas, ramas y arcos. */
    private static void drape(WorldGenLevel level, ChunkGeo geo, RandomSource random, int x0, int z0, int tries, int least) {
        for (int n = 0; n < tries; n++) {
            int x = random.nextInt(16), z = random.nextInt(16), ground = geo.at(x, z).top();
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x0 + x, z0 + z);
            Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            BlockPos beside = new BlockPos(x0 + x, 0, z0 + z).relative(side);
            top = Math.max(top, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, beside.getX(), beside.getZ())) - 1;
            if (top - ground < 9) continue;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x0 + x, ground + 7 + random.nextInt(top - ground - 7), z0 + z);
            BlockState wall = level.getBlockState(pos.relative(side));
            if (!level.isEmptyBlock(pos) || !(wall.is(BlockTags.LEAVES) || wall.is(BlockTags.LOGS) || wall.isSolidRender(level, pos.relative(side)))) {
                continue;
            }
            BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(side), true);
            int length = least + random.nextInt(least * 3);
            for (int k = 0; k < length && pos.getY() > ground + 2 && level.isEmptyBlock(pos); k++) {
                level.setBlock(pos, vine, 2);
                pos.move(Direction.DOWN);
            }
        }
    }

    // ---------- Embarcaderos ----------

    /** Los muelles de las ciudades que tienen agua cerca. */
    private static void docks(WorldGenLevel level, Geography geography, int x0, int z0, double heat) {
        int cell = Geography.CITY_SPACING * 16, ci = Math.floorDiv(x0 + 8, cell), cj = Math.floorDiv(z0 + 8, cell);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                var site = geography.site(i, j);
                if (site.isEmpty() || Math.abs(site.get().x() - x0) > 290 || Math.abs(site.get().z() - z0) > 290) continue;
                for (Geography.Dock dock : geography.docks(i, j)) {
                    if (Math.abs(dock.x() - x0 - 8) < 30 && Math.abs(dock.z() - z0 - 8) < 30) dock(level, dock, x0, z0, heat);
                }
            }
        }
    }

    private static void dock(WorldGenLevel level, Geography.Dock d, int x0, int z0, double heat) {
        boolean warm = heat > 0.3;
        BlockState plank = (warm ? Blocks.ACACIA_PLANKS : Blocks.SPRUCE_PLANKS).defaultBlockState(),
                post = (warm ? Blocks.STRIPPED_ACACIA_LOG : Blocks.STRIPPED_SPRUCE_LOG).defaultBlockState(),
                fence = (warm ? Blocks.ACACIA_FENCE : Blocks.SPRUCE_FENCE).defaultBlockState();
        for (int k = -4; k <= d.length(); k++) {
            for (int l = -3; l <= 3; l++) {
                // Al final se abre en forma de T
                if (Math.abs(l) > 1 && k < d.length() - 2) continue;
                int x = d.x() + d.dx() * k - d.dz() * l, z = d.z() + d.dz() * k + d.dx() * l;
                if (x < x0 || x > x0 + 15 || z < z0 || z > z0 + 15) continue;
                BlockPos deck = new BlockPos(x, d.level() + 1, z);
                if (k < 0) {
                    // En tierra solo la pasarela, si el suelo queda a mano
                    if (!level.getBlockState(deck).canBeReplaced()) continue;
                }
                level.setBlock(deck, plank, 2);
                for (int up = 1; up <= 3; up++) {
                    if (!level.isEmptyBlock(deck.above(up))) level.setBlock(deck.above(up), Blocks.AIR.defaultBlockState(), 2);
                }
                boolean end = k >= d.length() - 2, corner = end ? Math.abs(l) == 3 && k != d.length() - 1 : Math.abs(l) == 1 && Math.floorMod(k, 4) == 0;
                if (!corner) continue;
                for (int down = 0; down < 14; down++) {
                    BlockPos p = deck.below(down);
                    if (down > 0 && !level.getBlockState(p).canBeReplaced()) break;
                    level.setBlock(p, post, 2);
                }
                level.setBlock(deck.above(), fence, 2);
                if (end || k == 0) level.setBlock(deck.above(2), Blocks.LANTERN.defaultBlockState(), 2);
            }
        }
    }
}
