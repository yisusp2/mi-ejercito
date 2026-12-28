package com.miejercito;

import com.miejercito.reino.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.List;
import java.util.function.BiConsumer;

/** Comando /reino. El panel tiene botones pulsables en el chat. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class KingdomCommands {
    private KingdomCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("reino").executes(c -> run(c, KingdomCommands::panel));
        root.then(Commands.literal("nombre").then(Commands.argument("nombre", StringArgumentType.greedyString())
                .executes(c -> run(c, (p, k) -> {
                    k.name = StringArgumentType.getString(c, "nombre");
                    say(p, "Ahora se llama " + k.name);
                }))));
        root.then(Commands.literal("impuestos").then(Commands.argument("porcentaje", IntegerArgumentType.integer(0, 50))
                .executes(c -> run(c, (p, k) -> {
                    k.taxes = IntegerArgumentType.getInteger(c, "porcentaje");
                    say(p, "Impuestos al " + k.taxes + "%");
                }))));
        root.then(Commands.literal("censo").executes(c -> run(c, KingdomCommands::census)));
        root.then(Commands.literal("depositar").executes(c -> run(c, KingdomCommands::deposit)));
        root.then(Commands.literal("retirar").then(Commands.argument("cantidad", IntegerArgumentType.integer(1, 640))
                .executes(c -> run(c, (p, k) -> withdraw(p, k, IntegerArgumentType.getInteger(c, "cantidad"))))));

        for (Kingdom.Good good : Kingdom.Good.values()) {
            root.then(Commands.literal("vender").then(Commands.literal(good.label)
                    .executes(c -> run(c, (p, k) -> sell(p, k, good)))));
            root.then(Commands.literal("sacar").then(Commands.literal(good.label)
                    .executes(c -> run(c, (p, k) -> take(p, k, good)))));
        }
        for (Title title : Title.values()) {
            if (title.cost == 0) continue;
            root.then(Commands.literal("nombrar").then(Commands.literal(title.name().toLowerCase())
                    .executes(c -> run(c, (p, k) -> ennoble(p, k, title)))));
        }
        root.then(Commands.literal("capital").executes(c -> capital(c.getSource())));
        root.then(Commands.literal("diplomacia").executes(c -> run(c, KingdomCommands::diplomacy)));
        for (String action : List.of("regalo", "comercio", "alianza", "guerra", "paz")) {
            root.then(Commands.literal(action).then(Commands.argument("reino", IntegerArgumentType.integer(1))
                    .executes(c -> run(c, (p, k) -> {
                        List<NationData.Nation> nations = NationData.get(p.getServer()).list();
                        int index = IntegerArgumentType.getInteger(c, "reino") - 1;
                        if (index < nations.size()) Diplomacy.act(p, k, nations.get(index), action);
                        else say(p, "No conoces ese reino");
                    }))));
        }
        event.getDispatcher().register(root);
    }

    private static int run(CommandContext<CommandSourceStack> context, BiConsumer<Player, Kingdom> action)
            throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Realm realm = Realm.get(player.server);
        Kingdom kingdom = realm.of(player.getUUID());
        if (kingdom == null) {
            say(player, "Aún no tienes reino: usa la corona sobre un bloque");
            return 0;
        }
        action.accept(player, kingdom);
        realm.setDirty();
        return 1;
    }

    static void say(Player player, String text) { player.sendSystemMessage(Component.literal(text)); }

    static MutableComponent button(String label, String command) {
        return Component.literal("[" + label + "] ").withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    public static void panel(Player player, Kingdom k) {
        Census census = Census.get(player.getServer());
        long subjects = census.all().stream().filter(p -> p.alive && k.id.equals(p.realm)).count();
        long nobles = census.all().stream()
                .filter(p -> p.alive && k.id.equals(p.realm) && p.title != Title.NONE).count();
        player.sendSystemMessage(Component.literal("== " + k.name + " ==").withStyle(ChatFormatting.GOLD));
        say(player, "Tesoro: " + k.treasury + "  Impuestos: " + k.taxes + "%  Felicidad: " + k.happiness + "/100");
        say(player, "Súbditos: " + subjects + "  Nobles: " + nobles);
        for (Kingdom.Good good : Kingdom.Good.values()) {
            player.sendSystemMessage(Component.literal(good.label + ": " + Storage.count(player.getServer().overworld(), k, good) + "  ")
                    .append(button("vender", "/reino vender " + good.label))
                    .append(button("sacar", "/reino sacar " + good.label)));
        }
        player.sendSystemMessage(button("Censo", "/reino censo").append(button("Diplomacia", "/reino diplomacia"))
                .append(button("Depositar lo de la mano", "/reino depositar"))
                .append(button("Retirar 10", "/reino retirar 10")));
        player.sendSystemMessage(button("Impuestos 5%", "/reino impuestos 5")
                .append(button("10%", "/reino impuestos 10")).append(button("25%", "/reino impuestos 25")));
        player.sendSystemMessage(Component.literal("Mira a un súbdito: ")
                .append(button("Caballero", "/reino nombrar knight")).append(button("Barón", "/reino nombrar baron"))
                .append(button("Conde", "/reino nombrar count")).append(button("Duque", "/reino nombrar duke")));
    }

    private static void census(Player player, Kingdom k) {
        Census census = Census.get(player.getServer());
        long today = Census.today(player.getServer());
        say(player, "Censo de " + k.name + ":");
        census.all().stream().filter(p -> p.alive && k.id.equals(p.realm)).limit(40).forEach(p -> {
            Person spouse = census.find(p.spouse);
            say(player, " " + (p.title == Title.NONE ? "" : p.title.label(p.genome.female()) + " ") + p.fullName()
                    + ", " + p.age(today) + " años" + (spouse == null ? "" : ", cónyuge de " + spouse.fullName()));
        });
    }

    private static void deposit(Player player, Kingdom k) {
        ItemStack stack = player.getMainHandItem();
        if (!stack.is(MiEjercito.COIN.get())) {
            say(player, "Ten en la mano monedas del reino");
            return;
        }
        int total = stack.getCount();
        k.treasury += total;
        stack.setCount(0);
        say(player, "Depositadas " + total + " monedas");
    }

    private static void withdraw(Player player, Kingdom k, int amount) {
        if (k.treasury < amount) {
            say(player, "No hay suficiente en el tesoro");
            return;
        }
        k.treasury -= amount;
        give(player, MiEjercito.COIN.get(), amount);
    }

    private static void give(Player player, Item item, int amount) {
        while (amount > 0) {
            int size = Math.min(amount, new ItemStack(item).getMaxStackSize());
            ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(item, size));
            amount -= size;
        }
    }

    private static void sell(Player player, Kingdom k, Kingdom.Good good) {
        ServerLevel level = player.getServer().overworld();
        int amount = Storage.take(level, k, good, Storage.count(level, k, good));
        if (amount == 0) return;
        k.treasury += amount * good.price;
        say(player, "Vendidas " + amount + " de " + good.label + " por " + amount * good.price);
    }

    private static void take(Player player, Kingdom k, Kingdom.Good good) {
        int amount = Storage.take(player.getServer().overworld(), k, good, good == Kingdom.Good.WEAPONS ? 1 : 64);
        if (amount > 0) give(player, ModContent.itemFor(good), amount);
    }

    private static void ennoble(Player player, Kingdom k, Title title) {
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle().scale(8.0D);
        AABB area = player.getBoundingBox().expandTowards(look).inflate(1.0D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, start, start.add(look), area,
                e -> e instanceof LivingEntity && e.isAlive(), 64.0D);
        Entity target = hit == null ? null : hit.getEntity();
        Census census = Census.get(player.getServer());
        Person person = target == null ? null : census.find(People.idOf(target));
        if (person == null || !k.id.equals(person.realm)) {
            say(player, "Mira de cerca a un soldado o ciudadano de tu reino");
        } else if (person.title.ordinal() >= title.ordinal()) {
            say(player, person.fullName() + " ya tiene ese título o uno mayor");
        } else if (k.treasury < title.cost) {
            say(player, "Cuesta " + title.cost + " monedas");
        } else {
            k.treasury -= title.cost;
            person.title = title;
            person.history.add("Día " + Census.today(player.getServer()) + ": recibió el título de "
                    + title.label(person.genome.female()) + " en " + k.name + ".");
            census.setDirty();
            say(player, person.fullName() + " es ahora " + title.label(person.genome.female()));
        }
    }

    private static void diplomacy(Player player, Kingdom k) {
        List<NationData.Nation> nations = NationData.get(player.getServer()).list();
        if (nations.isEmpty()) {
            say(player, "Aún no has descubierto ningún reino. Explora en busca de sus ciudades.");
        }
        for (int i = 0; i < nations.size(); i++) {
            NationData.Nation other = nations.get(i);
            Kingdom.Relation relation = k.relation(other.id);
            String people = other.race < 0 ? "mixto" : Race.values()[other.race].label(false);
            player.sendSystemMessage(Component.literal((i + 1) + ". " + other.name + " (" + people + ")")
                    .withStyle(ChatFormatting.GOLD));
            say(player, "Gobierna: " + (other.rulerName.isEmpty() ? "desconocido" : other.rulerName) + ". "
                    + Diplomacy.stance(relation.stance) + ", relación " + relation.score);
            for (NationData.City city : other.cities.values()) {
                say(player, "  " + com.miejercito.mundo.CityPlan.Size.values()[city.size].label + " " + city.name
                        + " (" + city.center.getX() + ", " + city.center.getZ() + ")"
                        + (city.lordName.isEmpty() ? "" : " · cacique " + city.lordName));
            }
            int id = i + 1;
            MutableComponent row = button("Regalo (50)", "/reino regalo " + id);
            if (relation.stance == Kingdom.Stance.WAR) row.append(button("Paz (200)", "/reino paz " + id));
            else row.append(button("Comercio", "/reino comercio " + id)).append(button("Alianza", "/reino alianza " + id))
                    .append(button("Guerra", "/reino guerra " + id));
            player.sendSystemMessage(row);
        }
    }

    /** Donde esta la capital del territorio en el que se encuentra quien pregunta. */
    private static int capital(net.minecraft.commands.CommandSourceStack source) {
        var level = source.getServer().overworld();
        var chunks = level.getChunkSource();
        var biomes = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                new net.minecraft.resources.ResourceLocation("miejercito", "has_structure/reino"));
        var here = new net.minecraft.world.level.ChunkPos(net.minecraft.core.BlockPos.containing(source.getPosition()));
        var context = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(
                source.getServer().registryAccess(), chunks.getGenerator(), chunks.getGenerator().getBiomeSource(),
                chunks.randomState(), level.getStructureManager(), level.getSeed(), here, level,
                biome -> biome.is(biomes));
        var found = KingdomStructure.capital(context, KingdomStructure.region(here.x), KingdomStructure.region(here.z));
        String text = found.map(c -> "La capital de este territorio esta en x=" + c.getMiddleBlockX()
                        + " z=" + c.getMiddleBlockZ())
                .orElse("Este territorio no tiene capital: es casi todo mar o montana. Viaja unos 2500 bloques.");
        source.sendSuccess(() -> net.minecraft.network.chat.Component.literal(text), false);
        return found.isPresent() ? 1 : 0;
    }

}
