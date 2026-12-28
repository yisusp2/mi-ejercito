package com.miejercito;

import com.miejercito.reino.Kingdom;
import com.miejercito.reino.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

/**
 * La jornada, como la de un aldeano: va a su mesa de oficio y trabaja delante de ella.
 * Despues lleva lo producido a sus cofres. El constructor ademas sale a levantar las obras.
 */
class WorkGoal extends Goal {
    private enum Mode { WORK, BUILD, DEPOSIT, REST }

    private final CitizenEntity citizen;
    @Nullable private BlockPos target;
    private Mode mode = Mode.WORK;
    private int time, travel, shifts, retryDeposit;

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
        if (hour >= 11000 && hour < 12500 && citizen.getInventory().isEmpty()) {
            if (kingdom == null || kingdom.town == null) return false;
            mode = Mode.REST;
            target = kingdom.town.offset(citizen.getRandom().nextInt(7) - 3, 0, citizen.getRandom().nextInt(7) - 3);
            return true;
        }
        BlockPos station = citizen.getJobSite();
        if (hour >= 12500 || station == null) return false;
        if (kingdom != null && !citizen.getInventory().isEmpty() && citizen.tickCount >= retryDeposit) {
            List<BlockPos> chests = Storage.chestsFor(level, kingdom, station);
            if (chests.isEmpty()) {
                citizen.warn("No tengo ningún cofre donde guardar lo mío.");
                retryDeposit = citizen.tickCount + 600;
            } else {
                mode = Mode.DEPOSIT;
                target = chests.get(0);
                return true;
            }
        }
        if (hour >= 11000) return false;
        if (kingdom != null && citizen.getJob() == CitizenEntity.Job.BUILDER && Town.hasProject(level, kingdom)) {
            mode = Mode.BUILD;
            Blueprints.Layout layout = Blueprints.get(Building.valueOf(kingdom.project), kingdom.projectRotation);
            target = kingdom.projectPos.offset(layout.width() / 2, 0, layout.depth() / 2);
            return true;
        }
        mode = Mode.WORK;
        target = station;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return time > 0 && target != null && !citizen.isFollowing() && citizen.getTradingPlayer() == null
                && (mode != Mode.WORK || target.equals(citizen.getJobSite()));
    }

    @Override
    public void start() {
        time = switch (mode) {
            case BUILD -> 1200;
            case DEPOSIT -> 30;
            default -> 400;
        };
        travel = 0;
    }

    @Override
    public void stop() {
        citizen.getNavigation().stop();
        target = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        if (target == null || !(citizen.level() instanceof ServerLevel level)) return;
        double dx = citizen.getX() - target.getX() - 0.5D, dz = citizen.getZ() - target.getZ() - 0.5D;
        boolean far = mode == Mode.BUILD ? dx * dx + dz * dz > 100.0D
                : dx * dx + dz * dz > 3.0D || Math.abs(citizen.getY() - target.getY()) > 1.6D;
        if (far) {
            if (++travel % 20 == 1) {
                Path path = citizen.getNavigation().createPath(target, 1);
                if (path != null) citizen.getNavigation().moveTo(path, 0.9D);
            }
            // La obra se puede dirigir desde lejos; la mesa y el cofre hay que tocarlos
            if (mode == Mode.BUILD && travel > 160) far = false;
            else {
                if (travel > 400) {
                    if (mode == Mode.DEPOSIT) retryDeposit = citizen.tickCount + 600;
                    time = 0;
                }
                return;
            }
        }
        time--;
        citizen.getNavigation().stop();
        if (mode == Mode.REST) return;
        if (mode == Mode.BUILD) {
            build(level);
            return;
        }
        citizen.getLookControl().setLookAt(target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);
        if (mode == Mode.DEPOSIT) {
            if (time == 20) deposit(level);
            return;
        }
        if (time % 40 == 0) effect(level);
        if (time % 100 == 0) action(level);
        // Se produce cada dos turnos
        if (time <= 0 && ++shifts % 2 == 0) citizen.work(level);
    }

    private void deposit(ServerLevel level) {
        Realm realm = Realm.get(level.getServer());
        Kingdom kingdom = realm.byId(citizen.getRealmId());
        BlockPos station = citizen.getJobSite();
        if (kingdom == null || station == null) return;
        citizen.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, target, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.4F, 1.0F);
        if (!citizen.unload(level, Storage.chestsFor(level, kingdom, station))) {
            citizen.warn("No me queda sitio en los cofres.");
            retryDeposit = citizen.tickCount + 1200;
        }
        realm.setDirty();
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

    /** Golpe de trabajo sobre la mesa. */
    private void effect(ServerLevel level) {
        citizen.swing(InteractionHand.MAIN_HAND);
        SoundEvent sound = switch (citizen.getJob()) {
            case LUMBERJACK, BUILDER -> SoundEvents.WOOD_HIT;
            case MINER -> SoundEvents.STONE_HIT;
            case SMITH, SMELTER -> SoundEvents.ANVIL_LAND;
            case FISHER -> SoundEvents.FISHING_BOBBER_SPLASH;
            case FARMER -> SoundEvents.HOE_TILL;
            case LIBRARIAN -> SoundEvents.BOOK_PAGE_TURN;
            case TAILOR -> SoundEvents.WOOL_PLACE;
            case ALCHEMIST -> SoundEvents.BREWING_STAND_BREW;
            default -> null;
        };
        if (sound != null) level.playSound(null, citizen.blockPosition(), sound, SoundSource.NEUTRAL, 0.25F, 1.0F);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX() + 0.5D, target.getY() + 1.1D,
                target.getZ() + 0.5D, 3, 0.3D, 0.2D, 0.3D, 0.0D);
    }

    /** Lo que ademas hace a su alrededor sin separarse de la mesa. */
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
            default -> {}
        }
    }

    /** Cuida los cultivos pegados a su mesa: replanta lo maduro y abona lo demas. */
    private void farm(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(citizen.blockPosition().offset(-4, -2, -4),
                citizen.blockPosition().offset(4, 2, 4))) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof CropBlock crop) {
                if (crop.isMaxAge(state)) {
                    level.destroyBlock(pos, false);
                    level.setBlock(pos, crop.getStateForAge(0), 3);
                    citizen.getInventory().addItem(ModContent.GRAIN.get().getDefaultInstance());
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
}
