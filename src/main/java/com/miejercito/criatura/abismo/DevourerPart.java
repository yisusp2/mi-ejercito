package com.miejercito.criatura.abismo;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/** Una de las cajas que cubren el cuerpo: lo que recibe, lo recibe el animal. */
public class DevourerPart extends PartEntity<DevoradorAbisal> {
    public final String name;
    private final EntityDimensions size;
    private final float armour;

    DevourerPart(DevoradorAbisal parent, String name, float width, float height, float armour) {
        super(parent);
        this.name = name;
        this.armour = armour;
        size = EntityDimensions.scalable(width, height);
        refreshDimensions();
    }

    void place(Vec3 centre) {
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
        setPos(centre.x, centre.y - size.height / 2, centre.z);
    }

    Vec3 centre() { return position().add(0, size.height / 2, 0); }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean isPickable() { return true; }

    @Override
    public boolean hurt(DamageSource source, float amount) { return !isInvulnerableTo(source) && getParent().hurt(source, amount * armour); }

    @Override
    public boolean is(Entity other) { return this == other || getParent() == other; }

    @Override
    public EntityDimensions getDimensions(Pose pose) { return size; }

    @Override
    public boolean shouldBeSaved() { return false; }
}
