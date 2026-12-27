package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.*;

/**
 * Planos de los edificios, comunes a cliente (vista previa) y servidor (obra).
 * Sin girar, la fachada mira al norte. y=0 es el primer bloque sobre el suelo.
 */
public final class Blueprints {
    private Blueprints() {}

    public record Piece(BlockPos offset, BlockState state) {}

    /** Piezas en orden de obra y tamano de la planta. */
    public record Layout(List<Piece> pieces, int width, int depth, int height) {}

    private static final Map<String, Layout> CACHE = new HashMap<>();

    /** Giro con el que la fachada mira hacia quien tiene esa orientacion. */
    public static Rotation facing(Direction look) {
        return switch (look) {
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    public static synchronized Layout get(Building building, Rotation rotation) {
        return CACHE.computeIfAbsent(building.name() + rotation.name(), key -> rotate(design(building), rotation));
    }

    /** Esquina de la planta para que el edificio quede centrado sobre ese punto. */
    public static BlockPos originFor(BlockPos floor, Layout layout) {
        return floor.offset(-layout.width() / 2, 0, -layout.depth() / 2);
    }

    /** Bloques que se pueden quitar para allanar: solo tierra, arena y hojas. */
    public static boolean clearable(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.LEAVES);
    }

    public static boolean natural(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(Blocks.GRAVEL);
    }

    /** Cuantas piezas no se podran colocar porque hay algo que no se debe tocar. */
    public static int blocked(BlockGetter level, BlockPos origin, Layout layout) {
        int blocked = 0;
        for (Piece piece : layout.pieces()) {
            BlockState there = level.getBlockState(origin.offset(piece.offset()));
            if (there.canBeReplaced() || there.is(piece.state().getBlock()) || clearable(there)
                    || piece.offset().getY() < 0 && natural(there)) continue;
            blocked++;
        }
        return blocked;
    }

    private static Layout rotate(Plan plan, Rotation rotation) {
        int minX = 0, minZ = 0, maxX = 0, maxZ = 0, maxY = 0;
        for (BlockPos p : plan.blocks.keySet()) {
            minX = Math.min(minX, p.getX());
            maxX = Math.max(maxX, p.getX());
            minZ = Math.min(minZ, p.getZ());
            maxZ = Math.max(maxZ, p.getZ());
            maxY = Math.max(maxY, p.getY());
        }
        int width = maxX - minX + 1, depth = maxZ - minZ + 1;
        boolean sideways = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        List<Piece> pieces = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockState> entry : plan.blocks.entrySet()) {
            int x = entry.getKey().getX() - minX, y = entry.getKey().getY(), z = entry.getKey().getZ() - minZ;
            BlockPos pos = switch (rotation) {
                case CLOCKWISE_90 -> new BlockPos(depth - 1 - z, y, x);
                case CLOCKWISE_180 -> new BlockPos(width - 1 - x, y, depth - 1 - z);
                case COUNTERCLOCKWISE_90 -> new BlockPos(z, y, width - 1 - x);
                default -> new BlockPos(x, y, z);
            };
            pieces.add(new Piece(pos, entry.getValue().rotate(rotation)));
        }
        // De abajo arriba; en cada altura primero los bloques macizos y despues lo que se apoya en ellos
        pieces.sort(Comparator.<Piece>comparingInt(p -> p.offset().getY())
                .thenComparingInt(p -> p.state().canOcclude() ? 0 : 1)
                .thenComparingInt(p -> p.offset().getZ()).thenComparingInt(p -> p.offset().getX()));
        return new Layout(List.copyOf(pieces), sideways ? depth : width, sideways ? width : depth, maxY + 1);
    }

    // ---------- Herramientas de dibujo ----------

    /** Materiales de una construccion. */
    private record Style(Block wall, Block frame, Block floor, Block stairs, Block ridge) {}

    private static final Style OAK = new Style(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.SPRUCE_PLANKS,
            Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_PLANKS);
    private static final Style PLASTER = new Style(Blocks.WHITE_TERRACOTTA, Blocks.STRIPPED_SPRUCE_LOG,
            Blocks.OAK_PLANKS, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS);
    private static final Style BRICK = new Style(Blocks.BRICKS, Blocks.STRIPPED_OAK_LOG, Blocks.SPRUCE_PLANKS,
            Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICKS);
    private static final Style STONE = new Style(Blocks.STONE_BRICKS, Blocks.SPRUCE_LOG, Blocks.OAK_PLANKS,
            Blocks.BRICK_STAIRS, Blocks.BRICKS);
    private static final Style RUSTIC = new Style(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.OAK_PLANKS,
            Blocks.COBBLESTONE_STAIRS, Blocks.MOSSY_COBBLESTONE);

    private static final class Plan {
        final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();

        void put(int x, int y, int z, BlockState state) { blocks.put(new BlockPos(x, y, z), state); }

        void put(int x, int y, int z, Block block) { put(x, y, z, block.defaultBlockState()); }

