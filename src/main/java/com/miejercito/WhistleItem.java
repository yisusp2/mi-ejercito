package com.miejercito;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Clic: elige a que escuadron manda el baston. Agachado + clic: recuento del ejercito. */
public class WhistleItem extends Item {
    private static final String KEY = "miejercito_escuadron";

    public WhistleItem(Properties properties) { super(properties); }

    /** NONE significa "todo el ejercito". */
    public static Squad selected(Player player) {
        return Squad.byId(player.getPersistentData().getInt(KEY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            if (player.isShiftKeyDown()) {
                report(player);
            } else {
                Squad next = Squad.byId(selected(player).ordinal() + 1);
                player.getPersistentData().putInt(KEY, next.ordinal());
                player.displayClientMessage(next == Squad.NONE
                        ? Component.translatable("msg.miejercito.mando_todos")
                        : Component.translatable("msg.miejercito.mando", next.displayName()), true);
                player.playSound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.0F, 1.5F);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static void report(Player player) {
        List<SoldierEntity> all = player.level().getEntitiesOfClass(SoldierEntity.class,
                player.getBoundingBox().inflate(96.0D), s -> s.isAlive() && s.isOwnedBy(player));
        player.sendSystemMessage(Component.translatable("msg.miejercito.recuento", all.size()));
        for (Squad squad : Squad.values()) {
            List<SoldierEntity> members = all.stream().filter(s -> s.getSquad() == squad).toList();
            if (members.isEmpty()) continue;
            player.sendSystemMessage(Component.empty().append(squad.displayName()).append(": " + members.size()));
            for (SoldierEntity s : members) {
                player.sendSystemMessage(Component.literal("  ").append(s.getName()).append(
                        " \u2764 " + (int) Math.ceil(s.getHealth()) + "  [" + s.blockPosition().getX() + ", "
                                + s.blockPosition().getY() + ", " + s.blockPosition().getZ() + "]"));
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.miejercito.silbato.1"));
        tooltip.add(Component.translatable("tooltip.miejercito.silbato.2"));
    }
}
