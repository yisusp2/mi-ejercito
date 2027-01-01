package com.miejercito.criatura.abismo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

/** Depredador de las profundidades del Abismo Eterno: enorme, solitario y muy raro. Un animal, no un jefe. */
public class DevoradorAbisal extends Monster implements GeoEntity {
    /** Lo que esta haciendo. */
    public enum Mood { RESTING, PATROLLING, EXPLORING, INVESTIGATING, NOTICING, STALKING, CHASING, ATTACKING, REPOSITIONING, TERRITORIAL, RETREATING, RETURNING }

    private static final Mood[] MOODS = Mood.values();
    private static final DevourerAct[] ACTS = DevourerAct.values();
    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(DevoradorAbisal.class, EntityDataSerializers.BYTE);
    /** Gesto (byte bajo) y un contador, para distinguir dos iguales seguidos. */
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(DevoradorAbisal.class, EntityDataSerializers.INT);

    public static final PreyRules RULES = new PreyRules(PreyRules.ABYSSAL);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    /** Estado de las animaciones; solo lo usa el cliente. */
    public final DevourerAnimation animation = new DevourerAnimation(this);
    public final Spine spine = new Spine();
    private final DevourerPart[] parts;
    final DevourerPart head, neck, hips, tail1, tail2, tail3, fin;
    final SwimControl swim;
    final Senses senses = new Senses(this);

    /** Grados que gira por tick, con inercia. */
    float spin, tilt;
    private int actStart;
    private final Set<Integer> struck = new HashSet<>();
    private Vec3 shove = Vec3.ZERO;
    @Nullable
    private BlockPos home;
    int hunger, calm, biteRest, ramRest, tailRest, hurtRest, callRest, retreatRest;
    private int dry, swimSound;
    /** Ticks seguidos con hambre y sin encontrar nada. */
    int fruitless;
    boolean landed;
    /** Radio de su zona, en bloques. */
    double roam = 110;

