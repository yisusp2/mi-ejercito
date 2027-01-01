package com.miejercito.criatura.dragon;

import com.miejercito.MiEjercito;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Lo que pasa alrededor y a un dragon le importa: ruidos, y quien protege a quien. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class DragonEvents {
    private DragonEvents() {}

    private static void noise(net.minecraft.world.level.LevelAccessor world, Vec3 at, double loud) {
        if (world instanceof ServerLevel level) for (DragonSombrio d : DragonSenses.around(level, at, loud)) DragonSenses.hear(d, at, loud);
    }

    @SubscribeEvent
    public static void broken(BlockEvent.BreakEvent event) { noise(event.getLevel(), Vec3.atCenterOf(event.getPos()), 26); }

    @SubscribeEvent
    public static void placed(BlockEvent.EntityPlaceEvent event) { if (event.getEntity() instanceof LivingEntity) noise(event.getLevel(), Vec3.atCenterOf(event.getPos()), 18); }

    @SubscribeEvent
    public static void blast(ExplosionEvent.Detonate event) { noise(event.getLevel(), event.getExplosion().getPosition(), 64); }

    /** Su cuidador ha matado a quien le estaba atacando: eso no se olvida. */
    @SubscribeEvent
    public static void died(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof LivingEntity by)) return;
        for (DragonSombrio d : DragonSenses.around(level, dead.position(), 32)) if (by.getUUID().equals(d.getOwnerUUID()) && d.getLastHurtByMob() == dead && d.provoked > 0) d.trust(22);
    }

    /** En el aire no se baja uno sin querer: agacharse solo desmonta cerca del suelo. */
    @SubscribeEvent
    public static void mount(EntityMountEvent event) {
        if (event.isMounting() || !(event.getEntityBeingMounted() instanceof DragonSombrio d) || !(event.getEntityMounting() instanceof net.minecraft.world.entity.player.Player p)) return;
        if (d.isAlive() && !d.isRemoved() && p.isAlive() && !p.isRemoved() && p.isShiftKeyDown() && d.isFlying() && d.clearance(8) >= 7) {
            event.setCanceled(true);
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.miejercito.dragon.alto"), true);
        }
    }
}
