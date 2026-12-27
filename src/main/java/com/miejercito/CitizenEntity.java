package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/** Ciudadano: tiene oficio, trabaja, comercia, produce para el reino y forma familia. */
public class CitizenEntity extends PathfinderMob implements Identified, Merchant {
    /** El orden se guarda en la partida: los oficios nuevos van al final. */
    public enum Job {
        NONE("Sin oficio", "ciudadano", null, 0),
        FARMER("Campesino", "campesino", Kingdom.Good.FOOD, 4),
        LUMBERJACK("Leñador", "lenador", Kingdom.Good.WOOD, 3),
        MINER("Minero", "minero", Kingdom.Good.STONE, 3),
        SMELTER("Fundidor", "herrero", Kingdom.Good.IRON, 1),
        SMITH("Armero", "herrero", null, 0),
        MERCHANT("Mercader", "mercader", null, 0),
        FISHER("Pescador", "pescador", Kingdom.Good.FOOD, 3),
        SHEPHERD("Pastor", "pastor", Kingdom.Good.FOOD, 2),
        BUTCHER("Carnicero", "carnicero", Kingdom.Good.FOOD, 4),
        BAKER("Panadero", "panadero", Kingdom.Good.FOOD, 5),
        BUILDER("Constructor", "constructor", null, 0),
        HEALER("Curandero", "curandero", null, 0),
        LIBRARIAN("Bibliotecario", "bibliotecario", null, 0),
        TAILOR("Sastre", "sastre", null, 0),
        ALCHEMIST("Alquimista", "alquimista", null, 0),
        HUNTER("Cazador", "cazador", Kingdom.Good.FOOD, 3);

        public final String label, outfit;
        @Nullable public final Kingdom.Good product;
        public final int amount;

        Job(String label, String outfit, @Nullable Kingdom.Good product, int amount) {
            this.label = label;
            this.outfit = outfit;
            this.product = product;
            this.amount = amount;
        }

        public Item tool() {
            return switch (this) {
                case NONE -> Items.AIR;
                case FARMER -> Items.IRON_HOE;
                case LUMBERJACK -> Items.IRON_AXE;
                case MINER -> Items.IRON_PICKAXE;
                case SMELTER -> Items.COAL;
                case SMITH -> Items.IRON_INGOT;
                case MERCHANT -> Items.EMERALD;
                case FISHER -> Items.FISHING_ROD;
                case SHEPHERD -> Items.SHEARS;
                case BUTCHER -> Items.PORKCHOP;
                case BAKER -> Items.WHEAT;
                case BUILDER -> Items.BRICK;
                case HEALER -> Items.GLISTERING_MELON_SLICE;
                case LIBRARIAN -> Items.BOOK;
                case TAILOR -> Items.STRING;
                case ALCHEMIST -> Items.GLASS_BOTTLE;
                case HUNTER -> Items.BOW;
            };
        }

        /** El bloque que necesita para trabajar. */
        @Nullable
        public Predicate<BlockState> workplace() {
            return switch (this) {
                case NONE -> null;
                case FARMER -> s -> s.is(Blocks.COMPOSTER) || s.is(Blocks.FARMLAND);
                case LUMBERJACK -> s -> s.is(BlockTags.LOGS);
                case MINER -> s -> s.is(Blocks.STONECUTTER);
                case SMELTER -> s -> s.is(Blocks.BLAST_FURNACE) || s.is(Blocks.FURNACE);
                case SMITH -> s -> s.is(BlockTags.ANVIL) || s.is(Blocks.SMITHING_TABLE);
                case MERCHANT, FISHER -> s -> s.is(Blocks.BARREL);
                case SHEPHERD -> s -> s.is(Blocks.HAY_BLOCK);
                case BUTCHER -> s -> s.is(Blocks.SMOKER);
                case BAKER -> s -> s.is(Blocks.FURNACE);
                case BUILDER -> s -> s.is(Blocks.CRAFTING_TABLE);
                case HEALER -> s -> s.is(Blocks.CAULDRON) || s.is(Blocks.WATER_CAULDRON);
                case LIBRARIAN -> s -> s.is(Blocks.LECTERN);
                case TAILOR -> s -> s.is(Blocks.LOOM);
                case ALCHEMIST -> s -> s.is(Blocks.BREWING_STAND);
                case HUNTER -> s -> s.is(Blocks.FLETCHING_TABLE);
            };
        }
    }

