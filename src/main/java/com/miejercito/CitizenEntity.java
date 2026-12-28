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
import net.minecraft.world.SimpleContainer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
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

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** Ciudadano: tiene oficio, trabaja, comercia, produce para el reino y forma familia. */
public class CitizenEntity extends PathfinderMob implements Identified, Merchant {
    /** El orden se guarda en la partida: los oficios nuevos van al final. */
    public enum Job {
        NONE("Sin oficio", "ciudadano", "ninguno", 0),
        FARMER("Campesino", "campesino", "campesino", 4),
        LUMBERJACK("Leñador", "lenador", "lenador", 3),
        MINER("Minero", "minero", "minero", 3),
        SMELTER("Fundidor", "herrero", "fundidor", 1),
        SMITH("Armero", "herrero", "armero", 1),
        MERCHANT("Mercader", "mercader", "mercader", 5),
        FISHER("Pescador", "pescador", "pescador", 3),
        SHEPHERD("Pastor", "pastor", "pastor", 2),
        BUTCHER("Carnicero", "carnicero", "carnicero", 3),
        BAKER("Panadero", "panadero", "panadero", 4),
        BUILDER("Constructor", "constructor", "constructor", 2),
        HEALER("Curandero", "curandero", "curandero", 2),
        LIBRARIAN("Bibliotecario", "bibliotecario", "bibliotecario", 2),
        TAILOR("Sastre", "sastre", "sastre", 2),
        ALCHEMIST("Alquimista", "alquimista", "alquimista", 1),
        HUNTER("Cazador", "cazador", "cazador", 2);

        public final String label, outfit, id;
        public final int amount;

        Job(String label, String outfit, String id, int amount) {
            this.label = label;
            this.outfit = outfit;
            this.id = id;
            this.amount = amount;
        }

