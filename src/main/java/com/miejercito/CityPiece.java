package com.miejercito;

import com.miejercito.mundo.*;
import com.miejercito.mundo.terreno.Geography;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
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
        CityPlan.Size size = CityPlan.Size.values()[info.getInt("Size")];
        int r = size.radius + Math.max(size.fields, Walls.MARGIN);
        // La base de la caja es el primer bloque sobre el suelo: asi el terreno se adapta a ella
        return new BoundingBox(c.getX() - r, c.getY() + 1, c.getZ() - r, c.getX() + r, c.getY() + 90, c.getZ() + r);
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

    static BlockState state(String id) {
        return STATES.computeIfAbsent(id, key -> {
            // "bloque de un mod|sustituto vanilla": el primero que exista
            for (String option : key.split("\\|")) {
                BlockState state = parse(option);
                if (state != null) return state;
            }
            return Blocks.AIR.defaultBlockState();
        });
    }

    static BlockState parse(String id) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), id, false).blockState();
        } catch (CommandSyntaxException e) {
            return null;
        }
    }

    static void place(WorldGenLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 2);
        Block block = state.getBlock();
        // Vallas, muros y cristales se unen a sus vecinos al terminar el chunk
        if (block instanceof FenceBlock || block instanceof WallBlock || block instanceof IronBarsBlock
                || connects(state)) {
            level.getChunk(pos).markPosForPostprocessing(pos);
        }
    }

    /** Muebles y ventanas de mods que cambian de forma segun sus vecinos. */
    private static boolean connects(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if (id.startsWith("minecraft:") || id.contains("street_lamp")) return false;
        return state.getProperties().stream().anyMatch(p -> switch (p.getName()) {
            case "north", "shape", "left", "part" -> true;
            default -> false;
        });
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        CityPlan city = plan();
        Palette palette = Palette.ALL[info.getInt("Culture")].local(info.getInt("Place"));
        boolean woven = info.contains("Style");
        if (woven) palette = palette.regional(info.getInt("Culture"), info.getInt("Style"));
        ground(level, box, city, palette);
        // Si la ciudad sigue extramuros, lo de alrededor ya son calles y huertas
        if (!woven) fields(level, box, city, palette);
        Palette colors = palette;
        for (CityPlan.Lot lot : city.lots) {
            int x0 = center.getX() + lot.x(), z0 = center.getZ() + lot.z();
            if (x0 > box.maxX() || z0 > box.maxZ() || x0 + lot.sizeX() <= box.minX()
                    || z0 + lot.sizeZ() <= box.minZ()) continue;
            building(level, box, random, lot, canvases.computeIfAbsent(lot,
                    l -> Architecture.build(l.type(), l.seed(), colors)));
        }
        // La muralla, con sus torres y arqueros, envuelve la ciudad entera
        int o = size.radius + Walls.MARGIN;
        CityPlan.Lot ring = new CityPlan.Lot("walls", -o, -o, 0, info.getLong("Seed"), o * 2 + 1, o * 2 + 1);
        building(level, box, random, ring, canvases.computeIfAbsent(ring,
                l -> Walls.build(size, l.seed(), colors)));
    }

    private void ground(WorldGenLevel level, BoundingBox box, CityPlan city, Palette palette) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int y = center.getY(), r = city.size.radius;
        BlockState dirt = Blocks.DIRT.defaultBlockState();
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
                    // Empedrado irregular
                    case LANE -> state(switch (Math.floorMod(dx * 31 + dz * 17 + dx * dz, 7)) {
                        case 0 -> "cobblestone";
                        case 1 -> "andesite";
                        case 2 -> "gravel";
                        default -> palette.lane();
                    });
                    default -> switch (info.getInt("Place")) {
                        // En el desierto, arena con algun jardin regado
                        case Geography.DESERT -> (garden(dx, dz) ? Blocks.GRASS_BLOCK : Blocks.SAND).defaultBlockState();
                        case Geography.RED -> (garden(dx, dz) ? Blocks.GRASS_BLOCK : Blocks.COARSE_DIRT).defaultBlockState();
                        case Geography.JUNGLE -> (garden(dx, dz) ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState();
                        default -> Blocks.GRASS_BLOCK.defaultBlockState();
                    };
                }, 2);
            }
        }
    }

    private static boolean garden(int dx, int dz) {
        return Math.sin(dx * 0.23 + Math.sin(dz * 0.11) * 2) + Math.sin(dz * 0.19) > 0.7;
    }

    /**
     * Huertas y sembrados en las esquinas, fuera de la muralla. Siguen el relieve (solo donde el
     * terreno queda cerca de la altura de la ciudad), separados por muretes y cipreses.
     */
    private void fields(WorldGenLevel level, BoundingBox box, CityPlan city, Palette palette) {
        int extent = city.size.radius + city.size.fields;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // Con nieve no hay sembrados: bayas y calabazas
        boolean cold = info.getInt("Place") == Geography.SNOW;
        String[] crops = {"wheat[age=7]", "wheat[age=5]", "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]"};
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                int dx = x - center.getX(), dz = z - center.getZ();
                // Los ejes quedan libres para las carreteras
                if (Math.abs(dx) <= 6 || Math.abs(dz) <= 6 || Math.abs(dx) > extent || Math.abs(dz) > extent) continue;
                if (city.shape.distance(dx, dz) < 5) continue;
                int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (Math.abs(y - center.getY()) > 6) continue;
                pos.set(x, y, z);
                BlockState soil = level.getBlockState(pos);
                if (!soil.is(BlockTags.DIRT) && !soil.is(Blocks.SAND)) continue;
                pos.set(x, y + 1, z);
                if (!level.getBlockState(pos).getFluidState().isEmpty()) continue;
                BlockPos ground = new BlockPos(x, y, z), above = ground.above();
                int u = Math.floorMod(dx, 11), v = Math.floorMod(dz, 11);
                int plot = Math.floorDiv(dx, 11) * 7 + Math.floorDiv(dz, 11) * 13;
                if (u == 0 || v == 0) {
                    // Lindes: murete, cipres o paca de heno
                    int mark = Math.floorMod(dx * 13 + dz * 29, 37);
                    if (mark == 0) {
                        for (int up = 1; up <= 6; up++) {
                            level.setBlock(ground.above(up), state("spruce_leaves[persistent=true]"), 2);
                        }
                        level.setBlock(ground.above(1), state("spruce_log"), 2);
                    } else if (mark == 1) {
                        level.setBlock(above, state("hay_block"), 2);
                    } else if (Math.floorMod(plot, 3) == 0) {
                        place(level, above, state(palette.stoneWall()));
                    } else {
                        level.setBlock(ground, Blocks.DIRT_PATH.defaultBlockState(), 2);
                        level.setBlock(above, Blocks.AIR.defaultBlockState(), 2);
                    }
                } else if (Math.floorMod(plot, 9) == 4) {
                    continue;
                } else if (cold) {
                    int kind = Math.floorMod(plot, 3);
                    if (kind == 2 || (u + v) % 2 == 0) continue;
                    level.setBlock(ground, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                    level.setBlock(above, state(kind == 0 ? "sweet_berry_bush[age=2]" : Math.floorMod(u * v, 5) == 0 ? "pumpkin" : "fern"), 2);
                } else {
                    level.setBlock(ground, state("farmland[moisture=7]"), 2);
                    level.setBlock(above, state(crops[Math.floorMod(plot, crops.length)]), 2);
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
            BlockState block = state(CityPlan.turn(entry.getValue(), lot.side()));
            place(level, pos, block);
            // El agua en alto de las fuentes se pone a correr; si no, queda como un bloque suelto
            if (p.y() >= 4 && block.is(Blocks.WATER)) level.scheduleTick(pos, Fluids.WATER, 5);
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
            if (!box.isInside(pos)) continue;
            String role = spawn.role();
            // La corte vive en el palacio nuevo cuando lo hay
            if (info.getBoolean("Courtless") && (role.equals("king") || role.equals("queen") || role.equals("prince"))) role = "noble";
            Population.spawn(level, pos, role, info);
        }
    }
}
