package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.Monster;

import java.util.UUID;

/** El pulso de cada vecino, una vez por segundo: el animo con que se levanta, el miedo si algo acecha y los dones de su raza. */
final class Soul {
    private Soul() {}

    static void pulse(PathfinderMob npc, UUID id) {
        if (!(npc.level() instanceof ServerLevel level)) return;
        Person person = Census.get(level.getServer()).find(id);
        if (person == null) return;
        long now = level.getGameTime(), today = Census.today(level.getServer());
        Social.morning(person, today, now);
        boolean fighting = npc.getTarget() != null;
        // Solo importa si hay quien lo vea
        if (!fighting && level.hasNearbyAlivePlayer(npc.getX(), npc.getY(), npc.getZ(), 64)) {
            boolean brave = npc instanceof SoldierEntity || Persona.of(person).trait() == Persona.Trait.BRAVE;
            LivingEntity attacker = npc.getLastHurtByMob();
            boolean hurt = attacker != null && npc.tickCount - npc.getLastHurtByMobTimestamp() < 100;
            if (!brave && (hurt || !level.getEntitiesOfClass(Monster.class, npc.getBoundingBox().inflate(9, 4, 9), LivingEntity::isAlive).isEmpty())) person.mind.feel(Mood.AFRAID, now, 100);
        }
        Mood mood = fighting ? Mood.ANGRY : person.mind.mood(now);
        if (npc instanceof CitizenEntity c) c.mood(mood);
        else if (npc instanceof SoldierEntity s) s.mood(mood);
        RaceGifts.pulse(npc, person.genome, level);
    }
}
