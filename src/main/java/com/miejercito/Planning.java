package com.miejercito;

import com.miejercito.reino.Kingdom;
import com.miejercito.reino.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;

/** Lo que el monarca pide desde el catalogo; aqui se comprueba todo en el servidor. */
final class Planning {
    private Planning() {}

    /** Ordenes del catalogo. */
    static final int TOGGLE_AUTO = 0, CANCEL_LAST = 1, SET_CENTER = 2;

    private static Kingdom kingdom(ServerPlayer player) {
        Kingdom kingdom = Realm.get(player.server).of(player.getUUID());
        if (kingdom == null || player.level().dimension() != Level.OVERWORLD) {
            say(player, "Primero funda un reino con la corona (solo se construye en el mundo principal)");
            return null;
        }
        return kingdom;
    }

    private static boolean holdsPlan(ServerPlayer player) {
        return player.getMainHandItem().is(MiEjercito.TOWN_PLAN.get())
                || player.getOffhandItem().is(MiEjercito.TOWN_PLAN.get());
    }

    static void openCatalog(ServerPlayer player) {
        Kingdom k = kingdom(player);
        if (k == null) return;
        String project = k.project.isEmpty() ? "" : Building.valueOf(k.project).label;
        String queue = String.join(", ", k.queue.stream().map(s -> Building.valueOf(s.type()).label).toList());
        Net.send(player, new Net.Catalog(k.auto, k.treasury, k.stock(Kingdom.Good.WOOD),
                k.stock(Kingdom.Good.STONE), project, queue));
    }

    static void order(ServerPlayer player, int ordinal, BlockPos origin, int rotation) {
        if (!holdsPlan(player) || ordinal < 0 || ordinal >= Building.values().length || rotation < 0
                || rotation >= Rotation.values().length || origin.distSqr(player.blockPosition()) > 80 * 80
                || !player.serverLevel().hasChunkAt(origin)) return;
        Kingdom k = kingdom(player);
        if (k == null) return;
        Building building = Building.values()[ordinal];
        String problem = Town.order(player.serverLevel(), k, building, origin, Rotation.values()[rotation]);
        if (problem != null) {
            say(player, problem);
            return;
        }
        Realm.get(player.server).setDirty();
        say(player, "Encargo anotado: " + building.label + " (" + building.wood + " madera, " + building.stone
                + " piedra). Los constructores trabajan de día.");
        Town.assignJobs(player.serverLevel(), k);
        if (!Town.hasBuilder(player.serverLevel(), k)) {
            say(player, "Aún no tienes ningún Constructor cerca: trae un vecino con la carta de ciudadanía "
                    + "o dale un ladrillo a uno para que lo sea.");
        }
    }

    static void command(ServerPlayer player, int command) {
        if (!holdsPlan(player)) return;
        Kingdom k = kingdom(player);
        if (k == null) return;
        if (command == TOGGLE_AUTO) {
            k.auto = !k.auto;
            if (k.auto && k.town == null) k.town = player.blockPosition();
            say(player, k.auto ? "Los constructores levantarán el pueblo por su cuenta." : "Solo harán tus encargos.");
        } else if (command == CANCEL_LAST) {
            if (!k.queue.isEmpty()) {
                Kingdom.Site removed = k.queue.remove(k.queue.size() - 1);
                say(player, "Encargo anulado: " + Building.valueOf(removed.type()).label);
            } else if (!k.project.isEmpty()) {
                say(player, "Obra abandonada: " + Building.valueOf(k.project).label);
                k.project = "";
            }
        } else if (command == SET_CENTER) {
            k.town = player.blockPosition();
            k.plot = 0;
            say(player, "Centro del pueblo fijado aquí.");
        }
        Realm.get(player.server).setDirty();
        Town.assignJobs(player.serverLevel(), k);
        openCatalog(player);
    }

    private static void say(ServerPlayer player, String text) { player.sendSystemMessage(Component.literal(text)); }
}
