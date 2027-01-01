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
            if (!enabled.getAsBoolean() || npc.getTarget() != null || Talks.busy(npc) || !npc.level().isNight()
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
        private boolean met, talking;

        Chat(PathfinderMob npc, BooleanSupplier enabled) {
            this.npc = npc;
            this.enabled = enabled;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!enabled.getAsBoolean() || npc.getTarget() != null || SocialConfig.chatty() == 0
                    || npc.getRandom().nextInt(Math.max(10, 30000 / SocialConfig.chatty())) != 0 || Talks.busy(npc)) return false;
            List<LivingEntity> others = npc.level().getEntitiesOfClass(LivingEntity.class,
                    npc.getBoundingBox().inflate(8.0D, 3.0D, 8.0D),
                    e -> e != npc && e.isAlive() && (e instanceof Identified || e instanceof AbstractVillager) && !Talks.busy(e) && !Conversations.occupied(e));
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
            met = talking = false;
        }

        @Override
        public void stop() {
            friend = null;
            Talks.stop(npc);
        }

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
                // Si se les oye, se quedan hasta que acaben de hablar
                int rest = Social.meet(npc, friend);
                talking = rest > 100;
                time = Math.max(time, rest);
            }
            if (talking && !Talks.busy(npc)) time = Math.min(time, 20);
            if (time % 60 == 0 && npc.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.NOTE, npc.getX(), npc.getEyeY() + 0.6D, npc.getZ(), 1,
                        0.2D, 0.1D, 0.2D, 0.0D);
            }
        }
    }

    /**
     * El tiempo libre: ir a la plaza, pasar por casa o dar un paseo largo, y quedarse alli un rato.
     * Al mediodia tiran sobre todo hacia la plaza y al atardecer hacia casa.
     */
    static class Outing extends Goal {
        private final CitizenEntity npc;
        @Nullable private BlockPos destination;
        private int time, pause, next;

        Outing(CitizenEntity npc) {
            this.npc = npc;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (npc.tickCount < next || npc.level().isNight()) return false;
            next = npc.tickCount + 100 + npc.getRandom().nextInt(300);
            destination = choose();
            return destination != null;
        }

        @Nullable
        private BlockPos choose() {
            long hour = npc.level().getDayTime() % 24000L;
            BlockPos plaza = npc.plaza(), home = npc.hasRestriction() ? npc.getRestrictCenter() : null;
            int toPlaza = hour >= 5500 && hour < 7500 ? 60 : 30, toHome = hour >= 10500 ? 40 : 15;
            int roll = npc.getRandom().nextInt(100);
            BlockPos base = roll < toPlaza ? plaza : roll < toPlaza + toHome ? home : null;
            if (base != null && npc.isWithinRestriction(base)) {
                return base.offset(npc.getRandom().nextInt(9) - 4, 0, npc.getRandom().nextInt(9) - 4);
            }
            net.minecraft.world.phys.Vec3 walk = net.minecraft.world.entity.ai.util.LandRandomPos.getPos(npc, 20, 5);
            return walk == null ? null : BlockPos.containing(walk);
        }

        @Override
        public void start() {
            time = 600;
            pause = 100 + npc.getRandom().nextInt(400);
            npc.getNavigation().moveTo(destination.getX() + 0.5D, destination.getY(), destination.getZ() + 0.5D, 0.75D);
        }

        @Override
        public boolean canContinueToUse() {
            return time > 0 && pause > 0 && !npc.level().isNight() && npc.getTradingPlayer() == null;
        }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            time--;
            if (!npc.getNavigation().isDone()) return;
            // Ya ha llegado: se queda un rato mirando lo que pasa
            pause--;
            if (npc.getRandom().nextInt(60) == 0) {
                npc.getLookControl().setLookAt(npc.getX() + npc.getRandom().nextInt(9) - 4, npc.getEyeY(),
                        npc.getZ() + npc.getRandom().nextInt(9) - 4);
            }
        }

        @Override
        public void stop() { npc.getNavigation().stop(); }
    }
}
