package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.List;

/**
 * El pueblo: encargos del monarca, obras automaticas y lo que aporta cada edificio.
 * Nunca se sustituye un bloque puesto por el jugador; solo se allanan tierra, arena y hojas.
 */
final class Town {
    private Town() {}

    private static final int SPACING = 12, MAX_PLOTS = 120, MAX_QUEUE = 12;

    /** Orden en el que se reparten los oficios a los vecinos sin trabajo. */
    private static final CitizenEntity.Job[] PRIORITY = {CitizenEntity.Job.BUILDER, CitizenEntity.Job.LUMBERJACK,
            CitizenEntity.Job.MINER, CitizenEntity.Job.FARMER, CitizenEntity.Job.BAKER, CitizenEntity.Job.MERCHANT,
            CitizenEntity.Job.HEALER, CitizenEntity.Job.FISHER, CitizenEntity.Job.SMELTER, CitizenEntity.Job.SMITH,
            CitizenEntity.Job.BUTCHER, CitizenEntity.Job.SHEPHERD, CitizenEntity.Job.TAILOR,
            CitizenEntity.Job.LIBRARIAN, CitizenEntity.Job.HUNTER, CitizenEntity.Job.ALCHEMIST};

    private static List<CitizenEntity> citizens(ServerLevel level, Kingdom k) {
        return level.getEntitiesOfClass(CitizenEntity.class, new AABB(k.town).inflate(96.0D),
                c -> k.id.equals(c.getRealmId()));
    }

    /** Devuelve cuantos vecinos adultos hay. */
    static int assignJobs(ServerLevel level, Kingdom k) {
        if (k.town == null) return 0;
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

    private static int count(Kingdom k, Building b) { return k.built.getOrDefault(b.name(), 0); }

    static int warehouses(Kingdom k) { return Math.min(3, count(k, Building.WAREHOUSE)); }

    static boolean hasTownHall(Kingdom k) { return count(k, Building.TOWN_HALL) > 0; }

    /** Cada dia: lo que aportan los edificios y, si hay sitio y buen ambiente, un colono nuevo. */
    static void daily(ServerLevel level, ServerPlayer monarch, Kingdom k) {
        if (k.town == null) return;
        int joy = count(k, Building.WELL) + count(k, Building.FOUNTAIN) + 2 * count(k, Building.GARDEN)
                + 2 * count(k, Building.MANOR) + 3 * count(k, Building.TAVERN) + 3 * count(k, Building.TEMPLE)
                + 2 * count(k, Building.SCHOOL);
        k.happiness = Math.min(100, k.happiness + Math.min(15, joy));
        k.treasury += 8 * count(k, Building.MARKET) + 15 * count(k, Building.BANK);
        k.add(Kingdom.Good.FOOD, 10 * count(k, Building.MILL));
        k.add(Kingdom.Good.WEAPONS, count(k, Building.ARTILLERY));

        if (level.dimension() != Level.OVERWORLD || !level.hasChunkAt(k.town) || monarch.level() != level
                || monarch.blockPosition().distSqr(k.town) > 96 * 96) return;
        for (Kingdom.Site site : k.sites) {
            if (!site.type().equals(Building.TRAINING.name())) continue;
            level.getEntitiesOfClass(SoldierEntity.class, new AABB(site.pos()).inflate(24.0D),
                    s -> !s.isRaider() && s.isOwnedBy(monarch.getUUID())).forEach(SoldierEntity::addKill);
        }
        assignJobs(level, k);
        int count = citizens(level, k).size();
        if (k.happiness < 50 || count >= Math.min(40, 4 + k.houses.size() * 2)) return;
        CitizenEntity newcomer = MiEjercito.CITIZEN.get().create(level);
        if (newcomer == null) return;
        BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, k.town.offset(3, 0, 3));
        newcomer.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        Person person = Census.get(level.getServer()).newcomer(k.id, Census.today(level.getServer()));
        newcomer.settle(person, k.id, k.town);
        level.addFreshEntity(newcomer);
        monarch.sendSystemMessage(Component.literal(person.fullName() + " se ha mudado a " + k.name + "."));
    }

