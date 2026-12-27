package com.miejercito;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Vendas: clic para curarte, o clic sobre un herido para curarlo. */
public class BandageItem extends Item {
    private static final float HEAL = 6.0F;

    public BandageItem(Properties properties) { super(properties); }

    private void apply(ItemStack stack, Player player, LivingEntity target) {
        target.heal(HEAL);
        target.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 1.0F, 1.0F);
        player.getCooldowns().addCooldown(this, 40);
        if (!player.getAbilities().instabuild) stack.shrink(1);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getHealth() >= player.getMaxHealth()) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) apply(stack, player, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        if (target.getHealth() >= target.getMaxHealth()) return InteractionResult.PASS;
        if (!player.level().isClientSide) apply(player.getItemInHand(hand), player, target);
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }
}
