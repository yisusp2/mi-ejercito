package com.miejercito;

import com.miejercito.reino.Genome;
import com.miejercito.reino.Race;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Los dones de cada raza. Son pequenios, cada una tiene el suyo y su contrapartida, y se regulan o se quitan en la configuracion.
 * Los enanos ya rendian mas con las manos; ese don sigue donde estaba.
 */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
final class RaceGifts {
    private RaceGifts() {}

    /** Una vez por segundo. */
    static void pulse(PathfinderMob npc, Genome genome, ServerLevel level) {
        double power = SocialConfig.gifts();
        if (power <= 0) return;
        switch (genome.race()) {
            case ANGEL -> {
                // La luz los cura, y de vez en cuando curan a quien tengan cerca
                boolean light = level.isDay() && level.canSeeSky(npc.blockPosition());
                if (light && npc.getHealth() < npc.getMaxHealth() && npc.tickCount % 60 < 20) npc.heal((float) power);
                if (npc.tickCount % 200 < 20) bless(npc, level, (float) (2 * power));
            }
            case DEMON -> {
                if (!level.isDay()) give(npc, MobEffects.DAMAGE_RESISTANCE);
            }
            case KITSUNE -> {
                if (!level.isDay()) give(npc, MobEffects.MOVEMENT_SPEED);
                if (!level.isDay() && npc.tickCount % 120 < 20 && npc.getRandom().nextInt(3) == 0) {
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, npc.getX(), npc.getY() + 1.9, npc.getZ(), 2, 0.5, 0.2, 0.5, 0.005);
                }
            }
            case WOLF -> {
                // En manada pegan mas fuerte
                boolean pack = npc.getTarget() != null && !level.getEntitiesOfClass(PathfinderMob.class, npc.getBoundingBox().inflate(10),
                        o -> o != npc && o instanceof Identified i && i.genome().race() == Race.WOLF).isEmpty();
                if (pack) give(npc, MobEffects.DAMAGE_BOOST);
            }
            case DOG -> {
                // Huelen a quien los ataca y avisan corriendo
                if (npc.getTarget() != null) give(npc, MobEffects.MOVEMENT_SPEED);
            }
            default -> {}
        }
    }

    private static void give(LivingEntity who, MobEffect effect) { who.addEffect(new MobEffectInstance(effect, 50, 0, true, false)); }

    private static void bless(PathfinderMob angel, ServerLevel level, float amount) {
        for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, angel.getBoundingBox().inflate(7, 3, 7),
                e -> e != angel && e.isAlive() && e.getHealth() < e.getMaxHealth() * 0.8F && e instanceof Identified && (angel.getTarget() == null || e != angel.getTarget()))) {
            if (angel instanceof SoldierEntity s && !s.isAlliedTo(other) && !(other instanceof CitizenEntity)) continue;
            other.heal(amount);
            level.sendParticles(ParticleTypes.END_ROD, other.getX(), other.getY() + 1, other.getZ(), 6, 0.3, 0.5, 0.3, 0.02);
            return;
        }
    }

    private static Race race(LivingEntity e) { return e instanceof Identified i ? i.genome().race() : null; }

    /** Los angeles planean y la gente gato cae de pie. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (SocialConfig.gifts() <= 0) return;
        Race race = race(event.getEntity());
        if (race == Race.ANGEL) event.setCanceled(true);
        else if (race == Race.CAT) event.setDamageMultiplier(event.getDamageMultiplier() * 0.3F);
    }

    /** El fuego apenas quema a los demonios; a los angeles, en cambio, les prenden las plumas. */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        double power = SocialConfig.gifts();
        if (power <= 0) return;
        Race race = race(event.getEntity());
        if (race == null) return;
        if (race == Race.DEMON) {
            if (event.getSource().is(DamageTypeTags.IS_FIRE)) event.setAmount(event.getAmount() * (float) Math.max(0, 1 - 0.8 * power));
            else if (event.getSource().is(DamageTypeTags.IS_DROWNING) || event.getSource().is(DamageTypeTags.IS_FREEZING)) event.setAmount(event.getAmount() * 1.3F);
        } else if (race == Race.ANGEL && event.getSource().is(DamageTypeTags.IS_FIRE)) {
            event.setAmount(event.getAmount() * 1.2F);
        } else if (race == Race.ELF && event.getSource().is(DamageTypeTags.IS_PROJECTILE) && event.getEntity().getRandom().nextFloat() < 0.15 * power) {
            // Los elfos oyen venir la flecha
            event.setAmount(event.getAmount() * 0.4F);
        }
    }
}
