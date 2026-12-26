package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.npc.AbstractVillager;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Vida diaria compartida por ciudadanos y soldados libres. */
final class NpcGoals {
    private NpcGoals() {}

    /** De noche vuelve a casa. */
    static class HomeAtNight extends Goal {
        private final PathfinderMob npc;
        private final BooleanSupplier enabled;

        HomeAtNight(PathfinderMob npc, BooleanSupplier enabled) {
            this.npc = npc;
            this.enabled = enabled;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!enabled.getAsBoolean() || npc.getTarget() != null || !npc.level().isNight()
                    || !npc.hasRestriction()) return false;
            return npc.blockPosition().distSqr(npc.getRestrictCenter()) > 9.0D;
        }

        @Override
        public boolean canContinueToUse() {
            return enabled.getAsBoolean() && npc.getTarget() == null && !npc.getNavigation().isDone();
        }

        @Override
        public void start() {
            BlockPos home = npc.getRestrictCenter();
            npc.getNavigation().moveTo(home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D, 0.9D);
        }
    }

    /** De vez en cuando se acerca a otro NPC a charlar. */
    static class Chat extends Goal {
        private final PathfinderMob npc;
        private final BooleanSupplier enabled;
        @Nullable private LivingEntity friend;
        private int time;
        private boolean met;

        Chat(PathfinderMob npc, BooleanSupplier enabled) {
            this.npc = npc;
            this.enabled = enabled;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!enabled.getAsBoolean() || npc.getTarget() != null || npc.getRandom().nextInt(300) != 0) return false;
            List<LivingEntity> others = npc.level().getEntitiesOfClass(LivingEntity.class,
                    npc.getBoundingBox().inflate(8.0D, 3.0D, 8.0D),
                    e -> e != npc && e.isAlive() && (e instanceof Identified || e instanceof AbstractVillager));
            if (others.isEmpty()) return false;
            friend = others.get(npc.getRandom().nextInt(others.size()));
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return time > 0 && friend != null && friend.isAlive() && enabled.getAsBoolean() && npc.getTarget() == null;
        }

        @Override
        public void start() {
            time = 120;
            met = false;
        }

        @Override
        public void stop() { friend = null; }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            if (friend == null) return;
            time--;
            npc.getLookControl().setLookAt(friend, 30.0F, 30.0F);
            if (npc.distanceToSqr(friend) > 5.0D) {
                if (time % 10 == 0) npc.getNavigation().moveTo(friend, 0.8D);
                return;
            }
            npc.getNavigation().stop();
            if (friend instanceof PathfinderMob other && other.getTarget() == null) {
                other.getNavigation().stop();
                other.getLookControl().setLookAt(npc, 30.0F, 30.0F);
            }
            if (!met) {
                met = true;
                Social.meet(npc, friend);
            }
            if (time % 40 == 0 && npc.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.NOTE, npc.getX(), npc.getEyeY() + 0.6D, npc.getZ(), 1,
                        0.2D, 0.1D, 0.2D, 0.0D);
            }
        }
    }
}
