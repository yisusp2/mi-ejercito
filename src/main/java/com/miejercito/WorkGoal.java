package com.miejercito;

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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * La jornada, como la de un aldeano: va a su mesa de oficio y trabaja delante de ella un rato,
 * descansa, y por la tarde lleva lo producido a sus cofres. Entre turnos hace vida normal.
 */
class WorkGoal extends Goal {
    private enum Mode { WORK, DEPOSIT }

    private final CitizenEntity citizen;
    @Nullable private BlockPos target;
    private Mode mode = Mode.WORK;
    private int time, travel, retryDeposit, nextShift;

    WorkGoal(CitizenEntity citizen) {
        this.citizen = citizen;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (citizen.isBaby() || citizen.getTradingPlayer() != null || Talks.busy(citizen) || Conversations.occupied(citizen) || citizen.getRandom().nextInt(5) != 0
                || !(citizen.level() instanceof ServerLevel level)) return false;
        long hour = level.getDayTime() % 24000L;
        BlockPos station = citizen.getJobSite();
        if (hour >= 12500 || station == null) return false;
        if (!citizen.getInventory().isEmpty() && citizen.tickCount >= retryDeposit) {
            List<BlockPos> chests = Storage.chestsFor(level, station);
            if (chests.isEmpty()) {
                citizen.warn("No tengo ningún cofre donde guardar lo mío.");
                retryDeposit = citizen.tickCount + 600;
            } else {
                mode = Mode.DEPOSIT;
                target = chests.get(0);
                return true;
            }
        }
        // Cada uno empieza y acaba a su hora, para que no se muevan todos a la vez
        long own = hour - citizen.getId() % 7 * 100L;
        boolean shiftHours = own >= 1500 && own < 5500 || own >= 7500 && own < 10500;
        if (!shiftHours || citizen.tickCount < nextShift) return false;
        mode = Mode.WORK;
        target = station;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return time > 0 && target != null && citizen.getTradingPlayer() == null
                && (mode != Mode.WORK || target.equals(citizen.getJobSite()));
    }

    @Override
    public void start() {
        time = mode == Mode.DEPOSIT ? 30 : 240 + citizen.getRandom().nextInt(200);
        travel = 0;
    }

    @Override
    public void stop() {
        citizen.getNavigation().stop();
        // Tras un turno (o si no ha podido llegar) toca un buen descanso antes del siguiente
        if (mode == Mode.WORK) nextShift = citizen.tickCount + 1800 + citizen.getRandom().nextInt(1800);
        target = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        if (target == null || !(citizen.level() instanceof ServerLevel level)) return;
        double dx = citizen.getX() - target.getX() - 0.5D, dz = citizen.getZ() - target.getZ() - 0.5D;
        boolean far = dx * dx + dz * dz > 3.0D || Math.abs(citizen.getY() - target.getY()) > 1.6D;
        if (far) {
            if (++travel % 20 == 1) {
                Path path = citizen.getNavigation().createPath(target, 1);
                if (path != null) citizen.getNavigation().moveTo(path, 0.9D);
            }
            if (travel > 400) {
                if (mode == Mode.DEPOSIT) retryDeposit = citizen.tickCount + 600;
                time = 0;
            }
            return;
        }
        time--;
        citizen.getNavigation().stop();
        citizen.getLookControl().setLookAt(target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);
        if (mode == Mode.DEPOSIT) {
            if (time == 20) deposit(level);
            return;
        }
        if (time % 40 == 0) effect(level);
        if (time % 100 == 0) action(level);
        if (time <= 0) citizen.work();
    }

    private void deposit(ServerLevel level) {
        BlockPos station = citizen.getJobSite();
        if (station == null) return;
        citizen.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, target, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.4F, 1.0F);
        if (!citizen.unload(level, Storage.chestsFor(level, station))) {
            citizen.warn("No me queda sitio en los cofres.");
            retryDeposit = citizen.tickCount + 1200;
        }
    }

    /** Golpe de trabajo sobre la mesa. */
    private void effect(ServerLevel level) {
        citizen.swing(InteractionHand.MAIN_HAND);
        SoundEvent sound = switch (citizen.getJob()) {
            case FLETCHER, CARTOGRAPHER -> SoundEvents.WOOD_HIT;
            case MASON -> SoundEvents.STONE_HIT;
            case ARMORER, WEAPONSMITH, TOOLSMITH -> SoundEvents.ANVIL_LAND;
            case FISHER -> SoundEvents.FISHING_BOBBER_SPLASH;
            case FARMER -> SoundEvents.HOE_TILL;
            case LIBRARIAN -> SoundEvents.BOOK_PAGE_TURN;
            case SHEPHERD, LEATHERWORKER -> SoundEvents.WOOL_PLACE;
            case CLERIC -> SoundEvents.BREWING_STAND_BREW;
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
            case CLERIC -> level.getEntitiesOfClass(LivingEntity.class, citizen.getBoundingBox().inflate(12.0D),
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
                    citizen.getInventory().addItem(new ItemStack(Items.WHEAT));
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
