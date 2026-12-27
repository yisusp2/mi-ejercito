package com.miejercito;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** Lo que compra y vende cada oficio. Todo se paga con la moneda del reino. */
final class Trades {
    private Trades() {}

    static MerchantOffers offers(CitizenEntity.Job job) {
        MerchantOffers list = new MerchantOffers();
        switch (job) {
            case NONE -> {}
            case FARMER -> {
                buy(list, ModContent.GRAIN.get(), 16);
                sell(list, 1, ModContent.GRAIN.get(), 8);
                sell(list, 1, ModContent.BREAD.get(), 4);
            }
            case LUMBERJACK -> {
                buy(list, ModContent.WOOD.get(), 16);
                sell(list, 1, ModContent.WOOD.get(), 8);
            }
            case MINER -> {
                buy(list, ModContent.STONE.get(), 16);
                sell(list, 1, ModContent.STONE.get(), 8);
            }
            case SMELTER -> {
                buy(list, ModContent.INGOT.get(), 6);
                sell(list, 2, ModContent.INGOT.get(), 2);
            }
            case SMITH -> {
                buy(list, ModContent.INGOT.get(), 5);
                sell(list, 5, ModContent.SWORD.get(), 1);
                sell(list, 5, ModContent.HELMET.get(), 1);
                sell(list, 9, ModContent.CHESTPLATE.get(), 1);
                sell(list, 7, ModContent.LEGGINGS.get(), 1);
                sell(list, 4, ModContent.BOOTS.get(), 1);
                sell(list, 1, MiEjercito.CANNONBALL.get(), 4);
                sell(list, 24, MiEjercito.HAND_CANNON.get(), 1);
                sell(list, 48, MiEjercito.MORTAR.get(), 1);
            }
            case MERCHANT -> {
                buy(list, ModContent.CLOTH.get(), 8);
                buy(list, ModContent.HIDES.get(), 8);
                sell(list, 3, MiEjercito.CITIZENSHIP.get(), 1);
                sell(list, 5, MiEjercito.CONTRACT.get(), 1);
                sell(list, 6, MiEjercito.BATON.get(), 1);
                sell(list, 4, MiEjercito.WHISTLE.get(), 1);
            }
            case FISHER -> {
                buy(list, ModContent.FISH.get(), 14);
                sell(list, 1, ModContent.FISH.get(), 6);
            }
            case SHEPHERD -> {
                buy(list, ModContent.GRAIN.get(), 18);
                sell(list, 1, ModContent.CHEESE.get(), 5);
                sell(list, 2, ModContent.CLOTH.get(), 4);
            }
            case BUTCHER -> {
                buy(list, ModContent.GRAIN.get(), 18);
                sell(list, 1, ModContent.SAUSAGE.get(), 5);
            }
            case BAKER -> {
                buy(list, ModContent.GRAIN.get(), 14);
                sell(list, 1, ModContent.BREAD.get(), 6);
            }
            case BUILDER -> {
                buy(list, ModContent.STONE.get(), 18);
                sell(list, 1, ModContent.WOOD.get(), 6);
                sell(list, 1, ModContent.STONE.get(), 6);
                sell(list, 4, MiEjercito.TOWN_PLAN.get(), 1);
            }
            case HEALER -> {
                buy(list, ModContent.CLOTH.get(), 8);
                sell(list, 1, ModContent.BANDAGE.get(), 4);
                sell(list, 5, ModContent.ELIXIR.get(), 1);
            }
            case LIBRARIAN -> {
                buy(list, ModContent.SCROLL.get(), 12);
                sell(list, 1, ModContent.SCROLL.get(), 4);
                sell(list, 3, MiEjercito.REGISTRY_BOOK.get(), 1);
            }
            case TAILOR -> {
                buy(list, ModContent.HIDES.get(), 10);
                sell(list, 1, ModContent.CLOTH.get(), 3);
            }
            case ALCHEMIST -> {
                buy(list, ModContent.GRAIN.get(), 20);
                sell(list, 5, ModContent.ELIXIR.get(), 1);
            }
            case HUNTER -> {
                buy(list, ModContent.GRAIN.get(), 20);
                sell(list, 1, ModContent.HIDES.get(), 4);
            }
        }
        return list;
    }

    private static void buy(MerchantOffers list, Item item, int count) {
        list.add(new MerchantOffer(new ItemStack(item, count), new ItemStack(MiEjercito.COIN.get()), 12, 1, 0.05F));
    }

    private static void sell(MerchantOffers list, int price, Item item, int count) {
        list.add(new MerchantOffer(new ItemStack(MiEjercito.COIN.get(), price), new ItemStack(item, count),
                12, 1, 0.05F));
    }
}