        /** Lo que fabrica en su mesa. */
        @Nullable
        public Item output() {
            return switch (this) {
                case NONE, MERCHANT -> null;
                case FARMER -> ModContent.GRAIN.get();
                case LUMBERJACK, BUILDER -> ModContent.WOOD.get();
                case MINER -> ModContent.STONE.get();
                case SMELTER -> ModContent.INGOT.get();
                case SMITH -> ModContent.SWORD.get();
                case FISHER -> ModContent.FISH.get();
                case SHEPHERD -> ModContent.CHEESE.get();
                case BUTCHER -> ModContent.SAUSAGE.get();
                case BAKER -> ModContent.BREAD.get();
                case HEALER -> ModContent.BANDAGE.get();
                case LIBRARIAN -> ModContent.SCROLL.get();
                case TAILOR -> ModContent.CLOTH.get();
                case ALCHEMIST -> ModContent.ELIXIR.get();
                case HUNTER -> ModContent.HIDES.get();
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
    @Nullable private BlockPos jobSite;
    /** La mesa que acaba de dejar, para no volver a cogerla enseguida. */
    @Nullable private BlockPos leftSite;
    private final SimpleContainer inventory = new SimpleContainer(18);
    private long warnedAt = -100000L;
    /** Datos de quien se ha generado con una ciudad y aun no esta en el censo. */
    @Nullable private CompoundTag origin;

    public CitizenEntity(EntityType<? extends CitizenEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomNameVisible(true);
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
        setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        setDropChance(EquipmentSlot.HEAD, 0.0F);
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

    void arrive(CompoundTag data) { origin = data; }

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
    }

    @Nullable
    BlockPos getJobSite() { return jobSite; }

    SimpleContainer getInventory() { return inventory; }

    /** Deja su mesa libre y vuelve a estar sin oficio. */
    void quitJob() {
        leftSite = jobSite;
        jobSite = null;
        setJob(Job.NONE);
    }

    /** Como los aldeanos: sin mesa no hay oficio, y una mesa libre cercana se reclama. */
    private void updateJob() {
        if (jobSite != null) {
            if (!level().isLoaded(jobSite)) return;
            if (level().getBlockState(jobSite).getBlock() instanceof JobBlock block && block.job == getJob()) return;
            jobSite = null;
            setJob(Job.NONE);
        }
        List<CitizenEntity> others = level().getEntitiesOfClass(CitizenEntity.class, getBoundingBox().inflate(48.0D),
                c -> c != this && c.jobSite != null);
        Job current = getJob();
        jobSite = BlockPos.findClosestMatch(blockPosition(), 16, 4, p -> {
            if (!(level().getBlockState(p).getBlock() instanceof JobBlock block)) return false;
            if (current != Job.NONE && block.job != current) return false;
            return !p.equals(leftSite) && others.stream().noneMatch(c -> p.equals(c.jobSite));
        }).map(BlockPos::immutable).orElse(null);
        if (jobSite == null) {
            if (current != Job.NONE) setJob(Job.NONE);
        } else if (current == Job.NONE) {
            setJob(((JobBlock) level().getBlockState(jobSite).getBlock()).job);
            announce("Ahora soy " + getJob().label.toLowerCase() + ".");
        }
    }

    /** Guarda lo que lleva en esos cofres. Devuelve false si no ha cabido todo. */
    boolean unload(ServerLevel level, List<BlockPos> chests) {
        boolean all = true;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            ItemStack left = Storage.insert(level, chests, stack);
            inventory.setItem(i, left);
            all &= left.isEmpty();
        }
        return all;
    }

    /** Aviso en bocadillo y al monarca, sin repetirlo a cada momento. */
    void warn(String text) {
        if (!(level() instanceof ServerLevel server) || server.getGameTime() - warnedAt < 2400) return;
        warnedAt = server.getGameTime();
        announce(text);
        Kingdom kingdom = Realm.get(server.getServer()).byId(realmId);
        ServerPlayer monarch = kingdom == null ? null : server.getServer().getPlayerList().getPlayer(kingdom.monarch);
        if (monarch != null) {
            monarch.sendSystemMessage(Component.literal(getName().getString() + " (" + blockPosition().toShortString()
                    + "): " + text));
        }
    }

    @Override
    protected void dropEquipment() {
        super.dropEquipment();
        for (int i = 0; i < inventory.getContainerSize(); i++) spawnAtLocation(inventory.removeItemNoUpdate(i));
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
        if (level().isClientSide || !isAlive()) return;
        MinecraftServer server = level().getServer();
        if (origin != null) {
            Person person = Population.register(server, origin);
            settle(person, person.realm, BlockPos.of(origin.getLong("Home")));
            // La realeza no se aleja de palacio ni los nobles de su casa
            restrictTo(getRestrictCenter(), person.title == Title.KING ? 12 : person.title == Title.NONE ? 40 : 18);
            origin = null;
        }
        if (personId == null) return;
        if (tickCount % 100 == 0 || genes() == 0L) {
            Person person = Census.get(server).find(personId);
            if (person != null) {
                refresh(person);
                moveIn(server, person);
            }
        }
        // Los nobles no tienen oficio
        if (!isBaby() && entityData.get(TITLE).isEmpty() && tickCount % (getJob() == Job.NONE ? 200 : 40) == 20) {
            updateJob();
        }
    }

    /** En un pueblo construido, cada familia ocupa una casa. */
    private void moveIn(MinecraftServer server, Person person) {
        Kingdom kingdom = Realm.get(server).byId(realmId);
        if (kingdom == null || kingdom.houses.isEmpty()) return;
        UUID family = person.spouse != null && person.spouse.compareTo(person.id) < 0 ? person.spouse : person.id;
        BlockPos house = kingdom.houses.get(Math.floorMod(family.hashCode(), kingdom.houses.size()));
        if (!hasRestriction() || !getRestrictCenter().equals(house)) restrictTo(house, 48);
    }

    /** Termina un turno delante de su mesa: lo que fabrica se lo queda hasta guardarlo. */
    void work(ServerLevel level) {
        Realm realm = Realm.get(level.getServer());
        Kingdom kingdom = realm.byId(realmId);
        Job job = getJob();
        if (kingdom == null || isBaby() || job == Job.NONE) return;
        // Los enanos rinden mas por su fuerza
        int extra = Genome.unpack(genes()).race() == Race.DWARF ? 1 : 0;
        if (job == Job.MERCHANT) {
            gain(kingdom, job.amount + extra);
            realm.setDirty();
            return;
        }
        if (job == Job.HEALER || job == Job.LIBRARIAN) kingdom.happiness = Math.min(100, kingdom.happiness + 1);
        if (job == Job.SMITH) {
            if (Storage.count(level, kingdom, Kingdom.Good.IRON) < 2
                    || Storage.count(level, kingdom, Kingdom.Good.WOOD) < 1) {
                warn("Me falta hierro o madera en los cofres.");
                return;
            }
            Storage.take(level, kingdom, Kingdom.Good.IRON, 2);
            Storage.take(level, kingdom, Kingdom.Good.WOOD, 1);
        }
        int amount = job.amount + extra + (job == Job.SMITH ? 0 : Town.warehouses(kingdom));
        // El constructor prepara ademas la piedra que le falta para la obra
        if (job == Job.BUILDER) {
            add(ModContent.STONE.get(), amount);
        }
        add(job.output(), amount);
        announce("+" + amount + " " + new ItemStack(job.output()).getHoverName().getString());
        realm.setDirty();
    }

    private void add(Item item, int amount) {
        for (int left = amount; left > 0; ) {
            int size = Math.min(left, new ItemStack(item).getMaxStackSize());
            if (!inventory.addItem(new ItemStack(item, size)).isEmpty()) {
                warn("Voy cargado y no puedo guardar más.");
                return;
            }
            left -= size;
        }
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

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) Conversations.open(serverPlayer, this);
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
        if (jobSite != null) tag.putLong("JobSite", jobSite.asLong());
        tag.put("Inventory", inventory.createTag());
        if (origin != null) tag.put("Origin", origin);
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
        if (tag.contains("JobSite")) jobSite = BlockPos.of(tag.getLong("JobSite"));
        inventory.fromTag(tag.getList("Inventory", 10));
        if (tag.contains("Origin")) origin = tag.getCompound("Origin");
        // Las partidas anteriores llevaban una herramienta en la mano
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        if (tag.contains("Offers")) {
            offers = new MerchantOffers(tag.getCompound("Offers"));
            offersDay = tag.getLong("OffersDay");
        }
        setCustomNameVisible(true);
    }
}
