package com.miejercito;

import com.miejercito.mundo.CityPlan;
import com.miejercito.reino.Race;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/** Comando /reino: la capital del territorio y la diplomacia, con botones en el chat. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class KingdomCommands {
    private KingdomCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("reino").executes(KingdomCommands::diplomacy);
        root.then(Commands.literal("capital").executes(c -> capital(c.getSource())));
        // Comprobaciones tecnicas, solo para operadores
        root.then(Commands.literal("caminos").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.roads(c.getSource())));
        root.then(Commands.literal("terreno").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.terrain(c.getSource())));
        root.then(Commands.literal("prueba_magia").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.magic(c.getSource())));
        root.then(Commands.literal("prueba_arco").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.archers(c.getSource())));
        root.then(Commands.literal("prueba_asedio").requires(s -> s.hasPermission(2))
                .then(Commands.argument("paso", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 5))
                        .executes(c -> SelfTest.siege(c.getSource(),
                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "paso")))));
        root.then(Commands.literal("prueba_muebles").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.furniture(c.getSource())));
        root.then(Commands.literal("contar_muebles").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.countFurniture(c.getSource())));
        root.then(Commands.literal("diplomacia").executes(KingdomCommands::diplomacy));
        for (String action : List.of("regalo", "comercio", "alianza", "guerra", "paz")) {
            root.then(Commands.literal(action).then(Commands.argument("reino", IntegerArgumentType.integer(1))
                    .executes(c -> {
                        ServerPlayer player = c.getSource().getPlayerOrException();
                        List<NationData.Nation> nations = NationData.get(player.server).list();
                        int index = IntegerArgumentType.getInteger(c, "reino") - 1;
                        if (index < nations.size()) Diplomacy.act(player, nations.get(index), action);
                        else Diplomacy.say(player, "No conoces ese reino");
                        return 1;
                    })));
        }
        event.getDispatcher().register(root);
    }

    private static MutableComponent button(String label, String command) {
        return Component.literal("[" + label + "] ").withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    private static int diplomacy(CommandContext<net.minecraft.commands.CommandSourceStack> context)
            throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        List<NationData.Nation> nations = NationData.get(player.server).list();
        if (nations.isEmpty()) {
            Diplomacy.say(player, "Aún no has descubierto ningún reino. Explora en busca de sus ciudades.");
        }
        Embassy.Envoy envoy = Embassy.get(player.server).of(player.getUUID());
        for (int i = 0; i < nations.size(); i++) {
            NationData.Nation other = nations.get(i);
            Embassy.Relation relation = envoy.relation(other.id);
            String people = other.race < 0 ? "mixto" : Race.values()[other.race].label(false);
            player.sendSystemMessage(Component.literal((i + 1) + ". " + other.name + " (" + people + ")")
                    .withStyle(ChatFormatting.GOLD));
            Diplomacy.say(player, "Gobierna: " + (other.rulerName.isEmpty() ? "desconocido" : other.rulerName) + ". "
                    + Diplomacy.stance(relation.stance) + ", relación " + relation.score);
            for (NationData.City city : other.cities.values()) {
                Diplomacy.say(player, "  " + CityPlan.Size.values()[city.size].label + " " + city.name
                        + " (" + city.center.getX() + ", " + city.center.getZ() + ")"
                        + (city.lordName.isEmpty() ? "" : " · cacique " + city.lordName));
            }
            int id = i + 1;
            MutableComponent row = button("Obsequio", "/reino regalo " + id);
            if (relation.stance == Embassy.Stance.WAR) row.append(button("Paz", "/reino paz " + id));
            else row.append(button("Comercio", "/reino comercio " + id)).append(button("Alianza", "/reino alianza " + id))
                    .append(button("Guerra", "/reino guerra " + id));
            player.sendSystemMessage(row);
        }
        return 1;
    }

    /** Donde esta la capital del territorio en el que se encuentra quien pregunta. */
    private static int capital(net.minecraft.commands.CommandSourceStack source) {
        var level = source.getServer().overworld();
        var here = new net.minecraft.world.level.ChunkPos(net.minecraft.core.BlockPos.containing(source.getPosition()));
        var context = KingdomStructure.context(level, here);
        var found = KingdomStructure.capital(context, KingdomStructure.region(here.x), KingdomStructure.region(here.z));
        String text = found.map(c -> "La capital de este territorio esta en x=" + c.getMiddleBlockX()
                        + " z=" + c.getMiddleBlockZ())
                .orElse("Este territorio no tiene capital: es casi todo mar o montana. Viaja unos 2500 bloques.");
        source.sendSuccess(() -> net.minecraft.network.chat.Component.literal(text), false);
        return found.isPresent() ? 1 : 0;
    }

}
