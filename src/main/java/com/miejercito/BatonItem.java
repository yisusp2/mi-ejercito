package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Clic a un enemigo: atacar. Clic a un bloque: ir y vigilar.
 * Agachado + clic al aire: seguir / quieto / vigilar.
 * Agachado + clic a un bloque: defensivo / agresivo / pasivo.
 */
public class BatonItem extends Item {
    private static final double COMMAND_RADIUS = 96.0D;
    private static final double AIM_RANGE = 64.0D;

    public BatonItem(Properties properties) { super(properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        Level level = context.getLevel();
        if (!level.isClientSide) {
            if (player.isShiftKeyDown()) {
                cycleMode(player);
            } else {
                moveTo(player, context.getClickedPos().relative(context.getClickedFace()));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            if (player.isShiftKeyDown()) {
                cycleOrder(player);
            } else {
                aim(player);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!player.level().isClientSide) {
            if (target instanceof SoldierEntity soldier && soldier.isOwnedBy(player)) {
                toggleFollow(player, soldier);
            } else {
                attack(player, target);
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    /** Un solo soldado: que me siga o que vuelva a su vida. */
    private static void toggleFollow(Player player, SoldierEntity soldier) {
        boolean follow = soldier.getOrder() != Order.FOLLOW;
        if (follow) soldier.follow();
        else soldier.free(soldier.blockPosition());
        say(player, Component.translatable(follow ? "msg.miejercito.sigueme" : "msg.miejercito.descansa",
                soldier.getName()));
    }

    private static List<SoldierEntity> army(Player player) {
        Squad squad = WhistleItem.selected(player);
        return player.level().getEntitiesOfClass(SoldierEntity.class,
                player.getBoundingBox().inflate(COMMAND_RADIUS),
                s -> s.isAlive() && s.isOwnedBy(player) && (squad == Squad.NONE || s.getSquad() == squad));
    }

    private static void aim(Player player) {
        Vec3 start = player.getEyePosition();
        HitResult block = player.pick(AIM_RANGE, 1.0F, false);
        double limit = block.getType() == HitResult.Type.MISS ? AIM_RANGE * AIM_RANGE : block.getLocation().distanceToSqr(start);
        Vec3 end = start.add(player.getLookAngle().scale(AIM_RANGE));
        AABB area = player.getBoundingBox().expandTowards(player.getLookAngle().scale(AIM_RANGE)).inflate(1.0D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, start, end, area,
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator(), limit);
        if (hit != null && hit.getEntity() instanceof LivingEntity target) {
            attack(player, target);
        } else if (block instanceof BlockHitResult blockHit && block.getType() == HitResult.Type.BLOCK) {
            moveTo(player, blockHit.getBlockPos().relative(blockHit.getDirection()));
        }
    }

    private static void attack(Player player, LivingEntity target) {
        if (target instanceof SoldierEntity s && s.isOwnedBy(player)) return;
        List<SoldierEntity> army = army(player);
        army.forEach(s -> s.attack(target));
        say(player, Component.translatable("msg.miejercito.atacar", army.size(), target.getDisplayName()));
    }

    /** Coloca a los soldados en formacion cuadrada alrededor del punto. */
    private static void moveTo(Player player, BlockPos center) {
        List<SoldierEntity> army = army(player);
        int side = (int) Math.ceil(Math.sqrt(army.size()));
        for (int i = 0; i < army.size(); i++) {
            army.get(i).guard(center.offset((i % side - side / 2) * 2, 0, (i / side - side / 2) * 2));
        }
        say(player, Component.translatable("msg.miejercito.mover", army.size()));
    }

    private static void cycleOrder(Player player) {
        List<SoldierEntity> army = army(player);
        if (army.isEmpty()) {
            say(player, Component.translatable("msg.miejercito.sin_soldados"));
            return;
        }
        Order next = Order.values()[(army.get(0).getOrder().ordinal() + 1) % Order.values().length];
        for (SoldierEntity s : army) {
            switch (next) {
                case FOLLOW -> s.follow();
                case STAY -> s.stay();
                case GUARD -> s.guard(s.blockPosition());
                case FREE -> s.free(s.blockPosition());
            }
        }
        say(player, Component.translatable("msg.miejercito.orden." + next.key, army.size()));
    }

    private static void cycleMode(Player player) {
        List<SoldierEntity> army = army(player);
        if (army.isEmpty()) {
            say(player, Component.translatable("msg.miejercito.sin_soldados"));
            return;
        }
        CombatMode next = CombatMode.values()[(army.get(0).getCombatMode().ordinal() + 1) % CombatMode.values().length];
        army.forEach(s -> s.setCombatMode(next));
        say(player, Component.translatable("msg.miejercito.modo." + next.key, army.size()));
    }

    private static void say(Player player, Component message) {
        player.displayClientMessage(message, true);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        for (int i = 1; i <= 4; i++) {
            tooltip.add(Component.translatable("tooltip.miejercito.baston." + i));
        }
    }
}
