package com.miejercito;

import com.miejercito.reino.Kingdom;
import com.miejercito.reino.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.EnumSet;

/** La jornada: ir al puesto y hacer algo visible; al atardecer, reunirse en la plaza. */
class WorkGoal extends Goal {
    private final CitizenEntity citizen;
    @Nullable private BlockPos target;
    private int time;
    private boolean building, resting;

    WorkGoal(CitizenEntity citizen) {
        this.citizen = citizen;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (citizen.isBaby() || citizen.isFollowing() || citizen.getRandom().nextInt(20) != 0
                || !(citizen.level() instanceof ServerLevel level)) return false;
        long hour = level.getDayTime() % 24000L;
        Kingdom kingdom = Realm.get(level.getServer()).byId(citizen.getRealmId());
        building = resting = false;
        if (hour >= 11000 && hour < 12500) {
            if (kingdom == null || kingdom.town == null) return false;
            resting = true;
            target = kingdom.town.offset(citizen.getRandom().nextInt(7) - 3, 0, citizen.getRandom().nextInt(7) - 3);
            return true;
        }
        if (hour >= 11000) return false;
        if (citizen.getJob() == CitizenEntity.Job.BUILDER && kingdom != null
                && Town.hasProject(level, kingdom)) {
            building = true;
            Blueprints.Layout layout = Blueprints.get(Building.valueOf(kingdom.project), kingdom.projectRotation);
            target = kingdom.projectPos.offset(layout.width() / 2, 0, layout.depth() / 2);
            return true;
        }
        target = citizen.workplace();
        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        return time > 0 && target != null && !citizen.isFollowing() && citizen.getTradingPlayer() == null;
    }

    @Override
    public void start() { time = building ? 1200 : 500; }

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
        time--;
        double dx = citizen.getX() - target.getX() - 0.5D, dz = citizen.getZ() - target.getZ() - 0.5D;
        double distance = dx * dx + dz * dz;
        // Si no encuentra camino hasta la obra, al cabo de un rato trabaja desde donde esta
        boolean farButBuilding = building && time < 1000 && distance < 16384.0D;
        if (distance > (building ? 100.0D : 6.0D) && !farButBuilding) {
            if (time % 20 == 0) {
                citizen.getNavigation().moveTo(target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D, 0.9D);
            }
            return;
        }
        citizen.getNavigation().stop();
        if (resting) return;
        if (building) {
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
            return;
        }
        citizen.getLookControl().setLookAt(target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);
        if (time % 30 == 0) {
            citizen.swing(InteractionHand.MAIN_HAND);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX() + 0.5D, target.getY() + 1.1D,
                    target.getZ() + 0.5D, 2, 0.3D, 0.2D, 0.3D, 0.0D);
        }
        if (time % 100 == 0) action(level);
    }

    private void action(ServerLevel level) {
        switch (citizen.getJob()) {
            case FARMER -> harvest(level);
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

    /** Cosecha un cultivo maduro cercano y lo vuelve a plantar. */
    private void harvest(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(citizen.blockPosition().offset(-5, -2, -5),
                citizen.blockPosition().offset(5, 2, 5))) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) {
                level.destroyBlock(pos, false);
                level.setBlock(pos, crop.getStateForAge(0), 3);
                Realm realm = Realm.get(level.getServer());
                Kingdom kingdom = realm.byId(citizen.getRealmId());
                if (kingdom != null) {
                    kingdom.add(Kingdom.Good.FOOD, 1);
                    realm.setDirty();
                }
                return;
            }
        }
    }
}