        void remove(int x, int y, int z) { blocks.remove(new BlockPos(x, y, z)); }

        void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
            for (int y = y1; y <= y2; y++) {
                for (int x = x1; x <= x2; x++) {
                    for (int z = z1; z <= z2; z++) put(x, y, z, block);
                }
            }
        }

        void ring(int x1, int y, int z1, int x2, int z2, Block block) {
            fill(x1, y, z1, x2, y, z1, block);
            fill(x1, y, z2, x2, y, z2, block);
            fill(x1, y, z1, x1, y, z2, block);
            fill(x2, y, z1, x2, y, z2, block);
        }

        /** Suelo, rellenando los desniveles por debajo. */
        void floor(int x1, int z1, int x2, int z2, Block block) {
            fill(x1, -3, z1, x2, -2, z2, Blocks.COBBLESTONE);
            fill(x1, -1, z1, x2, -1, z2, block);
        }

        void stair(int x, int y, int z, Block stairs, Direction high) {
            put(x, y, z, stairs.defaultBlockState().setValue(StairBlock.FACING, high));
        }

        void door(int x, int y, int z, Direction direction) {
            BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, direction);
            put(x, y, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            put(x, y + 1, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }

        /** Cama con la cabecera hacia el sur. */
        void bed(int x, int y, int z, Block block) {
            BlockState bed = block.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
            put(x, y, z, bed.setValue(BedBlock.PART, BedPart.FOOT));
            put(x, y, z + 1, bed.setValue(BedBlock.PART, BedPart.HEAD));
        }

        void table(int x, int y, int z) {
            put(x, y, z, Blocks.OAK_FENCE);
            put(x, y + 1, z, Blocks.OAK_PRESSURE_PLATE);
        }

        void lamp(int x, int z) {
            put(x, -1, z, Blocks.COBBLESTONE);
            put(x, 0, z, Blocks.COBBLESTONE_WALL);
            put(x, 1, z, Blocks.OAK_FENCE);
            put(x, 2, z, Blocks.LANTERN);
        }

        void leaves(int x, int y, int z) {
            put(x, y, z, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        }

        /** Paredes con zocalo, postes, ventanas y una viga arriba. */
        void walls(int x1, int z1, int x2, int z2, int base, int height, Style style) {
            for (int y = base; y < base + height; y++) {
                for (int x = x1; x <= x2; x++) {
                    for (int z = z1; z <= z2; z++) {
                        boolean alongX = z == z1 || z == z2, alongZ = x == x1 || x == x2;
                        if (!alongX && !alongZ) continue;
                        int step = alongX ? x - x1 : z - z1, length = alongX ? x2 - x1 : z2 - z1;
                        Block block = style.wall();
                        if (alongX && alongZ || step % 4 == 0 && step != 0 && length - step > 1) block = style.frame();
                        else if (y == base + height - 1) block = style.frame();
                        else if (y == base && base == 0) block = Blocks.COBBLESTONE;
                        else if (y == base + 1 && step % 4 == 2) block = Blocks.GLASS_PANE;
                        put(x, y, z, block);
                    }
                }
            }
        }

        /** Tejado a dos aguas con alero; la cumbrera va de este a oeste. */
        void roof(int x1, int z1, int x2, int z2, int y, Style style) {
            int north = z1 - 1, south = z2 + 1, level = y;
            while (north < south) {
                for (int x = x1 - 1; x <= x2 + 1; x++) {
                    stair(x, level, north, style.stairs(), Direction.SOUTH);
                    stair(x, level, south, style.stairs(), Direction.NORTH);
                }
                for (int z = north + 1; z < south; z++) {
                    put(x1, level, z, style.wall());
                    put(x2, level, z, style.wall());
                }
                north++;
                south--;
                level++;
            }
            if (north == south) fill(x1 - 1, level, north, x2 + 1, level, north, style.ridge());
        }

        /** Casa cerrada: suelo, paredes, puerta al norte, tejado y faroles. Interior de x1+1 a x2-1. */
        void house(int w, int d, int height, Style style) {
            floor(1, 1, w, d, style.floor());
            walls(1, 1, w, d, 0, height, style);
            int door = (w + 1) / 2;
            door(door, 0, 1, Direction.SOUTH);
            put(door, -1, 0, Blocks.COBBLESTONE);
            roof(1, 1, w, d, height, style);
            put(2, 0, d - 1, Blocks.LANTERN);
            put(w - 1, 0, 2, Blocks.LANTERN);
        }

        /** Cobertizo abierto con tejado, para trabajar al aire libre. */
        void shed(int w, int d, Block ground, Style style) {
            floor(1, 1, w, d, ground);
            for (int x : new int[] {1, w}) {
                for (int z : new int[] {1, d}) fill(x, 0, z, x, 2, z, style.frame());
            }
            fill(2, 0, d, w - 1, 0, d, Blocks.COBBLESTONE);
            fill(2, 1, d, w - 1, 1, d, Blocks.OAK_FENCE);
            put(1, 2, 2, Blocks.LANTERN);
            fill(1, 2, 2, 1, 2, 2, Blocks.OAK_FENCE);
            roof(1, 1, w, d, 3, style);
        }

        void chimney(int x, int z, int top) {
            fill(x, 0, z, x, top, z, Blocks.BRICKS);
            put(x, top + 1, z, Blocks.CAMPFIRE);
        }

        /** Torre redondeada de piedra con almenas. */
        void turret(int x1, int z1, int size, int height) {
            int x2 = x1 + size - 1, z2 = z1 + size - 1;
            floor(x1, z1, x2, z2, Blocks.STONE_BRICKS);
            for (int y = 0; y < height; y++) ring(x1, y, z1, x2, z2, y % 5 == 4 ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS);
            fill(x1, height, z1, x2, height, z2, Blocks.STONE_BRICKS);
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
                    if (edge && (x + z - x1 - z1) % 2 == 0) put(x, height + 1, z, Blocks.STONE_BRICK_WALL);
                }
            }
        }

