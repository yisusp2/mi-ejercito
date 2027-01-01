package com.miejercito.criatura.dragon;

import com.miejercito.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.Vec3;

/**
 * El nido: un cuenco de barro, raices y roca oscura, con un borde alto de costillas y troncos muertos que se abre por dos lados. Cada chunk
 * pone su parte a partir de la semilla; el que tiene el centro pone ademas al dragon, una sola vez.
 */
public class NestPiece extends StructurePiece {
    private static final int REACH = 17;
    private final BlockPos centre;
    private final long seed;
    private boolean settled;

    NestPiece(BlockPos centre, long seed) {
        super(DragonContent.NEST_PIECE.get(), 0, new BoundingBox(centre.getX() - REACH, centre.getY() - 9, centre.getZ() - REACH, centre.getX() + REACH, centre.getY() + 26, centre.getZ() + REACH));
        this.centre = centre;
        this.seed = seed;
    }

    NestPiece(CompoundTag tag) {
        super(DragonContent.NEST_PIECE.get(), tag);
        centre = NbtUtils.readBlockPos(tag.getCompound("Centre"));
        seed = tag.getLong("Seed");
        settled = tag.getBoolean("Settled");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.put("Centre", NbtUtils.writeBlockPos(centre));
        tag.putLong("Seed", seed);
        tag.putBoolean("Settled", settled);
    }

    /** Ruido suave y repetible. */
    private double noise(double x, double z, int salt) {
        int i = Mth.floor(x), j = Mth.floor(z);
        double u = x - i, v = z - j;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        return Mth.lerp(v, Mth.lerp(u, hash(i, j, salt), hash(i + 1, j, salt)), Mth.lerp(u, hash(i, j + 1, salt), hash(i + 1, j + 1, salt)));
    }

