package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class ContractItem extends Item {
    public ContractItem(Properties properties) { super(properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (!level.isClientSide) {
            SoldierEntity soldier = MiEjercito.SOLDIER.get().create(level);
            if (soldier == null) return InteractionResult.FAIL;
            BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
            soldier.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, player.getYRot() + 180.0F, 0.0F);
            if (!level.noCollision(soldier)) return InteractionResult.FAIL;
            soldier.setOwner(player);
            soldier.free(pos);
            level.addFreshEntity(soldier);
            if (!player.getAbilities().instabuild) context.getItemInHand().shrink(1);
            player.displayClientMessage(Component.translatable("msg.miejercito.reclutado"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
