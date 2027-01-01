package com.miejercito.criatura.voragine;

import com.miejercito.MiEjercito;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Lo que le llega del mundo: el paso del tiempo y las vibraciones, las mismas que notan los sensores de sculk. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class VoragineEvents {
    private VoragineEvents() {}

    /** Solo para las pruebas: todo lo que suena. */
    static java.util.function.Consumer<String> ear;

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        VoragineWorld world = VoragineWorld.find(level);
        if (world != null) world.tick(level);
    }

    @SubscribeEvent
    public static void shake(VanillaGameEvent event) {
        if (VoragineWorld.quiet() || !(event.getLevel() instanceof ServerLevel level)) return;
        LivingEntity by = event.getCause() instanceof LivingEntity e ? e : event.getCause() instanceof Projectile p && p.getOwner() instanceof LivingEntity e ? e : null;
        double loud = loud(event.getVanillaEvent(), by);
        if (loud <= 0) return;
        if (ear != null) ear.accept(event.getVanillaEvent().getName() + " " + by + " " + event.getEventPosition());
        VoragineWorld world = VoragineWorld.find(level);
        if (world != null) for (Individual one : world.all) if (one.body != null && one.body.mind != null) one.body.mind.hear(event.getEventPosition(), loud, by);
    }

    /** Lo que retumba cada cosa. Agachado no se hace ruido al andar: esa es la forma de cruzar un desierto sin llamarla. */
    private static double loud(GameEvent e, LivingEntity by) {
        if (e == GameEvent.STEP) return (by != null && by.isSprinting() ? 0.56 : 0.34) * (by == null ? 1 : by instanceof Player ? 1 : Math.min(1.4, 0.16 + by.getBbWidth() * by.getBbHeight() * 0.16));
        if (e == GameEvent.HIT_GROUND) return 0.5;
        if (e == GameEvent.EXPLODE) return 9;
        if (e == GameEvent.BLOCK_DESTROY) return 0.9;
        if (e == GameEvent.BLOCK_PLACE) return 0.6;
        if (e == GameEvent.LIGHTNING_STRIKE) return 7;
        if (e == GameEvent.ENTITY_DAMAGE || e == GameEvent.PROJECTILE_LAND || e == GameEvent.ENTITY_ROAR) return 0.45;
        return 0;
    }
}
