package com.miejercito.criatura;

import com.miejercito.criatura.anim.Act;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** Depredador de la Cordillera de los Titanes: fuerte, territorial y hecho a la roca. */
public class Quebrantacumbres extends MountainBeast {
    public Quebrantacumbres(EntityType<? extends Quebrantacumbres> type, Level level) {
        super(type, level, TargetRules.predator());
        xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 56)
                .add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.ARMOR, 8)
                .add(Attributes.ARMOR_TOUGHNESS, 2)
                .add(Attributes.MOVEMENT_SPEED, 0.26)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.65)
                .add(Attributes.FOLLOW_RANGE, 32);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new BeastGoals.Flee(this));
        goalSelector.addGoal(2, new BeastGoals.Fight(this));
        goalSelector.addGoal(3, new BeastGoals.Warn(this));
        goalSelector.addGoal(4, new BeastGoals.Rest(this));
        goalSelector.addGoal(5, new BeastGoals.Roam(this));
        goalSelector.addGoal(6, new BeastGoals.Idle(this));
        targetSelector.addGoal(1, new BeastGoals.Hunger(this));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData group, @Nullable CompoundTag tag) {
        settle(blockPosition());
        // Muchos ya estan tumbados en su repisa cuando los encuentras
        sleepy = reason != MobSpawnType.SPAWN_EGG && random.nextInt(5) < 3;
        return super.finalizeSpawn(level, difficulty, reason, group, tag);
    }

    // ---------- Golpes ----------

    @Override
    protected void strike(Act act) {
        float base = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        switch (act) {
            case SWIPE_LEFT, SWIPE_RIGHT -> {
                // El zarpazo barre: alcanza a todo el que tenga delante
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(1.9, 0.8, 1.9), this::canAttack)) {
                    if (e == getTarget() || inFront(e, 0.45)) hit(e, 1.9, base, 0.55, 0.05);
                }
            }
            case BITE -> {
                if (getTarget() != null && inFront(getTarget(), 0.35)) hit(getTarget(), 1.7, base * 1.15F, 0.2, 0);
            }
            case GORE -> {
                boolean any = false;
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(1.6, 0.8, 1.6), this::canAttack)) {
                    if (inFront(e, 0.2)) any |= hit(e, 1.7, base * 1.5F, 1.3, 0.34);
                }
                if (any) playSound(Creatures.IMPACT.get(), 1.2F, 0.9F + random.nextFloat() * 0.2F);
            }
            default -> { }
        }
    }

    boolean inFront(LivingEntity e, double cos) {
        Vec3 to = e.position().subtract(position()).multiply(1, 0, 1), look = Vec3.directionFromRotation(0, yBodyRot);
        return to.lengthSqr() < 1 || to.normalize().dot(look) > cos;
    }

    private boolean hit(LivingEntity e, double reach, float damage, double knock, double lift) {
        double gap = Math.sqrt(distanceToSqr(e.getX(), getY(), e.getZ())) - (getBbWidth() + e.getBbWidth()) / 2;
        if (gap > reach || Math.abs(e.getY() - getY()) > 2.4 || !hasLineOfSight(e)) return false;
        if (!e.hurt(damageSources().mobAttack(this), damage)) return false;
        double dx = getX() - e.getX(), dz = getZ() - e.getZ();
        e.knockback(knock, dx, dz);
        if (lift > 0) {
            e.setDeltaMovement(e.getDeltaMovement().add(0, lift * (1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)), 0));
            e.hurtMarked = true;
        }
        setLastHurtMob(e);
        if (e.isDeadOrDying()) hunger = 3600 + random.nextInt(4800);
        return true;
    }

    // ---------- Voces y polvo ----------

    @Override
    protected void during(Act act, int time) {
        switch (act) {
            case ALERT -> { if (time == 9) voice(Creatures.GROWL.get(), 1.0F); }
            case ROAR -> { if (time == 13) voice(Creatures.ROAR.get(), 2.4F); }
            case HORNS -> { if (time == 10) voice(Creatures.GROWL.get(), 0.9F); }
            case SNIFF -> { if (time == 18) voice(Creatures.SNIFF.get(), 0.7F); }
            case SHAKE -> { if (time == 4) voice(Creatures.BREATH.get(), 0.7F); }
            case PANT -> { if (time == 6 || time == 27) voice(Creatures.BREATH.get(), 1.1F); }
            case WAKE -> { if (time == 24) voice(Creatures.GROWL.get(), 0.6F); }
            case SCRATCH -> { if (time == 9 || time == 21 || time == 33) scrape(true); }
            case BRACE -> {
                if (time == 2) voice(Creatures.GROWL.get(), 1.2F);
                if (time == 7 || time == 15) scrape(false);
            }
            case CHARGE -> {
                if (time == 1) voice(Creatures.CHARGE.get(), 1.7F);
                if (time % 2 == 0) dust(position(), 5, 0.4);
            }
            case SKID -> { if (time < 9) dust(position().add(Vec3.directionFromRotation(0, yBodyRot).scale(0.8)), 6, 0.35); }
            case SWIPE_LEFT, SWIPE_RIGHT -> { if (time == 4) voice(Creatures.SWIPE.get(), 1.1F); }
            case BITE -> { if (time == 3) voice(Creatures.BITE.get(), 1.1F); }
            default -> { }
        }
    }

    private void voice(SoundEvent sound, float volume) { playSound(sound, volume, 0.94F + random.nextFloat() * 0.12F); }

    private void scrape(boolean left) {
        playSound(Creatures.SCRATCH.get(), 0.9F, 0.9F + random.nextFloat() * 0.2F);
        Vec3 look = Vec3.directionFromRotation(0, yBodyRot);
        double s = left ? 0.38 : -0.38;
        dust(position().add(look.x * 0.7 + look.z * s, 0, look.z * 0.7 - look.x * s), 9, 0.15);
    }

    void dust(Vec3 at, int count, double spread) {
        if (!(level() instanceof ServerLevel server)) return;
        BlockState ground = level().getBlockState(BlockPos.containing(at.x, at.y - 0.3, at.z));
        if (ground.isAir()) return;
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.1, at.z, count, spread, 0.05, spread, 0.12);
    }

    @Override
    public int getAmbientSoundInterval() { return 130; }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return switch (getMood()) {
            case SLEEPING, RESTING -> Creatures.REST.get();
            case CHASING, FIGHTING, TERRITORIAL -> Creatures.GROWL.get();
            default -> random.nextInt(4) == 0 ? Creatures.GROWL.get() : Creatures.BREATH.get();
        };
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return Creatures.HURT.get(); }

    @Override
    protected SoundEvent getDeathSound() { return Creatures.DEATH.get(); }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        double speed = getDeltaMovement().horizontalDistance();
        playSound(Creatures.STEP.get(), (float) Mth.clamp(0.35 + speed * 1.6, 0.35, 0.95), 0.92F + random.nextFloat() * 0.16F);
    }

    @Override
    protected float getStandingEyeHeight(net.minecraft.world.entity.Pose pose, net.minecraft.world.entity.EntityDimensions size) { return size.height * 0.78F; }
}
