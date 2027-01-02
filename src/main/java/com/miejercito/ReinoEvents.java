package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class ReinoEvents {
    private ReinoEvents() {}

    /** Se empieza en tierra firme, no en mitad de un oceano. */
    @SubscribeEvent
    public static void onSpawn(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !(level.getChunkSource().getGenerator() instanceof TerrainGenerator generator)) return;
        int[] at = generator.geography().spawn();
        event.getSettings().setSpawn(new BlockPos(at[0], at[1], at[2]), 0.0F);
        event.setCanceled(true);
    }

    /** Aldeanos y mercaderes tambien reciben nombre, pasado y familia. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractVillager villager)
                || villager.getPersistentData().hasUUID(People.VILLAGER_KEY)) return;
        MinecraftServer server = event.getLevel().getServer();
        Census census = Census.get(server);
        long today = Census.today(server);
        Person person = null;
        if (villager instanceof Villager && villager.isBaby()) {
            List<Person> parents = event.getLevel().getEntitiesOfClass(Villager.class, villager.getBoundingBox().inflate(8.0D),
                            v -> !v.isBaby() && v != villager).stream()
                    .map(v -> census.find(People.idOf(v))).filter(Objects::nonNull).limit(2).toList();
            if (parents.size() == 2) person = census.baby(parents.get(0), parents.get(1), null, today);
        }
        if (person == null) person = census.newcomer(null, today);
        villager.getPersistentData().putUUID(People.VILLAGER_KEY, person.id);
        if (!villager.hasCustomName()) villager.setCustomName(Component.literal(person.fullName()));
    }

    /** Los zombis van a por los civiles y los soldados. */
    @SubscribeEvent
    public static void onZombie(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Zombie zombie)
                || zombie instanceof ZombifiedPiglin) return;
        zombie.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(zombie, CitizenEntity.class, true));
        zombie.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(zombie, SoldierEntity.class, true));
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide) return;
        UUID id = People.idOf(entity);
        if (id == null) return;
        MinecraftServer server = entity.getServer();
        Census census = Census.get(server);
        Person person = census.find(id);
        if (person == null) return;
        Person heir = census.died(person, Census.today(server),
                event.getSource().getLocalizedDeathMessage(event.getEntity()).getString());
        Population.succession(server, person, heir);
        long today = Census.today(server);
        ServerLevel level = (ServerLevel) entity.level();
        Talks.stop((net.minecraft.world.entity.LivingEntity) entity);
        Social.mourn(level, census, person, today);
        if (heir != null && person.realm != null && heir.title == person.title) {
            Chronicle.get(server).happened(census, "heredero", today, person.realm, heir.fullName(), heir.genome.female(), person.fullName(), heir.id, person.id);
        }
    }

    /** Las hazanias de los jugadores corren de boca en boca. */
    @SubscribeEvent
    public static void onFeat(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || People.idOf(event.getEntity()) != null || event.getEntity() instanceof net.minecraft.world.entity.player.Player) return;
        if (event.getEntity().getMaxHealth() < 90) return;
        Census census = Census.get(player.server);
        String what = event.getEntity().getType().getDescription().getString();
        Chronicle.News news = Chronicle.get(player.server).happened(census, "hazania", Census.today(player.server), null, player.getGameProfile().getName(),
                Chronicle.get(player.server).woman(player.getUUID()), "a " + what, player.getUUID(), null);
        // Lo vieron los que andaban cerca
        player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, player.getBoundingBox().inflate(48)).forEach(e -> {
            Person p = census.find(People.idOf(e));
            if (p != null) p.mind.learn(news.id());
        });
    }

    private static long spreadDay = -1;

    /** La diplomacia avanza una vez por dia de juego con cada jugador conectado. */
    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % 100 != 0) return;
        MinecraftServer server = level.getServer();
        long today = Census.today(server);
        if (spreadDay != today) {
            spreadDay = today;
            Chronicle.get(server).spread(Census.get(server), today, new Random());
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Embassy.Envoy envoy = Embassy.get(server).of(player.getUUID());
            if (envoy.lastDay == today) continue;
            boolean first = envoy.lastDay < 0;
            envoy.lastDay = today;
            if (!first) Diplomacy.newDay(player, envoy);
        }
    }

    /** El libro de recetas muestra las del mod desde el principio. */
    @SubscribeEvent
    public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        Roads.forget();
        WorldAtlas.forget();
    }

    @SubscribeEvent
    public static void recipes(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.awardRecipes(player.server.getRecipeManager().getRecipes().stream()
                .filter(r -> r.getId().getNamespace().equals(MiEjercito.ID)).toList());
    }
}