    /** Cada pocos segundos: enfermerias, cuarteles y torres actuan sobre quien este cerca. */
    static void pulse(ServerLevel level, Kingdom k) {
        for (Kingdom.Site site : k.sites) {
            if (!level.hasChunkAt(site.pos())) continue;
            AABB area = new AABB(site.pos());
            if (site.type().equals(Building.INFIRMARY.name())) {
                level.getEntitiesOfClass(LivingEntity.class, area.inflate(12.0D), e -> e instanceof Identified
                                && !(e instanceof SoldierEntity s && s.isRaider()) && e.getHealth() < e.getMaxHealth())
                        .forEach(e -> e.heal(2.0F));
            } else if (site.type().equals(Building.BARRACKS.name())) {
                level.getEntitiesOfClass(SoldierEntity.class, area.inflate(20.0D), s -> !s.isRaider())
                        .forEach(s -> s.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 0, true, false)));
            } else if (site.type().equals(Building.TOWER.name())) {
                level.getEntitiesOfClass(Monster.class, area.inflate(32.0D))
                        .forEach(m -> m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0, true, false)));
            }
        }
    }

    // ---------- Encargos ----------

    /** Devuelve el motivo del rechazo, o null si se ha anotado el encargo. */
    @Nullable
    static String order(ServerLevel level, Kingdom k, Building building, BlockPos origin, Rotation rotation) {
        if (k.queue.size() >= MAX_QUEUE) return "Ya hay " + MAX_QUEUE + " encargos pendientes.";
        Blueprints.Layout layout = Blueprints.get(building, rotation);
        if (Blueprints.blocked(level, origin, layout) > layout.pieces().size() / 10) {
            return "Hay demasiadas cosas en medio: elige un sitio más despejado.";
        }
        AABB box = footprint(building, origin, rotation);
        boolean overlaps = k.sites.stream().anyMatch(s -> box.intersects(footprint(s)))
                || k.queue.stream().anyMatch(s -> box.intersects(footprint(s)));
        if (!k.project.isEmpty()) {
            overlaps |= box.intersects(footprint(Building.valueOf(k.project), k.projectPos, k.projectRotation));
        }
        if (overlaps) return "Se solapa con otro edificio.";
        if (k.town == null) k.town = origin.offset(layout.width() / 2, 0, -1);
        k.queue.add(new Kingdom.Site(building.name(), origin.immutable(), rotation.ordinal()));
        return null;
    }

    private static AABB footprint(Building building, BlockPos origin, Rotation rotation) {
        Blueprints.Layout layout = Blueprints.get(building, rotation);
        return new AABB(origin.getX(), origin.getY() - 1, origin.getZ(),
                origin.getX() + layout.width(), origin.getY() + layout.height(), origin.getZ() + layout.depth());
    }

    private static AABB footprint(Kingdom.Site site) {
        return footprint(Building.valueOf(site.type()), site.pos(), Rotation.values()[site.rotation()]);
    }

    // ---------- Obras automaticas ----------

    private static Building next(ServerLevel level, Kingdom k) {
        if (count(k, Building.WELL) == 0) return Building.WELL;
        if (k.houses.size() < 2) return Building.HOUSE;
        List<CitizenEntity> all = citizens(level, k);
        for (CitizenEntity.Job job : PRIORITY) {
            for (Building b : Building.values()) {
                if (b.auto && b.job == job && count(k, b) == 0 && all.stream().anyMatch(c -> c.getJob() == job)) {
                    return b;
                }
            }
        }
        if (all.size() > k.houses.size() * 2) return Building.HOUSE;
        if (count(k, Building.TOWER) < 2) return Building.TOWER;
        return count(k, Building.FARM) < k.houses.size() / 2 ? Building.FARM : Building.HOUSE;
    }

    /** Espiral de parcelas: la 0 es el centro. */
    private static int[] plotAt(int index) {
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

    /** Suelo de una parcela automatica, o null si no es llana, natural y despejada. */
    @Nullable
    private static BlockPos site(ServerLevel level, BlockPos corner, Blueprints.Layout layout) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int x = 0; x < layout.width(); x++) {
            for (int z = 0; z < layout.depth(); z++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, corner.getX() + x, corner.getZ() + z);
                if (!Blueprints.natural(level.getBlockState(new BlockPos(corner.getX() + x, y - 1, corner.getZ() + z)))) {
                    return null;
                }
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        if (high - low > 2) return null;
        BlockPos origin = new BlockPos(corner.getX(), high, corner.getZ());
        for (BlockPos p : BlockPos.betweenClosed(origin, origin.offset(layout.width() - 1, 6, layout.depth() - 1))) {
            BlockState state = level.getBlockState(p);
            if (!state.getFluidState().isEmpty() || !(state.canBeReplaced() || Blueprints.clearable(state))) return null;
        }
        return origin;
    }

    /** Paga la obra; lo que falte en el almacen se compra a 1 moneda. Si no alcanza, avisa. */
    private static boolean pay(ServerLevel level, Kingdom k, Building building) {
        int wood = Math.max(0, building.wood - k.stock(Kingdom.Good.WOOD));
        int stone = Math.max(0, building.stone - k.stock(Kingdom.Good.STONE));
        if (k.treasury < wood + stone) {
            k.lackWood = wood;
            k.lackStone = stone;
            if (level.getGameTime() - k.warnedAt > 2400) {
                k.warnedAt = level.getGameTime();
                tell(level, k, "Para construir " + building.label + " faltan " + wood + " de madera y " + stone
                        + " de piedra: tus constructores van a buscarlos.");
            }
            return false;
        }
        k.lackWood = k.lackStone = 0;
        k.treasury -= wood + stone;
        k.add(Kingdom.Good.WOOD, -building.wood);
        k.add(Kingdom.Good.STONE, -building.stone);
        return true;
    }

    private static void start(ServerLevel level, Kingdom k, Building building, BlockPos origin, Rotation rotation) {
        k.project = building.name();
        k.projectPos = origin;
        k.projectRotation = rotation;
        k.projectStep = 0;
        clear(level, building, origin, rotation);
        tell(level, k, "Comienzan las obras: " + building.label + ".");
    }

    /** Allana el solar: quita plantas, hojas, tierra y arena que asomen dentro. */
    private static void clear(ServerLevel level, Building building, BlockPos origin, Rotation rotation) {
        Blueprints.Layout layout = Blueprints.get(building, rotation);
        for (BlockPos pos : BlockPos.betweenClosed(origin,
                origin.offset(layout.width() - 1, layout.height() - 1, layout.depth() - 1))) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            if (Blueprints.clearable(state) || state.canBeReplaced()) level.removeBlock(pos, false);
        }
    }

    static boolean hasBuilder(ServerLevel level, Kingdom k) {
        return k.town != null && citizens(level, k).stream()
                .anyMatch(c -> !c.isBaby() && c.getJob() == CitizenEntity.Job.BUILDER);
    }

    /** Hay obra en marcha, o se puede empezar una: primero los encargos, luego las automaticas. */
    static boolean hasProject(ServerLevel level, Kingdom k) {
        if (!k.project.isEmpty()) return true;
        if (!k.queue.isEmpty()) {
            Kingdom.Site order = k.queue.get(0);
            Building building = Building.valueOf(order.type());
            if (!level.hasChunkAt(order.pos()) || !pay(level, k, building)) return false;
            k.queue.remove(0);
            start(level, k, building, order.pos(), Rotation.values()[order.rotation()]);
            Realm.get(level.getServer()).setDirty();
            return true;
        }
        if (!k.auto || k.town == null) return false;
        Building building = next(level, k);
        for (int tries = 0; tries < 8 && k.plot < MAX_PLOTS; tries++) {
            int[] plot = plotAt(k.plot);
            BlockPos middle = k.town.offset(plot[0] * SPACING, 0, plot[1] * SPACING);
            Blueprints.Layout layout = Blueprints.get(building, Rotation.NONE);
            BlockPos corner = Blueprints.originFor(middle, layout);
            if (!level.hasChunkAt(corner) || !level.hasChunkAt(corner.offset(layout.width(), 0, layout.depth()))) {
                return false;
            }
            BlockPos origin = site(level, corner, layout);
            AABB box = origin == null ? null : footprint(building, origin, Rotation.NONE);
            if (box == null || k.sites.stream().anyMatch(s -> box.intersects(footprint(s)))) {
                k.plot++;
                continue;
            }
            if (!pay(level, k, building)) return false;
            k.plot++;
            start(level, k, building, origin, Rotation.NONE);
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
        List<Blueprints.Piece> pieces = Blueprints.get(building, k.projectRotation).pieces();
        while (k.projectStep < pieces.size()) {
            Blueprints.Piece piece = pieces.get(k.projectStep++);
            BlockPos pos = k.projectPos.offset(piece.offset());
            BlockState there = level.getBlockState(pos);
            if (!there.canBeReplaced() && !Blueprints.clearable(there)
                    && !(piece.offset().getY() < 0 && Blueprints.natural(there))) continue;
            place(level, pos, piece.state());
            if (k.projectStep >= pieces.size()) finish(level, k, building);
            return pos;
        }
        finish(level, k, building);
        return null;
    }

    private static void place(ServerLevel level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        if (block instanceof FenceBlock || block instanceof IronBarsBlock || block instanceof WallBlock) {
            level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), 3);
        } else {
            // Sin avisar a los vecinos: puertas, camas y escaleras se colocan tal cual
            level.setBlock(pos, state, 18);
        }
    }

    private static void finish(ServerLevel level, Kingdom k, Building building) {
        Blueprints.Layout layout = Blueprints.get(building, k.projectRotation);
        BlockPos middle = k.projectPos.offset(layout.width() / 2, 0, layout.depth() / 2);
        k.built.merge(building.name(), 1, Integer::sum);
        k.sites.add(new Kingdom.Site(building.name(), k.projectPos, k.projectRotation.ordinal()));
        for (int i = 0; i < building.capacity() / 2; i++) k.houses.add(middle);
        k.project = "";
        if (building == Building.STABLES) horse(level, k, middle);
        tell(level, k, "Tus constructores han terminado: " + building.label + ".");
    }

    private static void horse(ServerLevel level, Kingdom k, BlockPos pos) {
        Horse horse = EntityType.HORSE.create(level);
        if (horse == null) return;
        horse.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        horse.setTamed(true);
        horse.setOwnerUUID(k.monarch);
        horse.setPersistenceRequired();
        horse.equipSaddle(SoundSource.NEUTRAL);
        level.addFreshEntity(horse);
    }

    private static void tell(ServerLevel level, Kingdom k, String text) {
        ServerPlayer monarch = level.getServer().getPlayerList().getPlayer(k.monarch);
        if (monarch != null) monarch.sendSystemMessage(Component.literal(text));
    }
}
