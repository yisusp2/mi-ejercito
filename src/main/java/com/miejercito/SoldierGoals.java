package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

import java.util.EnumSet;

public final class SoldierGoals {
    private SoldierGoals() {}

    static class Melee extends MeleeAttackGoal {
        private final SoldierEntity soldier;

        Melee(SoldierEntity soldier) {
            super(soldier, 1.2D, true);
            this.soldier = soldier;
        }

        @Override
        public boolean canUse() {
            return soldier.getOrder() != Order.STAY && !soldier.isRanged() && super.canUse() && !soldier.isCaster();
        }

        @Override
        public boolean canContinueToUse() {
            return soldier.getOrder() != Order.STAY && !soldier.isRanged() && super.canContinueToUse();
        }

        @Override
        protected double getAttackReachSqr(LivingEntity target) {
            // Desde el caballo hace falta mas alcance
            return super.getAttackReachSqr(target) + (soldier.isPassenger() ? 6.0D : 0.0D);
        }
    }

    static class Ranged extends Goal {
        private final SoldierEntity soldier;
        private int cooldown;

        Ranged(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = soldier.getTarget();
            return target != null && target.isAlive() && (soldier.isRanged() || soldier.isCaster());
        }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() {
            soldier.setAggressive(true);
            cooldown = 20;
        }

        @Override
        public void stop() {
            soldier.setAggressive(false);
        }

        @Override
        public void tick() {
            LivingEntity target = soldier.getTarget();
            if (target == null) return;
            boolean sees = soldier.getSensing().hasLineOfSight(target);
            double range = soldier.attackRange();
            boolean inRange = soldier.distanceToSqr(target) < range * range;
            boolean needsSight = soldier.needsLineOfSight();
            soldier.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (soldier.getOrder() == Order.STAY || ((sees || !needsSight) && inRange)) {
                soldier.getNavigation().stop();
            } else {
                soldier.getNavigation().moveTo(target, 1.0D);
            }
            if (cooldown > 0) cooldown--;
            if (cooldown == 0 && inRange && (sees || !needsSight) && soldier.isRanged()) {
                soldier.shoot(target);
                cooldown = soldier.reloadTime();
            }
        }
    }

    static class FollowOwner extends Goal {
        private final SoldierEntity soldier;
        private int recalc;

        FollowOwner(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        private boolean shouldFollow(double minDistance) {
            Player owner = soldier.getOwnerPlayer();
            return soldier.getOrder() == Order.FOLLOW && !soldier.hasForcedTarget()
                    && owner != null && !owner.isSpectator()
                    && soldier.distanceToSqr(owner) > minDistance * minDistance;
        }

        @Override
        public boolean canUse() { return shouldFollow(6.0D); }

        @Override
        public boolean canContinueToUse() { return shouldFollow(3.0D); }

        @Override
        public void start() { recalc = 0; }

        @Override
        public void stop() { soldier.getNavigation().stop(); }

        @Override
        public void tick() {
            Player owner = soldier.getOwnerPlayer();
            if (owner == null || --recalc > 0) return;
            recalc = adjustedTickDelay(10);
            if (soldier.distanceToSqr(owner) > 24 * 24) {
                teleportNear(owner);
            } else {
                soldier.getNavigation().moveTo(owner, 1.2D);
            }
        }

        private void teleportNear(Player owner) {
            BlockPos base = owner.blockPosition();
            for (int i = 0; i < 10; i++) {
                BlockPos pos = base.offset(soldier.getRandom().nextInt(7) - 3, 0,
                        soldier.getRandom().nextInt(7) - 3);
                if (WalkNodeEvaluator.getBlockPathTypeStatic(soldier.level(), pos.mutable()) != BlockPathTypes.WALKABLE) {
                    continue;
                }
                double x = pos.getX() + 0.5D, y = pos.getY(), z = pos.getZ() + 0.5D;
                if (soldier.level().noCollision(soldier, soldier.getBoundingBox()
                        .move(x - soldier.getX(), y - soldier.getY(), z - soldier.getZ()))) {
                    // Si va montado se teletransporta junto con el caballo
                    soldier.getRootVehicle().moveTo(x, y, z, soldier.getYRot(), soldier.getXRot());
                    soldier.getNavigation().stop();
                    return;
                }
            }
        }
    }

    static class ReturnToPost extends Goal {
        private final SoldierEntity soldier;
        private int recalc;

        ReturnToPost(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (soldier.getOrder() != Order.GUARD || soldier.getTarget() != null) return false;
            BlockPos p = soldier.getGuardPos();
            double dx = soldier.getX() - p.getX() - 0.5D, dz = soldier.getZ() - p.getZ() - 0.5D;
            return dx * dx + dz * dz > (soldier.isPassenger() ? 6.0D : 2.5D)
                    || Math.abs(soldier.getY() - p.getY()) > 3.0D;
        }

        @Override
        public void start() { recalc = 0; }

        @Override
        public void stop() { soldier.getNavigation().stop(); }

        @Override
        public void tick() {
            if (--recalc > 0) return;
            recalc = adjustedTickDelay(20);
            BlockPos p = soldier.getGuardPos();
            soldier.getNavigation().moveTo(p.getX() + 0.5D, p.getY(), p.getZ() + 0.5D, 1.1D);
        }
    }

