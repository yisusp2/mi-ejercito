package com.miejercito.criatura.abismo;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Lo que percibe. Nota el agua que mueven los demas: lo que nada deprisa se siente de lejos y lo que esta quieto, solo de cerca. Nunca
 * sabe de nadie a quien no pueda notar, y solo escucha una vez cada tres cuartos de segundo.
 */
final class Senses {
    private static final double REACH = 46;
    private final DevoradorAbisal beast;
    private int wait;
    /** Por donde iba cada jugador en la ultima escucha, para saber lo que se mueve. */
    private final Map<Integer, Vec3> places = new HashMap<>();
    private final Map<Integer, Double> paces = new HashMap<>();
    /** Presa que ha identificado, y un movimiento que aun no sabe que es. */
    @Nullable
    LivingEntity prey;
    @Nullable
    Vec3 stir;
    int stirAge;
    /** Jugador metido en su zona y cuanto lleva. */
    @Nullable
    Player intruder;
    int intrusion;

    Senses(DevoradorAbisal beast) { this.beast = beast; }

    /** A que distancia nota a alguien. */
    double notice(LivingEntity e) {
        double moving = e instanceof Player ? paces.getOrDefault(e.getId(), 0.0) : e.getDeltaMovement().length();
        double range = 15 + Math.min(1, moving / 0.14) * 31;
        if (e.isShiftKeyDown()) range *= 0.6;
        if (beast.getMood() == DevoradorAbisal.Mood.RESTING) range *= 0.5;
        return range * Math.max(0.3, e.getVisibilityPercent(beast));
    }

    void tick() {
        if (stirAge > 0 && --stirAge == 0) stir = null;
        if (--wait > 0) return;
        wait = 15;
        if (beast.hunger == 0) beast.fruitless += 15;
        paces.clear();
        Map<Integer, Vec3> now = new HashMap<>();
        for (Player p : beast.level().players()) {
            if (p.distanceToSqr(beast) > 80 * 80) continue;
            Vec3 was = places.get(p.getId());
            if (was != null) paces.put(p.getId(), was.distanceTo(p.position()) / 15);
            now.put(p.getId(), p.position());
        }
        places.clear();
        places.putAll(now);
        LivingEntity best = null;
        Player near = null;
        double top = 1e9;
        for (LivingEntity e : beast.level().getEntitiesOfClass(LivingEntity.class, beast.getBoundingBox().inflate(REACH), e -> e != beast && e.isAlive() && e.isInWater())) {
            boolean food = DevoradorAbisal.RULES.prey(e);
            if (!food && !(e instanceof Player)) continue;
            double far = Math.sqrt(e.distanceToSqr(beast)), range = notice(e);
            if (far > range || e instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
            if (!beast.hasLineOfSight(e)) {
                // Lo oye, pero no sabe que es
                if (stir == null && far < range * 0.8) {
                    stir = e.position();
                    stirAge = 400;
                }
                continue;
            }
            if (e instanceof Player p && near == null) near = p;
            if (!food || e.getY() > beast.ceiling() + 30) continue;
            // Prefiere lo cercano y lo que merece la pena
            double cost = far / (0.6 + Math.min(2, e.getBbWidth()));
            if (cost < top) {
                top = cost;
                best = e;
            }
        }
        prey = best;
        if (best == null && stir == null && near != null) {
            stir = near.position();
            stirAge = 300;
        }
        if (near != null && near.distanceToSqr(beast) < 30 * 30) {
            intruder = near;
            intrusion += 15;
        } else if (intrusion > 0) {
            intrusion = Math.max(0, intrusion - 10);
            if (intrusion == 0) intruder = null;
        }
    }
}
