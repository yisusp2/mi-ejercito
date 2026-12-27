package com.miejercito;

import com.miejercito.reino.Kingdom;
import com.miejercito.reino.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * La jornada. Cada oficio va a su faena (arboles, piedra, agua, ovejas, cultivos o su puesto),
 * trabaja a la vista y al terminar el turno entrega lo producido. Nunca se queda parado.
 */
class WorkGoal extends Goal {
    private enum Mode { WORK, BUILD, GATHER_WOOD, GATHER_STONE, REST }

    private final CitizenEntity citizen;
    @Nullable private BlockPos target;
    private Mode mode = Mode.WORK;
    private int time, travel, shifts;

    WorkGoal(CitizenEntity citizen) {
        this.citizen = citizen;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (citizen.isBaby() || citizen.isFollowing() || citizen.getTradingPlayer() != null
                || citizen.getRandom().nextInt(5) != 0 || !(citizen.level() instanceof ServerLevel level)) return false;
        long hour = level.getDayTime() % 24000L;
        Kingdom kingdom = Realm.get(level.getServer()).byId(citizen.getRealmId());
        if (hour >= 11000 && hour < 12500) {
            if (kingdom == null || kingdom.town == null) return false;
            mode = Mode.REST;
            target = kingdom.town.offset(citizen.getRandom().nextInt(7) - 3, 0, citizen.getRandom().nextInt(7) - 3);
            return true;
        }
        if (hour >= 11000 || citizen.getJob() == CitizenEntity.Job.NONE) return false;
        mode = Mode.WORK;
        if (citizen.getJob() == CitizenEntity.Job.BUILDER && kingdom != null) {
            if (Town.hasProject(level, kingdom)) {
                mode = Mode.BUILD;
                Blueprints.Layout layout = Blueprints.get(Building.valueOf(kingdom.project), kingdom.projectRotation);
                target = kingdom.projectPos.offset(layout.width() / 2, 0, layout.depth() / 2);
                return true;
            }
            // Si faltan materiales, sale a buscarlos
            if (kingdom.lackWood > 0) mode = Mode.GATHER_WOOD;
            else if (kingdom.lackStone > 0) mode = Mode.GATHER_STONE;
        }
        target = switch (mode) {
            case GATHER_WOOD -> findTree(level);
            case GATHER_STONE -> findStone(level);
            default -> findTask(level, kingdom);
        };
        if (target == null) target = base(level, kingdom);
        return true;
    }

    // ---------- Donde trabajar ----------

    private BlockPos findTask(ServerLevel level, @Nullable Kingdom kingdom) {
        BlockPos found = switch (citizen.getJob()) {
            case LUMBERJACK -> findTree(level);
            case MINER -> findStone(level);
            case FISHER -> closest(16, 4, p -> level.getFluidState(p).is(FluidTags.WATER)
                    && level.getBlockState(p.above()).isAir());
            case FARMER -> closest(16, 3, p -> level.getBlockState(p).is(Blocks.FARMLAND));
            case SHEPHERD -> level.getEntitiesOfClass(Sheep.class, citizen.getBoundingBox().inflate(24.0D)).stream()
                    .findAny().map(Sheep::blockPosition).orElse(null);
            default -> null;
        };
        return found != null ? found : base(level, kingdom);
    }

    /** Su edificio del pueblo, su puesto mas cercano o, si no hay, cerca de casa. */
    private BlockPos base(ServerLevel level, @Nullable Kingdom kingdom) {
        if (kingdom != null) {
            for (Kingdom.Site site : kingdom.sites) {
                Building building = Building.valueOf(site.type());
                if (building.job != citizen.getJob() || !site.pos().closerThan(citizen.blockPosition(), 80.0D)) continue;
                Blueprints.Layout layout = Blueprints.get(building,
                        net.minecraft.world.level.block.Rotation.values()[site.rotation()]);
                return site.pos().offset(layout.width() / 2, 0, layout.depth() / 2);
            }
        }
        BlockPos station = citizen.workplace();
        if (station != null) return station;
        BlockPos home = citizen.hasRestriction() ? citizen.getRestrictCenter() : citizen.blockPosition();
        return home.offset(citizen.getRandom().nextInt(9) - 4, 0, citizen.getRandom().nextInt(9) - 4);
    }

    @Nullable
    private BlockPos closest(int radius, int height, java.util.function.Predicate<BlockPos> wanted) {
        return BlockPos.findClosestMatch(citizen.blockPosition(), radius, height, wanted).orElse(null);
    }