    public DevoradorAbisal(EntityType<? extends DevoradorAbisal> type, Level level) {
        super(type, level);
        head = new DevourerPart(this, "cabeza", 3.6F, 3.4F, 0.9F);
        neck = new DevourerPart(this, "cuello", 4.8F, 4.6F, 1);
        hips = new DevourerPart(this, "lomo", 4.8F, 4.8F, 1);
        tail1 = new DevourerPart(this, "cola", 3.8F, 4.0F, 1);
        tail2 = new DevourerPart(this, "cola", 2.9F, 3.0F, 0.85F);
        tail3 = new DevourerPart(this, "cola", 2.4F, 2.6F, 0.85F);
        fin = new DevourerPart(this, "caudal", 3.2F, 6.0F, 0.6F);
        parts = new DevourerPart[] {head, neck, hips, tail1, tail2, tail3, fin};
        // Las partes van numeradas a continuacion del animal, en el servidor y en el cliente
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        moveControl = swim = new SwimControl(this);
        lookControl = new SwimControl.Look(this);
        setNoGravity(true);
        noCulling = true;
        xpReward = 60;
        hunger = 1200 + random.nextInt(4800);
        callRest = 400 + random.nextInt(1200);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 450)
                .add(Attributes.ATTACK_DAMAGE, 22)
                .add(Attributes.ARMOR, 12)
                .add(Attributes.ARMOR_TOUGHNESS, 6)
                .add(Attributes.MOVEMENT_SPEED, 0.45)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 64);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new DevourerGoals.Retreat(this));
        goalSelector.addGoal(1, new DevourerGoals.Hunt(this));
        goalSelector.addGoal(2, new DevourerGoals.Defend(this));
        goalSelector.addGoal(3, new DevourerGoals.Stalk(this));
        goalSelector.addGoal(4, new DevourerGoals.GoHome(this));
        goalSelector.addGoal(5, new DevourerGoals.Investigate(this));
        goalSelector.addGoal(6, new DevourerGoals.Rest(this));
        goalSelector.addGoal(7, new DevourerGoals.Explore(this));
        goalSelector.addGoal(8, new DevourerGoals.Patrol(this));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(MOOD, (byte) Mood.PATROLLING.ordinal());
        entityData.define(ACT, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACT.equals(key) && level().isClientSide) actStart = tickCount;
    }

    // ---------- Animo y gestos ----------

    public Mood getMood() { return MOODS[Mth.clamp(entityData.get(MOOD), 0, MOODS.length - 1)]; }

    void setMood(Mood mood) { entityData.set(MOOD, (byte) mood.ordinal()); }

    public DevourerAct getAct() { return isDeadOrDying() ? DevourerAct.DEATH : ACTS[Mth.clamp(entityData.get(ACT) & 255, 0, ACTS.length - 1)]; }

    /** Cambia cada vez que empieza un gesto. */
    public int getActCount() { return isDeadOrDying() ? -1 : entityData.get(ACT) >> 8; }

    public int getActTime() { return tickCount - actStart; }

    public void play(DevourerAct act) {
        entityData.set(ACT, (entityData.get(ACT) & ~255) + 256 | act.ordinal());
        actStart = tickCount;
        struck.clear();
        landed = false;
    }

    // ---------- Cuerpo ----------

    public Vec3 centre() { return position().add(0, 3, 0); }

    public Vec3 forward() { return calculateViewVector(getXRot(), getYRot()); }

    /** Donde cierra la boca. */
    Vec3 mouth() { return centre().add(forward().scale(10.2)); }

    /** Por encima de esta altura no sube: es un animal de lo hondo. */
    double ceiling() { return level().getSeaLevel() - (getTarget() != null ? 24 : 70); }

    boolean noseInRock() {
        Vec3 nose = centre().add(forward().scale(12.5));
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        return !Waters.open(level(), at, nose.x, nose.y, nose.z);
    }

    /** La roca que toca con la cabeza o la cola le aparta un poco. */
    Vec3 shove() { return shove; }

    private void feelRock() {
        shove = shove.scale(0.6);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (DevourerPart part : parts) {
            Vec3 c = part.centre();
            double r = part.getBbWidth() * 0.5 + 0.4;
            Vec3 away = Vec3.ZERO;
            if (!Waters.open(level(), at, c.x + r, c.y, c.z)) away = away.add(-1, 0, 0);
            if (!Waters.open(level(), at, c.x - r, c.y, c.z)) away = away.add(1, 0, 0);
            if (!Waters.open(level(), at, c.x, c.y, c.z + r)) away = away.add(0, 0, -1);
            if (!Waters.open(level(), at, c.x, c.y, c.z - r)) away = away.add(0, 0, 1);
            if (!Waters.open(level(), at, c.x, c.y - r, c.z)) away = away.add(0, 1, 0);
            if (!Waters.open(level(), at, c.x, c.y + r, c.z)) away = away.add(0, -1, 0);
            shove = shove.add(away.scale(0.011));
        }
        if (shove.lengthSqr() > 0.02) shove = shove.normalize().scale(0.14);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        Vec3 c = centre(), f = forward();
        spine.tick(c, f);
        Vec3 look = calculateViewVector(getXRot(), getYRot() + Mth.wrapDegrees(yHeadRot - getYRot()) * 0.6F);
        head.place(c.add(f.scale(5)).add(look.scale(5.2)));
        neck.place(c.add(f.scale(4.7)));
        hips.place(spine.point(2));
        tail1.place(spine.point(3).add(0, 0.05, 0));
        tail2.place(spine.point(5));
        tail3.place(spine.point(6).add(spine.point(7)).scale(0.5));
        fin.place(spine.point(8).add(spine.point(9)).scale(0.5));
        if (level().isClientSide) {
            animation.tick();
            return;
        }
        if (isDeadOrDying()) return;
        if (hunger > 0) hunger--;
        if (calm > 0) calm--;
        if (biteRest > 0) biteRest--;
        if (ramRest > 0) ramRest--;
        if (tailRest > 0) tailRest--;
        if (hurtRest > 0) hurtRest--;
        if (retreatRest > 0) retreatRest--;
        if (tickCount % 2 == 0) feelRock();
        voices();
        if (isInWater()) dry = 0;
        else if (++dry > 100 && dry % 40 == 0) hurt(damageSources().dryOut(), 6);
        DevourerAct act = getAct();
        if (act == DevourerAct.NONE) return;
        int time = getActTime();
        if (act.to > 0 && time >= act.from && time <= act.to) strike(act);
        if (time >= act.length && getAct() == act) play(DevourerAct.NONE);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        senses.tick();
    }

    /** Sin gravedad ni rozamiento del juego: el movimiento entero lo lleva la natacion. Fuera del agua, cae. */
    @Override
    public void travel(Vec3 input) {
        if (!isControlledByLocalInstance()) return;
        if (isDeadOrDying()) setDeltaMovement(getDeltaMovement().scale(0.94).add(0, -0.004, 0));
        else if (!isInWater()) setDeltaMovement(getDeltaMovement().multiply(0.9, 1, 0.9).add(0, -0.08, 0));
        else if (isNoAi()) setDeltaMovement(Vec3.ZERO);
        move(MoverType.SELF, getDeltaMovement());
        calculateEntityAnimation(false);
    }

    @Override
    protected PathNavigation createNavigation(Level level) { return new WaterBoundPathNavigation(this, level); }

    @Override
    protected BodyRotationControl createBodyControl() { return new SwimControl.Body(this); }

    @Override
    protected float tickHeadTurn(float yaw, float distance) {
        yBodyRot = getYRot();
        return distance;
    }

    @Override
    public int getMaxHeadYRot() { return 40; }

    @Override
    public boolean isPushedByFluid() { return false; }

    @Override
    public void onInsideBubbleColumn(boolean down) {}

    @Override
    public void onAboveBubbleCol(boolean down) {}

    @Override
    public boolean isPushable() { return false; }

    @Override
    protected void doPush(Entity other) {}

    @Override
    public boolean canBeLeashed(net.minecraft.world.entity.player.Player player) { return false; }

    @Override
    protected boolean canRide(Entity vehicle) { return false; }

    @Override
    public boolean canBreatheUnderwater() { return true; }

    @Override
    public MobType getMobType() { return MobType.WATER; }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) { return 3.6F; }

    @Override
    public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(24, 10, 24); }

    // ---------- Partes ----------

    @Override
    public void setId(int id) {
        super.setId(id);
        // El constructor de la clase base tambien pasa por aqui, antes de que existan
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        spine.reset();
    }

    @Override
    public boolean isMultipartEntity() { return true; }

    @Override
    public PartEntity<?>[] getParts() { return parts; }

    DevourerPart[] body() { return parts; }

    // ---------- Golpes ----------

    private void strike(DevourerAct act) {
        float base = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        switch (act) {
            case BITE -> {
                Vec3 m = mouth();
                for (LivingEntity e : near(new AABB(m, m).inflate(3.3), 3.3, m)) {
                    if (!hit(e, base, forward().scale(0.3))) continue;
                    // Se lo lleva con la cabeza
                    e.setDeltaMovement(e.getDeltaMovement().add(m.subtract(e.position()).scale(0.12)));
                    e.hurtMarked = true;
                }
            }
            case RAM -> {
                Vec3 m = mouth();
                for (LivingEntity e : near(head.getBoundingBox().minmax(neck.getBoundingBox()).inflate(0.7), 6.5, m.subtract(forward().scale(2.5)))) hit(e, base * 0.85F, forward().scale(1.9).add(0, 0.25, 0));
            }
            case TAIL_LEFT, TAIL_RIGHT -> {
                Vec3 side = forward().cross(new Vec3(0, 1, 0)).normalize().scale(act == DevourerAct.TAIL_LEFT ? 1 : -1);
                for (DevourerPart part : new DevourerPart[] {tail1, tail2, tail3, fin}) {
                    // La caja va por el centro; el coletazo barre a los dos lados
                    for (LivingEntity e : near(part.getBoundingBox().inflate(4.2, 1.6, 4.2), 6.4, part.centre())) {
                        Vec3 out = e.position().subtract(part.centre()).multiply(1, 0.3, 1).normalize();
                        hit(e, base * 0.65F, out.scale(0.9).add(side.scale(0.8)).add(0, 0.2, 0));
                    }
                }
            }
            default -> { }
        }
    }

    private Iterable<LivingEntity> near(AABB box, double reach, Vec3 from) {
        return level().getEntitiesOfClass(LivingEntity.class, box, e -> e != this && e.isAlive() && !struck.contains(e.getId()) && (e == getTarget() || RULES.prey(e) || e == getLastHurtByMob())
                && RULES.foe(e) && e.getBoundingBox().distanceToSqr(from) < reach * reach);
    }

    private boolean hit(LivingEntity e, float damage, Vec3 push) {
        struck.add(e.getId());
        if (!e.hurt(damageSources().mobAttack(this), damage)) return false;
        double give = 1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        e.setDeltaMovement(e.getDeltaMovement().add(push.scale(give)));
        e.hurtMarked = true;
        setLastHurtMob(e);
        landed = true;
        if (e.isDeadOrDying()) ate(e);
        return true;
    }

    private void ate(LivingEntity e) {
        boolean big = e.getBbWidth() > 0.55F;
        hunger = big ? 9000 + random.nextInt(6000) : Math.min(hunger + 2400, 9000);
        fruitless = 0;
        calm = 300;
        if (e == getTarget()) setTarget(null);
    }

    @Override
    public boolean canAttack(LivingEntity target) { return RULES.foe(target) && super.canAttack(target); }

    @Override
    public void setTarget(@Nullable LivingEntity target) { super.setTarget(target != null && !RULES.foe(target) ? null : target); }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive()) {
            if (amount >= 5 && getAct() == DevourerAct.NONE && hurtRest == 0) {
                hurtRest = 50;
                play(DevourerAct.HURT);
            }
            if (source.getEntity() instanceof LivingEntity attacker && canAttack(attacker) && getMood() != Mood.RETREATING) {
                calm = 0;
                if (getTarget() == null) setTarget(attacker);
            }
        }
        return hurt;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) { return source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypeTags.IS_FALL) || super.isInvulnerableTo(source); }

    @Override
    public boolean doHurtTarget(Entity target) { return false; }

    // ---------- Territorio y memoria ----------

    public BlockPos home() {
        if (home == null) home = blockPosition();
        return home;
    }

    /** Lo deja con hambre, para las pruebas. */
    public void tempt() { hunger = calm = 0; }

    void settle(BlockPos pos) { home = pos.immutable(); }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData group, @Nullable CompoundTag tag) {
        settle(blockPosition());
        scale(Attributes.MAX_HEALTH, DevourerConfig.get(DevourerConfig.HEALTH));
        scale(Attributes.ATTACK_DAMAGE, DevourerConfig.get(DevourerConfig.DAMAGE));
        setHealth(getMaxHealth());
        return super.finalizeSpawn(level, difficulty, reason, group, tag);
    }

    private void scale(net.minecraft.world.entity.ai.attributes.Attribute attribute, double by) {
        AttributeInstance a = getAttribute(attribute);
        if (a != null && by != 1) a.setBaseValue(a.getBaseValue() * by);
    }

    /** Vive donde aparecio: se guarda con el mundo y no se esfuma al alejarse el jugador. */
    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public boolean isMaxGroupSizeReached(int size) { return size >= 1; }

    @Override
    public int getMaxSpawnClusterSize() { return 1; }

    @Override
    public boolean checkSpawnObstruction(LevelReader level) { return level.isUnobstructed(this); }

    @Override
    public float getWalkTargetValue(BlockPos pos, LevelReader level) { return 0; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Home", NbtUtils.writeBlockPos(home()));
        tag.putInt("Hunger", hunger);
        tag.putInt("Fruitless", fruitless);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Home")) home = NbtUtils.readBlockPos(tag.getCompound("Home"));
        if (tag.contains("Hunger")) hunger = tag.getInt("Hunger");
        fruitless = tag.getInt("Fruitless");
        setNoGravity(true);
    }

    // ---------- Voces ----------

    void voice(SoundEvent sound, float volume) { playSound(sound, volume, 0.95F + random.nextFloat() * 0.1F); }

    private void voices() {
        if (callRest > 0) callRest--;
        DevourerAct act = getAct();
        int time = getActTime();
        switch (act) {
            case ALERT -> { if (time == 8) voice(AbyssCreatures.ALERT.get(), 3.2F); }
            case BRACE -> { if (time == 4) voice(AbyssCreatures.ATTACK.get(), 3.4F); }
            case BITE -> { if (time == 5) voice(AbyssCreatures.BITE.get(), 2.6F); }
            case RAM -> {
                if (time == 1) voice(AbyssCreatures.RAM.get(), 3.4F);
                if (time % 2 == 0) foam(head.centre(), 10, 1.6);
            }
            case TAIL_LEFT, TAIL_RIGHT -> {
                if (time == 12) voice(AbyssCreatures.RAM.get(), 2.6F);
                if (time >= act.from && time <= act.to) foam(fin.centre(), 12, 2);
            }
            default -> { }
        }
        // El roce del agua, solo cuando va deprisa y muy de vez en cuando
        if (--swimSound <= 0 && swim.pace() > 0.17) {
            swimSound = (int) (110 - 120 * Math.min(0.5, swim.pace())) + random.nextInt(50);
            voice(AbyssCreatures.SWIM.get(), (float) Mth.clamp(0.5 + swim.pace() * 2.4, 0.6, 2));
        }
        if (callRest == 0 && act == DevourerAct.NONE && getTarget() == null && getMood() != Mood.STALKING && getMood() != Mood.RESTING) {
            callRest = 1400 + random.nextInt(2600);
            if (random.nextInt(3) > 0) {
                play(DevourerAct.CALL);
                voice(AbyssCreatures.VOICE.get(), 4.5F);
            } else voice(AbyssCreatures.CHAT.get(), 3.5F);
        }
    }

    private void foam(Vec3 at, int count, double spread) {
        if (level() instanceof ServerLevel server) server.sendParticles(ParticleTypes.BUBBLE, at.x, at.y, at.z, count, spread, spread * 0.7, spread, 0.1);
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() { return null; }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return AbyssCreatures.HURT.get(); }

    @Override
    protected void playHurtSound(DamageSource source) {
        if (hurtRest == 0 || hurtRest == 50) voice(getHurtSound(source), 2.4F);
    }

    @Override
    protected SoundEvent getDeathSound() { return AbyssCreatures.DEATH.get(); }

    @Override
    protected float getSoundVolume() { return 4; }

    /** Se hunde despacio hasta que acaba de morir. */
    @Override
    protected void tickDeath() {
        if (++deathTime < DevourerAct.DEATH.length || level().isClientSide || isRemoved()) return;
        for (DevourerPart part : parts) foam(part.centre(), 14, 1.5);
        level().broadcastEntityEvent(this, (byte) 60);
        remove(Entity.RemovalReason.KILLED);
    }

    // ---------- GeckoLib ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { animation.register(controllers); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    /** Ticks que tardan en volver a su sitio los huesos que deja libres una animacion. */
    @Override
    public double getBoneResetTime() { return 9; }
}
