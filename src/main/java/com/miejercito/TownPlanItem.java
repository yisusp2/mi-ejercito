package com.miejercito;

import com.miejercito.reino.Kingdom;
import com.miejercito.reino.Realm;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Marca donde construir el pueblo. Agachado, detiene las obras. */
public class TownPlanItem extends Item {
    public TownPlanItem(Properties properties) { super(properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (level instanceof ServerLevel server) {
            Realm realm = Realm.get(server.getServer());
            Kingdom kingdom = realm.of(player.getUUID());
            if (kingdom == null || server.dimension() != Level.OVERWORLD) {
                say(player, "Primero funda un reino con la corona (solo se construye en el mundo principal)");
                return InteractionResult.FAIL;
            }
            if (player.isShiftKeyDown()) {
                kingdom.town = null;
                say(player, "Obras detenidas.");
            } else {
                kingdom.town = context.getClickedPos().above();
                kingdom.plot = 0;
                kingdom.project = "";
                kingdom.built.clear();
                kingdom.houses.clear();
                say(player, "¡Aquí se levantará " + kingdom.name + "! Los constructores trabajarán de día "
                        + "donde el terreno sea llano y natural; no tocan lo que hayas construido.");
                if (Town.assignJobs(server, kingdom) == 0) {
                    say(player, "Trae vecinos con la carta de ciudadanía para que empiecen.");
                }
            }
            realm.setDirty();
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void say(Player player, String text) { player.sendSystemMessage(Component.literal(text)); }
}
