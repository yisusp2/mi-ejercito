package com.miejercito;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.LinkedHashMap;
import java.util.Map;

/** Las riquezas con las que se trata entre reinos. Se valoran en medias esmeraldas. */
final class Wealth {
    private Wealth() {}

    /** En el orden en que se gastan al pagar. */
    private static Map<Item, Integer> values() {
        Map<Item, Integer> map = new LinkedHashMap<>();
        map.put(Items.EMERALD, 2);
        map.put(Items.GOLD_INGOT, 2);
        map.put(Items.IRON_INGOT, 1);
        map.put(Items.EMERALD_BLOCK, 18);
        map.put(Items.GOLD_BLOCK, 18);
        map.put(Items.IRON_BLOCK, 9);
        map.put(Items.DIAMOND, 8);
        map.put(Items.NETHERITE_SCRAP, 24);
        map.put(Items.NETHERITE_INGOT, 96);
        return map;
    }

    /** Valor en esmeraldas de todo el monton; 0 si no es un material valioso. */
    static int value(ItemStack stack) {
        return stack.isEmpty() ? 0 : values().getOrDefault(stack.getItem(), 0) * stack.getCount() / 2;
    }

    /** Cobra ese valor en esmeraldas de la mochila del jugador, o nada si no llega. Devuelve el cambio. */
    static boolean pay(Player player, int emeralds) {
        if (player.getAbilities().instabuild) return true;
        int needed = emeralds * 2;
        Map<Item, Integer> values = values();
        int owned = 0;
        for (ItemStack stack : player.getInventory().items) {
            owned += values.getOrDefault(stack.getItem(), 0) * stack.getCount();
        }
        if (owned < needed) return false;
        for (Map.Entry<Item, Integer> entry : values.entrySet()) {
            for (ItemStack stack : player.getInventory().items) {
                if (needed <= 0 || !stack.is(entry.getKey())) continue;
                int used = Math.min(stack.getCount(), (needed + entry.getValue() - 1) / entry.getValue());
                stack.shrink(used);
                needed -= used * entry.getValue();
            }
        }
        give(player, Items.EMERALD, -needed / 2);
        return true;
    }

    static void give(Player player, Item item, int amount) {
        for (int left = amount; left > 0; ) {
            int size = Math.min(left, new ItemStack(item).getMaxStackSize());
            ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(item, size));
            left -= size;
        }
    }
}