        /** Lienzo de muralla de dos bloques de grosor. */
        void rampart(int x1, int x2) {
            floor(x1, 0, x2, 1, Blocks.STONE_BRICKS);
            fill(x1, 0, 0, x2, 3, 1, Blocks.STONE_BRICKS);
            for (int x = x1; x <= x2; x++) {
                put(x, 0, 0, Blocks.COBBLESTONE);
                if (x % 2 == 0) put(x, 4, 0, Blocks.STONE_BRICKS);
                put(x, 4, 1, Blocks.STONE_BRICK_WALL);
            }
        }
    }

    private static Plan design(Building building) {
        Plan p = new Plan();
        switch (building) {
            case CABIN -> {
                p.house(5, 5, 3, RUSTIC);
                p.bed(2, 0, 3, Blocks.BROWN_BED);
                p.put(4, 0, 4, Blocks.CHEST);
            }
            case HOUSE -> {
                p.house(7, 7, 4, PLASTER);
                p.bed(2, 0, 5, Blocks.RED_BED);
                p.bed(6, 0, 5, Blocks.BLUE_BED);
                p.table(4, 0, 4);
                p.stair(3, 0, 4, Blocks.OAK_STAIRS, Direction.WEST);
                p.stair(5, 0, 4, Blocks.OAK_STAIRS, Direction.EAST);
                p.put(4, 0, 6, Blocks.CHEST);
                p.chimney(6, 7, 9);
            }
            case BIG_HOUSE -> {
                p.house(9, 7, 8, PLASTER);
                p.fill(2, 3, 2, 8, 3, 6, Blocks.SPRUCE_PLANKS);
                p.ring(1, 3, 1, 9, 7, Blocks.STRIPPED_SPRUCE_LOG);
                // Escalera de mano junto a la pared este
                for (int y = 0; y <= 3; y++) {
                    p.put(8, y, 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
                }
                p.bed(2, 4, 4, Blocks.RED_BED);
                p.bed(4, 4, 4, Blocks.GREEN_BED);
                p.bed(6, 4, 4, Blocks.BLUE_BED);
                p.bed(2, 0, 5, Blocks.YELLOW_BED);
                p.put(7, 4, 6, Blocks.CHEST);
                p.put(3, 4, 6, Blocks.LANTERN);
                p.table(5, 0, 4);
                p.stair(4, 0, 4, Blocks.OAK_STAIRS, Direction.WEST);
                p.stair(6, 0, 4, Blocks.OAK_STAIRS, Direction.EAST);
                p.put(6, 0, 6, Blocks.CRAFTING_TABLE);
                p.put(7, 0, 6, Blocks.FURNACE);
            }
            case MANOR -> {
                p.house(11, 9, 8, BRICK);
                p.fill(2, 3, 2, 10, 3, 8, Blocks.DARK_OAK_PLANKS);
                p.ring(1, 3, 1, 11, 9, Blocks.STRIPPED_OAK_LOG);
                for (int y = 0; y <= 3; y++) {
                    p.put(10, y, 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
                }
                for (int x = 2; x <= 9; x += 3) p.bed(x, 4, 6, Blocks.PURPLE_BED);
                p.bed(2, 4, 2, Blocks.PURPLE_BED);
                p.bed(4, 4, 2, Blocks.PURPLE_BED);
                p.fill(5, 0, 2, 7, 0, 6, Blocks.RED_CARPET);
                p.table(3, 0, 5);
                p.table(3, 0, 6);
                p.stair(2, 0, 5, Blocks.DARK_OAK_STAIRS, Direction.WEST);
                p.stair(2, 0, 6, Blocks.DARK_OAK_STAIRS, Direction.WEST);
                p.fill(8, 0, 8, 10, 1, 8, Blocks.BOOKSHELF);
                p.chimney(3, 9, 13);
                p.chimney(9, 9, 13);
                for (int x = 4; x <= 8; x += 4) p.fill(x, 0, 0, x, 2, 0, Blocks.STONE_BRICK_WALL);
                for (int x = 4; x <= 8; x += 4) p.put(x, 3, 0, Blocks.LANTERN);
            }
            case FARM -> {
                p.fill(0, -2, 0, 8, -2, 8, Blocks.DIRT);
                p.fill(0, -1, 0, 8, -1, 8, Blocks.COARSE_DIRT);
                for (int x = 1; x <= 7; x++) {
                    for (int z = 1; z <= 7; z++) {
                        if (x == 4) {
                            p.put(x, -1, z, Blocks.WATER);
                        } else {
                            p.put(x, -1, z, Blocks.FARMLAND);
                            p.put(x, 0, z, x < 4 ? Blocks.WHEAT : Blocks.CARROTS);
                        }
                    }
                }
                p.ring(0, 0, 0, 8, 8, Blocks.OAK_FENCE);
                p.put(4, 0, 0, Blocks.OAK_FENCE_GATE);
                p.put(4, 0, 8, Blocks.COMPOSTER);
                for (int x : new int[] {0, 8}) {
                    for (int z : new int[] {0, 8}) p.put(x, 1, z, Blocks.LANTERN);
                }
            }
            case MILL -> {
                p.floor(2, 2, 8, 8, Blocks.COBBLESTONE);
                for (int y = 0; y <= 9; y++) p.ring(3, y, 3, 7, 7, y < 4 ? Blocks.STONE_BRICKS : Blocks.OAK_PLANKS);
                for (int x : new int[] {3, 7}) {
                    for (int z : new int[] {3, 7}) p.fill(x, 0, z, x, 9, z, Blocks.SPRUCE_LOG);
                }
                p.door(5, 0, 3, Direction.SOUTH);
                p.put(5, 6, 7, Blocks.GLASS_PANE);
                p.roof(3, 3, 7, 7, 10, RUSTIC);
                p.put(5, 7, 2, Blocks.SPRUCE_LOG);
                // Aspas en cruz delante de la fachada
                for (int i = 1; i <= 4; i++) {
                    p.put(5 + i, 7 + i, 1, Blocks.WHITE_WOOL);
                    p.put(5 - i, 7 + i, 1, Blocks.WHITE_WOOL);
                    p.put(5 + i, 7 - i, 1, Blocks.WHITE_WOOL);
                    p.put(5 - i, 7 - i, 1, Blocks.WHITE_WOOL);
                }
                p.put(5, 7, 1, Blocks.STRIPPED_SPRUCE_LOG);
                p.fill(4, 0, 6, 6, 1, 6, Blocks.HAY_BLOCK);
                p.put(4, 0, 4, Blocks.LANTERN);
            }
            case SAWMILL -> {
                p.shed(7, 7, Blocks.COARSE_DIRT, OAK);
                p.fill(2, 0, 5, 6, 0, 6, Blocks.OAK_LOG);
                p.fill(3, 1, 6, 5, 1, 6, Blocks.OAK_LOG);
                p.put(2, 0, 3, Blocks.CRAFTING_TABLE);
                p.put(6, 0, 3, Blocks.STONECUTTER);
            }
            case QUARRY -> {
                p.shed(7, 7, Blocks.STONE, RUSTIC);
                p.put(4, 0, 6, Blocks.STONECUTTER);
                p.fill(2, 0, 5, 2, 1, 6, Blocks.COBBLESTONE);
                p.put(6, 0, 6, Blocks.BARREL);
                p.put(6, 0, 5, Blocks.ANDESITE);
                p.put(6, 1, 6, Blocks.LANTERN);
            }
            case FOUNDRY -> {
                p.shed(7, 7, Blocks.COBBLESTONE, STONE);
                p.put(3, 0, 6, Blocks.BLAST_FURNACE);
                p.put(5, 0, 6, Blocks.FURNACE);
                p.chimney(4, 6, 7);
                p.put(2, 0, 3, Blocks.CAULDRON);
            }
            case FORGE -> {
                p.shed(7, 7, Blocks.STONE_BRICKS, OAK);
                p.put(3, 0, 5, Blocks.ANVIL);
                p.put(5, 0, 6, Blocks.SMITHING_TABLE);
                p.put(2, 0, 3, Blocks.GRINDSTONE);
                p.put(2, 0, 6, Blocks.BLAST_FURNACE);
                p.put(6, 0, 3, Blocks.CAULDRON);
                p.fill(6, 0, 5, 6, 1, 5, Blocks.OAK_FENCE);
            }
            case FISHERY -> {
                p.shed(7, 5, Blocks.SPRUCE_PLANKS, PLASTER);
                p.put(2, 0, 4, Blocks.BARREL);
                p.put(3, 0, 4, Blocks.BARREL);
                p.put(6, 0, 4, Blocks.CAULDRON);
                p.floor(1, 7, 7, 9, Blocks.COBBLESTONE);
                p.fill(2, -1, 7, 6, -1, 8, Blocks.WATER);
            }
            case PASTURE -> {
                p.floor(0, 0, 8, 8, Blocks.GRASS_BLOCK);
                p.ring(0, 0, 0, 8, 8, Blocks.OAK_FENCE);
                p.put(4, 0, 0, Blocks.OAK_FENCE_GATE);
                for (int x : new int[] {5, 8}) p.fill(x, 0, 5, x, 2, 5, Blocks.OAK_FENCE);
                for (int x : new int[] {5, 8}) p.fill(x, 0, 8, x, 2, 8, Blocks.OAK_FENCE);
                p.fill(5, 3, 5, 8, 3, 8, Blocks.SPRUCE_SLAB);
                p.put(7, 0, 7, Blocks.HAY_BLOCK);
                p.put(6, 0, 7, Blocks.HAY_BLOCK);
                p.put(1, -1, 7, Blocks.WATER);
            }
            case SMOKERY -> {
                p.shed(7, 7, Blocks.COBBLESTONE, BRICK);
                p.put(4, 0, 6, Blocks.SMOKER);
                p.put(2, 0, 6, Blocks.BARREL);
                p.table(3, 0, 4);
                p.table(4, 0, 4);
                p.put(6, 0, 5, Blocks.CAMPFIRE);
            }
            case BAKERY -> {
                p.house(7, 7, 4, BRICK);
                p.put(2, 0, 5, Blocks.FURNACE);
                p.put(2, 0, 6, Blocks.FURNACE);
                p.put(3, 0, 6, Blocks.CRAFTING_TABLE);
                p.put(5, 0, 6, Blocks.HAY_BLOCK);
                p.put(6, 0, 6, Blocks.HAY_BLOCK);
                p.table(6, 0, 4);
                p.chimney(2, 7, 9);
            }
            case WORKSHOP -> {
                p.shed(7, 7, Blocks.COBBLESTONE, OAK);
                p.put(4, 0, 6, Blocks.CRAFTING_TABLE);
                p.put(2, 0, 6, Blocks.STONE_BRICKS);
                p.put(2, 1, 6, Blocks.BRICKS);
                p.put(6, 0, 6, Blocks.BARREL);
                p.fill(6, 0, 3, 6, 0, 4, Blocks.OAK_LOG);
            }
            case TAILORY -> {
                p.house(7, 7, 4, PLASTER);
                p.put(2, 0, 5, Blocks.LOOM);
                p.put(2, 0, 6, Blocks.WHITE_WOOL);
                p.put(3, 0, 6, Blocks.RED_WOOL);
                p.put(4, 0, 6, Blocks.BLUE_WOOL);
                p.put(3, 1, 6, Blocks.YELLOW_WOOL);
                p.fill(3, 0, 3, 5, 0, 4, Blocks.CYAN_CARPET);
                p.table(6, 0, 5);
            }
            case ALCHEMY -> {
                p.house(7, 7, 4, STONE);
                p.put(2, 0, 5, Blocks.BREWING_STAND);
                p.put(2, 0, 4, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
                p.fill(3, 0, 6, 5, 1, 6, Blocks.BOOKSHELF);
                p.put(6, 0, 5, Blocks.CAULDRON);
                p.table(6, 0, 4);
                p.chimney(6, 7, 9);
            }
            case LODGE -> {
                p.house(7, 7, 4, RUSTIC);
                p.put(2, 0, 5, Blocks.FLETCHING_TABLE);
                p.put(6, 0, 6, Blocks.TARGET);
                p.put(5, 0, 6, Blocks.BARREL);
                p.fill(3, 0, 3, 5, 0, 5, Blocks.BROWN_CARPET);
                p.chimney(3, 7, 9);
            }
            case MARKET -> {
                p.floor(0, 0, 8, 8, Blocks.COBBLESTONE);
                Block[] awnings = {Blocks.RED_WOOL, Blocks.BLUE_WOOL, Blocks.YELLOW_WOOL, Blocks.GREEN_WOOL};
                int i = 0;
                for (int x : new int[] {0, 5}) {
                    for (int z : new int[] {0, 5}) {
                        for (int px : new int[] {x, x + 3}) {
                            for (int pz : new int[] {z, z + 3}) p.fill(px, 0, pz, px, 2, pz, Blocks.OAK_FENCE);
                        }
                        p.fill(x, 3, z, x + 3, 3, z + 3, awnings[i++]);
                        p.fill(x + 1, 0, z + 2, x + 2, 0, z + 2, Blocks.BARREL);
                    }
                }
                p.lamp(4, 4);
            }
            case TAVERN -> {
                p.house(11, 9, 5, OAK);
                p.fill(2, 0, 6, 8, 0, 6, Blocks.SPRUCE_PLANKS);
                for (int x = 2; x <= 10; x += 2) p.fill(x, 0, 8, x, 1, 8, Blocks.BARREL);
                for (int x : new int[] {3, 9}) {
                    p.table(x, 0, 3);
                    p.stair(x - 1, 0, 3, Blocks.OAK_STAIRS, Direction.WEST);
                    p.stair(x + 1, 0, 3, Blocks.OAK_STAIRS, Direction.EAST);
                }
                p.put(2, 1, 6, Blocks.LANTERN);
                p.put(8, 1, 6, Blocks.LANTERN);
                p.chimney(10, 9, 12);
                p.lamp(0, -1);
            }
            case WAREHOUSE -> {
                p.house(11, 9, 5, STONE);
                p.door(5, 0, 1, Direction.SOUTH);
                for (int x = 2; x <= 10; x += 2) {
                    p.fill(x, 0, 4, x, 1, 8, Blocks.BARREL);
                    if (x % 4 == 2) p.put(x, 2, 8, Blocks.HAY_BLOCK);
                }
            }
            case BANK -> {
                p.house(9, 7, 5, STONE);
                for (int x : new int[] {2, 8}) p.fill(x, 0, 0, x, 3, 0, Blocks.QUARTZ_PILLAR);
                p.fill(2, 0, 4, 8, 2, 4, Blocks.IRON_BARS);
                p.door(5, 0, 4, Direction.SOUTH);
                for (int x = 2; x <= 8; x += 2) p.put(x, 0, 6, Blocks.CHEST);
                p.table(3, 0, 3);
                p.fill(5, 0, 2, 5, 0, 3, Blocks.RED_CARPET);
            }
            case WELL -> {
                p.floor(0, 0, 8, 8, Blocks.STONE_BRICKS);
                p.put(4, -2, 4, Blocks.COBBLESTONE);
                p.put(4, -1, 4, Blocks.WATER);
                p.ring(3, 0, 3, 5, 5, Blocks.COBBLESTONE);
                for (int x : new int[] {3, 5}) {
                    for (int z : new int[] {3, 5}) p.fill(x, 1, z, x, 2, z, Blocks.OAK_FENCE);
                }
                p.fill(3, 3, 3, 5, 3, 5, Blocks.SPRUCE_SLAB);
                for (int x : new int[] {0, 8}) {
                    for (int z : new int[] {0, 8}) p.lamp(x, z);
                }
                for (int x = 3; x <= 5; x++) p.stair(x, 0, 8, Blocks.OAK_STAIRS, Direction.SOUTH);
            }
            case FOUNTAIN -> {
                p.floor(0, 0, 8, 8, Blocks.STONE_BRICKS);
                p.ring(1, 0, 1, 7, 7, Blocks.STONE_BRICKS);
                p.fill(2, -1, 2, 6, -1, 6, Blocks.PRISMARINE_BRICKS);
                for (int x = 2; x <= 6; x++) {
                    for (int z = 2; z <= 6; z++) p.put(x, 0, z, Blocks.WATER);
                }
                p.fill(4, 0, 4, 4, 2, 4, Blocks.CHISELED_STONE_BRICKS);
                p.put(4, 3, 4, Blocks.SEA_LANTERN);
            }
            case GARDEN -> {
                p.floor(0, 0, 10, 10, Blocks.GRASS_BLOCK);
                p.fill(5, -1, 0, 5, -1, 10, Blocks.GRAVEL);
                p.fill(0, -1, 5, 10, -1, 5, Blocks.GRAVEL);
                Block[] flowers = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.OXEYE_DAISY};
                for (int x = 1; x <= 9; x++) {
                    for (int z = 1; z <= 9; z++) {
                        if (x != 5 && z != 5 && (x * 3 + z * 7) % 4 == 0) p.put(x, 0, z, flowers[(x + z) % flowers.length]);
                    }
                }
                for (int x : new int[] {2, 8}) {
                    for (int z : new int[] {2, 8}) {
                        p.fill(x, 0, z, x, 3, z, Blocks.OAK_LOG);
                        for (int dx = -1; dx <= 1; dx++) {
                            for (int dz = -1; dz <= 1; dz++) {
                                if (dx != 0 || dz != 0) p.leaves(x + dx, 3, z + dz);
                                p.leaves(x + dx, 4, z + dz);
                            }
                        }
                    }
                }
                p.stair(4, 0, 7, Blocks.OAK_STAIRS, Direction.WEST);
                p.stair(6, 0, 7, Blocks.OAK_STAIRS, Direction.EAST);
                p.lamp(6, 4);
                p.lamp(4, 4);
            }
            case TOWN_HALL -> {
                p.house(13, 11, 7, STONE);
                p.door(6, 0, 1, Direction.SOUTH);
                for (int x : new int[] {3, 5, 9, 11}) p.fill(x, 0, 0, x, 5, 0, Blocks.QUARTZ_PILLAR);
                p.fill(2, -1, -1, 12, -1, 0, Blocks.STONE_BRICKS);
                p.fill(6, 0, 2, 8, 0, 8, Blocks.RED_CARPET);
                p.stair(7, 0, 9, Blocks.DARK_OAK_STAIRS, Direction.SOUTH);
                p.table(6, 0, 8);
                p.table(8, 0, 8);
                for (int z = 4; z <= 7; z++) {
                    p.stair(3, 0, z, Blocks.OAK_STAIRS, Direction.WEST);
                    p.stair(11, 0, z, Blocks.OAK_STAIRS, Direction.EAST);
                }
                p.fill(2, 0, 10, 4, 1, 10, Blocks.BOOKSHELF);
                p.fill(10, 0, 10, 12, 1, 10, Blocks.BOOKSHELF);
            }
            case TEMPLE -> {
                Style style = new Style(Blocks.SMOOTH_STONE, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE,
                        Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES);
                p.house(9, 13, 6, style);
                for (int z = 4; z <= 9; z += 2) {
                    for (int x : new int[] {2, 3, 7, 8}) p.stair(x, 0, z, Blocks.OAK_STAIRS, Direction.NORTH);
                }
                p.fill(5, 0, 2, 5, 0, 10, Blocks.RED_CARPET);
                p.fill(4, 0, 11, 6, 0, 11, Blocks.CHISELED_STONE_BRICKS);
                p.put(5, 1, 11, Blocks.LANTERN);
                // Campanario sobre la entrada
                for (int x : new int[] {3, 7}) {
                    for (int z : new int[] {1, 4}) p.fill(x, 6, z, x, 14, z, Blocks.STONE_BRICKS);
                }
                p.fill(3, 11, 1, 7, 11, 4, Blocks.STONE_BRICKS);
                p.put(5, 12, 2, Blocks.BELL);
                p.fill(3, 15, 1, 7, 15, 4, Blocks.DEEPSLATE_TILES);
                p.fill(4, 16, 2, 6, 16, 3, Blocks.DEEPSLATE_TILES);
                p.put(5, 17, 2, Blocks.LIGHTNING_ROD);
            }
            case SCHOOL -> {
                p.house(11, 9, 5, BRICK);
                for (int x = 3; x <= 9; x += 3) {
                    for (int z = 3; z <= 5; z += 2) {
                        p.table(x, 0, z);
                        p.stair(x, 0, z - 1, Blocks.OAK_STAIRS, Direction.NORTH);
                    }
                }
                p.fill(4, 1, 8, 8, 2, 8, Blocks.BLACK_CONCRETE);
                p.put(6, 0, 7, Blocks.LECTERN);
                p.fill(2, 0, 8, 2, 1, 8, Blocks.BOOKSHELF);
                p.fill(10, 0, 8, 10, 1, 8, Blocks.BOOKSHELF);
            }
            case LIBRARY -> {
                p.house(7, 7, 4, STONE);
                p.fill(2, 0, 6, 6, 2, 6, Blocks.BOOKSHELF);
                p.fill(2, 0, 3, 2, 1, 5, Blocks.BOOKSHELF);
                p.fill(6, 0, 3, 6, 1, 5, Blocks.BOOKSHELF);
                p.put(4, 0, 5, Blocks.LECTERN);
                p.fill(3, 0, 3, 5, 0, 4, Blocks.GREEN_CARPET);
            }
            case INFIRMARY -> {
                p.house(7, 7, 4, PLASTER);
                p.bed(2, 0, 4, Blocks.WHITE_BED);
                p.bed(6, 0, 4, Blocks.WHITE_BED);
                p.put(4, 0, 6, Blocks.CAULDRON);
                p.put(3, 0, 6, Blocks.CHEST);
                p.put(5, 0, 6, Blocks.BREWING_STAND);
                p.put(4, 3, 1, Blocks.RED_WOOL);
            }
            case STABLES -> {
                p.floor(1, 1, 11, 7, Blocks.COARSE_DIRT);
                for (int x = 1; x <= 11; x += 5) {
                    p.fill(x, 0, 1, x, 3, 1, Blocks.SPRUCE_LOG);
                    p.fill(x, 0, 7, x, 3, 7, Blocks.SPRUCE_LOG);
                    p.fill(x, 0, 4, x, 0, 6, Blocks.OAK_FENCE);
                }
                p.fill(2, 0, 7, 10, 1, 7, Blocks.SPRUCE_PLANKS);
                p.fill(6, 0, 7, 6, 1, 7, Blocks.SPRUCE_LOG);
                for (int x : new int[] {2, 7}) {
                    p.put(x, 0, 6, Blocks.HAY_BLOCK);
                    p.put(x + 3, 0, 6, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
                }
                p.roof(1, 1, 11, 7, 4, RUSTIC);
            }
            case TOWER -> {
                p.turret(1, 1, 5, 9);
                p.door(3, 0, 1, Direction.SOUTH);
                for (int y = 0; y <= 9; y++) {
                    p.put(3, y, 4, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
                }
                p.put(3, 4, 1, Blocks.GLASS_PANE);
                p.put(2, 10, 2, Blocks.LANTERN);
                p.put(4, 10, 4, Blocks.LANTERN);
            }
            case BARRACKS -> {
                Style style = new Style(Blocks.COBBLESTONE, Blocks.SPRUCE_LOG, Blocks.STONE_BRICKS,
                        Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_PLANKS);
                p.house(13, 9, 5, style);
                for (int x = 2; x <= 12; x += 2) p.bed(x, 0, 7, Blocks.GRAY_BED);
                p.table(4, 0, 3);
                p.table(10, 0, 3);
                p.put(12, 0, 2, Blocks.ANVIL);
                p.put(2, 0, 3, Blocks.CHEST);
                p.put(2, 0, 4, Blocks.GRINDSTONE);
                for (int x : new int[] {5, 9}) p.fill(x, 0, 0, x, 2, 0, Blocks.OAK_FENCE);
                for (int x : new int[] {5, 9}) p.put(x, 3, 0, Blocks.LANTERN);
            }
            case TRAINING -> {
                p.floor(0, 0, 10, 10, Blocks.COARSE_DIRT);
                p.fill(2, -1, 2, 8, -1, 8, Blocks.SAND);
                p.ring(0, 0, 0, 10, 10, Blocks.OAK_FENCE);
                p.remove(4, 0, 0);
                p.remove(5, 0, 0);
                p.remove(6, 0, 0);
                for (int x = 2; x <= 8; x += 3) {
                    p.put(x, 0, 8, Blocks.OAK_FENCE);
                    p.put(x, 1, 8, Blocks.HAY_BLOCK);
                    p.put(x, 2, 8, Blocks.CARVED_PUMPKIN);
                }
                p.put(1, 0, 3, Blocks.TARGET);
                p.put(1, 1, 5, Blocks.TARGET);
                p.put(1, 0, 5, Blocks.OAK_FENCE);
                p.put(9, 0, 2, Blocks.BARREL);
                p.lamp(1, 1);
                p.lamp(9, 9);
            }
            case ARTILLERY -> {
                p.floor(0, 0, 8, 6, Blocks.STONE_BRICKS);
                p.fill(0, 0, 0, 8, 0, 0, Blocks.STONE_BRICKS);
                for (int x = 0; x <= 8; x += 2) p.put(x, 1, 0, Blocks.STONE_BRICK_WALL);
                // Dos caniones de adorno apuntando al norte
                for (int x : new int[] {2, 6}) {
                    p.put(x, 0, 3, Blocks.SPRUCE_PLANKS);
                    p.put(x, 1, 3, Blocks.POLISHED_BLACKSTONE);
                    p.put(x, 1, 2, Blocks.POLISHED_BLACKSTONE_WALL);
                    p.put(x, 1, 1, Blocks.POLISHED_BLACKSTONE_WALL);
                }
                p.fill(3, 0, 5, 5, 0, 5, Blocks.BARREL);
                p.put(4, 1, 5, Blocks.LANTERN);
            }
            case WALL -> p.rampart(0, 8);
            case GATE -> {
                p.turret(0, -1, 3, 7);
                p.turret(6, -1, 3, 7);
                p.floor(3, -1, 5, 1, Blocks.COBBLESTONE);
                p.fill(3, 4, 0, 5, 5, 1, Blocks.STONE_BRICKS);
                for (int x = 3; x <= 5; x++) p.put(x, 6, 0, Blocks.STONE_BRICK_WALL);
                p.fill(3, 3, 0, 5, 3, 0, Blocks.IRON_BARS);
            }
        }
        furnish(p, building);
        return p;
    }

    /** Pone en cada edificio de trabajo su mesa de oficio y los cofres donde guardar. */
    private static void furnish(Plan p, Building building) {
        int chests = building == Building.WAREHOUSE ? 6 : building.job != null || building == Building.MILL
                || building == Building.ARTILLERY ? 1 : 0;
        if (chests == 0) return;
        Block table = building.job == null ? null : ModContent.jobBlock(building.job);
        // La granja esta ocupada por los cultivos: la mesa y el cofre van en la valla
        if (building == Building.FARM) {
            p.put(2, 0, 8, table);
            p.put(6, 0, 8, Blocks.CHEST);
            return;
        }
        int maxX = 0, maxZ = 0;
        for (BlockPos pos : p.blocks.keySet()) {
            maxX = Math.max(maxX, pos.getX());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        // Huecos libres con suelo y sitio para ponerse delante, empezando por el fondo
        for (int z = maxZ; z >= 0; z--) {
            for (int x = 1; x < maxX; x++) {
                if (!free(p, x, z) || !free(p, x, z - 1)) continue;
                if (table != null) {
                    p.put(x, 0, z, table);
                    table = null;
                } else if (chests > 0) {
                    p.put(x, 0, z, Blocks.CHEST);
                    chests--;
                }
                if (table == null && chests == 0) return;
            }
        }
    }

    private static boolean free(Plan p, int x, int z) {
        BlockState floor = p.blocks.get(new BlockPos(x, -1, z));
        return floor != null && floor.canOcclude() && !p.blocks.containsKey(new BlockPos(x, 0, z))
                && !p.blocks.containsKey(new BlockPos(x, 1, z));
    }
}
