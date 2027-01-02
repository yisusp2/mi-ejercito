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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** Ciudadano: tiene oficio como un aldeano, trabaja, comercia y tiene familia. */
public class CitizenEntity extends PathfinderMob implements Identified, Merchant {
    /** Los oficios de los aldeanos, cada uno con su bloque de trabajo vanilla. */
    public enum Job {
        NONE("Sin oficio", "ciudadano"),
        FARMER("Granjero", "campesino", Blocks.COMPOSTER),
        FISHER("Pescador", "pescador", Blocks.BARREL),
        SHEPHERD("Pastor", "pastor", Blocks.LOOM),
        FLETCHER("Flechero", "cazador", Blocks.FLETCHING_TABLE),
        LIBRARIAN("Bibliotecario", "bibliotecario", Blocks.LECTERN),
        CARTOGRAPHER("Cartógrafo", "mercader", Blocks.CARTOGRAPHY_TABLE),
        CLERIC("Clérigo", "curandero", Blocks.BREWING_STAND),
        ARMORER("Armero", "herrero", Blocks.BLAST_FURNACE),
        WEAPONSMITH("Herrero de armas", "herrero", Blocks.GRINDSTONE),
        TOOLSMITH("Herrero de herramientas", "minero", Blocks.SMITHING_TABLE),
        BUTCHER("Carnicero", "carnicero", Blocks.SMOKER),
        LEATHERWORKER("Peletero", "sastre", Blocks.CAULDRON, Blocks.WATER_CAULDRON),
        MASON("Albañil", "constructor", Blocks.STONECUTTER),
        // Los que llevan viajeros: su sitio es la parada y no dependen de ninguna mesa
        COACHMAN("Cochero", "mercader"),
        CAPTAIN("Capitán", "pescador"),
        PILOT("Piloto celeste", "mercader");

        public final String label, outfit;
        private final List<Block> stations;

        /** El oficio en femenino cuando cambia: cartografa, herrera de armas, albañila... */
        public String label(boolean female) {
            if (!female || this == NONE || this == PILOT) return label;
            if (this == CAPTAIN) return "Capitana";
            if (this == MASON) return "Albañila";
            int cut = label.indexOf(' ');
            String first = cut < 0 ? label : label.substring(0, cut), rest = cut < 0 ? "" : label.substring(cut);
            return (first.endsWith("o") ? first.substring(0, first.length() - 1) + "a" : first.endsWith("or") ? first + "a" : first) + rest;
        }

        Job(String label, String outfit, Block... stations) {
            this.label = label;
            this.outfit = outfit;
            this.stations = List.of(stations);
        }

        public boolean carries() { return ordinal() >= COACHMAN.ordinal(); }

        public boolean worksAt(Block block) { return stations.contains(block); }

        static Job of(Block block) {
            for (Job job : values()) {
                if (job.worksAt(block)) return job;
            }
            return NONE;
        }

