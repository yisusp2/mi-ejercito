package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Trae un colono a tu reino. */
public class CitizenshipItem extends Item {
    public CitizenshipItem(Properties properties) { super(properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (!level.isClientSide) {
            Kingdom kingdom = Realm.get(level.getServer()).of(player.getUUID());
            if (kingdom == null) {
                player.displayClientMessage(Component.literal("Primero funda un reino con la corona"), true);
                return InteractionResult.FAIL;
            }
            BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
            CitizenEntity citizen = MiEjercito.CITIZEN.get().create(level);
            if (citizen == null) return InteractionResult.FAIL;
            citizen.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, player.getYRot() + 180.0F, 0.0F);
            if (!level.noCollision(citizen)) return InteractionResult.FAIL;
            Person person = Census.get(level.getServer()).newcomer(kingdom.id, Census.today(level.getServer()));
            citizen.settle(person, kingdom.id, pos);
            level.addFreshEntity(citizen);
            if (!player.getAbilities().instabuild) context.getItemInHand().shrink(1);
            player.sendSystemMessage(Component.literal(person.fullName() + " se une a " + kingdom.name + "."));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
