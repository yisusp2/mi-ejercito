package com.miejercito;

import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class SoldierEvents {
    private SoldierEvents() {}

    /** Los proyectiles y explosiones de tus soldados no dañan a los tuyos (ni a tus caballos). */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getSource().getEntity() instanceof SoldierEntity soldier
                && soldier.isAlliedTo(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof SoldierEntity soldier && soldier != event.getEntity()) {
            soldier.addKill();
        }
    }
}
