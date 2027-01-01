package com.miejercito.criatura.dragon;

import com.miejercito.criatura.TargetRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** Vista, oido y criterio: a quien descubre y a quien elige. Mira una vez por segundo, y de tarde en tarde si no hay jugadores cerca. */
final class DragonSenses {
    private DragonSenses() {}

    static void tick(DragonSombrio d) {
        if (d.ridden()) {
            d.setTarget(null);
            return;
        }
        LivingEntity now = d.getTarget();
        if (now != null) {
            if (!keep(d, now)) {
                d.setTarget(null);
                d.calm = Math.max(d.calm, 60);
            }
            return;
        }
        if (d.calm > 0 && d.provoked == 0) return;
        ServerLevel level = (ServerLevel) d.level();
        boolean watched = level.hasNearbyAlivePlayer(d.getX(), d.getY(), d.getZ(), 110);
        if (!watched && d.tickCount / 20 % 4 != 0) return;
        LivingEntity next = d.getOwnerUUID() != null ? companion(d) : d.isBaby() || d.mother != null && d.getStage() == Stage.YOUNG ? defence(d) : wild(d);
        if (next != null) d.setTarget(next);
    }

    /** Radio en el que no consiente a nadie. Con un huevo, mas. */
    static double territory(DragonSombrio d) { return DragonConfig.get(DragonConfig.TERRITORY) * (d.egg != null ? 1.15 : 1) * (d.nested ? 1 : 0.6); }

    private static boolean keep(DragonSombrio d, LivingEntity e) {
        if (!d.canAttack(e) || e.level() != d.level() || e.isRemoved()) return false;
        if (d.getOwnerUUID() != null) {
            LivingEntity owner = d.getOwner();
            Vec3 centre = d.getOrder() == DragonSombrio.Order.FOLLOW && owner != null ? owner.position() : Vec3.atCenterOf(d.home());
            return e.position().distanceTo(centre) < (d.getOrder() == DragonSombrio.Order.STAY ? 24 : 48);
        }
        if (d.isBaby()) return d.distanceTo(e) < 16 && d.provoked > 0;
        double far = e.position().distanceTo(Vec3.atCenterOf(d.home())), most = territory(d) * 1.7;
        // Con un huevo no se aleja por un animal cualquiera
        if (d.egg != null && !(e instanceof Player) && e != d.getLastHurtByMob()) return far < 32;
        // Con una herida reciente lo persigue un poco mas alla; si no, con echarlo basta
        return far < most || d.provoked > 0 && far < most * 1.5;
    }

