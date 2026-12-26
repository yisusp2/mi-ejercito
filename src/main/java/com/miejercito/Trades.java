package com.miejercito;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** Lo que compra y vende cada oficio. La moneda es la esmeralda, como con los aldeanos. */
final class Trades {
    private Trades() {}

    static MerchantOffers offers(CitizenEntity.Job job) {
        MerchantOffers list = new MerchantOffers();
        switch (job) {
            case NONE -> {}
            case FARMER -> {
                buy(list, Items.WHEAT, 20);
                buy(list, Items.CARROT, 22);
                sell(list, 1, Items.APPLE, 4);
                sell(list, 1, Items.PUMPKIN_PIE, 4);
                sell(list, 1, Items.BONE_MEAL, 8);
            }
            case LUMBERJACK -> {
                buy(list, Items.STICK, 32);
                sell(list, 1, Items.OAK_LOG, 8);
                sell(list, 1, Items.SPRUCE_LOG, 8);
                sell(list, 3, Items.IRON_AXE, 1);
            }
            case MINER -> {
                buy(list, Items.COAL, 15);
                sell(list, 1, Items.COBBLESTONE, 32);
                sell(list, 1, Items.LAPIS_LAZULI, 4);
                sell(list, 4, Items.IRON_PICKAXE, 1);
            }
            case SMELTER -> {
                buy(list, Items.RAW_IRON, 5);
                sell(list, 3, Items.IRON_INGOT, 2);
                sell(list, 1, Items.BRICK, 10);
                sell(list, 1, Items.GLASS, 6);
            }
            case SMITH -> {
                buy(list, Items.IRON_INGOT, 4);
                sell(list, 5, Items.IRON_SWORD, 1);
                sell(list, 5, Items.SHIELD, 1);
                sell(list, 9, Items.IRON_CHESTPLATE, 1);
                sell(list, 1, MiEjercito.CANNONBALL.get(), 4);
            }
            case MERCHANT -> {
                buy(list, Items.GOLD_INGOT, 3);
                sell(list, 8, Items.SADDLE, 1);
                sell(list, 6, Items.NAME_TAG, 1);
                sell(list, 3, MiEjercito.CITIZENSHIP.get(), 1);
                sell(list, 5, MiEjercito.CONTRACT.get(), 1);
            }
            case FISHER -> {
                buy(list, Items.STRING, 20);
                sell(list, 1, Items.COOKED_COD, 6);
                sell(list, 1, Items.COOKED_SALMON, 5);
                sell(list, 3, Items.FISHING_ROD, 1);
            }
            case SHEPHERD -> {
                buy(list, Items.WHEAT, 18);
                sell(list, 1, Items.WHITE_WOOL, 4);
                sell(list, 2, Items.SHEARS, 1);
                sell(list, 2, Items.LEAD, 2);
            }
            case BUTCHER -> {
                buy(list, Items.PORKCHOP, 7);
                buy(list, Items.BEEF, 10);
                sell(list, 1, Items.COOKED_PORKCHOP, 5);
                sell(list, 1, Items.COOKED_BEEF, 5);
            }
            case BAKER -> {
                buy(list, Items.WHEAT, 16);
                buy(list, Items.EGG, 16);
                sell(list, 1, Items.BREAD, 6);
                sell(list, 1, Items.COOKIE, 18);
                sell(list, 2, Items.CAKE, 1);
            }
            case BUILDER -> {
                buy(list, Items.CLAY_BALL, 10);
                sell(list, 1, Items.STONE_BRICKS, 16);
                sell(list, 1, Items.OAK_PLANKS, 24);
                sell(list, 1, Items.LANTERN, 2);
                sell(list, 4, MiEjercito.TOWN_PLAN.get(), 1);
            }
            case HEALER -> {
                buy(list, Items.ROTTEN_FLESH, 32);
                sell(list, 2, Items.GOLDEN_CARROT, 3);
                sell(list, 12, Items.GOLDEN_APPLE, 1);
                potion(list, 4, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.HEALING));
            }
            case LIBRARIAN -> {
                buy(list, Items.PAPER, 24);
                sell(list, 1, Items.BOOK, 2);
                sell(list, 2, Items.COMPASS, 1);
                sell(list, 2, Items.CLOCK, 1);
                sell(list, 3, MiEjercito.REGISTRY_BOOK.get(), 1);
            }
            case TAILOR -> {
                buy(list, Items.WHITE_WOOL, 18);
                sell(list, 2, Items.LEATHER_HELMET, 1);
                sell(list, 4, Items.LEATHER_CHESTPLATE, 1);
                sell(list, 3, Items.LEATHER_BOOTS, 1);
                sell(list, 1, Items.RED_BED, 1);
            }
            case ALCHEMIST -> {
                buy(list, Items.NETHER_WART, 20);
                sell(list, 1, Items.GLOWSTONE_DUST, 4);
                potion(list, 5, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.STRENGTH));
                potion(list, 5, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.SWIFTNESS));
                potion(list, 6, PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Potions.HARMING));
            }
            case HUNTER -> {
                buy(list, Items.LEATHER, 8);
                buy(list, Items.FEATHER, 24);
                sell(list, 1, Items.ARROW, 16);
                sell(list, 3, Items.BOW, 1);
                sell(list, 4, Items.CROSSBOW, 1);
            }
        }
        return list;
    }

    private static void buy(MerchantOffers list, Item item, int count) {
        list.add(new MerchantOffer(new ItemStack(item, count), new ItemStack(Items.EMERALD), 12, 1, 0.05F));
    }

    private static void sell(MerchantOffers list, int price, Item item, int count) {
        list.add(new MerchantOffer(new ItemStack(Items.EMERALD, price), new ItemStack(item, count), 12, 1, 0.05F));
    }

    private static void potion(MerchantOffers list, int price, ItemStack potion) {
        list.add(new MerchantOffer(new ItemStack(Items.EMERALD, price), potion, 6, 1, 0.05F));
    }
}
