package com.miejercito;

import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import static net.minecraft.world.item.Items.*;

/**
 * Lo que compra y vende cada oficio. Se paga con esmeraldas, con oro y trocando materiales
 * comunes y raros.
 */
final class Trades {
    private Trades() {}

    static MerchantOffers offers(CitizenEntity.Job job) {
        MerchantOffers list = new MerchantOffers();
        switch (job) {
            case NONE -> {}
            case FARMER -> {
                trade(list, WHEAT, 20, EMERALD, 1);
                trade(list, EMERALD, 1, BREAD, 6);
                trade(list, GOLD_INGOT, 1, APPLE, 12);
                trade(list, IRON_INGOT, 2, CAKE, 1);
                trade(list, DIAMOND, 1, GOLDEN_CARROT, 12);
            }
            case FISHER -> {
                trade(list, STRING, 16, EMERALD, 1);
                trade(list, EMERALD, 1, COOKED_COD, 6);
                trade(list, COAL, 10, COOKED_SALMON, 5);
                trade(list, EMERALD, 4, FISHING_ROD, 1);
                trade(list, PRISMARINE_SHARD, 8, EMERALD, 3);
            }
            case SHEPHERD -> {
                trade(list, WHITE_WOOL, 16, EMERALD, 1);
                trade(list, EMERALD, 1, WHITE_WOOL, 8);
                trade(list, WHEAT, 12, LEAD, 2);
                trade(list, GOLD_INGOT, 2, SADDLE, 1);
                trade(list, EMERALD, 2, SHEARS, 1);
            }
            case FLETCHER -> {
                trade(list, STICK, 32, EMERALD, 1);
                trade(list, EMERALD, 1, ARROW, 16);
                trade(list, FLINT, 16, BOW, 1);
                trade(list, EMERALD, 5, CROSSBOW, 1);
                trade(list, GOLD_INGOT, 4, SPECTRAL_ARROW, 16);
            }
            case LIBRARIAN -> {
                trade(list, PAPER, 24, EMERALD, 1);
                trade(list, EMERALD, 1, BOOK, 2);
                trade(list, GOLD_INGOT, 3, NAME_TAG, 1);
                enchanted(list, 16, DIAMOND, 1, new EnchantmentInstance(Enchantments.ALL_DAMAGE_PROTECTION, 3));
                enchanted(list, 20, DIAMOND, 2, new EnchantmentInstance(Enchantments.MENDING, 1));
            }
            case CARTOGRAPHER -> {
                trade(list, PAPER, 24, EMERALD, 1);
                trade(list, EMERALD, 2, MAP, 1);
                trade(list, GOLD_INGOT, 1, COMPASS, 1);
                trade(list, EMERALD, 3, MiEjercito.CONTRACT.get(), 1);
                trade(list, EMERALD, 5, MiEjercito.BATON.get(), 1);
                trade(list, GOLD_INGOT, 3, MiEjercito.WHISTLE.get(), 1);
            }
            case CLERIC -> {
                trade(list, ROTTEN_FLESH, 32, EMERALD, 1);
                trade(list, EMERALD, 1, REDSTONE, 4);
                trade(list, GOLD_INGOT, 2, GLOWSTONE, 3);
                trade(list, EMERALD, 5, ENDER_PEARL, 1);
                trade(list, NETHERITE_SCRAP, 1, ENCHANTED_GOLDEN_APPLE, 1);
            }
            case ARMORER -> {
                trade(list, IRON_INGOT, 6, EMERALD, 1);
                trade(list, EMERALD, 6, IRON_HELMET, 1);
                trade(list, EMERALD, 10, IRON_CHESTPLATE, 1);
                trade(list, EMERALD, 8, IRON_LEGGINGS, 1);
                trade(list, EMERALD, 5, IRON_BOOTS, 1);
                trade(list, DIAMOND, 6, EMERALD, 12, DIAMOND_CHESTPLATE);
            }
            case WEAPONSMITH -> {
                trade(list, COAL, 16, EMERALD, 1);
                trade(list, EMERALD, 5, IRON_SWORD, 1);
                trade(list, EMERALD, 5, IRON_AXE, 1);
                trade(list, DIAMOND, 2, EMERALD, 8, DIAMOND_SWORD);
                trade(list, GOLD_INGOT, 1, MiEjercito.CANNONBALL.get(), 4);
                trade(list, EMERALD, 24, MiEjercito.HAND_CANNON.get(), 1);
                trade(list, EMERALD, 40, MiEjercito.MORTAR.get(), 1);
            }
            case TOOLSMITH -> {
                trade(list, IRON_INGOT, 6, EMERALD, 1);
                trade(list, EMERALD, 4, IRON_PICKAXE, 1);
                trade(list, EMERALD, 3, IRON_SHOVEL, 1);
                trade(list, DIAMOND, 3, EMERALD, 8, DIAMOND_PICKAXE);
                trade(list, NETHERITE_SCRAP, 1, EMERALD, 24);
            }
            case BUTCHER -> {
                trade(list, PORKCHOP, 14, EMERALD, 1);
                trade(list, BEEF, 10, EMERALD, 1);
                trade(list, EMERALD, 1, COOKED_PORKCHOP, 5);
                trade(list, COAL, 12, COOKED_BEEF, 6);
                trade(list, GOLD_INGOT, 1, COOKED_MUTTON, 8);
            }
            case LEATHERWORKER -> {
                trade(list, LEATHER, 8, EMERALD, 1);
                trade(list, EMERALD, 3, LEATHER_CHESTPLATE, 1);
                trade(list, IRON_INGOT, 3, LEATHER_HORSE_ARMOR, 1);
                trade(list, GOLD_INGOT, 6, IRON_HORSE_ARMOR, 1);
                trade(list, DIAMOND, 3, DIAMOND_HORSE_ARMOR, 1);
            }
            case MASON -> {
                trade(list, CLAY_BALL, 12, EMERALD, 1);
                trade(list, EMERALD, 1, STONE_BRICKS, 16);
                trade(list, COAL, 8, BRICKS, 8);
                trade(list, GOLD_INGOT, 1, QUARTZ_BLOCK, 8);
                trade(list, AMETHYST_SHARD, 8, EMERALD, 2);
            }
        }
        return list;
    }

    private static void trade(MerchantOffers list, Item cost, int count, Item result, int amount) {
        list.add(new MerchantOffer(new ItemStack(cost, count), new ItemStack(result, amount), 12, 1, 0.05F));
    }

    private static void trade(MerchantOffers list, Item cost, int count, Item second, int more, Item result) {
        list.add(new MerchantOffer(new ItemStack(cost, count), new ItemStack(second, more), new ItemStack(result),
                3, 1, 0.05F));
    }

    private static void enchanted(MerchantOffers list, int emeralds, Item rare, int count, EnchantmentInstance what) {
        list.add(new MerchantOffer(new ItemStack(EMERALD, emeralds), new ItemStack(rare, count),
                EnchantedBookItem.createForEnchantment(what), 3, 1, 0.05F));
    }
}