    @Nullable
    private static LivingEntity wild(DragonSombrio d) {
        double reach = territory(d);
        Vec3 nest = Vec3.atCenterOf(d.home());
        boolean home = d.position().distanceTo(nest) < reach * 1.6;
        AABB box = home ? new AABB(nest, nest).inflate(reach, 40, reach) : d.getBoundingBox().inflate(24);
        LivingEntity best = null;
        double score = 0;
        for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != d && d.canAttack(e))) {
            double toNest = e.position().distanceTo(nest), far = d.distanceTo(e);
            if (home && toNest > (d.egg != null && !(e instanceof Player) ? 26 : reach) || d.spurns(e) || !worth(d, e) || !notices(d, e, far, toNest)) continue;
            double s = 100 - far - toNest * 0.6 + (e instanceof Player ? 30 : 0) + (e == d.getLastHurtByMob() ? 60 : 0) + (d.egg != null && toNest < 10 ? 50 : 0);
            if (best == null || s > score) {
                best = e;
                score = s;
            }
        }
        return best;
    }

    /** Ni peces ni murcielagos, ni lo que esta bajo el agua o bajo tierra, donde no llega. */
    private static boolean worth(DragonSombrio d, LivingEntity e) {
        if (e instanceof AmbientCreature || e instanceof WaterAnimal) return false;
        if (e.getFluidHeight(FluidTags.WATER) > 2 || e.isUnderWater() && e.getBbHeight() < 1.5) return false;
        BlockPos at = e.blockPosition();
        int top = d.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
        return top - e.getY() < 7;
    }

    /** Despierto ve lo que tiene a la vista y oye lo que se mueve; dormido, solo lo que se acerca sin cuidado. */
    static boolean notices(DragonSombrio d, LivingEntity e, double far, double toNest) {
        boolean quiet = e.isCrouching() || e.isInvisible();
        if (d.asleep()) return far < (quiet ? 4.5 : e.isSprinting() ? 20 : e instanceof Player ? 13 : 8);
        // En los alrededores del nido no hace falta que lo vea: lo oye y lo huele
        if (far < (quiet ? 7 : 15) || !quiet && toNest < (d.egg != null ? 32 : d.nested ? 24 : 12) && far < 40) return true;
        double sight = territory(d) * (quiet ? 0.45 : 1) * e.getVisibilityPercent(d);
        return far < sight * 1.4 && d.hasLineOfSight(e);
    }

    /** La cria salvaje solo se defiende. */
    @Nullable
    private static LivingEntity defence(DragonSombrio d) {
        LivingEntity by = d.getLastHurtByMob();
        return by != null && d.provoked > 0 && d.canAttack(by) && by.getMaxHealth() < 30 && d.getHealth() > d.getMaxHealth() * 0.5F ? by : null;
    }

    /** El criado: defiende a su cuidador, ataca lo que el ataca, vigila si se lo pide y, con hambre, caza por su cuenta. */
    @Nullable
    private static LivingEntity companion(DragonSombrio d) {
        if (d.isBaby()) return defence(d);
        LivingEntity owner = d.getOwner();
        if (owner != null && d.obeys() && d.getOrder() != DragonSombrio.Order.STAY) {
            LivingEntity by = owner.getLastHurtByMob(), to = owner.getLastHurtMob();
            if (by != null && owner.tickCount - owner.getLastHurtByMobTimestamp() < 200 && d.canAttack(by) && d.distanceTo(by) < 40) return by;
            if (to != null && owner.tickCount - owner.getLastHurtMobTimestamp() < 120 && d.canAttack(to) && d.distanceTo(to) < 40) return to;
        }
        LivingEntity by = d.getLastHurtByMob();
        if (by != null && d.provoked > 0 && d.canAttack(by)) return by;
        boolean guard = d.obeys() && d.getOrder() == DragonSombrio.Order.GUARD;
        Vec3 post = guard || owner == null ? Vec3.atCenterOf(d.home()) : d.position();
        double reach = guard ? 26 : 12;
        for (Mob m : d.level().getEntitiesOfClass(Mob.class, new AABB(post, post).inflate(reach, 24, reach), d::canAttack)) {
            if (d.spurns(m)) continue;
            boolean hostile = TargetRules.kindOf(m) == TargetRules.Kind.HOSTILE && worth(d, m);
            if (hostile && (guard || m.getTarget() == d || owner != null && m.getTarget() == owner) && (d.distanceTo(m) < 20 || d.hasLineOfSight(m))) return m;
            if (d.starving() && m instanceof Animal && TargetRules.kindOf(m) != TargetRules.Kind.TAMED && !m.hasCustomName() && !m.isLeashed() && worth(d, m) && d.hasLineOfSight(m)) return m;
        }
        return null;
    }

    /** Algo ha sonado: si le pilla cerca, va a ver que es. */
    static void hear(DragonSombrio d, Vec3 at, double loud) {
        double far = d.position().distanceTo(at);
        if (far > loud * (d.asleep() ? 0.5 : 1) || d.getTarget() != null || d.ridden()) return;
        if (d.asleep()) d.wakeful = 500;
        d.noise = at;
        d.alert = Math.max(d.alert, 160);
    }

    /** Los dragones a los que interesa lo que pase en ese punto. */
    static Iterable<DragonSombrio> around(ServerLevel level, Vec3 at, double reach) {
        return level.getEntitiesOfClass(DragonSombrio.class, new AABB(at, at).inflate(reach), LivingEntity::isAlive);
    }
}
