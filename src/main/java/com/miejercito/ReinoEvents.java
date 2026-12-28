package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.stream.Collectors;

@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class ReinoEvents {
    private ReinoEvents() {}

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

    /** Con el libro del censo se lee la ficha de cualquier NPC. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInspect(PlayerInteractEvent.EntityInteract event) {
        if (!event.getItemStack().is(MiEjercito.REGISTRY_BOOK.get()) || People.idOf(event.getTarget()) == null
                && !(event.getTarget() instanceof Identified)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getLevel().isClientSide) return;
        sheet(event.getEntity(), People.idOf(event.getTarget()));
    }

    private static void sheet(Player player, UUID id) {
        Census census = Census.get(player.getServer());
        Person p = census.find(id);
        if (p == null) return;
        long today = Census.today(player.getServer());
        player.sendSystemMessage(Component.literal("== " + (p.title == Title.NONE ? "" : p.title.label(p.genome.female()) + " ")
                + p.fullName() + " ==").withStyle(ChatFormatting.GOLD));
        say(player, (p.genome.female() ? "Mujer" : "Hombre") + ", " + p.age(today) + " años. Raza: "
                + p.genome.race().label(p.genome.female()));
        say(player, "Madre: " + name(census, p.mother) + "  Padre: " + name(census, p.father));
        say(player, "Cónyuge: " + name(census, p.spouse));
        say(player, "Hermanos: " + names(census.siblings(p)));
        say(player, "Hijos: " + names(census.children(p)));
        Persona.of(p).story().forEach(line -> say(player, line));
        say(player, "Amistades: " + names(bonded(census, p, 20, 100)));
        say(player, "No soporta a: " + names(bonded(census, p, -100, -20)));
        p.history.stream().skip(Math.max(0, p.history.size() - 8)).forEach(line -> say(player, line));
    }

    private static List<Person> bonded(Census census, Person p, int min, int max) {
        return p.bonds.entrySet().stream().filter(e -> e.getValue() >= min && e.getValue() <= max)
                .map(e -> census.find(e.getKey())).filter(Objects::nonNull).limit(5).toList();
    }

    private static void say(Player player, String text) { player.sendSystemMessage(Component.literal(text)); }

    private static String name(Census census, UUID id) {
        Person p = census.find(id);
        return p == null ? "-" : p.fullName() + (p.alive ? "" : " (†)");
    }

    private static String names(List<Person> people) {
        return people.isEmpty() ? "-" : people.stream()
                .map(p -> p.fullName() + (p.alive ? "" : " (†)")).collect(Collectors.joining(", "));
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
        Kingdom kingdom = Realm.get(server).byId(person.realm);
        ServerPlayer monarch = kingdom == null ? null : server.getPlayerList().getPlayer(kingdom.monarch);
        if (monarch != null) {
            say(monarch, "Ha muerto " + person.fullName()
                    + (heir == null ? "." : ". Su título pasa a " + heir.fullName() + "."));
        }
    }

    /** Una vez al dia: impuestos, sueldos, comida, bodas, nacimientos, diplomacia y guerra. */
    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % 100 != 0) return;
        MinecraftServer server = level.getServer();
        Realm realm = Realm.get(server);
        long today = Census.today(server);
        for (Kingdom k : realm.all()) {
            ServerPlayer monarch = server.getPlayerList().getPlayer(k.monarch);
            if (monarch != null) Town.pulse(level, k);
            // Sin el monarca conectado el tiempo no corre para su reino
            if (monarch == null || k.lastDay == today) continue;
            k.lastDay = today;
            newDay(level, monarch, k, today);
            realm.setDirty();
        }
    }

    private static void newDay(ServerLevel level, ServerPlayer monarch, Kingdom k, long today) {
        MinecraftServer server = level.getServer();
        Census census = Census.get(server);
        List<Person> subjects = census.all().stream().filter(p -> p.alive && k.id.equals(p.realm)).toList();
        int adults = (int) subjects.stream().filter(p -> p.adult(today)).count();

        int bonus = subjects.stream().mapToInt(p -> p.title.bonus).sum();
        int income = adults * k.taxes * (100 + bonus) / 500;
        int upkeep = subjects.stream().mapToInt(p -> p.title.ordinal()).sum();

        // Sueldo de los soldados cargados: 1 moneda cada uno
        List<SoldierEntity> army = level.getEntitiesOfClass(SoldierEntity.class,
                monarch.getBoundingBox().inflate(128.0D), s -> !s.isRaider() && s.isOwnedBy(monarch.getUUID()));
        for (Kingdom.Relation r : k.relations.values()) {
            if (r.stance == Kingdom.Stance.TRADE) income += 15;
            if (r.stance == Kingdom.Stance.ALLIANCE) income += 25;
        }
        if (Town.hasTownHall(k)) income += income / 5;
        k.treasury += income - upkeep - army.size();
        if (k.treasury < 0) {
            k.treasury = 0;
            army.forEach(SoldierEntity::stay);
            say(monarch, "No hay dinero para pagar al ejército: tus soldados se niegan a moverse.");
        }

        ServerLevel world = server.overworld();
        int meals = Storage.take(world, k, Kingdom.Good.FOOD, subjects.size());
        // Si hay cofres lejanos sin cargar no se puede saber si falta comida
        boolean hungry = meals < subjects.size() && !Storage.partial(world, k);
        k.happiness = Math.max(0, Math.min(100, k.happiness + (hungry ? -10 : 5) + (15 - k.taxes) / 3));

        family(level, k, census, subjects, today);
        Town.daily(level, monarch, k);

        NationData nations = NationData.get(server);
        for (Map.Entry<UUID, Kingdom.Relation> entry : k.relations.entrySet()) {
            Kingdom.Relation r = entry.getValue();
            NationData.Nation other = nations.byId(entry.getKey());
            if (other == null) continue;
            if (r.stance == Kingdom.Stance.WAR) {
                if (Diplomacy.raid(level, k, other.id, 3 + level.random.nextInt(3))) {
                    say(monarch, "¡Tropas de " + other.name + " atacan tu capital!");
                }
            } else {
                r.score = Math.max(-100, Math.min(100, r.score + level.random.nextInt(7) - 3));
            }
        }
        say(monarch, "Día " + today + " en " + k.name + ": +" + income + " impuestos y comercio, -"
                + (upkeep + army.size()) + " gastos. Tesoro: " + k.treasury + (hungry ? ". ¡Falta comida!" : ""));
    }

    private static void family(ServerLevel level, Kingdom k, Census census, List<Person> subjects, long today) {
        List<Person> single = new ArrayList<>(subjects.stream()
                .filter(p -> p.spouse == null && p.adult(today)).toList());
        for (Person a : single) {
            if (a.spouse != null || level.random.nextInt(100) >= 25) continue;
            single.stream().filter(b -> b.spouse == null && b.genome.female() != a.genome.female()
                            && !census.closeKin(a, b) && a.bonds.getOrDefault(b.id, 0) > -20)
                    .max(Comparator.comparingInt(b -> a.bonds.getOrDefault(b.id, 0)))
                    .ifPresent(b -> census.marry(a, b, today));
        }
        if (k.happiness < 50) return;
        AABB area = new AABB(k.capital).inflate(128.0D);
        for (CitizenEntity mother : level.getEntitiesOfClass(CitizenEntity.class, area, c -> k.id.equals(c.getRealmId()))) {
            Person m = census.find(mother.getPersonId());
            Person f = m == null ? null : census.find(m.spouse);
            if (m == null || f == null || !m.genome.female() || m.age(today) > 45 || level.random.nextInt(100) >= 20) continue;
            CitizenEntity baby = MiEjercito.CITIZEN.get().create(level);
            if (baby == null) return;
            Person child = census.baby(m, f, k.id, today);
            baby.moveTo(mother.getX(), mother.getY(), mother.getZ(), 0.0F, 0.0F);
            baby.settle(child, k.id, mother.blockPosition());
            level.addFreshEntity(baby);
        }
    }

    /** El libro de recetas muestra las del mod desde el principio. */
    @SubscribeEvent
    public static void recipes(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.awardRecipes(player.server.getRecipeManager().getRecipes().stream()
                .filter(r -> r.getId().getNamespace().equals(MiEjercito.ID)).toList());
    }
}
