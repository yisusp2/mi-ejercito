package com.miejercito.criatura.voragine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/** Una caja que recibe los golpes en nombre del animal. No tiene vida propia: la coloca el cuerpo. */
public class VoraginePart extends PartEntity<GranVoragine> {
    final boolean head;
    private float wide;
    boolean solid;

    VoraginePart(GranVoragine parent, boolean head) {
        super(parent);
        this.head = head;
        wide = 8;
        refreshDimensions();
    }

    void place(Vec3 centre, float size, boolean out) {
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
        solid = out;
        if (Math.abs(size - wide) > 0.2F) {
            wide = size;
            refreshDimensions();
        }
        setPos(centre.x, centre.y - wide / 2, centre.z);
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    /** Bajo tierra no se la puede tocar. */
    @Override
    public boolean isPickable() { return solid && getParent().isAlive(); }

    @Override
    public boolean isInvisible() { return true; }

    @Override
    public boolean hurt(DamageSource source, float amount) { return !isInvulnerableTo(source) && getParent().hurt(this, source, amount); }

    @Override
    public boolean is(Entity other) { return this == other || getParent() == other; }

    @Override
    public EntityDimensions getDimensions(Pose pose) { return EntityDimensions.scalable(wide, wide); }

    @Override
    public boolean shouldBeSaved() { return false; }
}
