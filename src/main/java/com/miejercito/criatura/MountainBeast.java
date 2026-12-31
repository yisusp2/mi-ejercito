package com.miejercito.criatura;

import com.miejercito.criatura.anim.Act;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Base de los animales de la montania: animo y gesto sincronizados con el cliente, territorio, hambre, eleccion de victimas y
 * movimiento por terreno abrupto. Cada especie pone su cuerpo, sus golpes y sus voces.
 */
public abstract class MountainBeast extends Monster {
    /** Lo que esta haciendo; el cliente lo usa para la postura. */
    public enum Mood { EXPLORING, TRAVELLING, RESTING, SLEEPING, WATCHING, ALERT, TERRITORIAL, CHASING, FIGHTING, FLEEING, RECOVERING }

    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(MountainBeast.class, EntityDataSerializers.BYTE);
    /** Gesto en curso (byte bajo) y un contador, para distinguir dos iguales seguidos. */
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(MountainBeast.class, EntityDataSerializers.INT);
    private static final Mood[] MOODS = Mood.values();
    private static final Act[] ACTS = Act.values();

    private final TargetRules rules;
    private int actStart;
    /** Lo rellena el cliente con el estado de su animacion. */
    @Nullable
    public Object animation;

    boolean planning;
    float jumpHeight = 1;
    @Nullable
    private BlockPos home;
    /** Ticks hasta volver a tener hambre, sin ganas de pelea, y descanso entre embestidas y entre huidas. */
    int hunger, calm, chargePause, fleePause, flinchPause;
    boolean sleepy;

    protected MountainBeast(EntityType<? extends MountainBeast> type, Level level, TargetRules rules) {
        super(type, level);
        this.rules = rules;
        moveControl = new MountainNavigation.Control(this);
        setMaxUpStep(1.05F);
        setPathfindingMalus(BlockPathTypes.POWDER_SNOW, 0);
        setPathfindingMalus(BlockPathTypes.DANGER_POWDER_SNOW, 0);
        setPathfindingMalus(BlockPathTypes.WATER, 6);
        setPathfindingMalus(BlockPathTypes.LEAVES, 2);
        hunger = 600 + random.nextInt(3000);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(MOOD, (byte) 0);
        entityData.define(ACT, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACT.equals(key) && level().isClientSide) actStart = tickCount;
    }

    // ---------- Animo y gestos ----------

    public Mood getMood() { return MOODS[Mth.clamp(entityData.get(MOOD), 0, MOODS.length - 1)]; }

    public void setMood(Mood mood) { entityData.set(MOOD, (byte) mood.ordinal()); }

    public boolean isLying() { return getMood() == Mood.RESTING || getMood() == Mood.SLEEPING; }

    public Act getAct() {
        return isDeadOrDying() ? Act.DEATH : ACTS[Mth.clamp(entityData.get(ACT) & 255, 0, ACTS.length - 1)];
    }

    /** Ticks desde que empezo el gesto. */
    public int getActTime() { return isDeadOrDying() ? deathTime : tickCount - actStart; }

    public void play(Act act) {
        entityData.set(ACT, (entityData.get(ACT) & ~255) + 256 | act.ordinal());
        actStart = tickCount;
    }

