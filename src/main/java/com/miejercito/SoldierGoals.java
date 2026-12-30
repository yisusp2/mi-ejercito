package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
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

    /**
     * Combate a distancia. Los arqueros se ponen a cubierto mientras tensan, salen a un sitio con
     * el tiro limpio para disparar y nunca sueltan la flecha contra un bloque.
     */
    static class Ranged extends Goal {
        private final SoldierEntity soldier;
        private int cooldown, think, retry, blind;
        private boolean clear;
        @Nullable private BlockPos cover, firing;
        private Vec3 last = Vec3.ZERO, motion = Vec3.ZERO;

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
            cooldown = 12;
            think = retry = blind = 0;
            cover = firing = null;
            LivingEntity target = soldier.getTarget();
            last = target == null ? Vec3.ZERO : target.position();
            motion = Vec3.ZERO;
        }

        @Override
        public void stop() {
            soldier.setAggressive(false);
            soldier.getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity target = soldier.getTarget();
            if (target == null) return;
            // El servidor no sabe la velocidad de un jugador: se mide
            Vec3 step = target.position().subtract(last);
            last = target.position();
            if (step.lengthSqr() < 1.0D) motion = motion.scale(0.6D).add(step.scale(0.4D));
            double range = soldier.attackRange();
            boolean inRange = soldier.distanceToSqr(target) < range * range;
            soldier.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (cooldown > 0) cooldown--;

            if (soldier.usesArrows()) {
                // En cuanto esta cargado y hay tiro, dispara: moverse va despues
                if (cooldown == 0 && inRange && --retry <= 0) {
                    clear = soldier.shoot(target, motion);
                    if (clear) cooldown = soldier.reloadTime();
                    else retry = 3;
                }
                if (--think <= 0) {
                    think = 6;
                    if (cooldown > 0) clear = soldier.aim(target, soldier.getEyePosition(), motion) != null;
                    blind = clear && inRange ? 0 : blind + 1;
                    move(target, inRange);
                }
                return;
            }
            boolean sees = soldier.getSensing().hasLineOfSight(target);
            boolean needsSight = soldier.needsLineOfSight();
            if (soldier.getOrder() == Order.STAY || ((sees || !needsSight) && inRange)) {
                soldier.getNavigation().stop();
            } else {
                soldier.getNavigation().moveTo(target, 1.0D);
            }
            if (cooldown == 0 && inRange && (sees || !needsSight) && soldier.isRanged()) {
                soldier.shoot(target, motion);
                cooldown = soldier.reloadTime();
            }
        }

        private void move(LivingEntity target, boolean inRange) {
            boolean sentry = soldier.walksBeat();
            if (soldier.getOrder() == Order.STAY && !sentry) return; // quieto es quieto
            Player invader = target instanceof Player player && soldier.besieges(player) ? player : null;
            // Un arquero de muralla sin tiro desde arriba durante unos segundos baja a buscarlo
            boolean down = sentry && invader != null
                    && (soldier.getY() < soldier.getGuardPos().getY() - 1 || blind > 10);
            boolean close = soldier.distanceToSqr(target) < 25.0D;
            if (cooldown > 12 && !close && clear) {
                // Mientras tensa, a cubierto si lo tiene a un paso
                if (cover == null || !hidden(target, cover)) cover = find(target, 3, false);
                if (cover != null) go(cover);
                return;
            }
            cover = null;
            if (clear && inRange) {
                firing = soldier.blockPosition();
                soldier.getNavigation().stop();
                return;
            }
            // Sin tiro limpio: vuelve al ultimo sitio bueno, busca otro o se acerca
            if (firing != null && !firing.equals(soldier.blockPosition()) && shootsFrom(target, firing)) {
                go(firing);
                return;
            }
            BlockPos spot = find(target, sentry && !down ? 9 : 5, true);
            if (spot != null) {
                firing = spot;
                go(spot);
                return;
            }
            if (sentry && !down) return;
            Vec3 post = invader == null ? null : WarPlan.post(soldier, invader);
            if (post != null && soldier.distanceToSqr(post) > 4.0D) {
                soldier.getNavigation().moveTo(post.x, post.y, post.z, 1.15D);
            } else {
                soldier.getNavigation().moveTo(target, 1.1D);
            }
        }

        private void go(BlockPos pos) {
            soldier.getNavigation().moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 1.0D);
        }

        /** El objetivo no ve a alguien que este ahi de pie. */
        private boolean hidden(LivingEntity target, BlockPos pos) {
            Vec3 head = new Vec3(pos.getX() + 0.5D, pos.getY() + 1.5D, pos.getZ() + 0.5D);
            return soldier.level().clip(new ClipContext(target.getEyePosition(), head, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, soldier)).getType() != HitResult.Type.MISS;
        }

        private boolean shootsFrom(LivingEntity target, BlockPos pos) {
            Vec3 eye = new Vec3(pos.getX() + 0.5D, pos.getY() + soldier.getEyeHeight(), pos.getZ() + 0.5D);
            return soldier.aim(target, eye, Vec3.ZERO) != null;
        }

        /** El sitio mas cercano desde el que disparar, o en el que esconderse. */
        @Nullable
        private BlockPos find(LivingEntity target, int radius, boolean toShoot) {
            BlockPos from = soldier.blockPosition(), best = null;
            double bestDistance = Double.MAX_VALUE;
            for (int i = 0; i < 24; i++) {
                // Los de la muralla no se bajan de su adarve
                boolean onWall = soldier.walksBeat() && Math.abs(soldier.getGuardPos().getY() - from.getY()) <= 1;
                int dy = onWall ? soldier.getGuardPos().getY() - from.getY()
                        : soldier.getRandom().nextInt(3) - 1;
                BlockPos pos = from.offset(soldier.getRandom().nextInt(radius * 2 + 1) - radius, dy,
                        soldier.getRandom().nextInt(radius * 2 + 1) - radius);
                double distance = pos.distSqr(from);
                if (distance >= bestDistance || !walkable(soldier, pos)) continue;
                if (toShoot ? !shootsFrom(target, pos) : !hidden(target, pos)) continue;
                best = pos;
                bestDistance = distance;
            }
            return best;
        }
    }

    static boolean walkable(SoldierEntity soldier, BlockPos pos) {
        var level = soldier.level();
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP);
    }

    /** En guerra, toda la guardia de la ciudad va a por el invasor, lo vea o no. */
    static class Alarm extends Goal {
        private final SoldierEntity soldier;
        private Player enemy;
        private int wait;

        Alarm(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (soldier.nation() == null || soldier.getCombatMode() == CombatMode.PASSIVE || --wait > 0) return false;
            wait = adjustedTickDelay(20);
            enemy = null;
            double best = Double.MAX_VALUE;
            for (Player player : soldier.level().players()) {
                double distance = soldier.distanceToSqr(player);
                if (distance < best && soldier.besieges(player)) {
                    enemy = player;
                    best = distance;
                }
            }
            return enemy != null;
        }

        @Override
        public boolean canContinueToUse() { return soldier.besieges(enemy); }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() {
            soldier.hunt(true);
            soldier.setTarget(enemy);
        }

        @Override
        public void tick() {
            LivingEntity current = soldier.getTarget();
            // Si le esta pegando un soldado enemigo que tiene encima, primero se ocupa de el
            if (current != enemy && (current == null || !current.isAlive() || soldier.distanceToSqr(current) > 64.0D)) {
                soldier.setTarget(enemy);
            }
        }

        @Override
        public void stop() {
            soldier.hunt(false);
            if (soldier.getTarget() == enemy) soldier.setTarget(null);
            soldier.getNavigation().stop();
        }
    }

    /** Ocupa el sitio que le toca en el reparto: cerrar una puerta o cercar al invasor. */
    static class Formation extends Goal {
        private final SoldierEntity soldier;
        @Nullable private Vec3 post;
        private int recalc;

        Formation(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            post = soldier.getTarget() instanceof Player player && !soldier.isRanged()
                    && soldier.getOrder() != Order.STAY && soldier.besieges(player)
                    && soldier.distanceToSqr(player) > 36.0D ? WarPlan.post(soldier, player) : null;
            return post != null;
        }

        @Override
        public void start() { recalc = 0; }

        @Override
        public void stop() { soldier.getNavigation().stop(); }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            LivingEntity target = soldier.getTarget();
            if (target == null || post == null) return;
            soldier.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (--recalc > 0) return;
            recalc = 10 + soldier.getRandom().nextInt(8);
            if (soldier.distanceToSqr(post) > 3.0D) soldier.getNavigation().moveTo(post.x, post.y, post.z, 1.3D);
            else soldier.getNavigation().stop();
        }
    }

    /** Si el cuerpo a cuerpo no encuentra camino completo, al menos se acerca todo lo que puede. */
    static class Chase extends Goal {
        private final SoldierEntity soldier;
        private int recalc;

        Chase(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = soldier.getTarget();
            return target != null && target.isAlive() && soldier.getOrder() != Order.STAY
                    && soldier.distanceToSqr(target) > 6.0D;
        }

        @Override
        public void start() { recalc = 0; }

        @Override
        public void tick() {
            LivingEntity target = soldier.getTarget();
            if (target == null || --recalc > 0) return;
            recalc = adjustedTickDelay(20 + soldier.getRandom().nextInt(10));
            soldier.getNavigation().moveTo(target, 1.2D);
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

    /** Los arqueros pasean libremente por su trozo de muralla, sin bajarse del adarve. */
    static class Roam extends Goal {
        private final SoldierEntity soldier;
        private int wait, stuck, lost;
        private boolean returning;

        Roam(SoldierEntity soldier) {
            this.soldier = soldier;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!soldier.walksBeat() || soldier.getTarget() != null || !soldier.getNavigation().isDone()) return false;
            return --wait <= 0;
        }

        @Override
        public void start() {
            wait = 10 + soldier.getRandom().nextInt(50);
            stuck = 0;
            BlockPos post = soldier.getGuardPos();
            double dx = soldier.getX() - post.getX(), dz = soldier.getZ() - post.getZ();
            returning = soldier.getY() < post.getY() - 3 || dx * dx + dz * dz > 24 * 24;
            if (returning) {
                goBack(post);
                return;
            }
            lost = 0;
            int paths = 0;
            for (int i = 0; i < 80 && paths < 4; i++) {
                BlockPos pos = new BlockPos(post.getX() + soldier.getRandom().nextInt(41) - 20, post.getY(),
                        post.getZ() + soldier.getRandom().nextInt(41) - 20);
                if (pos.distSqr(soldier.blockPosition()) < 16.0D || !walkable(soldier, pos)
                        || !soldier.level().getEntitiesOfClass(SoldierEntity.class,
                                new net.minecraft.world.phys.AABB(pos).inflate(1.0D), s -> s != soldier).isEmpty()) continue;
                paths++;
                Path path = soldier.getNavigation().createPath(pos, 0);
                if (path == null || !path.canReach() || !onWall(path, post.getY())) continue;
                soldier.getNavigation().moveTo(path, 0.6D);
                return;
            }
        }

        /** Terminada la caza, vuelve a la muralla: andando, y por las escaleras de las puertas si hace falta. */
        private void goBack(BlockPos post) {
            wait = 5;
            Path back = longPath(post);
            if (back != null && back.canReach()) {
                soldier.getNavigation().moveTo(back, 0.9D);
                return;
            }
            boolean nobody = soldier.level().getNearestPlayer(soldier, 32.0D) == null;
            // Si no hay manera de llegar y nadie mira, aparece en su puesto
            if (nobody && ++lost > 40) {
                soldier.teleportTo(post.getX() + 0.5D, post.getY(), post.getZ() + 0.5D);
                lost = 0;
                return;
            }
            if (soldier.getY() < post.getY() - 3) {
                BlockPos city = soldier.city();
                if (city == null) return;
                // Las escaleras de las puertas solo sirven para los de la muralla exterior
                double out = Math.hypot(post.getX() - city.getX(), post.getZ() - city.getZ());
                if (out < soldier.cityRadius() - 8) return;
                Path stairs = stairs(city, post);
                if (stairs != null) soldier.getNavigation().moveTo(stairs, 0.9D);
            } else if (back != null) {
                // Ya arriba: recorre el adarve hasta su tramo
                soldier.getNavigation().moveTo(back, 0.9D);
            }
        }

        /** Hacia la escalera mas cercana: primero a su pie y, una vez alli, hasta el rellano. */
        @Nullable
        private Path stairs(BlockPos city, BlockPos post) {
            int height = post.getY() - city.getY() - 1, r = soldier.cityRadius();
            height = height <= 5 ? 5 : height <= 8 ? 7 : 9;
            BlockPos foot = null, top = null;
            double best = Double.MAX_VALUE;
            for (int[] side : new int[][] {{1, 0, 0, -1}, {0, 1, 1, 0}, {-1, 0, 0, 1}, {0, -1, -1, 0}}) {
                for (int hand : new int[] {-1, 1}) {
                    BlockPos middle = city.offset(side[2] * (r - 3), 0, side[3] * (r - 3));
                    BlockPos low = middle.offset(side[0] * hand * (14 + height), 1, side[1] * hand * (14 + height));
                    BlockPos high = middle.offset(side[0] * hand * 12, height + 1, side[1] * hand * 12);
                    // Ya en la escalera cuenta como estar en su pie
                    double away = Math.min(low.distSqr(soldier.blockPosition()), high.distSqr(soldier.blockPosition()));
                    if (away < best) {
                        best = away;
                        foot = low;
                        top = high;
                    }
                }
            }
            if (foot == null) return null;
            boolean there = soldier.getY() > city.getY() + 1.5D || foot.distSqr(soldier.blockPosition()) < 9.0D;
            return longPath(there ? top : foot);
        }

        @Nullable
        private Path longPath(BlockPos to) {
            var range = soldier.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
            double before = range.getBaseValue();
            range.setBaseValue(128.0D);
            Path path = soldier.getNavigation().createPath(to, 0);
            range.setBaseValue(before);
            return path;
        }

        private boolean onWall(Path path, int level) {
            for (int i = 0; i < path.getNodeCount(); i++) {
                if (path.getNodePos(i).getY() != level) return false;
            }
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return soldier.walksBeat() && soldier.getTarget() == null && !soldier.getNavigation().isDone()
                    && ++stuck < (returning ? 600 : 200);
        }

        @Override
        public void stop() { soldier.getNavigation().stop(); }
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
        public boolean canUse() {
            return soldier.isSentry() && soldier.getTarget() == null && soldier.getNavigation().isDone();
        }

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
