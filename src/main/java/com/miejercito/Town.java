package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * El pueblo crece en parcelas de 7x7 alrededor de la plaza. Solo se construye sobre terreno
 * natural y despejado, y nunca se sustituye un bloque puesto por el jugador.
 */
final class Town {
    private Town() {}

    private static final int SPACING = 10, MAX_PLOTS = 120;

    enum Building {
        WELL("la plaza y el pozo", 0, 16, null),
        HOUSE("una casa", 24, 8, null),
        FARM("una granja", 4, 0, CitizenEntity.Job.FARMER),
        SAWMILL("un aserradero", 8, 4, CitizenEntity.Job.LUMBERJACK),
        QUARRY("una cantera", 6, 8, CitizenEntity.Job.MINER),
        FOUNDRY("una fundición", 6, 14, CitizenEntity.Job.SMELTER),
        FORGE("una armería", 8, 14, CitizenEntity.Job.SMITH),
        MARKET("un mercado", 14, 4, CitizenEntity.Job.MERCHANT),
        FISHERY("una lonja", 12, 4, CitizenEntity.Job.FISHER),
        PASTURE("un redil", 16, 0, CitizenEntity.Job.SHEPHERD),
        SMOKERY("una carnicería", 8, 8, CitizenEntity.Job.BUTCHER),
        BAKERY("una panadería", 8, 10, CitizenEntity.Job.BAKER),
        WORKSHOP("un taller de obras", 10, 4, CitizenEntity.Job.BUILDER),
        INFIRMARY("una enfermería", 10, 6, CitizenEntity.Job.HEALER),
        LIBRARY("una biblioteca", 20, 4, CitizenEntity.Job.LIBRARIAN),
        TAILORY("una sastrería", 12, 4, CitizenEntity.Job.TAILOR),
        ALCHEMY("un laboratorio", 8, 10, CitizenEntity.Job.ALCHEMIST),
        LODGE("un refugio de caza", 12, 4, CitizenEntity.Job.HUNTER),
        TAVERN("una taberna", 30, 10, null),
        TOWER("una torre de vigía", 6, 40, null);

        final String label;
        final int wood, stone;
        @Nullable final CitizenEntity.Job job;

        Building(String label, int wood, int stone, @Nullable CitizenEntity.Job job) {
            this.label = label;
            this.wood = wood;
            this.stone = stone;
            this.job = job;
        }
    }

    /** Orden en el que se reparten los oficios a los vecinos sin trabajo. */
    private static final CitizenEntity.Job[] PRIORITY = {CitizenEntity.Job.BUILDER, CitizenEntity.Job.LUMBERJACK,
            CitizenEntity.Job.MINER, CitizenEntity.Job.FARMER, CitizenEntity.Job.BAKER, CitizenEntity.Job.MERCHANT,
            CitizenEntity.Job.HEALER, CitizenEntity.Job.FISHER, CitizenEntity.Job.SMELTER, CitizenEntity.Job.SMITH,
            CitizenEntity.Job.BUTCHER, CitizenEntity.Job.SHEPHERD, CitizenEntity.Job.TAILOR,
            CitizenEntity.Job.LIBRARIAN, CitizenEntity.Job.HUNTER, CitizenEntity.Job.ALCHEMIST};

    record Piece(BlockPos offset, BlockState state) {}

    private static List<CitizenEntity> citizens(ServerLevel level, Kingdom k) {
        return level.getEntitiesOfClass(CitizenEntity.class, new AABB(k.town).inflate(96.0D),
                c -> k.id.equals(c.getRealmId()));
    }

    /** Devuelve cuantos vecinos adultos hay. */
    static int assignJobs(ServerLevel level, Kingdom k) {
        List<CitizenEntity> all = citizens(level, k);
        int adults = 0;
        for (CitizenEntity citizen : all) {
            if (citizen.isBaby()) continue;
            adults++;
            if (citizen.getJob() != CitizenEntity.Job.NONE) continue;
            CitizenEntity.Job best = PRIORITY[0];
            long fewest = Long.MAX_VALUE;
            for (CitizenEntity.Job job : PRIORITY) {
                long count = all.stream().filter(c -> c.getJob() == job).count();
                if (count < fewest) {
                    fewest = count;
                    best = job;
                }
            }
            citizen.setJob(best);
        }
        return adults;
    }

