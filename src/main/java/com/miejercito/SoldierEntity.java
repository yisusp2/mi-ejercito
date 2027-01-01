package com.miejercito;

import com.miejercito.compat.CuriosCompat;
import com.miejercito.reino.Census;
import com.miejercito.reino.Person;
import com.miejercito.compat.SpellCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.common.ToolActions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import com.miejercito.reino.Genome;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

public class SoldierEntity extends PathfinderMob implements Identified {
    private static final EntityDataAccessor<Long> GENOME =
            SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> TRAITS =
            SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Byte> MOOD =
            SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<String> FULL_NAME =
            SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> RAIDER =
            SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable private UUID personId;
    @Nullable private UUID realmId;

    public static final int BACKPACK_SIZE = 9;

    private static final EntityDataAccessor<Integer> SQUAD =
            SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> KILLS =
            SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LEADER =
            SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.BOOLEAN);

    private int shieldReadyAt;
    private int potionReadyAt;
    private int casterCheckAt;
    private boolean caster;

    private final SimpleContainer backpack = new SimpleContainer(BACKPACK_SIZE);
    @Nullable private UUID ownerId;
    /** Guardia de un reino del mundo (su duenio es el reino). */
    private boolean nationGuard;
    @Nullable private CompoundTag origin;
    private Order order = Order.FREE;
    private CombatMode mode = CombatMode.DEFENSIVE;
    private BlockPos guardPos = BlockPos.ZERO;
    /** Objetivo marcado con el baston: ignora el limite de distancia. */
    @Nullable private LivingEntity forcedTarget;

    public SoldierEntity(EntityType<? extends SoldierEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomNameVisible(true);
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setDropChance(slot, 0.0F); // se sueltan a mano en dropEquipment
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.ATTACK_DAMAGE, 2.0D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new DoorGoal(this));
        // Por encima del combate a distancia: si no, un mago en posicion nunca llega a lanzar
        goalSelector.addGoal(1, new CastGoal(this));
        goalSelector.addGoal(2, new SoldierGoals.Ranged(this));
        goalSelector.addGoal(3, new SoldierGoals.Melee(this));
        goalSelector.addGoal(4, new SoldierGoals.FollowOwner(this));
        goalSelector.addGoal(5, new SoldierGoals.ReturnToPost(this));
        goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 1.0D));
        goalSelector.addGoal(6, new NpcGoals.HomeAtNight(this, () -> order == Order.FREE && !nationGuard));
        goalSelector.addGoal(6, new NpcGoals.Chat(this, () -> order == Order.FREE));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.7D) {
            @Override
            public boolean canUse() {
                return order == Order.FREE && getTarget() == null && super.canUse();
            }
        });
        goalSelector.addGoal(6, new SoldierGoals.Roam(this));
        goalSelector.addGoal(2, new SoldierGoals.Orders(this));
        goalSelector.addGoal(4, new SoldierGoals.Chase(this));
        targetSelector.addGoal(1, new SoldierGoals.Alarm(this));
        goalSelector.addGoal(7, new SoldierGoals.Patrol(this));
        goalSelector.addGoal(7, new SoldierGoals.Watch(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));

        // Los invasores atacan a jugadores, ciudadanos y soldados de otros bandos
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                e -> e instanceof Player || e instanceof CitizenEntity
                        || (e instanceof SoldierEntity s && !s.isRaider())) {
            @Override
            public boolean canUse() {
                return isRaider() && super.canUse();
            }
        });
        // Y cualquier soldado no pasivo defiende frente a invasores
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, SoldierEntity.class, 10, true, false,
                e -> e instanceof SoldierEntity s && s.isRaider()) {
            @Override
            public boolean canUse() {
                return !isRaider() && mode != CombatMode.PASSIVE && !hasForcedTarget() && super.canUse();
            }
        });
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                e -> Diplomacy.hostile(this, e)) {
            @Override
            public boolean canUse() {
                return mode != CombatMode.PASSIVE && !hasForcedTarget() && super.canUse();
            }
        });
        // Desde la muralla se ve mucho mas abajo de lo normal
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                e -> e instanceof Enemy && !(e instanceof NeutralMob neutral && !neutral.isAngry())
                        || Diplomacy.hostile(this, e)) {
            @Override
            public boolean canUse() {
                return sentry && super.canUse();
            }

            @Override
            protected net.minecraft.world.phys.AABB getTargetSearchArea(double distance) {
                return getBoundingBox().inflate(distance, 16.0D, distance);
            }
        });
        targetSelector.addGoal(1, new SoldierGoals.DefendOwner(this));
        targetSelector.addGoal(2, new SoldierGoals.AssistOwner(this));
        targetSelector.addGoal(3, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                return mode != CombatMode.PASSIVE && !hasForcedTarget() && super.canUse();
            }
        });
        targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                e -> e instanceof Enemy && !(e instanceof NeutralMob neutral && !neutral.isAngry())) {
            @Override
            public boolean canUse() {
                return !isRaider() && mode != CombatMode.PASSIVE && !hasForcedTarget() && super.canUse();
            }
        });
    }

    // ---------- Duenio y ordenes ----------

    // ---------- Identidad y bandos ----------

    @Nullable
    public UUID getPersonId() { return personId; }

    /** La caja de colision sigue a la genetica. */
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        Genome genome = genome();
        return genes() == 0L ? super.getDimensions(pose)
                : super.getDimensions(pose).scale(Math.min(1.0F, genome.widthScale()),
                        Math.min(1.0F, genome.heightScale()));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (GENOME.equals(key) || TRAITS.equals(key)) refreshDimensions();
    }

    @Override
    public long genes() { return entityData.get(GENOME); }

    @Override
    public long traits() { return entityData.get(TRAITS); }

    @Override
    public int mood() { return entityData.get(MOOD); }

    void mood(com.miejercito.reino.Mood mood) { entityData.set(MOOD, (byte) mood.ordinal()); }

    @Override
    public String outfit() {
        if (isRaider()) return "enemigo";
        return getSquad() == Squad.NONE ? "recluta" : getSquad().key;
    }

    public boolean isRaider() { return entityData.get(RAIDER); }

    public boolean isOwnedBy(UUID id) { return id.equals(ownerId); }

    /** Soldado de un reino enemigo: avanza hacia la capital y ataca. */
    public void makeRaider(UUID foreignRealm, BlockPos target) {
        ownerId = foreignRealm;
        entityData.set(RAIDER, true);
        mode = CombatMode.AGGRESSIVE;
        order = Order.GUARD;
        guardPos = target.immutable();
    }

    /** El reino del mundo al que sirve, o null si es de un jugador o un asaltante. */
    @Nullable
    UUID nation() { return nationGuard ? ownerId : null; }

    boolean isSentry() { return sentry; }

    /** Centinela sin ordenes de un jugador: recorre su tramo de muralla. */
    boolean walksBeat() { return sentry && nationGuard && order == Order.STAY; }

    float watchYaw() { return watchYaw; }

    /** Guardia de ciudad sin ordenes de un jugador: puede pasear. */
    boolean patrols() { return nationGuard && order == Order.FREE; }

    @Nullable
    UUID owner() { return ownerId; }

    /** Arquero de muralla: no se mueve de su puesto y vigila hacia fuera. */
    private boolean sentry;
    private float watchYaw;

    /** Guardia generado con una ciudad: patrulla alrededor de su puesto. */
    void enlist(CompoundTag data) {
        origin = data;
        ownerId = data.getUUID("Nation");
        nationGuard = true;
        free(BlockPos.of(data.getLong("Home")));
    }

    /** Le da arco y lo deja de centinela mirando hacia ese giro. */
    void post(float yaw) {
        sentry = true;
        watchYaw = yaw;
        entityData.set(SQUAD, Squad.ARCHERS.ordinal());
        ItemStack bow = new ItemStack(Items.BOW);
        bow.enchant(Enchantments.INFINITY_ARROWS, 1);
        setItemSlot(EquipmentSlot.MAINHAND, bow);
        backpack.setItem(0, new ItemStack(Items.ARROW, 1));
        order = Order.STAY;
        setYRot(yaw);
        setYHeadRot(yaw);
        yBodyRot = yaw;
    }

    /** Crea la ficha del censo la primera vez y la mantiene al dia. */
    private void updateIdentity() {
        Census census = Census.get(level().getServer());
        realmId = isRaider() || nationGuard ? ownerId : null;
        Person person = census.find(personId);
        if (person == null) {
            person = census.newcomer(realmId, Census.today(level().getServer()));
            personId = person.id;
        }
        if (!java.util.Objects.equals(person.realm, realmId) && (realmId != null || person.realm != null)) {
            person.realm = realmId;
            census.setDirty();
        }
        String title = person.title.label(person.genome.female());
        entityData.set(TRAITS, person.genome.packTraits());
        entityData.set(GENOME, person.genome.pack());
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(2.0D + getRank().ordinal() + strength());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(
                0.3D * (0.9D + person.genome.size() * 0.2D) / (0.9D + person.genome.width() * 0.2D));
        entityData.set(FULL_NAME, (title.isEmpty() ? "" : title + " ") + person.fullName());
    }

    public void setOwner(Player player) { ownerId = player.getUUID(); }

    public boolean isOwnedBy(Player player) { return player.getUUID().equals(ownerId); }

    @Nullable
    public Player getOwnerPlayer() {
        return ownerId == null ? null : level().getPlayerByUUID(ownerId);
    }

    public Order getOrder() { return order; }

    public CombatMode getCombatMode() { return mode; }

    public BlockPos getGuardPos() { return guardPos; }

    public void follow() {
        order = Order.FOLLOW;
        stopFighting();
    }

    public void stay() {
        order = Order.STAY;
        stopFighting();
    }

    /** Vida propia alrededor de su casa: pasea, charla y duerme cerca. */
    public void free(BlockPos home) {
        order = Order.FREE;
        guardPos = home.immutable();
        stopFighting();
    }

    public void guard(BlockPos pos) {
        order = Order.GUARD;
        guardPos = pos.immutable();
        stopFighting();
    }

    public void setCombatMode(CombatMode newMode) {
        mode = newMode;
        if (mode == CombatMode.PASSIVE) stopFighting();
    }

    public void attack(LivingEntity target) {
        if (!canAttack(target)) return;
        if (order == Order.STAY) {
            order = Order.GUARD;
            guardPos = blockPosition();
        }
        forcedTarget = target;
        setTarget(target);
    }

    public boolean hasForcedTarget() {
        return forcedTarget != null && forcedTarget.isAlive();
    }

    private void stopFighting() {
        forcedTarget = null;
        setTarget(null);
        setLastHurtByMob(null);
        getNavigation().stop();
    }

    // ---------- Rangos, escuadrones y mando ----------

    /** Entre companeros no se estorban el paso. */
    @Override
    public void push(Entity other) {
        if (other instanceof Identified && (!getNavigation().isDone()
                || other instanceof Mob mob && !mob.getNavigation().isDone())) return;
        super.push(other);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SQUAD, 0);
        entityData.define(KILLS, 0);
        entityData.define(LEADER, false);
        entityData.define(GENOME, 0L);
        entityData.define(TRAITS, 0L);
        entityData.define(MOOD, (byte) 0);
        entityData.define(FULL_NAME, "");
        entityData.define(RAIDER, false);
    }

    public Squad getSquad() { return Squad.byId(entityData.get(SQUAD)); }

    public int getKills() { return entityData.get(KILLS); }

    public Rank getRank() { return Rank.of(getKills()); }

    public boolean isLeader() { return entityData.get(LEADER); }

    public boolean canLead() {
        return getSquad() != Squad.NONE && getRank().ordinal() >= Rank.CORPORAL.ordinal();
    }

    public void cycleSquad() {
        entityData.set(SQUAD, Squad.byId(getSquad().ordinal() + 1).ordinal());
        entityData.set(LEADER, false);
        applySquadBonus();
        if (getSquad() != Squad.CAVALRY && getVehicle() instanceof AbstractHorse) stopRiding();
    }

    /** La infanteria aguanta mas: armadura extra y menos retroceso. */
    private void applySquadBonus() {
        boolean infantry = getSquad() == Squad.INFANTRY;
        getAttribute(Attributes.ARMOR).setBaseValue(infantry ? 4.0D : 0.0D);
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(infantry ? 0.5D : 0.0D);
    }

    /** La caballeria se sube a los caballos ensillados que haya domado su duenio. */
    private void mountUp() {
        if (getSquad() != Squad.CAVALRY || isPassenger() || order == Order.STAY || getTarget() != null) return;
        level().getEntitiesOfClass(AbstractHorse.class, getBoundingBox().inflate(16.0D),
                        h -> h.isAlive() && h.isSaddled() && !h.isVehicle() && ownerId != null
                                && ownerId.equals(h.getOwnerUUID()))
                .stream().findFirst().ifPresent(horse -> {
                    if (distanceToSqr(horse) < 6.0D) startRiding(horse);
                    else getNavigation().moveTo(horse, 1.2D);
                });
    }

    // ---------- Magia ----------

    /** Hechizos de las manos, la mochila y las ranuras Curios. */
    public List<SpellCompat.Spell> knownSpells() {
        List<SpellCompat.Spell> spells = new ArrayList<>();
        if (!SpellCompat.loaded()) return spells;
        spells.addAll(SpellCompat.read(getMainHandItem()));
        spells.addAll(SpellCompat.read(getOffhandItem()));
        for (int i = 0; i < backpack.getContainerSize(); i++) spells.addAll(SpellCompat.read(backpack.getItem(i)));
        for (IItemHandlerModifiable handler : CuriosCompat.slots(this).values()) {
            for (int i = 0; i < handler.getSlots(); i++) spells.addAll(SpellCompat.read(handler.getStackInSlot(i)));
        }
        return spells;
    }

    @Nullable
    public LivingEntity findWoundedFriend(double radius) {
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius),
                        e -> (e == this || isFriend(e)) && e.isAlive() && e.getHealth() < e.getMaxHealth() * 0.6F)
                .stream().findFirst().orElse(null);
    }

    public void toggleLeader() {
        if (isLeader()) {
            entityData.set(LEADER, false);
        } else if (canLead()) {
            squadMates(96.0D).forEach(s -> s.entityData.set(LEADER, false)); // solo un lider
            entityData.set(LEADER, true);
        }
    }

    private List<SoldierEntity> squadMates(double radius) {
        return level().getEntitiesOfClass(SoldierEntity.class, getBoundingBox().inflate(radius),
                s -> s != this && s.isAlive() && s.getSquad() == getSquad()
                        && ownerId != null && ownerId.equals(s.ownerId));
    }

    /** Los enanos pegan mas fuerte. */
    private double strength() {
        return genome().race() == com.miejercito.reino.Race.DWARF ? 3.0D : 0.0D;
    }

    public void addKill() {
        Rank before = getRank();
        entityData.set(KILLS, getKills() + 1);
        Rank now = getRank();
        if (now == before) return;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(30.0D + 4.0D * now.ordinal());
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(2.0D + now.ordinal() + strength());
        heal(getMaxHealth());
        playSound(SoundEvents.PLAYER_LEVELUP, 0.8F, 1.0F);
        Player owner = getOwnerPlayer();
        if (owner != null) {
            owner.sendSystemMessage(Component.translatable("msg.miejercito.ascenso",
                    Component.translatable("rango.miejercito." + now.key)));
        }
    }

    @Override
    public Component getName() {
        String own = entityData.get(FULL_NAME);
        Component base = hasCustomName() ? getCustomName()
                : own.isEmpty() ? getType().getDescription() : Component.literal(own);
        MutableComponent name = Component.literal(isLeader() ? "\u2605 " : "")
                .append(Component.translatable("rango.miejercito." + getRank().key))
                .append(" ").append(base);
        return name.withStyle(getSquad().color);
    }

    /** El lider protege a su escuadron y le marca objetivo. */
    private void lead() {
        List<SoldierEntity> mates = squadMates(16.0D);
        addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, false));
        LivingEntity target = getTarget();
        for (SoldierEntity mate : mates) {
            mate.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, false));
            if (target != null && mate.getTarget() == null && mate.mode != CombatMode.PASSIVE
                    && mate.canAttack(target)) {
                mate.setTarget(target);
            }
        }
    }

    // ---------- Escudo ----------

    @Nullable
    private InteractionHand shieldHand() {
        if (getOffhandItem().canPerformAction(ToolActions.SHIELD_BLOCK)) return InteractionHand.OFF_HAND;
        if (getMainHandItem().canPerformAction(ToolActions.SHIELD_BLOCK)) return InteractionHand.MAIN_HAND;
        return null;
    }

    private void updateShield() {
        InteractionHand hand = shieldHand();
        LivingEntity target = getTarget();
        boolean raise = hand != null && target != null && tickCount >= shieldReadyAt
                && distanceToSqr(target) < 12 * 12;
        if (raise && !isUsingItem()) {
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            startUsingItem(hand);
        } else if (!raise && isUsingItem()) {
            stopUsingItem();
        }
    }

    private void lowerShield(int ticks) {
        stopUsingItem();
        shieldReadyAt = tickCount + ticks;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        lowerShield(10);
        return super.doHurtTarget(target);
    }

    // ---------- Pociones ----------

    private static boolean isHarmful(List<MobEffectInstance> effects) {
        return effects.stream().anyMatch(e -> e.getEffect().getCategory() == MobEffectCategory.HARMFUL);
    }

    private static boolean heals(List<MobEffectInstance> effects) {
        return effects.stream().anyMatch(e -> e.getEffect() == MobEffects.HEAL);
    }

    /** Busca en la mochila y la mano secundaria. Como mucho una pocion cada pocos segundos. */
    private void usePotions() {
        if (tickCount < potionReadyAt) return;
        for (int i = -1; i < backpack.getContainerSize(); i++) {
            ItemStack stack = i < 0 ? getOffhandItem() : backpack.getItem(i);
            if (!(stack.getItem() instanceof PotionItem)) continue;
            List<MobEffectInstance> effects = PotionUtils.getMobEffects(stack);
            if (effects.isEmpty()) continue;
            boolean used = stack.getItem() instanceof ThrowablePotionItem
                    ? tryThrow(stack, effects) : tryDrink(stack, effects);
            if (used) {
                backpack.setChanged();
                potionReadyAt = tickCount + 100;
                return;
            }
        }
    }

    private boolean tryDrink(ItemStack stack, List<MobEffectInstance> effects) {
        if (isHarmful(effects)) return false;
        boolean needed = heals(effects)
                ? getHealth() < getMaxHealth() * 0.6F
                : getTarget() != null && effects.stream().anyMatch(e -> !hasEffect(e.getEffect()));
        if (!needed) return false;
        for (MobEffectInstance effect : effects) {
            MobEffect type = effect.getEffect();
            if (type.isInstantenous()) {
                type.applyInstantenousEffect(this, this, this, effect.getAmplifier(), 1.0D);
            } else {
                addEffect(new MobEffectInstance(effect));
            }
        }
        playSound(SoundEvents.GENERIC_DRINK, 1.0F, 1.0F);
        stack.shrink(1);
        ItemStack rest = backpack.addItem(new ItemStack(Items.GLASS_BOTTLE));
        if (!rest.isEmpty()) spawnAtLocation(rest);
        return true;
    }

    private boolean tryThrow(ItemStack stack, List<MobEffectInstance> effects) {
        LivingEntity aim = null;
        if (isHarmful(effects)) {
            LivingEntity target = getTarget();
            // Solo si no hay aliados cerca del objetivo
            if (target != null && distanceToSqr(target) > 16.0D && distanceToSqr(target) < 100.0D
                    && hasLineOfSight(target)
                    && level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(4.5D),
                            this::isFriend).isEmpty()) {
                aim = target;
            }
        } else {
            aim = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(8.0D),
                            e -> (e == this || isFriend(e)) && e.isAlive()
                                    && (heals(effects) ? e.getHealth() < e.getMaxHealth() * 0.5F
                                    : getTarget() != null && effects.stream().anyMatch(x -> !e.hasEffect(x.getEffect()))))
                    .stream().findFirst().orElse(null);
        }
        if (aim == null) return false;
        ThrownPotion potion = new ThrownPotion(level(), this);
        potion.setItem(stack.copyWithCount(1));
        double dx = aim.getX() - getX();
        double dy = aim.getY() - potion.getY();
        double dz = aim.getZ() - getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1.0D) {
            potion.shoot(0.0D, -1.0D, 0.0D, 0.5F, 0.0F); // a sus pies
        } else {
            potion.shoot(dx, dy + flat * 0.3D, dz, 0.75F, 4.0F);
        }
        swing(InteractionHand.MAIN_HAND);
        playSound(SoundEvents.SPLASH_POTION_THROW, 1.0F, 1.0F);
        level().addFreshEntity(potion);
        stack.shrink(1);
        return true;
    }

    // ---------- Fuego amigo ----------

    /** Quien ha invocado a esa criatura, si es un invocado de Iron's Spells o una mascota. */
    @Nullable
    private static Entity master(Entity other) {
        if (other instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwner() != null) return pet.getOwner();
        if (!SpellCompat.loaded()) return null;
        for (Class<?> type : other.getClass().getInterfaces()) {
            if (!type.getName().endsWith("IMagicSummon")) continue;
            try {
                return type.getMethod("getSummoner").invoke(other) instanceof Entity summoner ? summoner : null;
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }
        return null;
    }

    private boolean isFriend(Entity other) {
        // Las invocaciones son del bando de quien las llama
        Entity master = master(other);
        if (master != null && master != this && master != other && isFriend(master)) return true;
        if (master == this) return true;
        if (ownerId == null) return false;
        if (other.getUUID().equals(ownerId)) return true;
        if (other instanceof CitizenEntity citizen && realmId != null && realmId.equals(citizen.getRealmId())) return true;
        if (other instanceof AbstractHorse horse && ownerId.equals(horse.getOwnerUUID())) return true;
        return other instanceof SoldierEntity soldier && ownerId.equals(soldier.ownerId);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return isFriend(other) || super.isAlliedTo(other);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !isFriend(target) && super.canAttack(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (attacker != null && isFriend(attacker)) return false;
        // Un golpe suyo delata donde esta
        if (attacker instanceof Player player && besieges(player)) WarPlan.report(this, player);
        return super.hurt(source, amount);
    }

    // ---------- Comportamiento ----------

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;

        if (origin != null) {
            personId = Population.register(level().getServer(), origin).id;
            origin = null;
        }
        // Los guardias de partidas anteriores estaban clavados en su sitio
        if (nationGuard && !sentry && order == Order.GUARD) order = Order.FREE;
        if (forcedTarget != null && !forcedTarget.isAlive()) forcedTarget = null;
        if (personId == null || genes() == 0L || tickCount % 100 == 0) updateIdentity();
        if (personId != null && tickCount % 20 == getId() % 20) Soul.pulse(this, personId);
        if (order == Order.FREE && guardPos.equals(BlockPos.ZERO)) guardPos = blockPosition();
        // En plena pelea no hay limite de zona: si no, dejan de perseguir a pocos pasos de su puesto
        if (order == Order.FREE && getTarget() == null && alert == null) {
            restrictTo(guardPos, nationGuard ? 40 : 20);
        } else if (hasRestriction()) {
            restrictTo(BlockPos.ZERO, -1); // sin limite
        }

        LivingEntity target = getTarget();
        if (target != null && (!target.isAlive() || isFriend(target) || tooFar(target))) {
            setTarget(null);
            target = null;
        }
        updateShield();
        if (tickCount % 10 == 0) usePotions();
        if (tickCount % 20 == 0) mountUp();
        if (isLeader() && tickCount % 40 == 0) lead();

        // Quieto: no persigue, pero golpea a lo que tenga al alcance
        if (order == Order.STAY && target != null && !isRanged() && tickCount % 20 == 0
                && distanceToSqr(target) < 6.0D) {
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            swing(InteractionHand.MAIN_HAND);
            doHurtTarget(target);
        }
        if (tickCount % 60 == 0 && getHealth() < getMaxHealth()) eat();
    }

    /** El invasor al que busca o persigue la guardia, y el puesto de tiro que ha elegido. */
    @Nullable UUID alert;
    @Nullable BlockPos perch;

    /** Si lo tiene a la vista: hace falta linea de vision y que no este demasiado lejos. */
    boolean spots(LivingEntity other) {
        double range = walksBeat() || getSquad() == Squad.ARCHERS ? 64.0D : 48.0D;
        if (other.isInvisible()) range = 4.0D;
        return distanceToSqr(other) < range * range && getSensing().hasLineOfSight(other);
    }

    /** Centinela que sigue arriba, en su adarve. */
    boolean onWall() {
        return walksBeat() && getY() >= guardPos.getY() - 1;
    }

    /** Lo pone al servicio de un reino sin ficha del censo (para las pruebas del servidor). */
    void serve(UUID nation, BlockPos home) {
        ownerId = nation;
        nationGuard = true;
        free(home);
    }

    /** El centro y el radio de la ciudad que guarda. */
    @Nullable private BlockPos city;
    private int cityRadius;
    /** Hasta donde se persigue mas alla de las murallas. */
    private static final int LEASH = 40;

    /** Si es un jugador en guerra con su reino y esta en la ciudad o en sus alrededores. */
    boolean besieges(@Nullable Player player) {
        if (player == null || !nationGuard || !(level() instanceof ServerLevel server) || player.level() != level()
                || !player.isAlive() || player.isSpectator() || !canAttack(player)
                || Embassy.get(server.getServer()).stance(player.getUUID(), ownerId) != Embassy.Stance.WAR) return false;
        if (city == null) {
            city = guardPos;
            cityRadius = 48;
            NationData.Nation nation = NationData.get(server.getServer()).byId(ownerId);
            if (nation != null) {
                nation.cities.values().stream()
                        .min(java.util.Comparator.comparingDouble(c -> c.center.distSqr(guardPos)))
                        .ifPresent(c -> {
                            city = c.center;
                            cityRadius = com.miejercito.mundo.CityPlan.Size.values()[c.size].radius;
                        });
            }
        }
        double dx = player.getX() - city.getX(), dz = player.getZ() - city.getZ();
        double reach = cityRadius + LEASH;
        return dx * dx + dz * dz < reach * reach;
    }

    /** Persiguiendo a un invasor buscan caminos mucho mas largos. */
    void hunt(boolean hunting) {
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(hunting ? 72.0D : sightRange());
        this.hunting = hunting;
    }

    private boolean hunting;

    /** Los arqueros ven venir de lejos. */
    private double sightRange() {
        return walksBeat() || getSquad() == Squad.ARCHERS ? 56.0D : 32.0D;
    }

    @Nullable
    BlockPos city() { return city; }

    int cityRadius() { return cityRadius; }

    /** Tras un invasor saltan desde el adarve sin pensarlo... */
    @Override
    public int getMaxFallDistance() {
        return hunting ? 12 : super.getMaxFallDistance();
    }

    /** ...y caen de pie. */
    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return !(hunting && distance <= 14.0F) && super.causeFallDamage(distance, multiplier, source);
    }

    private boolean tooFar(LivingEntity target) {
        if (target == forcedTarget || isRaider()) return false;
        if (nationGuard && target instanceof Player player && besieges(player)) return false;
        if (order == Order.GUARD || order == Order.FREE) {
            return target.distanceToSqr(guardPos.getX(), guardPos.getY(), guardPos.getZ()) > 24 * 24;
        }
        Player owner = getOwnerPlayer();
        return order == Order.FOLLOW && owner != null && target.distanceToSqr(owner) > 32 * 32;
    }

    private void eat() {
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.getItem(i);
            if (stack.isEmpty() || !stack.isEdible()) continue;
            FoodProperties food = stack.getFoodProperties(this);
            if (food == null) continue;
            heal(food.getNutrition());
            playSound(SoundEvents.GENERIC_EAT, 1.0F, 1.0F);
            stack.shrink(1);
            backpack.setChanged();
            return;
        }
    }

    // ---------- Arco y ballesta ----------

    public ItemStack findAmmo() {
        return findInPack(stack -> stack.getItem() instanceof ArrowItem);
    }

    private ItemStack findInPack(Predicate<ItemStack> wanted) {
        if (wanted.test(getOffhandItem())) return getOffhandItem();
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.getItem(i);
            if (wanted.test(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private ItemStack findCannonball() {
        return findInPack(stack -> stack.is(MiEjercito.CANNONBALL.get()));
    }

    /** Artilleria en la mano, con balas, y solo si es artillero. */
    @Nullable
    private ArtilleryItem artillery() {
        return getSquad() == Squad.ARTILLERY && getMainHandItem().getItem() instanceof ArtilleryItem gun
                && !findCannonball().isEmpty() ? gun : null;
    }

    /** Arco siempre a distancia; artilleria y tridente solo si el objetivo esta lejos. */
    public boolean isRanged() {
        if (getMainHandItem().getItem() instanceof ProjectileWeaponItem && !findAmmo().isEmpty()) return true;
        LivingEntity target = getTarget();
        if (target == null) return false;
        ArtilleryItem gun = artillery();
        if (gun != null) return distanceToSqr(target) > gun.minRange * gun.minRange;
        return getMainHandItem().getItem() instanceof TridentItem && distanceToSqr(target) > 16.0D;
    }

    /** Quien pelea con magia mantiene la distancia: los magos, o cualquiera con un pergamino en la mano. */
    public boolean isCaster() {
        if (!SpellCompat.loaded()) return false;
        // Revisar el inventario solo una vez por segundo
        if (tickCount >= casterCheckAt) {
            casterCheckAt = tickCount + 20;
            boolean armed = !getMainHandItem().isEmpty() && SpellCompat.read(getMainHandItem()).isEmpty();
            // Un guerrero con un pergamino en la mochila lo lanza, pero sigue peleando con su arma
            caster = (getSquad() == Squad.MAGES || !armed) && !knownSpells().isEmpty();
        }
        return caster;
    }

    public double attackRange() {
        ArtilleryItem gun = artillery();
        if (gun != null) return gun.maxRange;
        return walksBeat() || getSquad() == Squad.ARCHERS ? 64.0D : 15.0D;
    }

    public int reloadTime() {
        ArtilleryItem gun = artillery();
        if (gun != null) return gun.reload;
        return getSquad() == Squad.ARCHERS ? 22 : 30;
    }

    /** El mortero dispara por encima de los muros. */
    public boolean needsLineOfSight() {
        ArtilleryItem gun = artillery();
        return gun == null || !gun.arcing;
    }

    private void shootArtillery(ArtilleryItem gun, LivingEntity target) {
        // No disparar si la explosion alcanzaria a los nuestros
        if (!level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(4.0D),
                this::isFriend).isEmpty()) return;
        ItemStack ball = findCannonball();
        Vec3 aim = gun.arcing ? target.position() : target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        gun.fire(level(), this, aim);
        swing(InteractionHand.MAIN_HAND);
        ball.shrink(1);
        backpack.setChanged();
    }

    /** Dispara flechas o lanza el tridente (la artilleria va aparte). */
    boolean usesArrows() {
        return artillery() == null && isRanged();
    }

    private double arrowSpeed() {
        if (getMainHandItem().getItem() instanceof TridentItem) return 1.8D;
        return getSquad() == Squad.ARCHERS ? 2.5D : 2.0D;
    }

    /** Hacia donde disparar desde ahi; null si el tiro no esta limpio. */
    @Nullable
    Vec3 aim(LivingEntity target, Vec3 eye, Vec3 motion) {
        return Ballistics.aim(level(), this, eye.subtract(0.0D, 0.1D, 0.0D), target, motion, arrowSpeed());
    }

    /** Devuelve false si no habia tiro limpio y no se ha disparado. */
    public boolean shoot(LivingEntity target, Vec3 motion) {
        ArtilleryItem gun = artillery();
        if (gun != null) {
            lowerShield(15);
            shootArtillery(gun, target);
            return true;
        }
        Vec3 way = aim(target, getEyePosition(), motion);
        if (way == null) return false;
        lowerShield(15);
        AbstractArrow projectile;
        ItemStack ammo = ItemStack.EMPTY;
        if (getMainHandItem().getItem() instanceof TridentItem) {
            // Se lanza una copia: el soldado nunca pierde su tridente
            ItemStack copy = getMainHandItem().copy();
            Map<Enchantment, Integer> enchantments = EnchantmentHelper.getEnchantments(copy);
            enchantments.remove(Enchantments.LOYALTY);
            EnchantmentHelper.setEnchantments(enchantments, copy);
            projectile = new ThrownTrident(level(), this, copy);
            playSound(SoundEvents.DROWNED_SHOOT, 1.0F, 1.0F);
            swing(InteractionHand.MAIN_HAND);
        } else {
            ammo = findAmmo();
            if (ammo.isEmpty()) return false;
            projectile = ProjectileUtil.getMobArrow(this, ammo, 1.0F);
            playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F);
        }
        // Los veteranos afinan mas
        float spread = Math.max(0.3F, 1.4F - 0.3F * getRank().ordinal());
        projectile.shoot(way.x, way.y, way.z, (float) arrowSpeed(), spread);
        level().addFreshEntity(projectile);
        if (!ammo.isEmpty()
                && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.INFINITY_ARROWS, getMainHandItem()) == 0) {
            ammo.shrink(1);
            backpack.setChanged();
        }
        return true;
    }

    // ---------- Inventario y guardado ----------

    public SimpleContainer getBackpack() { return backpack; }

    void openInventory(ServerPlayer player) {
        getNavigation().stop();
        NetworkHooks.openScreen(player,
                new SimpleMenuProvider((id, inv, p) -> new SoldierMenu(id, inv, this), getDisplayName()),
                buf -> SoldierMenu.writeNetwork(buf, this));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.getItemInHand(hand).getItem() instanceof BatonItem) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            if (!isOwnedBy(player)) {
                player.displayClientMessage(Component.translatable("msg.miejercito.no_es_tuyo"), true);
                return InteractionResult.CONSUME;
            }
            openInventory(serverPlayer);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected void dropEquipment() {
        super.dropEquipment();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = getItemBySlot(slot);
            // La guardia de las ciudades casi nunca deja su equipo
            if (!stack.isEmpty() && !EnchantmentHelper.hasVanishingCurse(stack)
                    && (!nationGuard || random.nextInt(12) == 0)) spawnAtLocation(stack);
            setItemSlot(slot, ItemStack.EMPTY);
        }
        for (ItemStack stack : backpack.removeAllItems()) {
            spawnAtLocation(stack);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerId != null) tag.putUUID("Owner", ownerId);
        tag.putString("Order", order.name());
        tag.putInt("Squad", getSquad().ordinal());
        tag.putInt("Kills", getKills());
        tag.putBoolean("Leader", isLeader());
        tag.putBoolean("Raider", isRaider());
        if (personId != null) tag.putUUID("Person", personId);
        if (realmId != null) tag.putUUID("Realm", realmId);
        tag.putLong("Genes", entityData.get(GENOME));
        tag.putLong("Traits", entityData.get(TRAITS));
        tag.putString("FullName", entityData.get(FULL_NAME));
        tag.putString("Mode", mode.name());
        tag.put("GuardPos", NbtUtils.writeBlockPos(guardPos));
        // Se guarda la posicion de cada hueco para que la mochila no se reordene
        ListTag items = new ListTag();
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.getItem(i);
            if (stack.isEmpty()) continue;
            CompoundTag entry = stack.save(new CompoundTag());
            entry.putByte("Slot", (byte) i);
            items.add(entry);
        }
        tag.put("Backpack", items);
        tag.putBoolean("NationGuard", nationGuard);
        tag.putBoolean("Sentry", sentry);
        tag.putFloat("WatchYaw", watchYaw);
        if (origin != null) tag.put("Origin", origin);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) ownerId = tag.getUUID("Owner");
        nationGuard = tag.getBoolean("NationGuard");
        sentry = tag.getBoolean("Sentry");
        watchYaw = tag.getFloat("WatchYaw");
        if (tag.contains("Origin")) origin = tag.getCompound("Origin");
        entityData.set(SQUAD, tag.getInt("Squad"));
        entityData.set(KILLS, tag.getInt("Kills"));
        entityData.set(LEADER, tag.getBoolean("Leader"));
        entityData.set(RAIDER, tag.getBoolean("Raider"));
        if (tag.hasUUID("Person")) personId = tag.getUUID("Person");
        if (tag.hasUUID("Realm")) realmId = tag.getUUID("Realm");
        entityData.set(TRAITS, tag.getLong("Traits"));
        entityData.set(GENOME, tag.getLong("Genes"));
        entityData.set(FULL_NAME, tag.getString("FullName"));
        setCustomNameVisible(true);
        if (tag.contains("Order")) order = Order.valueOf(tag.getString("Order"));
        if (tag.contains("Mode")) mode = CombatMode.valueOf(tag.getString("Mode"));
        guardPos = NbtUtils.readBlockPos(tag.getCompound("GuardPos"));
        backpack.clearContent();
        ListTag items = tag.getList("Backpack", 10);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag entry = items.getCompound(i);
            int slot = entry.getByte("Slot") & 255;
            if (slot < backpack.getContainerSize()) backpack.setItem(slot, ItemStack.of(entry));
        }
    }
}
