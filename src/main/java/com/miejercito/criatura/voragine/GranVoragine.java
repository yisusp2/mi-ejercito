package com.miejercito.criatura.voragine;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * La Gran Voragine mientras hay alguien para verla. Es una sola entidad: el cuerpo entero sale de un camino y un numero (ver {@link Track}).
 * Su posicion de entidad no es la de la cabeza, sino la del trozo de cuerpo mas cercano a los jugadores: asi el juego la mantiene cargada y a la vista
 * aunque la cabeza este a doscientos bloques.
 */
public class GranVoragine extends Mob implements GeoEntity, IEntityAdditionalSpawnData {
    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(GranVoragine.class, EntityDataSerializers.BYTE), ACT = SynchedEntityData.defineId(GranVoragine.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> COUNT = SynchedEntityData.defineId(GranVoragine.class, EntityDataSerializers.INT);
    private static final int PARTS = 24;

    /** Lo que hace el cliente con ella cada tick (ruidos, polvo, temblor). En un servidor dedicado no hace nada. */
    public static Consumer<GranVoragine> feel = v -> {};

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    public final VoragineAnimation animation = new VoragineAnimation(this);
    private final VoraginePart[] parts = new VoraginePart[PARTS];
    /** Servidor: su ejemplar y su cabeza. */
    @Nullable
    Individual me;
    @Nullable
    Mind mind;
    private Track track = new Track();
    private int rings = 38, actTime, dying = -1;
    private double anchor = 20;
    private boolean out;
    private final Set<Integer> struck = new HashSet<>();

    public GranVoragine(EntityType<? extends GranVoragine> type, Level level) {
        super(type, level);
        for (int i = 0; i < PARTS; i++) parts[i] = new VoraginePart(this, i < 2);
        setId(ENTITY_COUNTER.getAndAdd(PARTS + 1) + 1);
        noPhysics = true;
        noCulling = true;
        setNoGravity(true);
        xpReward = 400;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1000).add(Attributes.ARMOR, 12).add(Attributes.ARMOR_TOUGHNESS, 6).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, 128);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(MOOD, (byte) 0);
        entityData.define(ACT, (byte) 0);
        entityData.define(COUNT, 0);
    }

    /** Le da cuerpo a un ejemplar. */
    void embody(Individual one) {
        me = one;
        one.body = this;
        track = one.track;
        rings = one.rings;
        setUUID(one.id);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(VoragineConfig.get(VoragineConfig.HEALTH));
        setHealth(one.health <= 0 ? getMaxHealth() : one.health);
        one.health = getHealth();
        mind = new Mind(this, one);
        entityData.set(MOOD, (byte) one.mood.ordinal());
        settle(true);
    }

    public Track track() { return track; }

    public int rings() { return rings; }

    public Mood getMood() { return Mood.values()[Mth.clamp(entityData.get(MOOD), 0, Mood.values().length - 1)]; }

    public Act getAct() { return Act.values()[Mth.clamp(entityData.get(ACT), 0, Act.values().length - 1)]; }

    public int getActCount() { return entityData.get(COUNT); }

    void play(Act act) {
        actTime = 0;
        entityData.set(ACT, (byte) act.ordinal());
        entityData.set(COUNT, getActCount() + 1);
    }

    /** Si algo de su cuerpo asoma de la tierra. */
    public boolean exposed() { return out; }

    public Vec3 head() { return track.point(track.head); }

    // ---------- Tick ----------

    @Override
    public void tick() {
        super.tick();
        if (track.empty()) {
            if (level() instanceof ServerLevel server && me == null) VoragineWorld.get(server).adopt(this);
            return;
        }
        if (level().isClientSide) {
            track.glide();
            settle(false);
            animation.tick();
            feel.accept(this);
            return;
        }
        if (me == null || mind == null) return;
        if (getAct() != Act.NONE && ++actTime >= getAct().length && getAct() != Act.DEATH) {
            entityData.set(ACT, (byte) 0);
        }
        if (isDeadOrDying()) fall();
        else if (!isNoAi()) mind.tick();
        if (getMood() != me.mood) entityData.set(MOOD, (byte) me.mood.ordinal());
        me.health = getHealth();
        settle(false);
        // Alzada se mueve mucho mas deprisa: entonces, cada tick
        if ((tickCount % 2 == 0 || mind.rearing() != null) && track.changed()) VoragineNet.step(this);
        shoulder();
    }

    /** Nada del movimiento normal de un mob: la lleva su camino. */
    @Override
    public void travel(Vec3 input) {}

    @Override
    public void aiStep() {}

    @Override
    public void move(MoverType type, Vec3 by) {}

    /** El cliente la coloca por su cuenta, con el camino. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps, boolean jump) {}

    /** Coloca las cajas y elige el trozo de cuerpo que hace de posicion. */
    void settle(boolean now) {
        double length = Anatomy.body(rings);
        out = false;
        for (int i = 0; i < PARTS; i++) {
            double behind = i == 0 ? -15 : i == 1 ? -4 : 6 + (i - 2) * (length - 12) / (PARTS - 3.0);
            float r = (float) (i < 2 ? Anatomy.HEAD_RADIUS * (i == 0 ? 0.8 : 1) : Anatomy.girth(behind, rings));
            Vec3 p = ahead(track.head - behind);
            boolean solid = Ground.cover(level(), p, r) < 0.5;
            out |= solid;
            parts[i].place(p, r * 1.75F, solid);
        }
        if (now || tickCount % 5 == 0) anchor = anchor(now);
        Vec3 at = track.point(track.head - anchor);
        // El cliente no dibuja lo que cae en un trozo de mundo enterrado que nunca ha tenido que mirar: alli cuenta como si estuviera por encima del cielo
        setPos(at.x, level().isClientSide ? level().getMaxBuildHeight() + 8 : at.y, at.z);
    }

    /** Un punto del eje; por delante de la articulacion sigue recto, que es donde esta la cabeza. */
    public Vec3 ahead(double s) { return s <= track.head ? track.point(s) : head().add(track.way(track.head).scale(s - track.head)); }

    /** El punto del cuerpo desde el que mejor la alcanzan todos los que andan cerca. */
    private double anchor(boolean now) {
        double best = anchor, least = 1e18, length = Anatomy.body(rings);
        for (double b = 0; b <= length; b += 10) {
            Vec3 p = track.point(track.head - b);
            double worst = 0;
            boolean any = false;
            for (Player q : level().players()) {
                double d = (q.getX() - p.x) * (q.getX() - p.x) + (q.getZ() - p.z) * (q.getZ() - p.z);
                if (me == null || me.near(q.getX(), q.getZ()) < VoragineWorld.LEAVE) {
                    worst = Math.max(worst, d);
                    any = true;
                }
            }
            if (any && worst < least * 0.97) {
                least = worst;
                best = b;
            }
        }
        // Se desliza por el cuerpo; solo salta cuando acaba de aparecer
        return now || Math.abs(best - anchor) > 60 ? best : anchor + Mth.clamp(best - anchor, -6, 6);
    }

    // ---------- Lo que hace a los demas ----------

    boolean harms(LivingEntity e) { return e.isAlive() && e != this && !(e instanceof GranVoragine) && !(e instanceof Player p && (p.isCreative() || p.isSpectator())) && !e.isInvulnerable(); }

    private static double axis(Vec3 a, Vec3 b, Vec3 p) {
        Vec3 d = b.subtract(a);
        double k = Mth.clamp(p.subtract(a).dot(d) / Math.max(1e-6, d.lengthSqr()), 0, 1);
        return a.add(d.scale(k)).distanceTo(p);
    }

    /** El cuerpo no es un decorado: aparta a quien tiene pegado. */
    private void shoulder() {
        if (!out || tickCount % 2 != 0) return;
        for (VoraginePart part : parts) {
            if (!part.solid) continue;
            double r = part.getBbWidth() / 1.75;
            Vec3 c = part.position().add(0, part.getBbHeight() / 2, 0);
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 1), e -> e != this && !(e instanceof Player) && e.isPushable())) push(e);
        }
    }

    /** Empuja a uno hacia fuera del cuerpo. En el cliente se usa para el propio jugador. */
    public boolean push(LivingEntity e) {
        Vec3 p = e.position().add(0, e.getBbHeight() * 0.5, 0);
        double best = 1e9, s = 0;
        for (double b = -Anatomy.SKULL + 3; b < Anatomy.body(rings); b += 4) {
            double d = ahead(track.head - b).distanceToSqr(p);
            if (d < best) {
                best = d;
                s = b;
            }
        }
        Vec3 c = ahead(track.head - s), way = p.subtract(c), along = track.way(track.head - s);
        way = way.subtract(along.scale(way.dot(along)));
        double gap = way.length(), r = Anatomy.girth(s, rings) + e.getBbWidth() * 0.5;
        if (gap > r || Math.sqrt(best) > r + 3) return false;
        Vec3 n = gap < 0.01 ? new Vec3(-along.z, 0.2, along.x).normalize() : way.scale(1 / gap);
        double k = Mth.clamp((r - gap) * 0.16, 0.05, 0.55);
        Vec3 v = e.getDeltaMovement();
        e.setDeltaMovement(v.x * 0.7 + n.x * k, Math.max(v.y, n.y > 0.35 ? n.y * k : v.y), v.z * 0.7 + n.z * k);
        e.hasImpulse = true;
        return true;
    }

    private void fling(LivingEntity e, Vec3 by) {
        double give = 1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) * 0.7;
        e.setDeltaMovement(e.getDeltaMovement().scale(0.4).add(by.scale(give)));
        e.hurtMarked = true;
        e.hasImpulse = true;
    }

    /** Emergencia colosal: la tierra revienta. Golpea y lanza a quien esta encima, y no rompe un solo bloque. */
    void erupt(Vec3 at, double force) {
        double reach = 9 + 9 * force;
        float most = (float) (VoragineConfig.get(VoragineConfig.EMERGE) * force);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach, 16, reach), this::harms)) {
            Vec3 d = new Vec3(e.getX() - at.x, 0, e.getZ() - at.z);
            double far = d.length();
            if (far > reach || e.getY() > at.y + 12) continue;
            double k = 1 - far / reach;
            if (most > 0.5F) e.hurt(damageSources().mobAttack(this), (float) (most * (0.35 + 0.65 * k)));
            fling(e, (far < 0.2 ? new Vec3(1, 0, 0) : d.scale(1 / far)).scale((0.5 + 0.9 * k) * (0.5 + 0.5 * force)).add(0, (0.35 + 0.75 * k) * (0.5 + 0.5 * force), 0));
        }
        if (level() instanceof ServerLevel server) {
            BlockState sand = server.getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - 1.5, at.z));
            if (sand.isAir()) sand = net.minecraft.world.level.block.Blocks.SAND.defaultBlockState();
            for (ServerPlayer p : server.players()) {
                server.sendParticles(p, new BlockParticleOption(ParticleTypes.BLOCK, sand), true, at.x, at.y + 1, at.z, (int) (260 * force), 7, 1.2, 7, 0.9);
                server.sendParticles(p, new BlockParticleOption(VoragineContent.DUST.get(), sand), true, at.x, at.y + 2, at.z, (int) (90 * force), 8, 2, 8, 0.35);
            }
        }
    }

    /** Las fauces se cierran: de la articulacion al morro. */
    void bite() {
        voice(VoragineContent.BITE.get(), 4);
        Vec3 a = head().add(track.way(track.head).scale(6)), b = ahead(track.head + Anatomy.SKULL);
        float damage = VoragineConfig.get(VoragineConfig.BITE).floatValue();
        boolean got = false;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(10), this::harms)) {
            double far = axis(a, b, e.position().add(0, e.getBbHeight() * 0.5, 0));
            if (far > 9) continue;
            if (e.hurt(damageSources().mobAttack(this), damage * (far < 5.5 ? 1 : 0.5F))) got = true;
            fling(e, e.position().subtract(b).multiply(1, 0, 1).normalize().scale(0.8).add(0, 0.45, 0));
        }
        int top = Ground.top(level(), b.x, b.z);
        if (top != Ground.NONE && b.y < top + 4) erupt(new Vec3(b.x, top, b.z), got ? 0.02 : 0.15);
    }

    void begin() { struck.clear(); }

    /** Barrido corporal: arrastra a quien pilla el cuello mientras recorre el suelo. */
    void sweep(Rearing r) {
        for (double b = -Anatomy.SKULL; b < r.ext - 14; b += 7) {
            Vec3 p = ahead(track.head - b), along = track.way(track.head - Math.max(0, b));
            double wide = Anatomy.girth(b, rings) + 2.5;
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(p, p).inflate(wide), this::harms)) {
                if (struck.contains(e.getId()) || e.position().add(0, 1, 0).distanceTo(p) > wide) continue;
                struck.add(e.getId());
                e.hurt(damageSources().mobAttack(this), VoragineConfig.get(VoragineConfig.SWEEP).floatValue());
                Vec3 out = e.position().subtract(p), push = out.subtract(along.scale(out.dot(along))).multiply(1, 0, 1).normalize();
                fling(e, push.scale(1.7).add(0, 0.6, 0));
            }
        }
    }

    void roar() {
        play(Act.ROAR);
        voice(VoragineContent.ROAR.get(), 7);
    }

    /** Los ruidos salen de la cabeza, o del suelo que tiene encima. 'loud' por 64 es hasta donde llegan. */
    void voice(SoundEvent sound, float loud) {
        Vec3 p = head();
        int top = Ground.top(level(), p.x, p.z);
        level().playSound(null, p.x, top == Ground.NONE ? p.y : Math.max(p.y, top - 2), p.z, sound, SoundSource.HOSTILE, loud, 0.92F + random.nextFloat() * 0.16F);
    }

    // ---------- Danio y muerte ----------

    boolean hurt(VoraginePart part, DamageSource source, float amount) {
        // Dentro de la boca no hay coraza; en el lomo, mucha
        boolean soft = part.head && (getAct() == Act.BITE || getAct() == Act.JAWS || getAct() == Act.ROAR || getAct() == Act.BREACH);
        return hurt(source, source.is(DamageTypeTags.BYPASSES_ARMOR) ? amount : amount * (soft ? 1.4F : part.head ? 1 : 0.65F));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL) || source.is(net.minecraft.world.damagesource.DamageTypes.CRAMMING) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)) return false;
        // Las explosiones alcanzan varias cajas a la vez: solo cuenta una por golpe (de eso se encarga la invulnerabilidad normal)
        boolean done = super.hurt(source, amount);
        if (done && mind != null && !isDeadOrDying()) {
            mind.wounded(source.getEntity() instanceof LivingEntity e ? e : null, amount);
            if (amount > 9 && getAct() == Act.NONE && mind.rearing() != null) play(Act.HURT);
        }
        return done;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (me == null || !(level() instanceof ServerLevel server)) return;
        me.mood = Mood.DYING;
        play(Act.DEATH);
        VoragineWorld.get(server).died(me, server);
    }

    /** Se desploma, queda tendida y la arena se la va tragando. */
    private void fall() {
        if (dying < 0) dying = 0;
        dying++;
        Rearing r = mind.rearing();
        if (r != null) {
            if (dying == 8) r.pose(Rearing.COIL, 0, 26);
            if (dying == 60) r.pose(r.settle(level(), Rearing.FLAT, 24), 24, 44);
            r.tick(r.out() ? 0 : 0.5, 0);
        } else if (dying < 110 && head().y > Ground.guess((ServerLevel) level(), head().x, head().z) + 2) me.motion.plunge(0.5);
        if (dying == 104) erupt(new Vec3(parts[0].getX(), Ground.guess((ServerLevel) level(), parts[0].getX(), parts[0].getZ()), parts[0].getZ()), 0.2);
        if (dying > 120) track.sink(0.16);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= 230 && !level().isClientSide && !isRemoved()) remove(RemovalReason.KILLED);
    }

    /** El botin queda sobre la arena, junto a la cabeza. */
    private Vec3 spoils() {
        Vec3 p = ahead(track.head + 8);
        int y = level() instanceof ServerLevel s ? Ground.guess(s, p.x, p.z) : Mth.floor(p.y);
        return new Vec3(p.x, Math.max(p.y, y) + 1, p.z);
    }

    @Nullable
    @Override
    public ItemEntity spawnAtLocation(ItemStack stack, float up) {
        if (stack.isEmpty() || level().isClientSide) return null;
        Vec3 p = spoils();
        ItemEntity item = new ItemEntity(level(), p.x, p.y, p.z, stack, random.nextGaussian() * 0.15, 0.35, random.nextGaussian() * 0.15);
        item.setDefaultPickUpDelay();
        item.setExtendedLifetime();
        if (captureDrops() != null) captureDrops().add(item);
        else level().addFreshEntity(item);
        return item;
    }

    @Override
    protected void dropExperience() {
        if (!(level() instanceof ServerLevel server) || wasExperienceConsumed() || lastHurtByPlayerTime <= 0 || !server.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT)) return;
        ExperienceOrb.award(server, spoils(), net.minecraftforge.event.ForgeEventFactory.getExperienceDrop(this, lastHurtByPlayer, getExperienceReward()));
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return VoragineContent.HURT.get(); }

    @Override
    protected SoundEvent getDeathSound() { return VoragineContent.DEATH.get(); }

    @Override
    protected void playHurtSound(DamageSource source) { if (random.nextInt(3) == 0) voice(VoragineContent.HURT.get(), 3); }

    @Override
    public void playAmbientSound() {}

    @Override
    protected float getSoundVolume() { return 5; }

    // ---------- Cosas de mob que no le tocan ----------

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    protected void doPush(Entity other) {}

    @Override
    protected void pushEntities() {}

    @Override
    public boolean isInWall() { return false; }

    @Override
    public boolean fireImmune() { return true; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public void checkDespawn() {}

    @Override
    public boolean canBeLeashed(Player player) { return false; }

    @Override
    public boolean canChangeDimensions() { return false; }

    @Override
    public boolean causeFallDamage(float distance, float factor, DamageSource source) { return false; }

    @Override
    public boolean isPushedByFluid() { return false; }

    @Override
    protected boolean updateInWaterStateAndDoFluidPushing() { return false; }

    @Override
    public boolean isSteppingCarefully() { return true; }

    @Override
    protected float getStandingEyeHeight(net.minecraft.world.entity.Pose pose, net.minecraft.world.entity.EntityDimensions size) { return 1; }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) { return true; }

    // ---------- Partes, red y disco ----------

    @Override
    public void setId(int id) {
        super.setId(id);
        // El constructor de la clase base tambien pasa por aqui, antes de que existan
        if (parts != null) for (int i = 0; i < parts.length; i++) if (parts[i] != null) parts[i].setId(id + i + 1);
    }

    @Override
    public boolean isMultipartEntity() { return true; }

    @Override
    public PartEntity<?>[] getParts() { return parts; }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }

    @Override
    public void writeSpawnData(FriendlyByteBuf b) {
        b.writeByte(rings);
        b.writeBoolean(!track.empty());
        if (!track.empty()) track.write(b, true);
    }

    @Override
    public void readSpawnData(FriendlyByteBuf b) {
        rings = b.readByte();
        if (b.readBoolean()) {
            track.read(b, true);
            settle(true);
        }
    }

    void read(FriendlyByteBuf b) { track.read(b, false); }

    /** La guarda el mundo entero (ver {@link VoragineWorld}), no el chunk en el que cae: si no, al recargar saldrian dos. */
    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (me != null) tag.put("ejemplar", me.save());
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { animation.register(controllers); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    public double getBoneResetTime() { return 7; }
}