    private static final EntityDataAccessor<Long> GENOME =
            SynchedEntityData.defineId(CitizenEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> JOB =
            SynchedEntityData.defineId(CitizenEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CHILD =
            SynchedEntityData.defineId(CitizenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> TITLE =
            SynchedEntityData.defineId(CitizenEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> FULL_NAME =
            SynchedEntityData.defineId(CitizenEntity.class, EntityDataSerializers.STRING);

    @Nullable private UUID personId;
    @Nullable private UUID realmId;
    @Nullable private Player customer;
    @Nullable private MerchantOffers offers;
    private long offersDay;
    @Nullable private UUID leaderId;
    @Nullable private BlockPos workPos;
    private int workSearchAt;

    public CitizenEntity(EntityType<? extends CitizenEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomNameVisible(true);
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
        setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.4D));
        goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Monster.class, 10.0F, 1.0D, 1.35D));
        goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        goalSelector.addGoal(2, new WhileTrading());
        goalSelector.addGoal(3, new FollowLeader());
        goalSelector.addGoal(4, new NpcGoals.HomeAtNight(this, () -> leaderId == null));
        goalSelector.addGoal(5, new WorkGoal(this));
        goalSelector.addGoal(6, new NpcGoals.Chat(this, () -> leaderId == null));
        goalSelector.addGoal(7, new MoveTowardsRestrictionGoal(this, 0.9D));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
    }