    /** Cada dia: oficios para los ociosos y, si hay buen ambiente y sitio, llega un colono. */
    static void daily(ServerLevel level, ServerPlayer monarch, Kingdom k) {
        if (k.town == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD
                || !level.hasChunkAt(k.town) || monarch.level() != level
                || monarch.blockPosition().distSqr(k.town) > 96 * 96) return;
        assignJobs(level, k);
        int count = citizens(level, k).size();
        if (k.happiness < 50 || count >= Math.min(30, 4 + k.houses.size() * 2)) return;
        CitizenEntity newcomer = MiEjercito.CITIZEN.get().create(level);
        if (newcomer == null) return;
        BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, k.town.offset(3, 0, 3));
        newcomer.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        Person person = Census.get(level.getServer()).newcomer(k.id, Census.today(level.getServer()));
        newcomer.settle(person, k.id, k.town);
        level.addFreshEntity(newcomer);
        monarch.sendSystemMessage(Component.literal(person.fullName() + " se ha mudado a " + k.name + "."));
    }

    // ---------- Obras ----------

    private static int count(Kingdom k, Building b) { return k.built.getOrDefault(b.name(), 0); }

    private static Building next(ServerLevel level, Kingdom k) {
        if (count(k, Building.WELL) == 0) return Building.WELL;
        if (count(k, Building.HOUSE) < 2) return Building.HOUSE;
        List<CitizenEntity> all = citizens(level, k);
        for (CitizenEntity.Job job : PRIORITY) {
            for (Building b : Building.values()) {
                if (b.job == job && count(k, b) == 0 && all.stream().anyMatch(c -> c.getJob() == job)) return b;
            }
        }
        if (all.size() > count(k, Building.HOUSE) * 2) return Building.HOUSE;
        if (count(k, Building.TAVERN) == 0) return Building.TAVERN;
        if (count(k, Building.TOWER) < 2) return Building.TOWER;
        return count(k, Building.FARM) < count(k, Building.HOUSE) / 2 ? Building.FARM : Building.HOUSE;
    }

    /** Espiral de parcelas: la 0 es el centro. */
    static int[] plotAt(int index) {
        int x = 0, z = 0, dx = 1, dz = 0, leg = 1, walked = 0, turns = 0;
        for (int i = 0; i < index; i++) {
            x += dx;
            z += dz;
            if (++walked == leg) {
                walked = 0;
                int t = dx;
                dx = -dz;
                dz = t;
                if (++turns % 2 == 0) leg++;
            }
        }
        return new int[] {x, z};
    }

    private static boolean natural(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(Blocks.GRAVEL);
    }

    /** Altura del suelo de la parcela, o null si no es llana, natural y despejada. */
    @Nullable
    private static BlockPos site(ServerLevel level, BlockPos corner) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, corner.getX() + x, corner.getZ() + z);
                BlockState ground = level.getBlockState(pos.set(corner.getX() + x, y - 1, corner.getZ() + z));
                if (!natural(ground)) return null;
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        if (high - low > 2) return null;
        for (BlockPos p : BlockPos.betweenClosed(corner.getX(), high, corner.getZ(),
                corner.getX() + 6, high + 6, corner.getZ() + 6)) {
            BlockState state = level.getBlockState(p);
            if (!state.getFluidState().isEmpty() || !(state.canBeReplaced() || state.is(BlockTags.LEAVES))) return null;
        }
        return new BlockPos(corner.getX(), high, corner.getZ());
    }

    /** Hay obra en marcha, o se puede empezar una pagando los materiales. */
    static boolean hasProject(ServerLevel level, Kingdom k) {
        if (k.town == null) return false;
        if (!k.project.isEmpty()) return true;
        Building building = next(level, k);
        int missing = Math.max(0, building.wood - k.stock(Kingdom.Good.WOOD))
                + Math.max(0, building.stone - k.stock(Kingdom.Good.STONE));
        // Lo que falte se compra fuera con el tesoro
        if (k.treasury < missing * 2) return false;
        for (int tries = 0; tries < 8 && k.plot < MAX_PLOTS; tries++) {
            int[] plot = plotAt(k.plot);
            BlockPos corner = k.town.offset(plot[0] * SPACING - 3, 0, plot[1] * SPACING - 3);
            if (!level.hasChunkAt(corner) || !level.hasChunkAt(corner.offset(6, 0, 6))) return false;
            k.plot++;
            BlockPos origin = site(level, corner);
            if (origin == null) continue;
            k.treasury -= missing * 2;
            k.add(Kingdom.Good.WOOD, -building.wood);
            k.add(Kingdom.Good.STONE, -building.stone);
            k.project = building.name();
            k.projectPos = origin;
            k.projectStep = 0;
            Realm.get(level.getServer()).setDirty();
            return true;
        }
        Realm.get(level.getServer()).setDirty();
        return false;
    }

    /** Coloca el siguiente bloque; devuelve su posicion o null si no queda obra. */
    @Nullable
    static BlockPos step(ServerLevel level, Kingdom k) {
        if (k.project.isEmpty()) return null;
        Building building = Building.valueOf(k.project);
        List<Piece> pieces = blueprint(building);
        while (k.projectStep < pieces.size()) {
            Piece piece = pieces.get(k.projectStep++);
            BlockPos pos = k.projectPos.offset(piece.offset());
            BlockState there = level.getBlockState(pos);
            if (!there.canBeReplaced() && !(piece.offset().getY() < 0 && natural(there))) continue;
            place(level, pos, piece.state());
            if (k.projectStep >= pieces.size()) finish(level, k, building);
            return pos;
        }
        finish(level, k, building);
        return null;
    }

    private static void place(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof FenceBlock) {
            level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), 3);
        } else {
            // Sin avisar a los vecinos: puertas y camas se colocan en dos pasos
            level.setBlock(pos, state, 18);
        }
    }

    private static void finish(ServerLevel level, Kingdom k, Building building) {
        k.built.merge(building.name(), 1, Integer::sum);
        if (building == Building.HOUSE) k.houses.add(k.projectPos.offset(3, 0, 3));
        k.project = "";
        ServerPlayer monarch = level.getServer().getPlayerList().getPlayer(k.monarch);
        if (monarch != null) {
            monarch.sendSystemMessage(Component.literal("Tus constructores han terminado " + building.label + "."));
        }
    }

    // ---------- Planos ----------

    private static final class Plan {
        final List<Piece> pieces = new ArrayList<>();

        void put(int x, int y, int z, BlockState state) { pieces.add(new Piece(new BlockPos(x, y, z), state)); }

        void put(int x, int y, int z, Block block) { put(x, y, z, block.defaultBlockState()); }

        void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
            for (int y = y1; y <= y2; y++) {
                for (int x = x1; x <= x2; x++) {
                    for (int z = z1; z <= z2; z++) put(x, y, z, block);
                }
            }
        }

        /** Suelo, rellenando los desniveles por debajo. */
        void floor(int x1, int z1, int x2, int z2, Block block) {
            fill(x1, -3, z1, x2, -2, z2, Blocks.COBBLESTONE);
            fill(x1, -1, z1, x2, -1, z2, block);
        }

        /** Casa cerrada con puerta al norte y ventanas. */
        void cabin(Block wall, Block floor, Block roof) {
            floor(1, 1, 5, 5, floor);
            for (int y = 0; y <= 2; y++) {
                for (int x = 1; x <= 5; x++) {
                    for (int z = 1; z <= 5; z++) {
                        if (x != 1 && x != 5 && z != 1 && z != 5) continue;
                        if (x == 3 && z == 1 && y < 2) continue;
                        boolean corner = (x == 1 || x == 5) && (z == 1 || z == 5);
                        boolean window = y == 1 && (x == 3 || z == 3);
                        put(x, y, z, corner ? Blocks.OAK_LOG : window ? Blocks.GLASS : wall);
                    }
                }
            }
            BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
            put(3, 0, 1, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            put(3, 1, 1, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            fill(1, 3, 1, 5, 3, 5, roof);
            fill(2, 4, 2, 4, 4, 4, roof);
        }

        /** Cobertizo abierto para trabajar. */
        void shed(Block floor, Block roof) {
            floor(1, 1, 5, 5, floor);
            for (int x = 1; x <= 5; x += 4) {
                for (int z = 1; z <= 5; z += 4) fill(x, 0, z, x, 2, z, Blocks.OAK_LOG);
            }
            fill(2, 0, 5, 4, 0, 5, Blocks.COBBLESTONE);
            fill(1, 3, 1, 5, 3, 5, roof);
        }
    }

    static List<Piece> blueprint(Building building) {
        Plan p = new Plan();
        switch (building) {
            case WELL -> {
                p.floor(1, 1, 5, 2, Blocks.COBBLESTONE);
                p.floor(1, 4, 5, 5, Blocks.COBBLESTONE);
                p.floor(1, 3, 2, 3, Blocks.COBBLESTONE);
                p.floor(4, 3, 5, 3, Blocks.COBBLESTONE);
                p.put(3, -2, 3, Blocks.COBBLESTONE);
                p.put(3, -1, 3, Blocks.WATER);
                for (int x = 2; x <= 4; x++) {
                    for (int z = 2; z <= 4; z++) {
                        if (x != 3 || z != 3) p.put(x, 0, z, Blocks.STONE_BRICKS);
                    }
                }
                for (int x = 1; x <= 5; x += 4) {
                    for (int z = 1; z <= 5; z += 4) {
                        p.put(x, 0, z, Blocks.COBBLESTONE_WALL);
                        p.put(x, 1, z, Blocks.LANTERN);
                    }
                }
            }
            case HOUSE -> {
                p.cabin(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS);
                BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
                p.put(2, 0, 3, bed.setValue(BedBlock.PART, BedPart.FOOT));
                p.put(2, 0, 4, bed.setValue(BedBlock.PART, BedPart.HEAD));
                p.put(4, 0, 4, Blocks.CHEST);
                p.put(4, 0, 2, Blocks.LANTERN);
            }
            case FARM -> {
                p.fill(0, -2, 0, 6, -2, 6, Blocks.DIRT);
                for (int x = 1; x <= 5; x++) {
                    for (int z = 1; z <= 5; z++) {
                        if (x == 3 && z == 3) {
                            p.put(x, -1, z, Blocks.WATER);
                        } else {
                            p.put(x, -1, z, Blocks.FARMLAND);
                            p.put(x, 0, z, Blocks.WHEAT);
                        }
                    }
                }
                p.put(0, 0, 0, Blocks.COMPOSTER);
                p.put(6, 0, 6, Blocks.LANTERN);
            }
            case SAWMILL -> {
                p.shed(Blocks.COARSE_DIRT, Blocks.SPRUCE_PLANKS);
                p.fill(2, 0, 4, 4, 1, 4, Blocks.OAK_LOG);
                p.put(2, 0, 2, Blocks.CRAFTING_TABLE);
            }
            case QUARRY -> {
                p.shed(Blocks.STONE, Blocks.COBBLESTONE);
                p.put(3, 0, 4, Blocks.STONECUTTER);
                p.put(2, 0, 4, Blocks.COBBLESTONE);
                p.put(4, 0, 4, Blocks.BARREL);
            }
            case FOUNDRY -> {
                p.shed(Blocks.COBBLESTONE, Blocks.STONE_BRICKS);
                p.put(2, 0, 4, Blocks.BLAST_FURNACE);
                p.put(4, 0, 4, Blocks.FURNACE);
            }
            case FORGE -> {
                p.shed(Blocks.STONE_BRICKS, Blocks.DARK_OAK_PLANKS);
                p.put(2, 0, 4, Blocks.ANVIL);
                p.put(4, 0, 4, Blocks.SMITHING_TABLE);
                p.put(4, 0, 2, Blocks.GRINDSTONE);
            }
            case MARKET -> {
                p.shed(Blocks.OAK_PLANKS, Blocks.RED_WOOL);
                p.fill(2, 0, 4, 4, 0, 4, Blocks.BARREL);
                p.put(2, 1, 4, Blocks.LANTERN);
            }
            case FISHERY -> {
                p.shed(Blocks.OAK_PLANKS, Blocks.BLUE_WOOL);
                p.put(2, 0, 4, Blocks.BARREL);
                p.put(4, 0, 4, Blocks.BARREL);
                p.put(3, 0, 4, Blocks.CAULDRON);
            }
            case PASTURE -> {
                p.floor(0, 0, 6, 6, Blocks.GRASS_BLOCK);
                for (int i = 0; i <= 6; i++) {
                    if (i != 3) p.put(i, 0, 0, Blocks.OAK_FENCE);
                    p.put(i, 0, 6, Blocks.OAK_FENCE);
                }
                for (int i = 1; i <= 5; i++) {
                    p.put(0, 0, i, Blocks.OAK_FENCE);
                    p.put(6, 0, i, Blocks.OAK_FENCE);
                }
                p.put(3, 0, 0, Blocks.OAK_FENCE_GATE);
                p.put(5, 0, 5, Blocks.HAY_BLOCK);
                p.put(4, 0, 5, Blocks.HAY_BLOCK);
            }
            case SMOKERY -> {
                p.shed(Blocks.COBBLESTONE, Blocks.DARK_OAK_PLANKS);
                p.put(3, 0, 4, Blocks.SMOKER);
                p.put(2, 0, 4, Blocks.BARREL);
            }
            case BAKERY -> {
                p.cabin(Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS);
                p.put(2, 0, 4, Blocks.FURNACE);
                p.put(3, 0, 4, Blocks.CRAFTING_TABLE);
                p.put(4, 0, 4, Blocks.HAY_BLOCK);
            }
            case WORKSHOP -> {
                p.shed(Blocks.COBBLESTONE, Blocks.OAK_PLANKS);
                p.put(3, 0, 4, Blocks.CRAFTING_TABLE);
                p.put(2, 0, 4, Blocks.STONE_BRICKS);
            }
            case INFIRMARY -> {
                p.cabin(Blocks.BIRCH_PLANKS, Blocks.OAK_PLANKS, Blocks.RED_TERRACOTTA);
                p.put(2, 0, 4, Blocks.CAULDRON);
                p.put(4, 0, 4, Blocks.CHEST);
                p.put(4, 0, 2, Blocks.LANTERN);
            }
            case LIBRARY -> {
                p.cabin(Blocks.STONE_BRICKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_PLANKS);
                p.fill(2, 0, 4, 4, 1, 4, Blocks.BOOKSHELF);
                p.put(3, 0, 3, Blocks.LECTERN);
                p.put(4, 0, 2, Blocks.LANTERN);
            }
            case TAILORY -> {
                p.cabin(Blocks.OAK_PLANKS, Blocks.BIRCH_PLANKS, Blocks.CYAN_TERRACOTTA);
                p.put(2, 0, 4, Blocks.LOOM);
                p.put(3, 0, 4, Blocks.WHITE_WOOL);
                p.put(4, 0, 4, Blocks.BLUE_WOOL);
                p.put(4, 0, 2, Blocks.LANTERN);
            }
            case ALCHEMY -> {
                p.cabin(Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.PURPLE_TERRACOTTA);
                p.put(2, 0, 4, Blocks.BREWING_STAND);
                p.put(3, 0, 4, Blocks.CAULDRON);
                p.put(4, 0, 2, Blocks.LANTERN);
            }
            case LODGE -> {
                p.cabin(Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.MOSSY_COBBLESTONE);
                p.put(2, 0, 4, Blocks.FLETCHING_TABLE);
                p.put(4, 0, 4, Blocks.TARGET);
                p.put(4, 0, 2, Blocks.LANTERN);
            }
            case TAVERN -> {
                p.cabin(Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.DARK_OAK_PLANKS);
                p.put(2, 0, 4, Blocks.BARREL);
                p.put(2, 1, 4, Blocks.BARREL);
                p.put(4, 0, 3, Blocks.OAK_FENCE);
                p.put(4, 1, 3, Blocks.OAK_PRESSURE_PLATE);
                p.put(4, 0, 4, Blocks.LANTERN);
            }
            case TOWER -> {
                p.floor(2, 2, 4, 4, Blocks.STONE_BRICKS);
                for (int y = 0; y <= 4; y++) {
                    for (int x = 2; x <= 4; x++) {
                        for (int z = 2; z <= 4; z++) {
                            if (x != 3 || z != 3) p.put(x, y, z, Blocks.COBBLESTONE);
                        }
                    }
                }
                p.fill(1, 5, 1, 5, 5, 5, Blocks.STONE_BRICKS);
                for (int x = 1; x <= 5; x += 4) {
                    for (int z = 1; z <= 5; z += 4) p.put(x, 6, z, Blocks.LANTERN);
                }
            }
        }
        return p.pieces;
    }
}
