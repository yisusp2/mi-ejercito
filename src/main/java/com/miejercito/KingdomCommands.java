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
        root.then(Commands.literal("titanes").requires(s -> s.hasPermission(2)).executes(c -> titans(c.getSource())));
        root.then(Commands.literal("abismo").requires(s -> s.hasPermission(2)).executes(c -> abyss(c.getSource())));
        // Comprobaciones tecnicas, solo para operadores
        root.then(Commands.literal("caminos").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.roads(c.getSource())));
        root.then(Commands.literal("terreno").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.terrain(c.getSource())));
        root.then(Commands.literal("prueba_abismo").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.abyss(c.getSource())));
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
        root.then(Commands.literal("prueba_bestia").requires(s -> s.hasPermission(2))
                .executes(c -> com.miejercito.criatura.BeastTest.run(c.getSource().getLevel(), net.minecraft.core.BlockPos.containing(c.getSource().getPosition())))
                .then(Commands.literal("sitios").executes(c -> com.miejercito.criatura.BeastTest.places(c.getSource().getLevel(), net.minecraft.core.BlockPos.containing(c.getSource().getPosition())))));
        root.then(Commands.literal("prueba_devorador").requires(s -> s.hasPermission(2))
                .executes(c -> com.miejercito.criatura.abismo.DevourerTest.run(c.getSource().getLevel())));
        root.then(Commands.literal("prueba_dragon").requires(s -> s.hasPermission(2))
                .executes(c -> com.miejercito.criatura.dragon.DragonTest.run(c.getSource().getServer().overworld()))
                .then(Commands.literal("recargada").executes(c -> com.miejercito.criatura.dragon.DragonTest.reload(c.getSource().getServer().overworld()))));
        root.then(Commands.literal("voragine").requires(s -> s.hasPermission(2)).executes(c -> com.miejercito.criatura.voragine.VoragineTest.find(c.getSource())));
        root.then(Commands.literal("prueba_voragine").requires(s -> s.hasPermission(2))
                .executes(c -> com.miejercito.criatura.voragine.VoragineTest.run(c.getSource().getServer().overworld()))
                .then(Commands.literal("recargada").executes(c -> com.miejercito.criatura.voragine.VoragineTest.reload(c.getSource().getServer().overworld()))));
        root.then(Commands.literal("prueba_sociedad").requires(s -> s.hasPermission(2))
                .executes(c -> SocialTest.run(c.getSource().getServer().overworld()))
                .then(Commands.literal("recargada").executes(c -> SocialTest.reload(c.getSource().getServer().overworld()))));
        root.then(Commands.literal("contar_muebles").requires(s -> s.hasPermission(2))
                .executes(c -> SelfTest.countFurniture(c.getSource())));
        root.then(Commands.literal("lugar").executes(c -> RealmCommands.place(c.getSource().getPlayerOrException())));
        root.then(Commands.literal("ciudades").executes(c -> RealmCommands.cities(c.getSource().getPlayerOrException())));
        root.then(Commands.literal("viaje").executes(c -> Voyages.status(c.getSource().getPlayerOrException()))
                .then(Commands.literal("cancelar").executes(c -> {
                    Voyages.cancel(c.getSource().getPlayerOrException());
                    return 1;
                })));
        root.then(Commands.literal("noticias").executes(c -> RealmCommands.news(c.getSource().getPlayerOrException())));
        root.then(Commands.literal("reinos").executes(c -> RealmCommands.realms(c.getSource().getPlayerOrException())));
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

    static MutableComponent button(String label, String command) {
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

    /** Donde esta la Cordillera de los Titanes mas cercana y los esqueletos que hay por alli. */
    private static int titans(net.minecraft.commands.CommandSourceStack source) {
        if (!(source.getServer().overworld().getChunkSource().getGenerator() instanceof TerrainGenerator terrain)) {
            source.sendFailure(Component.literal("Este mundo usa el terreno clasico: no tiene Cordillera de los Titanes"));
            return 0;
        }
        var at = net.minecraft.core.BlockPos.containing(source.getPosition());
        int[] land = terrain.geography().titanLand(at.getX(), at.getZ());
        if (land == null) {
            source.sendFailure(Component.literal("No hay ninguna Cordillera de los Titanes a menos de 48000 bloques"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Cordillera de los Titanes: centro en x=" + land[0] + " z=" + land[1] + ", unos "
                + land[2] * 2 + " x " + land[3] * 2 + " bloques").withStyle(ChatFormatting.GOLD), false);
        boolean inside = Math.hypot(land[0] - at.getX(), land[1] - at.getZ()) < land[2];
        var found = terrain.geography().titanRemains(inside ? at.getX() : land[0], inside ? at.getZ() : land[1], land[2]);
        for (var r : found.subList(0, Math.min(8, found.size()))) {
            source.sendSuccess(() -> Component.literal("  " + r.rest().label + " (titan de " + r.length() + " bloques) ")
                    .append(button(r.x() + " " + (r.y() + 40) + " " + r.z(), "/tp @s " + r.x() + " " + (r.y() + 40) + " " + r.z())), false);
        }
        return found.size();
    }

    /** Donde esta el Abismo Eterno mas cercano, y lo mejor que ver en el. */
    private static int abyss(net.minecraft.commands.CommandSourceStack source) {
        if (!(source.getServer().overworld().getChunkSource().getGenerator() instanceof TerrainGenerator terrain)) {
            source.sendFailure(Component.literal("Este mundo usa el terreno clasico: no tiene Abismo Eterno"));
            return 0;
        }
        if (!terrain.geography().config.abyss().on()) {
            source.sendFailure(Component.literal("Este mundo es de una version anterior a la 7.0: el Abismo Eterno solo sale en mundos nuevos"));
            return 0;
        }
        var at = net.minecraft.core.BlockPos.containing(source.getPosition());
        int[] land = terrain.geography().abyssLand(at.getX(), at.getZ());
        if (land == null) {
            source.sendFailure(Component.literal("No hay ningun Abismo Eterno a menos de 60000 bloques"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Abismo Eterno: centro en x=" + land[0] + " z=" + land[1] + ", unos "
                + land[2] * 2 + " x " + land[3] * 2 + " bloques").withStyle(ChatFormatting.DARK_AQUA), false);
        boolean inside = terrain.geography().abyss(at.getX(), at.getZ()) > 0.05;
        var found = terrain.geography().depths(inside ? at.getX() : land[0], inside ? at.getZ() : land[1], inside ? 1500 : land[2]);
        for (var d : found) {
            source.sendSuccess(() -> Component.literal("  " + d.kind() + " (a " + (63 - d.y()) + " de profundidad) ")
                    .append(button(d.x() + " " + (d.y() + 8) + " " + d.z(), "/tp @s " + d.x() + " " + (d.y() + 8) + " " + d.z())), false);
        }
        return found.size();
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