    /** Gestos que no se pueden cortar: golpes, embestida y salto atras. */
    boolean committed() {
        return switch (getAct()) {
            case BRACE, CHARGE, GORE, SKID, SWIPE_LEFT, SWIPE_RIGHT, BITE, BACKSTEP -> true;
            default -> false;
        };
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || isDeadOrDying()) return;
        if (hunger > 0) hunger--;
        if (calm > 0) calm--;
        if (chargePause > 0) chargePause--;
        if (fleePause > 0) fleePause--;
        if (flinchPause > 0) flinchPause--;
        Act act = getAct();
        if (act == Act.NONE) return;
        int time = getActTime();
        if (act.hit > 0 && time == act.hit) strike(act);
        during(act, time);
        if (act != Act.CHARGE && time >= act.length() && getAct() == act) play(Act.NONE);
    }

    /** El golpe de un gesto, en su momento justo. */
    protected abstract void strike(Act act);

    /** Sonidos y polvo que acompanian a un gesto. */
    protected abstract void during(Act act, int time);

    // ---------- Victimas ----------

    public TargetRules rules() { return rules; }

    @Override
    public boolean canAttack(LivingEntity target) {
        return rules.allows(target) && super.canAttack(target);
    }

    /** Ningun camino (venganza, otro mod, una orden) puede hacer que ataque a otra criatura hostil. */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        super.setTarget(target != null && !rules.allows(target) ? null : target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive()) {
            if (amount >= 3 && !committed() && flinchPause == 0) {
                flinchPause = 25;
                play(Act.FLINCH);
            }
            if (source.getEntity() instanceof LivingEntity attacker && attacker != this && canAttack(attacker)) provoked(attacker, true);
        }
        return hurt;
    }

    /** Se revuelve contra quien le ataca, y los suyos que lo vean de cerca le ayudan. */
    void provoked(LivingEntity attacker, boolean call) {
        if (getMood() == Mood.FLEEING) return;
        calm = 0;
        if (getTarget() == null || random.nextInt(3) == 0) setTarget(attacker);
        if (!call) return;
        List<? extends MountainBeast> kin = level().getEntitiesOfClass(getClass(), getBoundingBox().inflate(18, 10, 18), o -> o != this && o.getTarget() == null);
        for (int i = 0; i < Math.min(2, kin.size()); i++) if (kin.get(i).hasLineOfSight(this)) kin.get(i).provoked(attacker, false);
    }

    /** A que distancia repara en alguien: menos si va agachado, y mucho menos dormido. */
    double notice(LivingEntity other, double range) {
        if (getMood() == Mood.SLEEPING) range *= 0.45;
        if (other instanceof Player && other.isShiftKeyDown()) range *= 0.6;
        return range * Math.max(0.3, other.getVisibilityPercent(this));
    }

    // ---------- Territorio ----------

    public BlockPos home() {
        if (home == null) home = blockPosition();
        return home;
    }

    void settle(BlockPos pos) { home = pos.immutable(); }

    // ---------- Movimiento ----------

    @Override
    protected PathNavigation createNavigation(Level level) { return new MountainNavigation(this, level); }

    /** Al trazar el camino cuenta con los repechos que salva de un salto. */
    @Override
    public float maxUpStep() { return planning ? Math.max(2.05F, super.maxUpStep()) : super.maxUpStep(); }

    @Override
    public int getMaxFallDistance() { return 5; }

    @Override
    protected int calculateFallDamage(float distance, float multiplier) {
        return super.calculateFallDamage(Math.max(0, distance - 4), multiplier * 0.6F);
    }

    @Override
    protected float getJumpPower() { return jumpHeight > 1.2F ? 0.60F * getBlockJumpFactor() + 0.01F : super.getJumpPower(); }

    /** En el aire conserva el impulso: hace falta para subirse a una repisa. */
    @Override
    protected float getFlyingSpeed() { return Math.max(0.02F, getSpeed() * 0.16F); }

    /** Salto de repisa a repisa. */
    void leapTo(Vec3 to) {
        double dx = to.x - getX(), dz = to.z - getZ(), dy = to.y - getY(), far = Math.sqrt(dx * dx + dz * dz);
        if (far < 0.5) return;
        double push = Math.min(0.62, far / 7.4);
        setYRot((float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90);
        setDeltaMovement(dx / far * push, 0.42 + Math.max(0, dy) * 0.12, dz / far * push);
        hasImpulse = true;
        setOnGround(false);
    }

    /** Hueco de mas de cuatro bloques justo delante, en esa direccion. */
    boolean cliffAhead(Vec3 dir, double far) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int x = Mth.floor(getX() + dir.x * far), z = Mth.floor(getZ() + dir.z * far), y = Mth.floor(getY() + 0.1);
        for (int d = -1; d <= 4; d++) if (level().getBlockState(at.set(x, y - d, z)).blocksMotion()) return false;
        return true;
    }

    /** La luz le da igual; prefiere la roca. */
    @Override
    public float getWalkTargetValue(BlockPos pos, LevelReader level) { return Creatures.rocky(level, pos) ? 2 : 0; }

    @Override
    public boolean isMaxGroupSizeReached(int size) { return size >= 3; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Home", NbtUtils.writeBlockPos(home()));
        tag.putInt("Hunger", hunger);
        tag.putByte("Mood", (byte) (isLying() ? getMood().ordinal() : 0));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Home")) home = NbtUtils.readBlockPos(tag.getCompound("Home"));
        if (tag.contains("Hunger")) hunger = tag.getInt("Hunger");
        sleepy = tag.getByte("Mood") != 0;
    }

    /** Se queda en el suelo hasta que acaba de desplomarse. */
    @Override
    protected void tickDeath() {
        if (++deathTime < Act.DEATH.length() + 6 || level().isClientSide || isRemoved()) return;
        level().broadcastEntityEvent(this, (byte) 60);
        remove(Entity.RemovalReason.KILLED);
    }
}
