package com.miejercito;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;

/** Armadura del reino: algo mejor que la de hierro. */
enum ReinoArmor implements ArmorMaterial {
    INSTANCE;

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return switch (type) {
            case HELMET -> 220;
            case CHESTPLATE -> 320;
            case LEGGINGS -> 300;
            case BOOTS -> 260;
        };
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return switch (type) {
            case HELMET -> 2;
            case CHESTPLATE -> 6;
            case LEGGINGS -> 5;
            case BOOTS -> 2;
        };
    }

    @Override
    public int getEnchantmentValue() { return 12; }

    @Override
    public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_IRON; }

    @Override
    public Ingredient getRepairIngredient() { return Ingredient.of(ModContent.INGOT.get()); }

    @Override
    public String getName() { return MiEjercito.ID + ":reino"; }

    @Override
    public float getToughness() { return 1.0F; }

    @Override
    public float getKnockbackResistance() { return 0.0F; }
}
