package com.miejercito.criatura.dragon;

import com.miejercito.SoldierEntity;
import com.miejercito.criatura.TargetRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.ForgeEventFactory;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Dragon Sombrio: el mismo ser desde que rompe el huevo hasta que lleva jinete, asi que al crecer conserva todo lo suyo. El salvaje
 * guarda su nido y ataca a cuanto entra en su territorio; el criado reconoce a quien lo cuida, pero no deja de ser un dragon.
 */
public class DragonSombrio extends PathfinderMob implements GeoEntity, OwnableEntity {
    /** Lo que esta haciendo. */
    public enum Mood { RESTING, LYING, SLEEPING, EXPLORING, PATROLLING, OBSERVING, INVESTIGATING, GUARDING, BROODING, THREATENING, CHASING, FIGHTING, RETURNING, FOLLOWING, PLAYING }

    /** Lo que le ha pedido su cuidador. */
    public enum Order { FOLLOW, STAY, GUARD, ROAM }

    /** Caracter, para siempre. */
    public enum Temper { FIERCE, CURIOUS, PROUD, PLAYFUL, WARY }

    private static final Mood[] MOODS = Mood.values();
    private static final DragonAct[] ACTS = DragonAct.values();
    private static final EntityDataAccessor<Byte> STAGE = data(EntityDataSerializers.BYTE), MOOD = data(EntityDataSerializers.BYTE), ORDER = data(EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> GROWTH = data(EntityDataSerializers.FLOAT), AIM = data(EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> FEMALE = data(EntityDataSerializers.BOOLEAN), FLYING = data(EntityDataSerializers.BOOLEAN), VEILED = data(EntityDataSerializers.BOOLEAN);
    /** Gesto (byte bajo) y un contador, para distinguir dos iguales seguidos. */
    private static final EntityDataAccessor<Integer> ACT = data(EntityDataSerializers.INT), TRUST = data(EntityDataSerializers.INT), ENERGY = data(EntityDataSerializers.INT),
            /** Lo que falta de descanso de cada habilidad, un byte por cada una (255 = recien usada). */
            RESTS = data(EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = data(EntityDataSerializers.OPTIONAL_UUID);

    private static <T> EntityDataAccessor<T> data(net.minecraft.network.syncher.EntityDataSerializer<T> type) { return SynchedEntityData.defineId(DragonSombrio.class, type); }

    /** Confianza a partir de la cual obedece, y a partir de la cual se deja montar. */
    public static final int OBEYS = 400, CARRIES = 650, MOST = 1000;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    /** Estado de las animaciones; solo lo usa el cliente. */
    public final DragonAnimation animation = new DragonAnimation(this);
    private final DragonPart[] parts;
    final DragonPart head, neck, tail, tailEnd;
    final DragonMotion motion;
    final Trip trip = new Trip(this);
    private float size;

    private int actStart, actEnd;
    private final Set<Integer> struck = new HashSet<>();
    final int[] rest = new int[Power.values().length];
    private float energy = 100;
    private int veil, breathLeft;
    @Nullable
    private Vec3 waveFrom, waveAlong;

    Temper temper = Temper.PROUD;
    /** De 0 a 20. */
    private int food = 14;
    private int petRest, bondClock, careToday;
    private long today = -1;
    @Nullable
    UUID mother;
    @Nullable
    private BlockPos home;
    /** Vive en un nido suyo (salvaje o adoptado). */
    boolean nested;
    @Nullable
    BlockPos egg;
    /** Ticks: lo que le queda de calma, de alerta, sin dormir; y lo ultimo que le ha llamado la atencion. */
    int calm, alert, wakeful, provoked, aloft;
    @Nullable
    Vec3 noise;
    private int breathSound;

    public DragonSombrio(EntityType<? extends DragonSombrio> type, Level level) {
        super(type, level);
        head = new DragonPart(this, "cabeza", 1.9F, 1.8F, 1);
        neck = new DragonPart(this, "cuello", 1.9F, 2.4F, 1);
        tail = new DragonPart(this, "cola", 1.9F, 1.7F, 0.8F);
        tailEnd = new DragonPart(this, "cola", 1.6F, 1.3F, 0.6F);
        parts = new DragonPart[] {head, neck, tail, tailEnd};
        // Las partes van numeradas a continuacion del animal, en el servidor y en el cliente
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        moveControl = motion = new DragonMotion(this);
        lookControl = new DragonMotion.Look(this);
        noCulling = false;
        xpReward = 80;
        setPathfindingMalus(BlockPathTypes.WATER, 3);
        setPathfindingMalus(BlockPathTypes.LEAVES, 4);
        setPathfindingMalus(BlockPathTypes.DANGER_OTHER, 2);
        resize();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, Stage.ADULT.health).add(Attributes.ATTACK_DAMAGE, Stage.ADULT.damage).add(Attributes.ARMOR, Stage.ADULT.armour)
                .add(Attributes.ARMOR_TOUGHNESS, 4).add(Attributes.MOVEMENT_SPEED, Stage.ADULT.speed).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, 64);
    }

    @Override
    protected void registerGoals() { DragonGoals.add(this, goalSelector); }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(STAGE, (byte) Stage.ADULT.ordinal());
        entityData.define(GROWTH, 1F);
        entityData.define(MOOD, (byte) 0);
        entityData.define(ORDER, (byte) 0);
        entityData.define(AIM, 0F);
        entityData.define(FEMALE, false);
        entityData.define(FLYING, false);
        entityData.define(VEILED, false);
        entityData.define(ACT, 0);
        entityData.define(TRUST, 0);
        entityData.define(ENERGY, 100);
        entityData.define(RESTS, 0);
        entityData.define(OWNER, Optional.empty());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STAGE.equals(key) || GROWTH.equals(key)) resize();
        if (ACT.equals(key) && level().isClientSide) {
            actStart = tickCount;
            waveFrom = null;
        }
        if (FLYING.equals(key)) {
            setNoGravity(isFlying());
            if (level().isClientSide && isFlying() && isControlledByLocalInstance()) motion.launch();
        }
    }

    // ---------- Edad, sexo y tamanio ----------

    public Stage getStage() { return Stage.at(entityData.get(STAGE)); }

    public float getGrowth() { return entityData.get(GROWTH); }

    public boolean isFemale() { return entityData.get(FEMALE); }

    public void setFemale(boolean female) { entityData.set(FEMALE, female); }

    /** Escala respecto al modelo de su edad. */
    public float size() { return size <= 0 ? 1 : size; }

    /** Cuanto abulta respecto a un adulto hecho. */
    float bulk() { return size() * getStage().back / Stage.ADULT.back; }

    private void resize() {
        float next = getStage().scale(getGrowth());
        if (Math.abs(next - size) < 1e-4) return;
        size = next;
        refreshDimensions();
        setMaxUpStep(Math.max(1.05F, 1.7F * bulk()));
        if (parts != null) for (DragonPart part : parts) part.refreshDimensions();
    }

    /** Pone una edad; la vida guarda la proporcion. */
    public void setAge(Stage stage, float growth) {
        float whole = getMaxHealth() <= 0 ? 1 : getHealth() / getMaxHealth();
        entityData.set(STAGE, (byte) stage.ordinal());
        entityData.set(GROWTH, Mth.clamp(growth, 0, 1));
        resize();
        Stage next = stage.next();
        float t = stage == Stage.ADULT ? 1 : growth * 0.8F;
        double h = DragonConfig.get(DragonConfig.HEALTH), d = DragonConfig.get(DragonConfig.DAMAGE);
        base(Attributes.MAX_HEALTH, Math.min(1024, Mth.lerp(t, stage.health, next.health) * h));
        base(Attributes.ATTACK_DAMAGE, Mth.lerp(t, stage.damage, next.damage) * d);
        base(Attributes.ARMOR, Mth.lerp(t, stage.armour, next.armour));
        base(Attributes.MOVEMENT_SPEED, stage.speed);
        base(Attributes.KNOCKBACK_RESISTANCE, 0.1 + 0.3 * stage.ordinal());
        if (whole > 0) setHealth(Math.max(1, whole * getMaxHealth()));
    }

    private void base(Attribute attribute, double value) { getAttribute(attribute).setBaseValue(value); }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        Stage stage = entityData == null ? Stage.ADULT : getStage();
        float b = stage.back * size();
        return EntityDimensions.scalable(Math.max(0.5F, b * 0.72F), Math.max(0.55F, b * 0.84F));
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) { return dimensions.height * 0.92F; }

    @Override
    public boolean isBaby() { return getStage() == Stage.HATCHLING; }

    // ---------- Animo, gestos y habilidades ----------

    public Mood getMood() { return MOODS[Mth.clamp(entityData.get(MOOD), 0, MOODS.length - 1)]; }

    void setMood(Mood mood) { entityData.set(MOOD, (byte) mood.ordinal()); }

    /** Para las fotos: esa postura, sin que decida el. */
    public void pose(Mood mood) { setMood(mood); }

    public void hover() { setFlying(true); }

    public boolean asleep() { return getMood() == Mood.SLEEPING; }

    /** Echado en el suelo, despierto o dormido. */
    public boolean lying() {
        Mood m = getMood();
        return !isFlying() && (m == Mood.SLEEPING || m == Mood.LYING || m == Mood.BROODING);
    }

    public DragonAct getAct() { return isDeadOrDying() ? DragonAct.DEATH : ACTS[Mth.clamp(entityData.get(ACT) & 255, 0, ACTS.length - 1)]; }

    public int getActCount() { return isDeadOrDying() ? -1 : entityData.get(ACT) >> 8; }

    public int getActTime() { return tickCount - actStart; }

    public void play(DragonAct act) {
        entityData.set(ACT, (entityData.get(ACT) & 0xFFFFFF) + 256 & ~255 | act.ordinal());
        actStart = tickCount;
        actEnd = act.length;
        struck.clear();
        waveFrom = null;
    }

    /** Un gesto sin importancia: solo si no esta con otra cosa. */
    boolean gesture(DragonAct act) {
        if (getAct() != DragonAct.NONE || isFlying()) return false;
        play(act);
        return true;
    }

    public boolean isFlying() { return entityData.get(FLYING); }

    void setFlying(boolean flying) { entityData.set(FLYING, flying); }

    public boolean isVeiled() { return entityData.get(VEILED); }

    /** Inclinacion de la cabeza: hacia donde apunta. */
    public float aim() { return entityData.get(AIM); }

    void setAim(float aim) { if (Math.abs(aim - aim()) > 0.4F) entityData.set(AIM, aim); }

    public int getEnergy() { return entityData.get(ENERGY); }

    /** De 0 (lista) a 1 (recien usada). */
    public float resting(Power power) { return (entityData.get(RESTS) >> power.ordinal() * 8 & 255) / 255F; }

    /** Si ahora mismo puede usarla. */
    public boolean ready(Power power) {
        return rest[power.ordinal()] <= 0 && energy >= power.cost && getStage().ordinal() >= power.since.ordinal() && getAct().idle() && !isDeadOrDying() && !(power == Power.VEIL && veil > 0);
    }

    /** El unico camino para usar una habilidad, la pida el dragon o su jinete. */
    public boolean use(Power power) {
        if (level().isClientSide || !ready(power)) return false;
        energy -= power.cost;
        rest[power.ordinal()] = power.rest();
        if (power == Power.BREATH) breathLeft = DragonConfig.get(DragonConfig.BREATH_SECONDS) * 20;
        play(power.act);
        shareRests();
        return true;
    }

    /** Corta el aliento, por ejemplo al soltar la tecla. */
    public void stopBreath() { breathLeft = 0; }

    private void shareRests() {
        int all = 0;
        for (Power p : Power.values()) all |= (rest[p.ordinal()] <= 0 ? 0 : Mth.clamp(Math.round(255F * rest[p.ordinal()] / Math.max(1, p.rest())), 1, 255)) << p.ordinal() * 8;
        entityData.set(RESTS, all);
        entityData.set(ENERGY, Math.round(energy));
    }

    /** Hacia donde mira la boca. */
    public Vec3 aimed() { return calculateViewVector(aim(), yHeadRot); }

    public Vec3 centre() { return position().add(0, getStage().back * 0.68 * size(), 0); }

    public Vec3 forward() { return calculateViewVector(getXRot(), getYRot()); }

    private Vec3 flat() { return calculateViewVector(0, getYRot()); }

    /** La boca cuando muerde o sopla: el cuello se estira hacia donde apunta. */
    public Vec3 mouth() {
        Stage s = getStage();
        return position().add(0, s.back * 0.72 * size(), 0).add(flat().scale(s.snout * 0.38 * size())).add(aimed().scale(s.snout * 0.66 * size()));
    }

    private void tickPowers(DragonAct act, int time) {
        ServerLevel level = (ServerLevel) level();
        switch (act) {
            case BREATH_IN -> {
                if (time == 1) voice(DragonContent.CHARGE.get(), 2);
                if (time >= act.length) play(DragonAct.BREATH);
            }
            case BREATH -> {
                energy -= 0.55F;
                if (--breathLeft <= 0 || energy <= 0) {
                    play(DragonAct.BREATH_OUT);
                    return;
                }
                if (time % 48 == 1) voice(DragonContent.BREATH.get(), 2.6F);
                if (time % 4 == 0) breathe();
            }
            case WAVE -> {
                if (time == 8) voice(DragonContent.DARKNESS.get(), 3);
                if (time >= act.from && time <= act.to) wave(level, time - act.from);
            }
            case ROAR -> {
                if (time == 12) voice(isBaby() || getStage() == Stage.YOUNG ? DragonContent.CUB_ROAR.get() : DragonContent.ROAR.get(), 6);
                if (time == 22) frighten();
            }
            case VEIL -> {
                if (time == 4) voice(DragonContent.VEIL.get(), 2.5F);
                if (time == 13) {
                    veil = DragonConfig.get(DragonConfig.VEIL_SECONDS) * 20;
                    entityData.set(VEILED, true);
                    for (Mob mob : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(28), m -> m.getTarget() == this || ridden() && hasPassenger(e -> e == m.getTarget()))) mob.setTarget(null);
                }
            }
            default -> { }
        }
    }

    /** Un golpe de niebla venenosa: un cono delante de la boca que no atraviesa paredes y no toca al jinete ni a los suyos. */
    private void breathe() {
        Vec3 from = mouth(), along = aimed();
        double reach = DragonConfig.get(DragonConfig.BREATH_RANGE) * (0.35 + 0.65 * bulk());
        float power = (float) (DragonConfig.get(DragonConfig.BREATH_DAMAGE) * (0.3 + 0.7 * bulk()));
        LivingEntity rider = getControllingPassenger();
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(along.scale(reach))).inflate(4), this::harms)) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(from);
            double far = to.length() - e.getBbWidth() * 0.5;
            if (far > reach) continue;
            if (far > 1.5 && to.normalize().dot(along) < 0.90 - Math.min(0.12, e.getBbWidth() * 0.06)) continue;
            if (!sees(from, e)) continue;
            e.invulnerableTime = 0;
            e.hurt(damageSources().indirectMagic(this, rider != null ? rider : this), power);
            int seconds = DragonConfig.get(DragonConfig.POISON_SECONDS);
            if (seconds > 0) e.addEffect(new MobEffectInstance(MobEffects.POISON, seconds * 20, DragonConfig.get(DragonConfig.POISON_LEVEL) - 1), this);
            provokedBy(e);
        }
    }

    private boolean sees(Vec3 from, LivingEntity e) {
        return level().clip(new net.minecraft.world.level.ClipContext(from, e.getEyePosition(), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() == net.minecraft.world.phys.HitResult.Type.MISS
                || hasLineOfSight(e) || through(from, e);
    }

    /** El veneno se cuela entre las hojas y las raices: bajo los mangles no hay refugio. */
    boolean through(Vec3 from, LivingEntity e) {
        Vec3 to = e.getBoundingBox().getCenter().subtract(from);
        int n = (int) (to.length() * 2);
        if (n > 90) return false;
        net.minecraft.core.BlockPos.MutableBlockPos at = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int i = 1; i < n; i++) {
            Vec3 p = from.add(to.scale(i / (double) n));
            net.minecraft.world.level.block.state.BlockState s = level().getBlockState(at.set(net.minecraft.util.Mth.floor(p.x), net.minecraft.util.Mth.floor(p.y), net.minecraft.util.Mth.floor(p.z)));
            if (s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.world.level.block.Blocks.MANGROVE_ROOTS)) continue;
            if (!s.getCollisionShape(level(), at).isEmpty()) return false;
        }
        return true;
    }

    /** La onda sale del pecho y avanza dos bloques largos por tick; golpea una vez a cada uno. */
    private void wave(ServerLevel level, int step) {
        if (waveFrom == null) {
            waveAlong = isFlying() || ridden() ? aimed() : calculateViewVector(Mth.clamp(aim(), -20, 20), yHeadRot);
            waveFrom = centre().add(flat().scale(2.2 * size()));
            setDeltaMovement(getDeltaMovement().subtract(waveAlong.scale(isFlying() ? 0.1 : 0)));
        }
        double reach = DragonConfig.get(DragonConfig.WAVE_RANGE) * (0.5 + 0.5 * bulk()), far = reach * step / 11.0;
        if (far > reach) return;
        Vec3 at = waveFrom.add(waveAlong.scale(far));
        double wide = (2.4 + far * 0.10) * (0.5 + 0.5 * bulk());
        LivingEntity rider = getControllingPassenger();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(wide + 1), e -> harms(e) && !struck.contains(e.getId()))) {
            if (e.getBoundingBox().distanceToSqr(at) > wide * wide || !sees(waveFrom, e)) continue;
            struck.add(e.getId());
            e.invulnerableTime = 0;
            e.hurt(damageSources().indirectMagic(this, rider != null ? rider : this), (float) (DragonConfig.get(DragonConfig.WAVE_DAMAGE) * (0.3 + 0.7 * bulk())));
            int blind = DragonConfig.get(DragonConfig.WAVE_BLIND) * 20;
            if (blind > 0) {
                e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, blind + 40, 0), this);
                e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, blind, 0), this);
            }
            shove(e, waveAlong.multiply(1, 0.3, 1).scale(1.1).add(0, 0.25, 0));
            provokedBy(e);
        }
    }

    private void frighten() {
        int ticks = DragonConfig.get(DragonConfig.ROAR_SECONDS) * 20;
        double reach = 8 + 14 * bulk();
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach), e -> harms(e) && distanceTo(e) < reach)) {
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 0), this);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks / 2, 0), this);
            if (e instanceof PathfinderMob mob && !(e instanceof DragonSombrio) && mob.getMaxHealth() < 90) {
                mob.setTarget(null);
                Vec3 away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(mob, 16, 7, position());
                if (away != null) mob.getNavigation().moveTo(away.x, away.y, away.z, 1.4);
            }
        }
    }

    // ---------- Golpes ----------

    private void strike(DragonAct act) {
        float base = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        double s = size();
        switch (act) {
            case BITE -> {
                for (LivingEntity e : near(mouth(), 1.0 + 1.7 * s)) if (hit(e, base)) shove(e, aimed().scale(0.25));
            }
            case CLAW -> {
                Vec3 at = position().add(0, getStage().back * 0.35 * s, 0).add(flat().scale(getStage().snout * 0.52 * s));
                for (LivingEntity e : near(at, 1.0 + 2.3 * s)) if (hit(e, base * 0.8F)) shove(e, flat().scale(0.7).add(0, 0.22, 0));
            }
            case TAIL -> {
                for (DragonPart part : new DragonPart[] {tail, tailEnd}) for (LivingEntity e : near(part.centre(), 0.9 + 2.9 * s))
                    if (hit(e, base * 0.65F)) shove(e, e.position().subtract(position()).multiply(1, 0, 1).normalize().scale(1.5).add(0, 0.35, 0));
            }
            default -> { }
        }
    }

    private Iterable<LivingEntity> near(Vec3 at, double reach) {
        return level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach), e -> !struck.contains(e.getId()) && harms(e) && e.getBoundingBox().distanceToSqr(at) < reach * reach);
    }

    private boolean hit(LivingEntity e, float damage) {
        struck.add(e.getId());
        if (!e.hurt(damageSources().mobAttack(this), damage)) return false;
        setLastHurtMob(e);
        provokedBy(e);
        if (e.isDeadOrDying() && e.getType().getCategory() != MobCategory.MONSTER) eat(6);
        return true;
    }

    private void shove(LivingEntity e, Vec3 push) {
        double give = (1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)) * (0.35 + 0.65 * bulk());
        e.setDeltaMovement(e.getDeltaMovement().add(push.scale(give)));
        e.hurtMarked = true;
    }

    private void provokedBy(LivingEntity e) { if (e == getTarget()) provoked = 200; }

    /** Su gente: la cria con su madre y los hermanos; el criado, con su cuidador y los que son de el. */
    public boolean kin(Entity e) {
        if (e == this || e.isPassengerOfSameVehicle(this) || hasPassenger(e)) return true;
        if (e instanceof DragonSombrio d) {
            if (getUUID().equals(d.mother) || d.getUUID().equals(mother) || mother != null && mother.equals(d.mother)) return true;
            if (mother == null && d.mother != null && nested && d.home != null && home().closerThan(d.home, 24)) return true;
        }
        UUID owner = getOwnerUUID();
        if (owner == null) return false;
        if (owner.equals(e.getUUID())) return true;
        return e instanceof OwnableEntity pet && owner.equals(pet.getOwnerUUID()) || e instanceof SoldierEntity soldier && soldier.isOwnedBy(owner) || getOwner() != null && getOwner().isAlliedTo(e);
    }

    /** A quien pueden alcanzar sus golpes: a cualquiera menos a los suyos. */
    boolean harms(LivingEntity e) {
        if (!e.isAlive() || e.isSpectator() || e instanceof ArmorStand || e.isInvulnerable() || e.getType().is(TargetRules.UNTOUCHABLE)) return false;
        if (e instanceof Player p && p.isCreative()) return false;
        if (!kin(e)) return true;
        // La mascota de su cuidador, si asi se ha configurado; al jinete, al cuidador y a otros dragones suyos, nunca
        return DragonConfig.get(DragonConfig.BREATH_HURTS_OWN) && getAct() == DragonAct.BREATH && !(e instanceof Player) && !(e instanceof DragonSombrio) && !hasPassenger(e) && mother == null;
    }

    @Override
    public boolean canAttack(LivingEntity target) { return harms(target) && super.canAttack(target) && (getOwnerUUID() == null || !(target instanceof Player) || DragonConfig.get(DragonConfig.TAMED_FIGHT_PLAYERS)); }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && !canAttack(target)) target = null;
        if (target != null && asleep()) wakeful = 600;
        super.setTarget(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isVeiled() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) amount *= 1 - DragonConfig.get(DragonConfig.VEIL_SHIELD).floatValue();
        boolean hurt = super.hurt(source, amount);
        if (!hurt || level().isClientSide || !isAlive()) return hurt;
        wakeful = Math.max(wakeful, 800);
        alert = 200;
        if (amount >= 4 && getAct() == DragonAct.NONE && hurtSound == 0) play(DragonAct.HURT);
        if (source.getEntity() instanceof LivingEntity attacker && !hasPassenger(attacker)) {
            if (attacker.getUUID().equals(getOwnerUUID())) {
                trust(-60);
                if (!isBaby()) gesture(DragonAct.THREAT);
            } else if (!kin(attacker)) {
                calm = 0;
                provoked = 300;
                LivingEntity now = getTarget();
                // No cambia de presa por cualquier picotazo: solo si la que tiene esta lejos
                if (now == null || now != attacker && distanceToSqr(now) > 400 && distanceToSqr(attacker) < distanceToSqr(now) * 0.4) setTarget(attacker);
            }
        }
        return true;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypeTags.IS_FALL) || source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL) || source.is(net.minecraft.world.damagesource.DamageTypes.CACTUS)
                || source.is(net.minecraft.world.damagesource.DamageTypes.SWEET_BERRY_BUSH) || source.getEntity() != null && hasPassenger(source.getEntity()) || super.isInvulnerableTo(source);
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return effect.getEffect() != MobEffects.POISON && effect.getEffect() != MobEffects.BLINDNESS && effect.getEffect() != MobEffects.DARKNESS && super.canBeAffected(effect);
    }

    @Override
    public boolean causeFallDamage(float distance, float factor, DamageSource source) { return false; }

    @Override
    public double getVisibilityPercent(@Nullable Entity looker) { return super.getVisibilityPercent(looker) * (isVeiled() ? 0.15 : 1); }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        ejectPassengers();
        if (!level().isClientSide) setFlying(false);
    }

    @Override
    protected void tickDeath() {
        if (++deathTime < DragonAct.DEATH.length || level().isClientSide || isRemoved()) return;
        level().broadcastEntityEvent(this, (byte) 60);
        remove(RemovalReason.KILLED);
    }

    // ---------- Cada tick ----------

    @Override
    public void aiStep() {
        super.aiStep();
        place();
        if (level().isClientSide) {
            animation.tick();
            DragonFeel.tick(this);
            return;
        }
        if (isDeadOrDying()) return;
        for (int i = 0; i < rest.length; i++) if (rest[i] > 0) rest[i]--;
        if (calm > 0) calm--;
        if (alert > 0) alert--;
        if (wakeful > 0) wakeful--;
        if (provoked > 0) provoked--;
        if (petRest > 0) petRest--;
        if (hurtSound > 0) hurtSound--;
        aloft = isFlying() ? aloft + 1 : 0;
        if (veil > 0 && --veil == 0) entityData.set(VEILED, false);
        // La fuerza sombria vuelve sola, y mas deprisa a oscuras
        if (getAct() != DragonAct.BREATH) energy = Math.min(100, energy + (level().getMaxLocalRawBrightness(blockPosition()) < 8 ? 0.34F : 0.20F));
        if (tickCount % 5 == 0) shareRests();
        if (tickCount % 20 == 0) live();
        if (horizontalCollision || isFlying()) brush();
        DragonAct act = getAct();
        int time = getActTime();
        if (act != DragonAct.NONE) {
            sounds(act, time);
            if (act.to > 0 && time >= act.from && time <= act.to) strike(act);
            tickPowers(act, time);
            tickFlightActs(act, time);
            if (time >= actEnd && getAct() == act) play(act == DragonAct.CROUCH ? DragonAct.TAKEOFF : DragonAct.NONE);
        }
        murmur();
    }

    /** Recoloca cabeza, cuello y cola segun la postura. */
    private void place() {
        Stage s = getStage();
        float k = size();
        Vec3 f = isFlying() ? forward() : flat(), up = new Vec3(0, 1, 0), c = position();
        double low = lying() ? 0.55 : 1;
        if (asleep()) {
            Vec3 side = f.cross(up).scale(-1);
            head.place(c.add(0, 0.7 * k, 0).add(f.scale(s.snout * 0.20 * k)).add(side.scale(s.snout * 0.42 * k)));
            neck.place(c.add(0, 0.9 * k, 0).add(f.scale(s.snout * 0.58 * k)));
            tail.place(c.add(0, 0.8 * k, 0).add(f.scale(-s.snout * 0.52 * k)));
            tailEnd.place(c.add(0, 0.7 * k, 0).add(f.scale(-s.snout * 0.45 * k)).add(side.scale(s.snout * 0.42 * k)));
            return;
        }
        DragonAct act = getAct();
        Vec3 look = calculateViewVector(aim(), getYRot() + Mth.wrapDegrees(yHeadRot - getYRot()) * 0.7F);
        double high = act == DragonAct.BREATH || act == DragonAct.BITE && getActTime() > 6 ? s.back * 0.68 : act == DragonAct.EAT || act == DragonAct.SNIFF || act == DragonAct.NUZZLE || act == DragonAct.FEED ? s.back * 0.3 : isFlying() ? s.head * 0.9 : s.head;
        head.place(c.add(0, high * low * k, 0).add(f.scale(s.snout * 0.5 * k)).add(look.scale(s.snout * 0.34 * k)));
        neck.place(c.add(0, (s.back + high) * 0.46 * low * k, 0).add(f.scale(s.snout * 0.52 * k)));
        float bend = (float) Mth.clamp(animationLag(), -40, 40);
        tail.place(c.add(0, s.back * 0.52 * low * k, 0).subtract(f.yRot(bend * 0.3F * Mth.DEG_TO_RAD).scale(s.snout * 0.56 * k)));
        tailEnd.place(c.add(0, s.back * 0.46 * low * k, 0).subtract(f.yRot(bend * Mth.DEG_TO_RAD).scale(s.snout * 0.92 * k)));
    }

    private float animationLag() { return Mth.wrapDegrees(getYRot() - yRotO) * 5; }

    /** Cada segundo: hambre, crecimiento, confianza, huevo. */
    private void live() {
        ServerLevel level = (ServerLevel) level();
        long day = level.getDayTime() / 24000;
        if (random.nextInt(isBaby() ? 45 : 75) == 0 && food > 0) food--;
        if (food > 12 && getHealth() < getMaxHealth() && tickCount % 80 == 0) heal(Math.max(1, getMaxHealth() * 0.01F));
        grow(20 * (food > 4 || getOwnerUUID() == null ? 1 : 0.5));
        bond();
        if (tickCount % 60 == 0) lookForEgg(level);
        if (day != today) {
            if (today >= 0) lay(level);
            today = day;
            careToday = 0;
        }
        DragonSenses.tick(this);
    }

    /** Avanza su edad. Al cumplirla pasa a la siguiente con el mismo cuerpo, caracter y recuerdos. */
    public void grow(double ticks) {
        Stage stage = getStage();
        float g = getGrowth();
        if (stage == Stage.ADULT && g >= 1) return;
        g += (float) (ticks / (DragonConfig.get(DragonConfig.GROWTH[stage.ordinal()]) * 24000));
        if (g >= 1 && stage != Stage.ADULT) {
            setAge(stage.next(), 0);
            setHealth(getMaxHealth());
            play(isFlying() ? DragonAct.NONE : DragonAct.SHAKE);
            if (level() instanceof ServerLevel s) s.sendParticles(DragonContent.SMOKE.get(), getX(), getY() + getBbHeight() / 2, getZ(), 40, getBbWidth() * 0.6, getBbHeight() * 0.4, getBbWidth() * 0.6, 0.02);
            tell("crece_" + stage.next().file);
        } else {
            // El cliente no necesita enterarse de cada pizca
            pending += g - getGrowth();
            if (pending > 0.004 || g >= 1) {
                setAge(stage, getGrowth() + (float) pending);
                pending = 0;
            }
        }
    }

    private double pending;

    private void tell(String what) { if (getOwner() instanceof Player p) p.displayClientMessage(Component.translatable("msg.miejercito.dragon." + what, getDisplayName()), true); }

    // ---------- Vinculo ----------

    @Nullable
    @Override
    public UUID getOwnerUUID() { return entityData.get(OWNER).orElse(null); }

    public void setCaretaker(@Nullable UUID id) { entityData.set(OWNER, Optional.ofNullable(id)); }

    public int getTrust() { return entityData.get(TRUST); }

    public void setTrust(int trust) { entityData.set(TRUST, Mth.clamp(trust, 0, MOST)); }

    public boolean obeys() { return getOwnerUUID() != null && getTrust() >= OBEYS; }

    public boolean carries(Player player) { return getStage() == Stage.ADULT && player.getUUID().equals(getOwnerUUID()) && getTrust() >= CARRIES; }

    public Order getOrder() { return Order.values()[Mth.clamp(entityData.get(ORDER), 0, 3)]; }

    void setOrder(Order order) { entityData.set(ORDER, (byte) order.ordinal()); }

    /** Nombre de como esta la relacion, para contarselo a su cuidador. */
    public String bondName() {
        int t = getTrust();
        return t < 200 ? "recelo" : t < OBEYS ? "curiosidad" : t < CARRIES ? "confianza" : t < 850 ? "lealtad" : "inseparables";
    }

    void trust(int amount) {
        if (getOwnerUUID() == null || amount == 0) return;
        int before = getTrust();
        if (amount > 0) {
            double k = DragonConfig.get(DragonConfig.TRUST) * (temper == Temper.WARY ? 0.75 : temper == Temper.CURIOUS || temper == Temper.PLAYFUL ? 1.15 : 1);
            amount = Math.max(1, (int) Math.round(amount * k));
        }
        setTrust(before + amount);
        int now = getTrust();
        if (before < OBEYS && now >= OBEYS) tell("obedece");
        if (before < CARRIES && now >= CARRIES) tell(getStage() == Stage.ADULT ? "monta" : "montara");
    }

    /** El tiempo que pasan juntos tambien cuenta, hasta cierto punto cada dia; y pasar hambre, al reves. */
    private void bond() {
        if (getOwnerUUID() == null) return;
        LivingEntity owner = getOwner();
        if (owner != null && owner.isAlive() && distanceToSqr(owner) < 20 * 20 && ++bondClock >= 20) {
            bondClock = 0;
            if (careToday < 40) {
                careToday++;
                trust(1);
            }
        }
        if (food == 0 && tickCount % 1200 == 0) trust(-2);
    }

    boolean hungry() { return food < 9; }

    boolean starving() { return food < 4; }

    public int getFood() { return food; }

    void eat(int amount) { food = Mth.clamp(food + amount, 0, 20); }

    /** Come: crece un poco, se cura y, si se lo dan, coge confianza. */
    void feed(ItemStack stack, @Nullable Player from) {
        boolean venom = stack.is(DragonContent.VENOMOUS);
        boolean wanted = food < 17;
        eat(venom ? 6 : 5);
        heal(getMaxHealth() * 0.06F);
        if (wanted) grow(DragonConfig.get(DragonConfig.FEEDING) * 1200 * (venom ? 1.5 : 1));
        if (from != null && getOwnerUUID() == null && mother == null && isBaby()) setCaretaker(from.getUUID());
        if (from != null && from.getUUID().equals(getOwnerUUID()) && wanted) trust(venom ? 24 : 16);
        play(DragonAct.EAT);
        voice(isBaby() ? DragonContent.CUB_HAPPY.get() : DragonContent.PURR.get(), 1);
        if (level() instanceof ServerLevel s) {
            Vec3 m = position().add(flat().scale(getStage().snout * 0.8 * size())).add(0, 0.3, 0);
            s.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, stack.copyWithCount(1)), m.x, m.y + 0.3, m.z, 10, 0.15, 0.15, 0.15, 0.05);
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean mine = player.getUUID().equals(getOwnerUUID()), orphan = getOwnerUUID() == null && mother == null && isBaby();
        if (hand != InteractionHand.MAIN_HAND || isDeadOrDying()) return InteractionResult.PASS;
        if (stack.is(net.minecraft.world.item.Items.NAME_TAG) || stack.is(net.minecraft.world.item.Items.LEAD)) return InteractionResult.PASS;
        if (stack.is(DragonContent.FOOD)) {
            if (!mine && !orphan) return refuse(player);
            if (level().isClientSide) return InteractionResult.SUCCESS;
            if (food >= 20 && getHealth() >= getMaxHealth() || !getAct().idle()) {
                player.displayClientMessage(Component.translatable("msg.miejercito.dragon.lleno", getDisplayName()), true);
                return InteractionResult.CONSUME;
            }
            feed(stack, player);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            return InteractionResult.CONSUME;
        }
        if (!mine) return orphan ? InteractionResult.PASS : refuse(player);
        if (!stack.isEmpty()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (player.isSecondaryUseActive()) {
            if (!obeys()) {
                player.displayClientMessage(Component.translatable("msg.miejercito.dragon.no_obedece", getDisplayName(), bondText()), true);
                return InteractionResult.CONSUME;
            }
            Order next = Order.values()[(getOrder().ordinal() + 1) % 4];
            setOrder(next);
            settle(blockPosition(), nested && next != Order.FOLLOW && home != null && home.closerThan(blockPosition(), 8));
            setTarget(null);
            player.displayClientMessage(Component.translatable("msg.miejercito.dragon.orden_" + next.name().toLowerCase(java.util.Locale.ROOT), getDisplayName()), true);
            return InteractionResult.CONSUME;
        }
        if (carries(player) && !isFlying() && !isVehicle()) {
            wakeful = 400;
            setTarget(null);
            getNavigation().stop();
            player.startRiding(this);
            play(DragonAct.MOUNT);
            return InteractionResult.CONSUME;
        }
        pet(player);
        return InteractionResult.CONSUME;
    }

    private Component bondText() { return Component.translatable("msg.miejercito.dragon.vinculo_" + bondName()); }

    private void pet(Player player) {
        boolean again = petRest > 0;
        if (!again) {
            petRest = 900;
            trust(9);
            heal(1);
        }
        if (getAct().idle() && !isFlying()) play(getTrust() < 200 && random.nextInt(3) == 0 ? DragonAct.ALERT : DragonAct.PET);
        voice(isBaby() ? DragonContent.CUB_HAPPY.get() : DragonContent.PURR.get(), 1);
        if (!again) heart();
        player.displayClientMessage(Component.translatable("msg.miejercito.dragon.estado", getDisplayName(), bondText(), Component.translatable("msg.miejercito.dragon.hambre_" + (food > 14 ? 0 : food > 8 ? 1 : food > 3 ? 2 : 3)),
                Component.translatable(isFemale() ? "msg.miejercito.dragon.hembra" : "msg.miejercito.dragon.macho"), Component.translatable("msg.miejercito.dragon.caracter_" + temper.name().toLowerCase(java.util.Locale.ROOT))), true);
    }

    private void heart() {
        if (level() instanceof ServerLevel s) s.sendParticles(ParticleTypes.WITCH, getX(), getY() + getBbHeight() * 0.9, getZ(), 8, getBbWidth() * 0.4, 0.3, getBbWidth() * 0.4, 0.02);
    }

    /** A un extranio le gruñe, y si insiste, le muerde. */
    private InteractionResult refuse(Player player) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!isBaby() && getAct().idle()) {
            if (alert > 0 && canAttack(player)) player.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.4F);
            gesture(DragonAct.THREAT);
            alert = 120;
        } else voice(DragonContent.CUB_WHINE.get(), 1);
        return InteractionResult.CONSUME;
    }

    // ---------- Nido y huevos ----------

    public BlockPos home() {
        if (home == null) home = blockPosition();
        return home;
    }

    public void settle(BlockPos pos, boolean nest) {
        home = pos.immutable();
        nested = nest;
    }

    private void lookForEgg(ServerLevel level) {
        egg = null;
        if (!level.isLoaded(home()) || home().distSqr(blockPosition()) > 64 * 64) return;
        for (BlockPos p : BlockPos.betweenClosed(home().offset(-4, -2, -4), home().offset(4, 3, 4))) {
            if (level.getBlockEntity(p) instanceof ShadowEgg e && e.guardedBy(this)) {
                egg = p.immutable();
                return;
            }
        }
    }

    /** Solo las hembras adultas, en su nido, y muy de tarde en tarde. */
    private void lay(ServerLevel level) { if (canLay() && random.nextDouble() < DragonConfig.get(DragonConfig.LAYING)) layEgg(level); }

    public boolean canLay() { return isFemale() && getStage() == Stage.ADULT && egg == null && !isFlying() && !ridden() && (nested || obeys() && getOrder() != Order.FOLLOW) && home().closerThan(blockPosition(), 12) && Incubation.bed((ServerLevel) level(), home()) >= 8; }

    /** Pone el huevo en el centro del nido. */
    @Nullable
    public BlockPos layEgg(ServerLevel level) {
        if (!isFemale()) return null;
        for (BlockPos p : BlockPos.withinManhattan(home(), 2, 2, 2)) {
            if (!level.getBlockState(p).canBeReplaced() || !level.getFluidState(p).isEmpty() || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)) continue;
            BlockPos at = p.immutable();
            level.setBlock(at, DragonContent.EGG.get().defaultBlockState(), 3);
            if (level.getBlockEntity(at) instanceof ShadowEgg e) e.laidBy(getUUID(), getOwnerUUID(), random.nextFloat());
            egg = at;
            return at;
        }
        return null;
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData group, @Nullable CompoundTag tag) {
        if (reason != MobSpawnType.STRUCTURE && reason != MobSpawnType.BREEDING) {
            setFemale(random.nextDouble() < DragonConfig.get(DragonConfig.FEMALES));
            settle(blockPosition(), false);
        }
        temper = Temper.values()[random.nextInt(5)];
        setAge(getStage(), getGrowth());
        setHealth(getMaxHealth());
        return super.finalizeSpawn(level, difficulty, reason, group, tag);
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public boolean requiresCustomPersistence() { return true; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Stage", entityData.get(STAGE));
        tag.putDouble("Growth", getGrowth() + pending);
        tag.putBoolean("Female", isFemale());
        tag.putInt("Trust", getTrust());
        tag.putByte("Order", entityData.get(ORDER));
        tag.putByte("Temper", (byte) temper.ordinal());
        tag.putInt("Food", food);
        tag.putFloat("Energy", energy);
        tag.putIntArray("Rests", rest);
        tag.putInt("Veil", veil);
        tag.put("Home", NbtUtils.writeBlockPos(home()));
        tag.putBoolean("Nested", nested);
        tag.putLong("Today", today);
        tag.putInt("Care", careToday);
        tag.putInt("PetRest", petRest);
        tag.putInt("Wakeful", wakeful);
        tag.putBoolean("Flying", isFlying());
        if (getOwnerUUID() != null) tag.putUUID("Caretaker", getOwnerUUID());
        if (mother != null) tag.putUUID("Mother", mother);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        float health = tag.contains("Health") ? tag.getFloat("Health") : 0;
        if (tag.contains("Stage")) setAge(Stage.at(tag.getByte("Stage")), (float) tag.getDouble("Growth"));
        super.readAdditionalSaveData(tag);
        if (tag.contains("Stage")) {
            setFemale(tag.getBoolean("Female"));
            entityData.set(ORDER, tag.getByte("Order"));
            temper = Temper.values()[Mth.clamp(tag.getByte("Temper"), 0, 4)];
            food = tag.getInt("Food");
            energy = tag.getFloat("Energy");
            int[] r = tag.getIntArray("Rests");
            System.arraycopy(r, 0, rest, 0, Math.min(r.length, rest.length));
            veil = tag.getInt("Veil");
            entityData.set(VEILED, veil > 0);
            home = NbtUtils.readBlockPos(tag.getCompound("Home"));
            nested = tag.getBoolean("Nested");
            today = tag.getLong("Today");
            careToday = tag.getInt("Care");
            petRest = tag.getInt("PetRest");
            wakeful = tag.getInt("Wakeful");
            setFlying(tag.getBoolean("Flying"));
        }
        setCaretaker(tag.hasUUID("Caretaker") ? tag.getUUID("Caretaker") : null);
        mother = tag.hasUUID("Mother") ? tag.getUUID("Mother") : null;
        setTrust(tag.getInt("Trust"));
        // Los atributos se recalculan con la configuracion de ahora; la vida que tenia, se respeta
        if (health > 0) setHealth(Math.min(health, getMaxHealth()));
        setNoGravity(isFlying());
    }

    // ---------- Cuerpo y movimiento ----------

    /** Mandos del jinete, desde su teclado. */
    public void controls(boolean up, boolean down, boolean fast) {
        motion.up = up;
        motion.down = down;
        motion.fast = fast;
    }

    /** Si lo lleva alguien. */
    public boolean ridden() { return getControllingPassenger() instanceof Player; }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() { return getFirstPassenger() instanceof Player p && p.getUUID().equals(getOwnerUUID()) ? p : null; }

    @Override
    protected boolean canAddPassenger(Entity passenger) { return getPassengers().isEmpty() && passenger instanceof Player p && carries(p); }

    @Override
    public boolean canBeLeashed(Player player) { return isBaby() && player.getUUID().equals(getOwnerUUID()) && !isLeashed(); }

    @Override
    protected boolean canRide(Entity vehicle) { return isBaby(); }

    /** El asiento, entre las dos filas de espinas; acompania al cuerpo cuando cabecea o se ladea. */
    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        Vec3 seat = seat(1);
        move.accept(passenger, seat.x, seat.y + passenger.getMyRidingOffset(), seat.z);
    }

    Vec3 seat(float partial) {
        float k = size(), pitch = isFlying() ? getXRot() : 0, roll = level().isClientSide ? animation.bank(partial) : 0;
        double hub = 3.3 * k;
        Vec3 on = level().isClientSide ? animation.saddle() : null;
        Vec3 off = on == null ? new Vec3(0, 1.62 * k, 0.35 * k) : new Vec3(on.x * k, on.y * k - hub, on.z * k);
        off = off.zRot(-roll * Mth.DEG_TO_RAD).xRot(-pitch * Mth.DEG_TO_RAD).yRot(-getYRot() * Mth.DEG_TO_RAD);
        return position().add(0, hub, 0).add(off);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (isFlying()) return super.getDismountLocationForPassenger(passenger);
        Vec3 side = flat().cross(new Vec3(0, 1, 0)).scale(getBbWidth() * 0.5 + 0.9);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 at = position().add(side.scale(s));
            BlockPos.MutableBlockPos p = BlockPos.containing(at.x, getY() + 2, at.z).mutable();
            for (int i = 0; i < 5; i++, p.move(0, -1, 0)) {
                double floor = level().getBlockFloorHeight(p);
                if (!net.minecraft.world.entity.vehicle.DismountHelper.isBlockFloorValid(floor)) continue;
                Vec3 to = new Vec3(at.x, p.getY() + floor, at.z);
                if (net.minecraft.world.entity.vehicle.DismountHelper.canDismountTo(level(), passenger, passenger.getLocalBoundsForPose(Pose.STANDING).move(to))) return to;
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    protected void tickRidden(Player rider, Vec3 input) {
        super.tickRidden(rider, input);
        yHeadRot = Mth.rotLerp(0.5F, yHeadRot, getYRot() + Mth.clamp(Mth.wrapDegrees(rider.getYRot() - getYRot()), -60, 60));
        if (!level().isClientSide) setAim(Mth.clamp(rider.getXRot(), -55, 60));
        if (!isControlledByLocalInstance()) return;
        if (isFlying()) motion.ride(rider);
        else {
            float most = 7, off = Mth.wrapDegrees(rider.getYRot() - getYRot());
            if (input.horizontalDistanceSqr() > 0.01 || getAct().breath()) motion.turn(rider.getYRot(), most);
            else if (Math.abs(off) > 50) motion.turn(rider.getYRot() - Math.signum(off) * 48, most * 0.6F);
            yBodyRot = getYRot();
            setXRot(0);
        }
    }

    @Override
    protected Vec3 getRiddenInput(Player rider, Vec3 input) {
        if (isFlying() || getAct().planted()) return Vec3.ZERO;
        float ahead = rider.zza;
        return new Vec3(rider.xxa * 0.35F, 0, ahead < 0 ? ahead * 0.35F : ahead);
    }

    @Override
    protected float getRiddenSpeed(Player rider) { return (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * (motion.fast ? 0.40F : 0.19F); }

    @Override
    public void travel(Vec3 input) {
        if (!level().isClientSide) squeeze();
        if (!isControlledByLocalInstance() || !isFlying() || isDeadOrDying()) {
            super.travel(input);
            return;
        }
        Vec3 before = position();
        move(MoverType.SELF, getDeltaMovement());
        if (ridden() && motion.touched(before)) touchDown();
        calculateEntityAnimation(true);
        fallDistance = 0;
    }

    /** Lo llama el ordenador del jinete al tocar tierra. */
    private void touchDown() {
        if (level().isClientSide) {
            entityData.set(FLYING, false);
            DragonNet.toServer(new DragonNet.Flight(false));
        } else setFlying(false);
        setDeltaMovement(getDeltaMovement().multiply(0.5, 0, 0.5));
        setXRot(0);
    }

    /** Sitio libre encima para abrir las alas y subir. */
    public boolean canTakeOff() {
        if (!getStage().flies() || isFlying() || isDeadOrDying()) return false;
        float h = getBbHeight();
        AABB box = getBoundingBox();
        return free(box.move(0, h * 0.9 + 0.6, 0)) && free(box.inflate(bulk() * 0.5, 0, bulk() * 0.5).move(0, h * 1.9 + 1, 0));
    }

    /** Si en ese hueco no hay nada que lo pare. Las ramas y los troncos de los arboles los aparta. */
    private boolean free(AABB box) {
        if (level().noCollision(this, box)) return true;
        if (isBaby()) return false;
        net.minecraft.world.phys.shapes.VoxelShape body = net.minecraft.world.phys.shapes.Shapes.create(box);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            BlockState s = level().getBlockState(p);
            if (s.isAir() || thicket(s)) continue;
            net.minecraft.world.phys.shapes.VoxelShape shape = s.getCollisionShape(level(), p);
            if (!shape.isEmpty() && net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(shape.move(p.getX(), p.getY(), p.getZ()), body, net.minecraft.world.phys.shapes.BooleanOp.AND)) return false;
        }
        return true;
    }

    /** Arboles y, en su propio nido, las costillas del borde. */
    private boolean thicket(BlockState s) {
        return s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.world.level.block.Blocks.MANGROVE_ROOTS) || s.getBlock() instanceof VineBlock
                || nested && (s.is(com.miejercito.ModBlocks.FOSSIL_BONE.get()) || s.is(com.miejercito.ModBlocks.ANCESTRAL_BONE.get())) && home().closerThan(blockPosition(), 24);
    }

    /** A quien ha dejado por imposible (donde no llega con nada), y hasta cuando. */
    @Nullable
    private UUID spurned;
    private int spurnedUntil;

    void spurn(LivingEntity e) {
        spurned = e.getUUID();
        spurnedUntil = tickCount + 1200;
        setTarget(null);
    }

    boolean spurns(LivingEntity e) { return e.getUUID().equals(spurned) && tickCount < spurnedUntil && e != getLastHurtByMob(); }

    /** Ticks durante los que se abre paso volando entre los arboles que lo tienen enganchado. Nunca a traves de otra cosa. */
    int squeeze;

    private void squeeze() {
        boolean through = false;
        if (squeeze > 0) {
            squeeze--;
            AABB next = getBoundingBox().expandTowards(getDeltaMovement()).deflate(0.05);
            if (isFlying() && !ridden() && !level().noCollision(this, next) && free(next)) {
                through = true;
                squeeze = Math.max(squeeze, 12);
            }
        }
        noPhysics = through;
    }

    public boolean takeOff() {
        if (!canTakeOff() || !getAct().idle()) return false;
        getNavigation().stop();
        squeeze = 140;
        play(DragonAct.CROUCH);
        return true;
    }

    /** Despegue y aterrizaje van con su animacion: primero se agacha, luego salta. */
    private void tickFlightActs(DragonAct act, int time) {
        switch (act) {
            case TAKEOFF -> {
                if (time == 2) {
                    setFlying(true);
                    motion.kick(0.3);
                    if (!ridden()) setDeltaMovement(flat().scale(0.22 + 0.1 * bulk()).add(0, 0.34 + 0.26 * bulk(), 0));
                }
                if (time > 2 && time < 9 && !ridden()) setDeltaMovement(getDeltaMovement().multiply(1, 0.93, 1));
            }
            case LAND -> {
                if (ridden()) break;
                Vec3 v = getDeltaMovement();
                setDeltaMovement(v.x * 0.84, isFlying() ? Mth.clamp(v.y * 0.8 - 0.05, -0.26, -0.1) : v.y, v.z * 0.84);
                setXRot(getXRot() * 0.8F);
                if (isFlying() && (onGround() || time > 24 && verticalCollisionBelow)) setFlying(false);
                if (isFlying() && time == act.length - 1) play(DragonAct.NONE);
            }
            default -> { }
        }
    }

    /** Empieza a posarse si ya esta cerca del suelo. */
    boolean settleDown() {
        if (!isFlying() || getAct() == DragonAct.LAND) return true;
        if (!getAct().idle()) return false;
        play(DragonAct.LAND);
        return true;
    }

    /** Distancia al suelo, hasta un maximo. */
    public double clearance(double most) {
        BlockPos.MutableBlockPos at = blockPosition().mutable();
        for (int i = 0; i < most; i++) {
            if (!level().getBlockState(at).getCollisionShape(level(), at).isEmpty() || !level().getFluidState(at).isEmpty()) return Math.max(0, getY() - at.getY() - 1);
            at.move(0, -1, 0);
        }
        return most;
    }

    /** Las hojas y lianas no paran a un animal de este tamanio. */
    private void brush() {
        if (tickCount % 3 != 0 || isBaby() || !DragonConfig.get(DragonConfig.BREAKS_LEAVES) || getOwnerUUID() != null && !horizontalCollision && !verticalCollision || !ForgeEventFactory.getMobGriefingEvent(level(), this)) return;
        AABB box = getBoundingBox().inflate(0.5, 0.2, 0.5).move(getDeltaMovement());
        int most = 24;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY + 0.5, box.minZ), BlockPos.containing(box.maxX, box.maxY + 1, box.maxZ))) {
            BlockState state = level().getBlockState(p);
            boolean wildLeaf = state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
            if (!wildLeaf && !(state.getBlock() instanceof VineBlock)) continue;
            level().destroyBlock(p, false, this);
            if (--most == 0) return;
        }
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        GroundPathNavigation n = new GroundPathNavigation(this, level);
        n.setCanFloat(true);
        n.setMaxVisitedNodesMultiplier(1.5F);
        return n;
    }

    @Override
    protected BodyRotationControl createBodyControl() { return new DragonMotion.Body(this); }

    @Override
    protected float tickHeadTurn(float yaw, float distance) {
        yBodyRot = getYRot();
        return distance;
    }

    @Override
    public int getMaxHeadYRot() { return 65; }

    /** Hace pie en los charcos del pantano: solo nada donde cubre de verdad. */
    @Override
    public boolean isAffectedByFluids() { return isBaby() || getFluidHeight(FluidTags.WATER) > getBbHeight() * 0.5 || isInLava(); }

    @Override
    public boolean isPushedByFluid() { return isBaby(); }

    @Override
    public boolean isPushable() { return isBaby(); }

    @Override
    protected void doPush(Entity other) { if (!hasPassenger(other) && !(other instanceof DragonSombrio) && !isBaby() && !other.isPassengerOfSameVehicle(this)) super.doPush(other); }

    @Override
    public AABB getBoundingBoxForCulling() {
        float r = 10 * bulk();
        return getBoundingBox().inflate(r, r * 0.6, r);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double far = 64 + 110 * bulk();
        return distance < far * far;
    }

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
        yBodyRot = yBodyRotO = getYRot();
    }

    @Override
    public boolean isMultipartEntity() { return true; }

    @Override
    public PartEntity<?>[] getParts() { return parts; }

    // ---------- Voces ----------

    private int hurtSound;

    public void voice(SoundEvent sound, float volume) { playSound(sound, volume, (isBaby() ? 1 : 1.35F - 0.35F * bulk()) * (0.95F + random.nextFloat() * 0.1F)); }

    private void sounds(DragonAct act, int time) {
        boolean small = isBaby() || getStage() == Stage.YOUNG;
        switch (act) {
            case THREAT -> { if (time == 6) voice(small ? DragonContent.CUB_ROAR.get() : DragonContent.THREAT.get(), 3.5F); }
            case BITE -> { if (time == 2) voice(DragonContent.BITE.get(), small ? 1 : 2); }
            case CLAW -> { if (time == 3) voice(DragonContent.CLAW.get(), 1.8F); }
            case TAIL -> { if (time == 3) voice(DragonContent.TAIL.get(), 2); }
            case TAKEOFF -> { if (time == 1) voice(DragonContent.TAKEOFF.get(), 2.6F); }
            case LAND -> { if (time == 6) voice(DragonContent.LANDING.get(), 2.6F); }
            case SNIFF -> { if (time == 14 || time == 38) voice(DragonContent.SNIFF.get(), 1.2F); }
            case ALERT -> { if (time == 4) voice(small ? DragonContent.CUB_WHINE.get() : DragonContent.GROWL.get(), 1.8F); }
            case CALL -> { if (time == 4) voice(small ? DragonContent.CUB_CALL.get() : DragonContent.GROWL.get(), 1.3F); }
            case NUZZLE, FEED -> { if (time == 20) voice(DragonContent.PURR.get(), 1.4F); }
            case PLAY -> { if (time == 6 || time == 34) voice(small ? DragonContent.CUB_HAPPY.get() : DragonContent.PURR.get(), 1); }
            default -> { }
        }
    }

    /** La respiracion, que solo se oye de cerca, y algun gruñido. */
    private void murmur() {
        if (--breathSound > 0 || getAct() != DragonAct.NONE) return;
        breathSound = 110 + random.nextInt(90);
        if (isBaby()) {
            if (!asleep() && random.nextInt(3) == 0) voice(random.nextBoolean() ? DragonContent.CUB_CALL.get() : DragonContent.CUB_HAPPY.get(), 0.6F);
        } else if (!asleep() && !isFlying() && random.nextInt(6) == 0) voice(DragonContent.GROWL.get(), 1.5F);
        else voice(DragonContent.BREATHING.get(), asleep() ? 1.1F : 0.7F);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        if (bulk() < 0.3F) super.playStepSound(pos, block);
        else playSound(DragonContent.STEP.get(), 0.35F + 0.75F * bulk(), 1.5F - 0.5F * bulk());
    }

    @Override
    protected float nextStep() { return moveDist + Math.max(1, 1.15F * bulk()); }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() { return null; }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return isBaby() || getStage() == Stage.YOUNG ? DragonContent.CUB_HURT.get() : DragonContent.HURT.get(); }

    @Override
    protected void playHurtSound(DamageSource source) {
        if (hurtSound > 0) return;
        hurtSound = 14;
        voice(getHurtSound(source), 1 + 1.4F * bulk());
    }

    @Override
    protected SoundEvent getDeathSound() { return isBaby() ? DragonContent.CUB_HURT.get() : DragonContent.DEATH.get(); }

    @Override
    protected float getSoundVolume() { return 1 + 2.4F * bulk(); }

    @Override
    public SoundSource getSoundSource() { return getOwnerUUID() != null ? SoundSource.NEUTRAL : SoundSource.HOSTILE; }

    void smoke(ParticleOptions what, int count, double spread) {
        if (level() instanceof ServerLevel s) s.sendParticles(what, getX(), getY() + getBbHeight() * 0.6, getZ(), count, getBbWidth() * spread, getBbHeight() * spread * 0.6, getBbWidth() * spread, 0.01);
    }

    // ---------- GeckoLib ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { animation.register(controllers); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    /** Ticks que tardan en volver a su sitio los huesos que deja libres una animacion. */
    @Override
    public double getBoneResetTime() { return 7; }
}
