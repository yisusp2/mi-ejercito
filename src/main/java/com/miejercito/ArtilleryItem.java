package com.miejercito;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/** Canion de mano (tiro tenso) y mortero (tiro curvo). Gastan balas de canion. */
public class ArtilleryItem extends Item {
    public final double minRange;
    public final double maxRange;
    public final float power;
    public final int reload;
    public final boolean arcing;

    public ArtilleryItem(Properties properties, double minRange, double maxRange, float power, int reload, boolean arcing) {
        super(properties);
        this.minRange = minRange;
        this.maxRange = maxRange;
        this.power = power;
        this.reload = reload;
        this.arcing = arcing;
    }

    /** Dispara una bala que cae exactamente en el punto indicado si nada se interpone. */
    public void fire(Level level, LivingEntity shooter, Vec3 target) {
        CannonballEntity ball = new CannonballEntity(level, shooter, power);
        Vec3 delta = target.subtract(ball.position());
        double flat = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        int ticks = arcing ? 30 + (int) (flat / 2.0D) : Math.max(3, (int) (flat / 1.8D));
        // Los proyectiles pierden un 1% de velocidad y caen 0.03 por tick
        double travelled = (1.0D - Math.pow(0.99D, ticks)) / 0.01D;
        double fall = 0.03D / 0.01D * (ticks - travelled);
        ball.setDeltaMovement(delta.x / travelled, (delta.y + fall) / travelled, delta.z / travelled);
        level.addFreshEntity(ball);
        level.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(),
                SoundEvents.GENERIC_EXPLODE, shooter.getSoundSource(), 0.6F, 1.6F);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean creative = player.getAbilities().instabuild;
        ItemStack ammo = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack candidate = player.getInventory().getItem(i);
            if (candidate.is(MiEjercito.CANNONBALL.get())) {
                ammo = candidate;
                break;
            }
        }
        if (ammo.isEmpty() && !creative) return InteractionResultHolder.fail(stack);
        if (!level.isClientSide) {
            fire(level, player, player.pick(maxRange, 1.0F, false).getLocation());
            if (!creative) ammo.shrink(1);
            player.getCooldowns().addCooldown(this, reload);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.miejercito.artilleria", (int) minRange, (int) maxRange));
    }
}
