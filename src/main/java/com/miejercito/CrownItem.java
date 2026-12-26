package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.Random;

/** Usada sobre un bloque funda el reino (o abre su panel). Al aire se pone como casco. */
public class CrownItem extends ArmorItem {
    public CrownItem(Properties properties) { super(ArmorMaterials.GOLD, Type.HELMET, properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (!level.isClientSide) {
            Realm realm = Realm.get(level.getServer());
            Kingdom kingdom = realm.of(player.getUUID());
            if (kingdom == null) {
                kingdom = new Kingdom();
                kingdom.monarch = player.getUUID();
                kingdom.name = "Reino " + Stories.surname(new Random());
                kingdom.capital = context.getClickedPos().above();
                kingdom.lastDay = Census.today(level.getServer());
                realm.add(kingdom);
                player.sendSystemMessage(Component.literal("¡Has fundado el " + kingdom.name
                        + "! Puedes cambiar el nombre con /reino nombre <nombre>"));
            }
            KingdomCommands.panel(player, kingdom);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
