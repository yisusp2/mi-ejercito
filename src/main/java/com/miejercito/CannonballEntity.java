package com.miejercito;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/** Explota al impactar sin romper bloques. */
public class CannonballEntity extends ThrowableItemProjectile {
    private float power = 3.0F;

    public CannonballEntity(EntityType<? extends CannonballEntity> type, Level level) {
        super(type, level);
    }

    public CannonballEntity(Level level, LivingEntity shooter, float power) {
        super(MiEjercito.CANNONBALL_ENTITY.get(), shooter, level);
        this.power = power;
    }

    @Override
    protected Item getDefaultItem() { return MiEjercito.CANNONBALL.get(); }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            level().explode(this, getX(), getY(), getZ(), power, Level.ExplosionInteraction.NONE);
            discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Power", power);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Power")) power = tag.getFloat("Power");
    }
}