    private class WhileTrading extends Goal {
        WhileTrading() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP)); }

        @Override
        public boolean canUse() { return customer != null; }

        @Override
        public void tick() {
            getNavigation().stop();
            if (customer != null) getLookControl().setLookAt(customer, 30.0F, 30.0F);
        }
    }

    private class FollowLeader extends Goal {
        FollowLeader() { setFlags(EnumSet.of(Flag.MOVE)); }

        @Nullable
        private Player leader() { return leaderId == null ? null : level().getPlayerByUUID(leaderId); }

        @Override
        public boolean canUse() {
            Player leader = leader();
            return leader != null && distanceToSqr(leader) > 16.0D;
        }

        @Override
        public void tick() {
            Player leader = leader();
            if (leader != null && tickCount % 10 == 0) getNavigation().moveTo(leader, 1.1D);
        }
    }

    public void follow(@Nullable Player player) {
        leaderId = player == null ? null : player.getUUID();
        getNavigation().stop();
    }

    public boolean isFollowing() { return leaderId != null; }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(GENOME, 0L);
        entityData.define(JOB, 0);
        entityData.define(CHILD, false);
        entityData.define(TITLE, "");
        entityData.define(FULL_NAME, "");
    }

    public void settle(Person person, UUID kingdom, BlockPos home) {
        personId = person.id;
        realmId = kingdom;
        restrictTo(home, 48);
        refresh(person);
    }

    private void refresh(Person person) {
        entityData.set(GENOME, person.genome.pack());
        entityData.set(FULL_NAME, person.fullName());
        entityData.set(TITLE, person.title.label(person.genome.female()));
        entityData.set(CHILD, level() instanceof ServerLevel server
                && !person.adult(Census.today(server.getServer())));
    }

    @Nullable
    public UUID getPersonId() { return personId; }

    @Nullable
    public UUID getRealmId() { return realmId; }

    public Job getJob() { return Job.values()[entityData.get(JOB)]; }

    public void setJob(Job job) {
        entityData.set(JOB, job.ordinal());
        offers = null;
        workPos = null;
        workSearchAt = 0;
        setItemInHand(InteractionHand.MAIN_HAND, job == Job.NONE ? ItemStack.EMPTY : new ItemStack(job.tool()));
    }

    /** El lugar de trabajo mas cercano; se busca de vez en cuando. */
    @Nullable
    BlockPos workplace() {
        Predicate<BlockState> wanted = getJob().workplace();
        if (wanted == null) return null;
        if (workPos != null && wanted.test(level().getBlockState(workPos))) return workPos;
        if (tickCount < workSearchAt) return null;
        workSearchAt = tickCount + 600;
        workPos = BlockPos.findClosestMatch(blockPosition(), 24, 4, p -> wanted.test(level().getBlockState(p)))
                .orElse(null);
        return workPos;
    }

    @Override
    public boolean isBaby() { return entityData.get(CHILD); }

    /** La caja de colision sigue a la genetica. */
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        Genome genome = Genome.unpack(genes());
        return genes() == 0L ? super.getDimensions(pose)
                : super.getDimensions(pose).scale(genome.widthScale(), genome.heightScale());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (GENOME.equals(key)) refreshDimensions();
    }

    @Override
    public long genes() { return entityData.get(GENOME); }

    @Override
    public String outfit() { return entityData.get(TITLE).isEmpty() ? getJob().outfit : "noble"; }

    @Override
    public Component getName() {
        if (hasCustomName()) return getCustomName();
        String title = entityData.get(TITLE);
        String job = isBaby() || getJob() == Job.NONE ? "" : " · " + getJob().label;
        return Component.literal((title.isEmpty() ? "" : title + " ") + entityData.get(FULL_NAME) + job);
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (level().isClientSide || !isAlive() || personId == null) return;
        MinecraftServer server = level().getServer();
        if (tickCount % 100 == 0 || genes() == 0L) {
            Person person = Census.get(server).find(personId);
            if (person != null) {
                refresh(person);
                moveIn(server, person);
            }
        }
        if (getJob() != Job.NONE && getMainHandItem().isEmpty()) setJob(getJob());
        if (tickCount % 200 == 40 && getJob() == Job.NONE && !isBaby()) chooseJob();
    }

    /** En un pueblo construido, cada familia ocupa una casa. */
    private void moveIn(MinecraftServer server, Person person) {
        Kingdom kingdom = Realm.get(server).byId(realmId);
        if (kingdom == null || kingdom.houses.isEmpty()) return;
        UUID family = person.spouse != null && person.spouse.compareTo(person.id) < 0 ? person.spouse : person.id;
        BlockPos house = kingdom.houses.get(Math.floorMod(family.hashCode(), kingdom.houses.size()));
        if (!hasRestriction() || !getRestrictCenter().equals(house)) restrictTo(house, 48);
    }

    /** Los adultos sin oficio toman el menos representado a su alrededor. */
    private void chooseJob() {
        Job[] wanted = {Job.BUILDER, Job.LUMBERJACK, Job.MINER, Job.FARMER, Job.BAKER, Job.MERCHANT, Job.HEALER,
                Job.FISHER, Job.SMELTER, Job.SMITH};
        List<CitizenEntity> others = level().getEntitiesOfClass(CitizenEntity.class, getBoundingBox().inflate(64.0D),
                c -> c != this && realmId != null && realmId.equals(c.getRealmId()));
        Job best = wanted[0];
        long fewest = Long.MAX_VALUE;
        for (Job job : wanted) {
            long count = others.stream().filter(c -> c.getJob() == job).count();
            if (count < fewest) {
                fewest = count;
                best = job;
            }
        }
        setJob(best);
    }

    /** Entrega lo producido en el turno. */
    void work(MinecraftServer server) {
        Realm realm = Realm.get(server);
        Kingdom kingdom = realm.byId(realmId);
        Job job = getJob();
        if (kingdom == null || isBaby() || job == Job.NONE) return;
        // Los enanos rinden mas por su fuerza
        int extra = Genome.unpack(genes()).race() == Race.DWARF ? 1 : 0;
        switch (job) {
            case MERCHANT -> gain(kingdom, 5 + extra);
            case TAILOR -> gain(kingdom, 4 + extra);
            case ALCHEMIST -> gain(kingdom, 6 + extra);
            case HEALER, LIBRARIAN -> {
                kingdom.happiness = Math.min(100, kingdom.happiness + 1);
                announce("+1 felicidad");
            }
            case SMITH -> {
                if (kingdom.stock(Kingdom.Good.IRON) < 2 || kingdom.stock(Kingdom.Good.WOOD) < 1) {
                    announce("Me falta hierro o madera");
                    return;
                }
                kingdom.add(Kingdom.Good.IRON, -2);
                kingdom.add(Kingdom.Good.WOOD, -1);
                kingdom.add(Kingdom.Good.WEAPONS, 1 + extra);
                announce("+" + (1 + extra) + " armas");
            }
            default -> {
                if (job.product == null) return;
                int amount = job.amount + extra + Town.warehouses(kingdom);
                kingdom.add(job.product, amount);
                announce("+" + amount + " " + job.product.label);
            }
        }
        realm.setDirty();
    }

    private void gain(Kingdom kingdom, int coins) {
        kingdom.treasury += coins;
        announce("+" + coins + " monedas");
    }

    /** Bocadillo para quien este mirando. */
    void announce(String text) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) < 256.0D) Net.send(player, new Net.Bubble(getId(), text, 0));
        }
    }

    /** El oficio se asigna dandole (sin gastarla) su herramienta. */
    @Nullable
    private static Job jobFor(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.getItem() instanceof HoeItem) return Job.FARMER;
        if (stack.getItem() instanceof PickaxeItem) return Job.MINER;
        if (stack.getItem() instanceof AxeItem) return Job.LUMBERJACK;
        if (stack.is(Items.BEEF)) return Job.BUTCHER;
        for (Job job : Job.values()) {
            if (job != Job.NONE && stack.is(job.tool())) return job;
        }
        return null;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        Job job = jobFor(player.getItemInHand(hand));
        if (player instanceof ServerPlayer serverPlayer) {
            if (job != null && !isBaby() && isSubjectOf(serverPlayer)) {
                setJob(job);
                player.displayClientMessage(Component.literal(entityData.get(FULL_NAME) + " ahora es: " + job.label), true);
            } else {
                Conversations.open(serverPlayer, this);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    boolean isSubjectOf(ServerPlayer player) {
        Kingdom kingdom = Realm.get(player.server).of(player.getUUID());
        return kingdom != null && kingdom.id.equals(realmId);
    }

    // ---------- Comercio ----------

    boolean canTrade() { return !isBaby() && getJob() != Job.NONE && customer == null; }

    /** Los amigos pagan menos. */
    void trade(ServerPlayer player, int affinity) {
        if (!canTrade()) return;
        MerchantOffers list = getOffers();
        long today = Census.today(player.server);
        if (today != offersDay) {
            offersDay = today;
            list.forEach(MerchantOffer::resetUses);
        }
        for (MerchantOffer offer : list) {
            offer.resetSpecialPriceDiff();
            if (affinity >= 40) offer.addToSpecialPriceDiff(-Math.max(1, offer.getBaseCostA().getCount() / (affinity >= 75 ? 3 : 6)));
        }
        setTradingPlayer(player);
        openTradingScreen(player, getDisplayName(), 1);
    }

    @Override
    public void setTradingPlayer(@Nullable Player player) { customer = player; }

    @Nullable
    @Override
    public Player getTradingPlayer() { return customer; }

    @Override
    public MerchantOffers getOffers() {
        if (offers == null) offers = Trades.offers(getJob());
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers newOffers) { offers = newOffers; }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        playSound(SoundEvents.VILLAGER_YES, 1.0F, 1.0F);
        if (level() instanceof ServerLevel server) {
            Realm realm = Realm.get(server.getServer());
            Kingdom kingdom = realm.byId(realmId);
            if (kingdom != null) {
                kingdom.treasury += 1;
                realm.setDirty();
            }
        }
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {}

    @Override
    public int getVillagerXp() { return 0; }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() { return false; }

    @Override
    public SoundEvent getNotifyTradeSound() { return SoundEvents.VILLAGER_YES; }

    public boolean isClientSide() { return level().isClientSide; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (personId != null) tag.putUUID("Person", personId);
        if (realmId != null) tag.putUUID("Realm", realmId);
        tag.putInt("Job", entityData.get(JOB));
        tag.putLong("Genes", entityData.get(GENOME));
        tag.putString("FullName", entityData.get(FULL_NAME));
        tag.putString("NobleTitle", entityData.get(TITLE));
        tag.putBoolean("Child", isBaby());
        if (hasRestriction()) tag.putLong("Home", getRestrictCenter().asLong());
        if (leaderId != null) tag.putUUID("Leader", leaderId);
        if (offers != null) {
            tag.put("Offers", offers.createTag());
            tag.putLong("OffersDay", offersDay);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Person")) personId = tag.getUUID("Person");
        if (tag.hasUUID("Realm")) realmId = tag.getUUID("Realm");
        entityData.set(JOB, tag.getInt("Job"));
        entityData.set(GENOME, tag.getLong("Genes"));
        entityData.set(FULL_NAME, tag.getString("FullName"));
        entityData.set(TITLE, tag.getString("NobleTitle"));
        entityData.set(CHILD, tag.getBoolean("Child"));
        if (tag.contains("Home")) restrictTo(BlockPos.of(tag.getLong("Home")), 48);
        if (tag.hasUUID("Leader")) leaderId = tag.getUUID("Leader");
        if (tag.contains("Offers")) {
            offers = new MerchantOffers(tag.getCompound("Offers"));
            offersDay = tag.getLong("OffersDay");
        }
        setCustomNameVisible(true);
    }
}
