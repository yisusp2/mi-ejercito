package com.miejercito.reino;

import com.miejercito.CitizenEntity;
import com.miejercito.SoldierEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;

import javax.annotation.Nullable;
import java.util.UUID;

/** Relaciona cada NPC del mundo con su ficha del censo. */
public final class People {
    private People() {}

    public static final String VILLAGER_KEY = "miejercito_persona";

    @Nullable
    public static UUID idOf(Entity entity) {
        if (entity instanceof SoldierEntity s) return s.getPersonId();
        if (entity instanceof CitizenEntity c) return c.getPersonId();
        if (entity instanceof AbstractVillager && entity.getPersistentData().hasUUID(VILLAGER_KEY)) {
            return entity.getPersistentData().getUUID(VILLAGER_KEY);
        }
        return null;
    }
}
