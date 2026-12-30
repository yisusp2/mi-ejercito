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

/** Cualquier soldado que lleve un libro o un pergamino lanza sus hechizos en combate. */
class CastGoal extends Goal {
    private static final Set<String> HEALS = Set.of(
            "heal", "greater_heal", "cloud_of_regeneration", "healing_circle", "blessing_of_life");
    private static final Set<String> BUFFS = Set.of(
            "fortify", "haste", "charge", "oakskin", "evasion", "shield", "heat_surge", "frostbite",
            "spider_aspect", "echoing_strikes", "abyssal_shroud", "invisibility");
    /** Llaman criaturas que luchan a su lado: solo con enemigo y sin repetirlos enseguida. */
    static final Set<String> SUMMONS = Set.of("raise_dead", "summon_vex", "summon_polar_bear", "summon_swords");
    /** Utilidad y movimiento: los soldados no los usan. */
    static final Set<String> IGNORED = Set.of(
            "recall", "portal", "pocket_dimension", "summon_ender_chest", "summon_horse", "touch_dig",
            "planar_sight", "telekinesis", "wololo", "angel_wing", "angel_wings", "ascension", "teleport",
            "frost_step", "blood_step", "thunder_step", "burning_dash", "counterspell", "sacrifice", "gust");

    private record Plan(SpellCompat.Spell spell, LivingEntity aim) {}

    private final SoldierEntity soldier;
    private final Map<String, Integer> readyAt = new HashMap<>();
    /** Cuando lanzo cada hechizo por ultima vez: toca el que lleve mas sin usarse. */
    private final Map<String, Integer> usedAt = new HashMap<>();
    @Nullable private SpellCompat.Cast cast;
    @Nullable private Plan plan;
    private int nextCast;

    CastGoal(SoldierEntity soldier) {
        this.soldier = soldier;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!SpellCompat.loaded() || soldier.tickCount < nextCast) return false;
        nextCast = soldier.tickCount + 10;
        plan = choose();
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
        usedAt.put(plan.spell().id(), soldier.tickCount);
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
            // Las invocaciones duran un buen rato: no se amontonan
            int least = SUMMONS.contains(plan.spell().id()) ? 900 : 60;
            readyAt.put(plan.spell().id(), soldier.tickCount + Math.max(least, plan.spell().cooldown()));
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
            } else if (SUMMONS.contains(spell.id())) {
                if (target != null) options.add(new Plan(spell, target));
            } else if (target != null && soldier.distanceToSqr(target) < 28 * 28 && soldier.hasLineOfSight(target)) {
                options.add(new Plan(spell, target));
            }
        }
        if (options.isEmpty()) return null;
        // Curar va primero; del resto, el que lleve mas tiempo sin lanzar (al azar entre iguales)
        boolean hurt = options.stream().anyMatch(o -> HEALS.contains(o.spell().id()));
        if (hurt) options.removeIf(o -> !HEALS.contains(o.spell().id()));
        java.util.Collections.shuffle(options, new java.util.Random(soldier.getRandom().nextLong()));
        return options.stream()
                .min(java.util.Comparator.comparingInt(o -> usedAt.getOrDefault(o.spell().id(), -1))).orElse(null);
    }
}