    /** Ataca a quien golpea al duenio. */
    static class DefendOwner extends TargetGoal {
        private final SoldierEntity soldier;
        private LivingEntity enemy;
        private int timestamp;

        DefendOwner(SoldierEntity soldier) {
            super(soldier, false);
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            Player owner = soldier.getOwnerPlayer();
            if (owner == null || soldier.getCombatMode() == CombatMode.PASSIVE || soldier.hasForcedTarget()) return false;
            enemy = owner.getLastHurtByMob();
            return owner.getLastHurtByMobTimestamp() != timestamp
                    && canAttack(enemy, TargetingConditions.DEFAULT);
        }

        @Override
        public void start() {
            soldier.setTarget(enemy);
            Player owner = soldier.getOwnerPlayer();
            if (owner != null) timestamp = owner.getLastHurtByMobTimestamp();
            super.start();
        }
    }

    /** Ataca a lo que el duenio golpea. */
    static class AssistOwner extends TargetGoal {
        private final SoldierEntity soldier;
        private LivingEntity enemy;
        private int timestamp;

        AssistOwner(SoldierEntity soldier) {
            super(soldier, false);
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            Player owner = soldier.getOwnerPlayer();
            if (owner == null || soldier.getCombatMode() == CombatMode.PASSIVE || soldier.hasForcedTarget()) return false;
            enemy = owner.getLastHurtMob();
            return owner.getLastHurtMobTimestamp() != timestamp
                    && canAttack(enemy, TargetingConditions.DEFAULT);
        }

        @Override
        public void start() {
            soldier.setTarget(enemy);
            Player owner = soldier.getOwnerPlayer();
            if (owner != null) timestamp = owner.getLastHurtMobTimestamp();
            super.start();
        }
    }

    /** Los arqueros recorren el adarve a un lado y otro de su puesto, sin bajarse de la muralla. */
    static class Beat extends Goal {
        private final SoldierEntity soldier;
        private int wait, side = 1;

        Beat(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!soldier.walksBeat() || soldier.getTarget() != null || !soldier.getNavigation().isDone()) return false;
            if (wait > 0) {
                wait--;
                return false;
            }
            return true;
        }

        @Override
        public void start() {
            wait = 5 + soldier.getRandom().nextInt(20);
            side = -side;
            BlockPos post = soldier.getGuardPos();
            // La tangente de la muralla es perpendicular a hacia donde vigila
            double angle = soldier.watchYaw() * net.minecraft.util.Mth.DEG_TO_RAD;
            double tx = Math.cos(angle) * side, tz = Math.sin(angle) * side;
            BlockPos far = post;
            for (int i = 1; i <= 12; i++) {
                BlockPos next = post.offset((int) Math.round(tx * i), 0, (int) Math.round(tz * i));
                if (!walkable(next)) break;
                far = next;
            }
            soldier.getNavigation().moveTo(far.getX() + 0.5D, far.getY(), far.getZ() + 0.5D, 0.6D);
        }

        private boolean walkable(BlockPos pos) {
            var level = soldier.level();
            return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                    && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                    && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty();
        }

        @Override
        public boolean canContinueToUse() {
            return soldier.walksBeat() && soldier.getTarget() == null && !soldier.getNavigation().isDone();
        }
    }

    /** La guardia de las ciudades recorre su zona en vez de quedarse plantada. */
    static class Patrol extends Goal {
        private final SoldierEntity soldier;
        private int wait;

        Patrol(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!soldier.patrols() || soldier.getTarget() != null || !soldier.getNavigation().isDone()) return false;
            if (wait > 0) {
                wait--;
                return false;
            }
            return true;
        }

        @Override
        public void start() {
            wait = 10 + soldier.getRandom().nextInt(40);
            net.minecraft.world.phys.Vec3 to = net.minecraft.world.entity.ai.util.LandRandomPos.getPos(soldier, 14, 4);
            if (to != null) soldier.getNavigation().moveTo(to.x, to.y, to.z, 0.7D);
        }

        @Override
        public boolean canContinueToUse() {
            return soldier.patrols() && soldier.getTarget() == null && !soldier.getNavigation().isDone();
        }
    }

    /** El centinela barre el horizonte con la mirada. */
    static class Watch extends Goal {
        private final SoldierEntity soldier;

        Watch(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.LOOK));
        }

        @Override
        public boolean canUse() { return soldier.isSentry() && soldier.getTarget() == null; }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            float yaw = soldier.watchYaw() + net.minecraft.util.Mth.sin((soldier.tickCount + soldier.getId() * 17) / 60.0F) * 60.0F;
            double x = soldier.getX() - net.minecraft.util.Mth.sin(yaw * net.minecraft.util.Mth.DEG_TO_RAD) * 12.0D;
            double z = soldier.getZ() + net.minecraft.util.Mth.cos(yaw * net.minecraft.util.Mth.DEG_TO_RAD) * 12.0D;
            soldier.getLookControl().setLookAt(x, soldier.getEyeY() - 2.0D, z);
        }
    }
}