        static Job byName(String name) {
            for (Job job : values()) {
                if (job.name().equals(name)) return job;
            }
            return NONE;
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
    private static final EntityDataAccessor<Long> TRAITS =
            SynchedEntityData.defineId(CitizenEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Byte> MOOD =
            SynchedEntityData.defineId(CitizenEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<String> FULL_NAME =
            SynchedEntityData.defineId(CitizenEntity.class, EntityDataSerializers.STRING);

    @Nullable private UUID personId;
    @Nullable private UUID realmId;
    @Nullable private Player customer;
    @Nullable private MerchantOffers offers;
    private long offersDay;
    @Nullable private BlockPos jobSite;
    /** La mesa que acaba de dejar, para no volver a cogerla enseguida. */
    @Nullable private BlockPos leftSite;
    private final SimpleContainer inventory = new SimpleContainer(18);
    private long warnedAt = -100000L;
    @Nullable private BlockPos plaza;
    /** Datos de quien se ha generado con una ciudad y aun no esta en el censo. */
    @Nullable private CompoundTag origin;

    /** Quien solo va de camino: el viaje del que forma parte, o 0. Ni se guarda ni figura en el censo. */
    private int trip;
    /** Hacia donde camina cuando viaja a pie. */
    @Nullable net.minecraft.world.phys.Vec3 ahead;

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
        goalSelector.addGoal(2, new DoorGoal(this));
        goalSelector.addGoal(2, new WhileTrading());
        goalSelector.addGoal(3, new OnTheRoad());
        goalSelector.addGoal(4, new NpcGoals.HomeAtNight(this, () -> true));
        goalSelector.addGoal(5, new WorkGoal(this));
        goalSelector.addGoal(6, new NpcGoals.Chat(this, () -> true));
        goalSelector.addGoal(7, new NpcGoals.Outing(this));
        goalSelector.addGoal(7, new MoveTowardsRestrictionGoal(this, 0.9D));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
    }

    /** Anda por la carretera hacia su destino, a tramos cortos. */
    private class OnTheRoad extends Goal {
        OnTheRoad() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() { return ahead != null && !isPassenger(); }

        @Override
        public void tick() {
            if (ahead == null || (tickCount + getId()) % 10 != 0) return;
            getLookControl().setLookAt(ahead.x, ahead.y + 1.5, ahead.z);
            if (!getNavigation().moveTo(ahead.x, ahead.y, ahead.z, 1.0D)) getMoveControl().setWantedPosition(ahead.x, ahead.y, ahead.z, 1.0D);
        }
    }

    /** Le da cara y nombre para un viaje, sin apuntarlo en el censo. */
    void travel(int trip, Genome genome, String name, String title, Job job) {
        this.trip = trip;
        entityData.set(TRAITS, genome.packTraits());
        entityData.set(GENOME, genome.pack());
        entityData.set(FULL_NAME, name);
        entityData.set(TITLE, title);
        setJob(job);
    }

    int trip() { return trip; }

    @Override
    public boolean shouldBeSaved() { return trip == 0 && super.shouldBeSaved(); }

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

    /** Al cruzarse por calles y puertas no se empujan: asi no se quedan trabados entre ellos. */
    @Override
    public void push(net.minecraft.world.entity.Entity other) {
        if (other instanceof Identified && (!getNavigation().isDone()
                || other instanceof net.minecraft.world.entity.Mob mob && !mob.getNavigation().isDone())) return;
        super.push(other);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(GENOME, 0L);
        entityData.define(TRAITS, 0L);
        entityData.define(MOOD, (byte) 0);
        entityData.define(JOB, 0);
        entityData.define(CHILD, false);
        entityData.define(TITLE, "");
        entityData.define(FULL_NAME, "");
    }

    void arrive(CompoundTag data) { origin = data; }

    /** La plaza de su ciudad, donde se reunen los vecinos. */
    @Nullable
    BlockPos plaza() {
        if (plaza != null || realmId == null || !(level() instanceof ServerLevel server)) return plaza;
        NationData.Nation nation = NationData.get(server.getServer()).byId(realmId);
        if (nation == null) return null;
        plaza = nation.cities.values().stream().map(c -> c.center)
                .min(java.util.Comparator.comparingDouble(blockPosition()::distSqr)).orElse(null);
        return plaza;
    }

    public void settle(Person person, UUID kingdom, BlockPos home) {
        personId = person.id;
        realmId = kingdom;
        restrictTo(home, 48);
        refresh(person);
    }

    private void refresh(Person person) {
        entityData.set(TRAITS, person.genome.packTraits());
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
            if (getJob().worksAt(level().getBlockState(jobSite).getBlock())) return;
            jobSite = null;
            setJob(Job.NONE);
        }
        List<CitizenEntity> others = level().getEntitiesOfClass(CitizenEntity.class, getBoundingBox().inflate(48.0D),
                c -> c != this && c.jobSite != null);
        Job current = getJob();
        jobSite = BlockPos.findClosestMatch(blockPosition(), 16, 4, p -> {
            Job there = Job.of(level().getBlockState(p).getBlock());
            if (there == Job.NONE || current != Job.NONE && there != current) return false;
            return !p.equals(leftSite) && others.stream().noneMatch(c -> p.equals(c.jobSite));
        }).map(BlockPos::immutable).orElse(null);
        if (jobSite == null) {
            if (current != Job.NONE) setJob(Job.NONE);
        } else if (current == Job.NONE) {
            setJob(Job.of(level().getBlockState(jobSite).getBlock()));
            Person person = level() instanceof ServerLevel server ? Census.get(server.getServer()).find(personId) : null;
            String text = "Ahora soy " + getJob().label(genome().female()).toLowerCase() + ".";
            if (person != null) Conversations.shout(this, person, text, com.miejercito.reino.Mood.PROUD);
            else announce(text);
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

    /** Aviso en bocadillo y a quien este cerca, sin repetirlo a cada momento. */
    void warn(String text) {
        if (!(level() instanceof ServerLevel server) || server.getGameTime() - warnedAt < 2400) return;
        warnedAt = server.getGameTime();
        Person person = Census.get(server.getServer()).find(personId);
        if (person != null) Conversations.shout(this, person, text, com.miejercito.reino.Mood.CALM);
        else announce(text);
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) < 256.0D) {
                player.sendSystemMessage(Component.literal(getName().getString() + ": " + text));
            }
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
    public String outfit() { return entityData.get(TITLE).isEmpty() ? getJob().outfit : "noble"; }

    @Override
    public Component getName() {
        if (hasCustomName()) return getCustomName();
        String title = entityData.get(TITLE);
        String job = isBaby() || getJob() == Job.NONE ? "" : " · " + getJob().label(genome().female());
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
            if (origin.contains("Job")) setJob(Job.byName(origin.getString("Job")));
            // La realeza no se aleja de palacio ni los nobles de su casa
            restrictTo(getRestrictCenter(), getJob().carries() ? 5 : person.title.crowned() ? 12 : person.title == Title.NONE ? 40 : 18);
            origin = null;
        }
        if (personId == null) return;
        if (tickCount % 100 == 0 || genes() == 0L) {
            Person person = Census.get(server).find(personId);
            if (person != null) refresh(person);
        }
        if (tickCount % 20 == getId() % 20) Soul.pulse(this, personId);
        // Los nobles no tienen oficio
        if (!isBaby() && entityData.get(TITLE).isEmpty() && !getJob().carries() && tickCount % (getJob() == Job.NONE ? 200 : 40) == 20) {
            updateJob();
        }
    }

    /** Termina un turno delante de su mesa: lo que fabrica se lo queda hasta guardarlo. */
    void work() {
        Job job = getJob();
        if (isBaby() || job == Job.NONE || job.carries()) return;
        // Los enanos rinden mas por su fuerza
        int extra = genome().race() == Race.DWARF ? 1 : 0;
        ItemStack made = produce(job);
        add(made.getItem(), made.getCount() + (made.getMaxStackSize() > 1 ? extra : 0));
        announce("+" + made.getCount() + " " + made.getHoverName().getString());
    }

    private ItemStack produce(Job job) {
        int roll = random.nextInt(10);
        return switch (job) {
            case NONE, COACHMAN, CAPTAIN, PILOT -> ItemStack.EMPTY;
            case FARMER -> roll < 5 ? new ItemStack(Items.WHEAT, 3) : roll < 7 ? new ItemStack(Items.CARROT, 2)
                    : roll < 9 ? new ItemStack(Items.POTATO, 2) : new ItemStack(Items.BREAD);
            case FISHER -> roll < 7 ? new ItemStack(Items.COD, 2) : new ItemStack(Items.SALMON);
            case SHEPHERD -> new ItemStack(Items.WHITE_WOOL, 2);
            case FLETCHER -> roll < 5 ? new ItemStack(Items.ARROW, 6) : roll < 8 ? new ItemStack(Items.STICK, 4)
                    : new ItemStack(Items.FLINT, 2);
            case LIBRARIAN -> roll < 7 ? new ItemStack(Items.PAPER, 4) : new ItemStack(Items.BOOK);
            case CARTOGRAPHER -> roll < 8 ? new ItemStack(Items.PAPER, 3) : new ItemStack(Items.MAP);
            case CLERIC -> roll < 4 ? new ItemStack(Items.REDSTONE, 2) : roll < 8 ? new ItemStack(Items.LAPIS_LAZULI, 2)
                    : new ItemStack(Items.GLOWSTONE_DUST);
            case ARMORER -> roll < 9 ? new ItemStack(Items.IRON_INGOT) : new ItemStack(Items.IRON_HELMET);
            case WEAPONSMITH -> roll < 9 ? new ItemStack(Items.IRON_INGOT) : new ItemStack(Items.IRON_SWORD);
            case TOOLSMITH -> roll < 9 ? new ItemStack(Items.IRON_NUGGET, 4) : new ItemStack(Items.IRON_PICKAXE);
            case BUTCHER -> new ItemStack(roll < 5 ? Items.COOKED_PORKCHOP : Items.COOKED_BEEF, 2);
            case LEATHERWORKER -> new ItemStack(Items.LEATHER, 2);
            case MASON -> roll < 4 ? new ItemStack(Items.STONE_BRICKS, 4) : roll < 7 ? new ItemStack(Items.BRICK, 4)
                    : new ItemStack(Items.CLAY_BALL, 3);
        };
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

    /** Bocadillo para quien este mirando. */
    void announce(String text) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) < 256.0D) Net.send(player, new Net.Bubble(getId(), text));
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) {
            if (trip != 0) Traffic.talk(serverPlayer, this);
            // Agachado se charla; si no, se habla del viaje
            else if (!getJob().carries() || player.isShiftKeyDown() || !Voyages.offer(serverPlayer, this)) Conversations.open(serverPlayer, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // ---------- Comercio ----------

    boolean canTrade() { return !isBaby() && getJob() != Job.NONE && !getJob().carries() && customer == null; }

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
        tag.putString("JobName", getJob().name());
        tag.putLong("Genes", entityData.get(GENOME));
        tag.putLong("Traits", entityData.get(TRAITS));
        tag.putString("FullName", entityData.get(FULL_NAME));
        tag.putString("NobleTitle", entityData.get(TITLE));
        tag.putBoolean("Child", isBaby());
        if (hasRestriction()) tag.putLong("Home", getRestrictCenter().asLong());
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
        entityData.set(JOB, Job.byName(tag.getString("JobName")).ordinal());
        entityData.set(TRAITS, tag.getLong("Traits"));
        entityData.set(GENOME, tag.getLong("Genes"));
        entityData.set(FULL_NAME, tag.getString("FullName"));
        entityData.set(TITLE, tag.getString("NobleTitle"));
        entityData.set(CHILD, tag.getBoolean("Child"));
        if (tag.contains("Home")) restrictTo(BlockPos.of(tag.getLong("Home")), 48);
        if (tag.contains("JobSite")) jobSite = BlockPos.of(tag.getLong("JobSite"));
        inventory.fromTag(tag.getList("Inventory", 10));
        if (tag.contains("Origin")) origin = tag.getCompound("Origin");
        if (tag.contains("Offers")) {
            offers = new MerchantOffers(tag.getCompound("Offers"));
            offersDay = tag.getLong("OffersDay");
        }
        setCustomNameVisible(true);
    }
}