    private double hash(int x, int z, int salt) {
        long h = seed + x * 341873128712L + z * 132897987541L + salt * 42317861L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    /** Donde se abre el borde: la entrada principal y otra por detras. */
    private double gate() { return hash(1, 2, 90) * Math.PI * 2; }

    private double open(double angle) {
        double a = Math.abs(Mth.wrapDegrees((angle - gate()) * Mth.RAD_TO_DEG)), b = Math.abs(Mth.wrapDegrees((angle - gate() - 2.7) * Mth.RAD_TO_DEG));
        return Math.max(Mth.clamp(1.45 - a / 26, 0, 1), Mth.clamp(1.3 - b / 20, 0, 1));
    }

    /** Altura del nido sobre su suelo a esa distancia del centro. */
    private double rise(double r, double angle, int x, int z) {
        double n = noise(x * 0.22, z * 0.22, 1) - 0.5, rim = (3.1 + 2.2 * noise(Math.cos(angle) * 2 + 9, Math.sin(angle) * 2 + 9, 2)) * (1 - open(angle) * 0.92);
        if (r < 6.4) return 0;
        if (r < 10) return rim * Mth.smoothstep((r - 6.4) / 3.6) + n * 1.2 * Math.min(1, r - 6.4);
        return rim * (1 - Mth.smoothstep((r - 10) / 5.5)) + n * 1.4;
    }

    private BlockState skin(int x, int z, double r, double up, boolean top) {
        double k = noise(x * 0.35, z * 0.35, 3), q = hash(x, z, 4);
        if (r < 2.3) return q < 0.5 ? Blocks.MUD.defaultBlockState() : q < 0.8 ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState();
        if (r < 6.8) {
            if (q < 0.05) return Blocks.SOUL_SOIL.defaultBlockState();
            return k < 0.36 ? Blocks.MUD.defaultBlockState() : k < 0.52 ? Blocks.PACKED_MUD.defaultBlockState() : k < 0.66 ? Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState() : q < 0.6 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.ROOTED_DIRT.defaultBlockState();
        }
        if (r < 12.5) {
            if (q < 0.03) return Blocks.CRYING_OBSIDIAN.defaultBlockState();
            if (k < 0.30) return Blocks.DEEPSLATE.defaultBlockState();
            if (k < 0.48) return q < 0.5 ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
            if (k < 0.60) return q < 0.6 ? Blocks.TUFF.defaultBlockState() : Blocks.SMOOTH_BASALT.defaultBlockState();
            if (k < 0.74) return Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState();
            return top && q < 0.6 ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState();
        }
        return k < 0.45 ? Blocks.MUD.defaultBlockState() : q < 0.25 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : q < 0.5 ? Blocks.PODZOL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int y0 = centre.getY();
        for (int x = Math.max(box.minX(), centre.getX() - REACH); x <= Math.min(box.maxX(), centre.getX() + REACH); x++) {
            for (int z = Math.max(box.minZ(), centre.getZ() - REACH); z <= Math.min(box.maxZ(), centre.getZ() + REACH); z++) {
                int dx = x - centre.getX(), dz = z - centre.getZ();
                double r = Math.sqrt(dx * dx + dz * dz), angle = Math.atan2(dz, dx);
                if (r > REACH) continue;
                clear(level, at, x, z, r, y0);
                double edge = 14.6 + (noise(x * 0.3, z * 0.3, 7) - 0.5) * 3;
                if (r > edge) continue;
                int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                int top = y0 - 1 + (int) Math.round(rise(r, angle, x, z));
                if (r > 11.5) top = (int) Math.round(Mth.lerp(Mth.clamp((r - 11.5) / 3.2, 0, 1), top, Math.max(floor, y0 - 3)));
                // Si el terreno asoma por dentro del cuenco, se rebaja; por fuera se respeta
                if (r < 11 && floor > top) for (int y = floor; y > top; y--) level.setBlock(at.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                else if (floor > top) continue;
                int from = Math.max(Math.min(floor, top) - 1, y0 - 9);
                for (int y = from; y <= top; y++) {
                    boolean skin = y > top - 2;
                    level.setBlock(at.set(x, y, z), skin ? skin(x, z, r, y - y0, y == top) : y < y0 - 3 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState(), 2);
                }
                litter(level, at, x, top + 1, z, r, angle);
            }
        }
        prune(level, at, box, y0);
        ribs(level, box, y0);
        if (!settled && box.isInside(centre) && box.isInside(centre.atY(box.minY()))) {
            settled = true;
            settle(level);
        }
    }

    /** Quita los arboles (y el agua que quede por encima) para que pueda entrar y salir volando. */
    private void clear(WorldGenLevel level, BlockPos.MutableBlockPos at, int x, int z, double r, int y0) {
        double high = r < 13 ? 26 : 26 - (r - 13) * 4;
        int top = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), y0 + (int) high);
        for (int y = top; y >= y0 - 2; y--) {
            BlockState s = level.getBlockState(at.set(x, y, z));
            if (s.isAir()) continue;
            boolean tree = s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES) || s.getBlock() instanceof VineBlock || s.canBeReplaced() && s.getFluidState().isEmpty() || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.MANGROVE_PROPAGULE)
                    || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.LILY_PAD) || s.is(Blocks.BEE_NEST) || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.MUSHROOM_STEM) || s.is(net.minecraft.tags.BlockTags.FLOWERS);
            if (tree && (r < 14.5 || y > y0 + 3)) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    /** La copa de un arbol del chunk de al lado, que ya estaba y se ha quedado sin tronco, puede asomar sobre el nido: se recorta. */
    private void prune(WorldGenLevel level, BlockPos.MutableBlockPos at, BoundingBox box, int y0) {
        for (int x = Math.max(box.minX() - 5, centre.getX() - REACH); x <= Math.min(box.maxX() + 5, centre.getX() + REACH); x++) {
            for (int z = Math.max(box.minZ() - 5, centre.getZ() - REACH); z <= Math.min(box.maxZ() + 5, centre.getZ() + REACH); z++) {
                if (x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ() || !level.hasChunk(x >> 4, z >> 4)) continue;
                int dx = x - centre.getX(), dz = z - centre.getZ();
                if (dx * dx + dz * dz > 14.5 * 14.5) continue;
                for (int y = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), y0 + 26); y >= y0; y--) {
                    BlockState s = level.getBlockState(at.set(x, y, z));
                    if (s.is(net.minecraft.tags.BlockTags.LEAVES) || s.getBlock() instanceof VineBlock && !s.canSurvive(level, at)) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    /** Lo que hay por el suelo: huesos, setas, zarzas secas, brotes de amatista entre las piedras. */
    private void litter(WorldGenLevel level, BlockPos.MutableBlockPos at, int x, int y, int z, double r, double angle) {
        double q = hash(x, z, 11);
        at.set(x, y, z);
        if (r < 2.6) return;
        if (!level.getBlockState(at).canBeReplaced() || !level.getFluidState(at).isEmpty()) return;
        BlockState below = level.getBlockState(at.below());
        if (r < 6.5) {
            if (q < 0.030) level.setBlock(at, Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, q < 0.015 ? Direction.Axis.X : Direction.Axis.Z), 2);
            else if (q < 0.10) level.setBlock(at, Blocks.MOSS_CARPET.defaultBlockState(), 2);
            return;
        }
        if (r < 13) {
            if (q < 0.035 && below.isFaceSturdy(level, at.below(), Direction.UP)) level.setBlock(at, Blocks.MEDIUM_AMETHYST_BUD.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.UP), 2);
            else if (q < 0.085) level.setBlock(at, Blocks.MOSS_CARPET.defaultBlockState(), 2);
            else if (q < 0.115) level.setBlock(at, Blocks.COBWEB.defaultBlockState(), 2);
            else if (q < 0.135 && below.isFaceSturdy(level, at.below(), Direction.UP)) level.setBlock(at, Blocks.SKELETON_SKULL.defaultBlockState().setValue(net.minecraft.world.level.block.SkullBlock.ROTATION, (int) (hash(x, z, 12) * 15)), 2);
            return;
        }
        if (q < 0.06 && below.is(net.minecraft.tags.BlockTags.DIRT)) level.setBlock(at, Blocks.DEAD_BUSH.defaultBlockState(), 2);
        else if (q < 0.12) level.setBlock(at, Blocks.BROWN_MUSHROOM.defaultBlockState(), 2);
    }

    /** Costillas de titan y troncos secos clavados en el borde, inclinados hacia fuera para no estorbar el vuelo. */
    private void ribs(WorldGenLevel level, BoundingBox box, int y0) {
        for (int i = 0; i < 15; i++) {
            double a = i / 15.0 * Math.PI * 2 + (hash(i, 0, 21) - 0.5) * 0.3, wide = open(a);
            if (wide > 0.35) continue;
            boolean bone = hash(i, 1, 21) < 0.34;
            double r = 9.2 + hash(i, 2, 21) * 1.6, base = y0 - 2 + rise(r, a, centre.getX() + (int) (Math.cos(a) * r), centre.getZ() + (int) (Math.sin(a) * r)), tall = (bone ? 7.5 : 5.5) + hash(i, 3, 21) * 4, lean = bone ? 4.5 : 2.5 + hash(i, 4, 21) * 3, twist = (hash(i, 5, 21) - 0.5) * 1.2;
            int steps = (int) (tall * 2.4);
            for (int s = 0; s <= steps; s++) {
                double t = s / (double) steps, out = r + (bone ? lean * Math.sin(t * Math.PI * 0.78) : lean * t), b = a + twist * t * 0.25, y = base + tall * (bone ? Math.sin(t * Math.PI * 0.5) : t);
                double px = centre.getX() + 0.5 + Math.cos(b) * out, pz = centre.getZ() + 0.5 + Math.sin(b) * out, thick = bone ? 1.0 - t * 0.75 : 0.75 - t * 0.55;
                for (int ox = -1; ox <= 1; ox++) for (int oy = -1; oy <= 1; oy++) for (int oz = -1; oz <= 1; oz++) {
                    BlockPos p = BlockPos.containing(px + ox * 0.5, y + oy * 0.5, pz + oz * 0.5);
                    if (!box.isInside(p) || Vec3.atCenterOf(p).distanceToSqr(px, y, pz) > thick * thick + 0.25) continue;
                    Direction.Axis axis = t < 0.7 && bone || !bone && lean < tall ? Direction.Axis.Y : Math.abs(Math.cos(a)) > 0.7 ? Direction.Axis.X : Direction.Axis.Z;
                    level.setBlock(p, bone ? hash(p.getX() + p.getY() * 7, p.getZ(), 22) < 0.78 ? ModBlocks.FOSSIL_BONE.get().defaultBlockState() : ModBlocks.ANCESTRAL_BONE.get().defaultBlockState()
                            : (i % 3 == 0 ? Blocks.STRIPPED_DARK_OAK_WOOD : i % 3 == 1 ? Blocks.DARK_OAK_LOG : Blocks.MANGROVE_LOG).defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis), 2);
                }
                // Lianas que cuelgan de los troncos
                if (!bone && s % 3 == 1 && t > 0.4) {
                    Direction d = Direction.Plane.HORIZONTAL.stream().toList().get((int) (hash(i, s, 23) * 3.99));
                    BlockPos p = BlockPos.containing(px, y, pz).relative(d);
                    for (int n = 0; n < 1 + hash(i, s, 24) * 4; n++) {
                        BlockPos v = p.below(n);
                        if (!box.isInside(v) || !level.isEmptyBlock(v) || n == 0 && !level.getBlockState(v.relative(d.getOpposite())).isFaceSturdy(level, v.relative(d.getOpposite()), d)) break;
                        level.setBlock(v, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(d.getOpposite()), true), 2);
                    }
                }
            }
        }
    }

    /** Un adulto, macho o hembra a suertes. Y, aparte y muy de vez en cuando, un huevo si es hembra. */
    private void settle(WorldGenLevel level) {
        DragonSombrio d = DragonContent.DRAGON.get().create(level.getLevel());
        if (d == null) return;
        boolean female = hash(3, 3, 31) < DragonConfig.get(DragonConfig.FEMALES);
        double a = gate() + Math.PI * 0.8;
        d.setAge(Stage.ADULT, 1);
        d.setFemale(female);
        d.moveTo(centre.getX() + 0.5 + Math.cos(a) * 3.2, centre.getY() + 0.1, centre.getZ() + 0.5 + Math.sin(a) * 3.2, (float) (gate() * Mth.RAD_TO_DEG) - 90, 0);
        d.settle(centre, true);
        d.finalizeSpawn(level, level.getCurrentDifficultyAt(centre), MobSpawnType.STRUCTURE, null, null);
        level.addFreshEntityWithPassengers(d);
        if (female && hash(4, 4, 31) < DragonConfig.get(DragonConfig.EGG_IN_NEST)) {
            level.setBlock(centre, DragonContent.EGG.get().defaultBlockState(), 2);
            if (level.getBlockEntity(centre) instanceof ShadowEgg egg) {
                egg.laidBy(d.getUUID(), null, (float) hash(5, 5, 31));
                egg.setProgress(hash(6, 6, 31) * 0.5);
            }
        }
    }
}
