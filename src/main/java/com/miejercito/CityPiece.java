package com.miejercito;

import com.miejercito.mundo.*;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Una ciudad entera. Cada chunk coloca su parte, recalculando el trazado desde la semilla. */
public class CityPiece extends StructurePiece {
    private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();

    private final CompoundTag info;
    private final BlockPos center;
    private final CityPlan.Size size;
    private volatile CityPlan plan;
    private final Map<CityPlan.Lot, Canvas> canvases = new ConcurrentHashMap<>();

    CityPiece(CompoundTag info) {
        super(ModWorld.CITY.get(), 0, box(info));
        this.info = info;
        this.center = BlockPos.of(info.getLong("Center"));
        this.size = CityPlan.Size.values()[info.getInt("Size")];
    }

    private static BoundingBox box(CompoundTag info) {
        if (info.contains("BB")) {
            int[] b = info.getIntArray("BB");
            return new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]);
        }
        BlockPos c = BlockPos.of(info.getLong("Center"));
        int r = CityPlan.Size.values()[info.getInt("Size")].radius + 2;
        // La base de la caja es el primer bloque sobre el suelo: asi el terreno se adapta a ella
        return new BoundingBox(c.getX() - r, c.getY() + 1, c.getZ() - r, c.getX() + r, c.getY() + 60, c.getZ() + r);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.merge(info);
    }

    private CityPlan plan() {
        CityPlan result = plan;
        if (result == null) {
            synchronized (this) {
                if (plan == null) plan = new CityPlan(size, info.getLong("Seed"));
                result = plan;
            }
        }
        return result;
    }

    private static BlockState state(String id) {
        return STATES.computeIfAbsent(id, key -> {
            try {
                return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), key, false).blockState();
            } catch (CommandSyntaxException e) {
                return Blocks.AIR.defaultBlockState();
            }
        });
    }

    private static void place(WorldGenLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 2);
        Block block = state.getBlock();
        // Vallas, muros y cristales se unen a sus vecinos al terminar el chunk
        if (block instanceof FenceBlock || block instanceof WallBlock || block instanceof IronBarsBlock) {
            level.getChunk(pos).markPosForPostprocessing(pos);
        }
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        CityPlan city = plan();
        Palette palette = Palette.ALL[info.getInt("Culture")];
        ground(level, box, city, palette);
        for (CityPlan.Lot lot : city.lots) {
            int x0 = center.getX() + lot.x(), z0 = center.getZ() + lot.z();
            if (x0 > box.maxX() || z0 > box.maxZ() || x0 + lot.sizeX() <= box.minX()
                    || z0 + lot.sizeZ() <= box.minZ()) continue;
            building(level, box, random, lot, canvases.computeIfAbsent(lot,
                    l -> Architecture.build(l.type(), l.seed(), palette)));
        }
    }

    private void ground(WorldGenLevel level, BoundingBox box, CityPlan city, Palette palette) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int y = center.getY(), r = city.size.radius;
        BlockState wall = state(palette.stone()), dirt = Blocks.DIRT.defaultBlockState();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                int dx = x - center.getX(), dz = z - center.getZ();
                CityPlan.Ground ground = city.ground(dx, dz);
                if (ground == CityPlan.Ground.OUTSIDE) continue;
                // Cimientos hasta tocar tierra firme
                for (int depth = 1; depth <= 24; depth++) {
                    pos.set(x, y - depth, z);
                    BlockState below = level.getBlockState(pos);
                    if (!below.canBeReplaced() && below.getFluidState().isEmpty()) break;
                    level.setBlock(pos, dirt, 2);
                }
                for (int up = 1; up <= 45; up++) {
                    pos.set(x, y + up, z);
                    if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                pos.set(x, y, z);
                level.setBlock(pos, switch (ground) {
                    case PLAZA -> state(palette.plaza());
                    case AVENUE, GATE, WALL -> state(palette.stone());
                    case LANE -> state(palette.lane());
                    default -> Blocks.GRASS_BLOCK.defaultBlockState();
                }, 2);
                int edge = Math.max(Math.abs(dx), Math.abs(dz));
                if (ground == CityPlan.Ground.WALL) {
                    for (int up = 1; up <= 6; up++) place(level, pos.set(x, y + up, z).immutable(), wall);
                    // Almenas en la cara exterior y faroles de vez en cuando
                    if (edge == r + 1 && (dx + dz & 1) == 0) place(level, new BlockPos(x, y + 7, z), wall);
                    if (edge == r && (dx + dz) % 12 == 0) {
                        place(level, new BlockPos(x, y + 7, z), Blocks.LANTERN.defaultBlockState());
                    }
                } else if (ground == CityPlan.Ground.GATE) {
                    // Arco sobre cada puerta
                    for (int up = 5; up <= 6; up++) place(level, new BlockPos(x, y + up, z), wall);
                    if (edge == r + 1) place(level, new BlockPos(x, y + 7, z), wall);
                }
            }
        }
    }

    private void building(WorldGenLevel level, BoundingBox box, RandomSource random, CityPlan.Lot lot, Canvas canvas) {
        for (Map.Entry<Canvas.Pos, String> entry : canvas.blocks.entrySet()) {
            Canvas.Pos p = entry.getKey();
            int[] at = CityPlan.turn(lot, p.x(), p.z());
            BlockPos pos = new BlockPos(center.getX() + at[0], center.getY() + p.y(), center.getZ() + at[1]);
            if (!box.isInside(pos)) continue;
            place(level, pos, state(CityPlan.turn(entry.getValue(), lot.side())));
            String loot = canvas.loot.get(p);
            if (loot != null) {
                RandomizableContainerBlockEntity.setLootTable(level, random, pos,
                        new ResourceLocation(MiEjercito.ID, "chests/" + loot));
            }
        }
        for (Canvas.Spawn spawn : canvas.spawns) {
            int[] at = CityPlan.turn(lot, spawn.pos().x(), spawn.pos().z());
            BlockPos pos = new BlockPos(center.getX() + at[0], center.getY() + spawn.pos().y(),
                    center.getZ() + at[1]);
            if (box.isInside(pos)) Population.spawn(level, pos, spawn.role(), info);
        }
    }
}
