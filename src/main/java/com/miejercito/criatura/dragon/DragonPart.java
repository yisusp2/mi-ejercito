package com.miejercito.criatura.dragon;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/** Cabeza, cuello y cola: cajas que reciben los golpes y los clics en nombre del dragon. Crecen con el. */
public class DragonPart extends PartEntity<DragonSombrio> {
    public final String name;
    private final float width, height, hurt;

    DragonPart(DragonSombrio parent, String name, float width, float height, float hurt) {
        super(parent);
        this.name = name;
        this.width = width;
        this.height = height;
        this.hurt = hurt;
        refreshDimensions();
    }

    /** Recoloca la caja con su centro en ese punto. */
    void place(Vec3 centre) {
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
        setPos(centre.x, centre.y - getBbHeight() / 2, centre.z);
    }

    Vec3 centre() { return position().add(0, getBbHeight() / 2, 0); }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    /** De cria es tan pequenio que basta con la caja del cuerpo. */
    @Override
    public boolean isPickable() { return getParent().getStage() != Stage.HATCHLING; }

    @Override
    public boolean hurt(DamageSource source, float amount) { return !isInvulnerableTo(source) && getParent().hurt(source, amount * hurt); }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) { return getParent().interact(player, hand); }

    @Override
    public boolean is(Entity other) { return this == other || getParent() == other; }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        float s = getParent().size();
        return EntityDimensions.scalable(width * s, height * s);
    }

    @Override
    public boolean shouldBeSaved() { return false; }
}