    /** Un tronco con hojas naturales encima: las casas de madera no cuentan. */
    private static boolean tree(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).is(BlockTags.LOGS)) return false;
        BlockPos top = pos;
        for (int i = 0; i < 16 && level.getBlockState(top.above()).is(BlockTags.LOGS); i++) top = top.above();
        for (BlockPos near : BlockPos.betweenClosed(top.offset(-1, 0, -1), top.offset(1, 2, 1))) {
            BlockState state = level.getBlockState(near);
            if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)) return true;
        }
        return false;
    }

    @Nullable
    private BlockPos findTree(ServerLevel level) {
        return closest(20, 4, p -> level.getBlockState(p.below()).is(BlockTags.DIRT) && tree(level, p));
    }

    /** Piedra a la vista. Solo se pica de mentira: no deja agujeros. */
    @Nullable
    private BlockPos findStone(ServerLevel level) {
        return closest(16, 6, p -> level.getBlockState(p).is(BlockTags.BASE_STONE_OVERWORLD)
                && (level.getBlockState(p.above()).isAir() || level.getBlockState(p.north()).isAir()
                || level.getBlockState(p.south()).isAir() || level.getBlockState(p.east()).isAir()
                || level.getBlockState(p.west()).isAir()));
    }

    // ---------- La faena ----------

    @Override
    public boolean canContinueToUse() {
        return time > 0 && target != null && !citizen.isFollowing() && citizen.getTradingPlayer() == null;
    }

    @Override
    public void start() {
        time = mode == Mode.BUILD ? 1200 : 400;
        travel = 0;
    }

    @Override
    public void stop() {
        citizen.getNavigation().stop();
        if (target != null && citizen.level() instanceof ServerLevel level) {
            level.destroyBlockProgress(citizen.getId(), target, -1);
        }
        target = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        if (target == null || !(citizen.level() instanceof ServerLevel level)) return;
        double dx = citizen.getX() - target.getX() - 0.5D, dz = citizen.getZ() - target.getZ() - 0.5D;
        boolean far = dx * dx + dz * dz > (mode == Mode.BUILD ? 100.0D : 7.0D);
        // Si no encuentra camino, al cabo de un rato trabaja desde donde esta
        if (far && ++travel < 160) {
            if (travel % 20 == 1) {
                citizen.getNavigation().moveTo(target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D, 0.9D);
            }
            return;
        }
        time--;
        citizen.getNavigation().stop();
        if (mode == Mode.REST) return;
        if (mode == Mode.BUILD) {
            build(level);
            return;
        }
        citizen.getLookControl().setLookAt(target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);
        if (time % 20 == 0) effect(level);
        if (time % 100 == 0) action(level);
        if (time <= 0) finish(level, far);
    }

    private void build(ServerLevel level) {
        if (time % 3 != 0) return;
        Realm realm = Realm.get(level.getServer());
        Kingdom kingdom = realm.byId(citizen.getRealmId());
        BlockPos placed = kingdom == null ? null : Town.step(level, kingdom);
        if (placed == null) {
            time = 0;
            return;
        }
        realm.setDirty();
        citizen.getLookControl().setLookAt(placed.getX() + 0.5D, placed.getY(), placed.getZ() + 0.5D);
        citizen.swing(InteractionHand.MAIN_HAND);
    }

    /** Golpe de herramienta, con sonido y particulas propios de cada faena. */
    private void effect(ServerLevel level) {
        citizen.swing(InteractionHand.MAIN_HAND);
        SoundEvent sound = switch (mode) {
            case GATHER_WOOD -> SoundEvents.WOOD_HIT;
            case GATHER_STONE -> SoundEvents.STONE_HIT;
            default -> switch (citizen.getJob()) {
                case LUMBERJACK -> SoundEvents.WOOD_HIT;
                case MINER -> SoundEvents.STONE_HIT;
                case SMITH, SMELTER -> SoundEvents.ANVIL_LAND;
                case FISHER -> SoundEvents.FISHING_BOBBER_SPLASH;
                case FARMER -> SoundEvents.HOE_TILL;
                default -> null;
            };
        };
        if (sound != null) level.playSound(null, citizen.blockPosition(), sound, SoundSource.NEUTRAL, 0.25F, 1.0F);
        level.sendParticles(citizen.getJob() == CitizenEntity.Job.FISHER ? ParticleTypes.SPLASH
                        : ParticleTypes.HAPPY_VILLAGER, target.getX() + 0.5D, target.getY() + 1.1D,
                target.getZ() + 0.5D, 3, 0.3D, 0.2D, 0.3D, 0.0D);
        if (level.getBlockState(target).is(BlockTags.LOGS) || level.getBlockState(target)
                .is(BlockTags.BASE_STONE_OVERWORLD)) {
            level.destroyBlockProgress(citizen.getId(), target, Math.min(9, (400 - time) / 40));
        }
    }

    private void action(ServerLevel level) {
        switch (citizen.getJob()) {
            case FARMER -> farm(level);
            case HEALER -> level.getEntitiesOfClass(LivingEntity.class, citizen.getBoundingBox().inflate(12.0D),
                            e -> e instanceof Identified && e.getHealth() < e.getMaxHealth()
                                    && !(e instanceof SoldierEntity s && s.isRaider()))
                    .stream().findFirst().ifPresent(hurt -> {
                        hurt.heal(4.0F);
                        level.sendParticles(ParticleTypes.HEART, hurt.getX(), hurt.getEyeY() + 0.5D, hurt.getZ(), 3,
                                0.3D, 0.2D, 0.3D, 0.0D);
                    });
            case SHEPHERD -> level.getEntitiesOfClass(Sheep.class, citizen.getBoundingBox().inflate(10.0D),
                            Sheep::readyForShearing)
                    .stream().findFirst().ifPresent(sheep -> sheep.shear(SoundSource.NEUTRAL));
            default -> {}
        }
    }

    /** Cosecha lo maduro y replanta, abona lo que crece y siembra la tierra vacia. */
    private void farm(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(citizen.blockPosition().offset(-4, -2, -4),
                citizen.blockPosition().offset(4, 2, 4))) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof CropBlock crop) {
                if (crop.isMaxAge(state)) {
                    level.destroyBlock(pos, false);
                    level.setBlock(pos, crop.getStateForAge(0), 3);
                    store(level, Kingdom.Good.FOOD, 1);
                } else {
                    level.setBlock(pos, crop.getStateForAge(Math.min(crop.getMaxAge(), crop.getAge(state) + 1)), 3);
                }
                return;
            }
            if (state.isAir() && level.getBlockState(pos.below()).is(Blocks.FARMLAND)) {
                level.setBlock(pos, Blocks.WHEAT.defaultBlockState(), 3);
                return;
            }
        }
    }

    private void store(ServerLevel level, Kingdom.Good good, int amount) {
        Realm realm = Realm.get(level.getServer());
        Kingdom kingdom = realm.byId(citizen.getRealmId());
        if (kingdom != null) {
            kingdom.add(good, amount);
            realm.setDirty();
        }
    }

    /** Fin del turno: se tala el arbol, se entrega lo recogido o se apunta la produccion. */
    private void finish(ServerLevel level, boolean far) {
        boolean wood = mode == Mode.GATHER_WOOD || mode == Mode.WORK && citizen.getJob() == CitizenEntity.Job.LUMBERJACK;
        int felled = wood && !far && tree(level, target) ? fell(level, target) : 0;
        if (mode == Mode.GATHER_WOOD || mode == Mode.GATHER_STONE) {
            Realm realm = Realm.get(level.getServer());
            Kingdom kingdom = realm.byId(citizen.getRealmId());
            if (kingdom == null) return;
            int amount = 12 + felled;
            if (mode == Mode.GATHER_WOOD) {
                kingdom.add(Kingdom.Good.WOOD, amount);
                kingdom.lackWood = Math.max(0, kingdom.lackWood - amount);
                citizen.announce("+" + amount + " madera para la obra");
            } else {
                kingdom.add(Kingdom.Good.STONE, amount);
                kingdom.lackStone = Math.max(0, kingdom.lackStone - amount);
                citizen.announce("+" + amount + " piedra para la obra");
            }
            realm.setDirty();
            return;
        }
        if (felled > 0) store(level, Kingdom.Good.WOOD, felled);
        // Se entrega cada dos turnos
        if (++shifts % 2 == 0) citizen.work(level.getServer());
    }

    /** Tala el tronco entero y replanta. */
    private int fell(ServerLevel level, BlockPos base) {
        Block log = level.getBlockState(base).getBlock();
        int count = 0;
        for (BlockPos pos = base; count < 16 && level.getBlockState(pos).is(log); pos = pos.relative(Direction.UP)) {
            level.destroyBlock(pos, false);
            count++;
        }
        Block sapling = log == Blocks.SPRUCE_LOG ? Blocks.SPRUCE_SAPLING : log == Blocks.BIRCH_LOG ? Blocks.BIRCH_SAPLING
                : log == Blocks.ACACIA_LOG ? Blocks.ACACIA_SAPLING : log == Blocks.JUNGLE_LOG ? Blocks.JUNGLE_SAPLING
                : Blocks.OAK_SAPLING;
        if (level.getBlockState(base.below()).is(BlockTags.DIRT)) level.setBlock(base, sapling.defaultBlockState(), 3);
        return count;
    }
}
