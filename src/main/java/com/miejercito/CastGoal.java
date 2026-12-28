package com.miejercito;

import com.miejercito.compat.SpellCompat;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Los magos lanzan los hechizos de sus libros y pergaminos. */
class CastGoal extends Goal {
    private static final Set<String> HEALS = Set.of(
            "heal", "greater_heal", "cloud_of_regeneration", "healing_circle", "blessing_of_life");
    private static final Set<String> BUFFS = Set.of(
            "fortify", "haste", "charge", "oakskin", "evasion", "shield", "heat_surge", "frostbite",
            "spider_aspect", "echoing_strikes", "abyssal_shroud", "invisibility");
    /** Utilidad, movimiento o invocaciones: los soldados no los usan. */
    static final Set<String> IGNORED = Set.of(
            "recall", "portal", "pocket_dimension", "summon_ender_chest", "summon_horse", "touch_dig",
            "planar_sight", "telekinesis", "wololo", "angel_wing", "angel_wings", "ascension", "teleport",
            "frost_step", "blood_step", "thunder_step", "burning_dash", "raise_dead", "summon_vex",
            "summon_polar_bear", "summon_swords", "counterspell", "sacrifice", "gust");

    private record Plan(SpellCompat.Spell spell, LivingEntity aim) {}

    private final SoldierEntity soldier;
    private final Map<String, Integer> readyAt = new HashMap<>();
    @Nullable private SpellCompat.Cast cast;
    @Nullable private Plan plan;
    private int nextCast;

    CastGoal(SoldierEntity soldier) {
        this.soldier = soldier;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (soldier.getSquad() != Squad.MAGES || !SpellCompat.loaded() || soldier.tickCount < nextCast) return false;
        nextCast = soldier.tickCount + 10;
        plan = choose();
        if (soldier.getTags().contains("pergamino")) {
            LivingEntity target = soldier.getTarget();
            com.mojang.logging.LogUtils.getLogger().info("PRUEBA mago: hechizos {}, objetivo {}, lo ve {}, elegido {}",
                    soldier.knownSpells().size(), target == null ? "ninguno" : target.getType().toShortString()
                            + " a " + (int) soldier.distanceTo(target), target != null && soldier.hasLineOfSight(target),
                    plan == null ? "nada" : plan.spell().id());
        }
        return plan != null;
    }

    @Override
    public boolean canContinueToUse() {
        return cast != null && plan != null && plan.aim().isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void start() {
        soldier.getNavigation().stop();
        face(plan.aim());
        cast = SpellCompat.Cast.start(soldier, plan.spell());
        if (cast == null) {
            readyAt.put(plan.spell().id(), soldier.tickCount + 100);
        } else {
            soldier.swing(InteractionHand.MAIN_HAND);
        }
    }

    @Override
    public void tick() {
        if (cast == null || plan == null) return;
        face(plan.aim());
        if (cast.tick()) {
            if (soldier.getTags().contains("pergamino")) {
                com.mojang.logging.LogUtils.getLogger().info("PRUEBA mago: lanzado {}", plan.spell().id());
            }
            readyAt.put(plan.spell().id(), soldier.tickCount + Math.max(60, plan.spell().cooldown()));
            nextCast = soldier.tickCount + 30;
            cast = null;
        }
    }

    @Override
    public void stop() {
        if (cast != null) cast.finish(true);
        cast = null;
        plan = null;
    }

    private void face(LivingEntity aim) {
        if (aim == soldier) return;
        double dx = aim.getX() - soldier.getX();
        double dy = aim.getEyeY() - soldier.getEyeY() - 0.3D;
        double dz = aim.getZ() - soldier.getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        soldier.setYRot(yaw);
        soldier.setXRot(pitch);
        soldier.setYHeadRot(yaw);
        soldier.yBodyRot = yaw;
    }

    @Nullable
    private Plan choose() {
        LivingEntity target = soldier.getTarget();
        LivingEntity wounded = soldier.findWoundedFriend(12.0D);
        List<Plan> options = new ArrayList<>();
        for (SpellCompat.Spell spell : soldier.knownSpells()) {
            if (IGNORED.contains(spell.id()) || soldier.tickCount < readyAt.getOrDefault(spell.id(), 0)) continue;
            if (HEALS.contains(spell.id())) {
                if (wounded == null) continue;
                // heal y greater_heal solo curan a quien los lanza
                boolean selfOnly = spell.id().equals("heal") || spell.id().equals("greater_heal");
                if (!selfOnly) options.add(new Plan(spell, wounded));
                else if (soldier.getHealth() < soldier.getMaxHealth() * 0.6F) options.add(new Plan(spell, soldier));
            } else if (BUFFS.contains(spell.id())) {
                if (target != null) options.add(new Plan(spell, soldier));
            } else if (target != null && soldier.distanceToSqr(target) < 20 * 20 && soldier.hasLineOfSight(target)) {
                options.add(new Plan(spell, target));
            }
        }
        return options.isEmpty() ? null : options.get(soldier.getRandom().nextInt(options.size()));
    }
}
