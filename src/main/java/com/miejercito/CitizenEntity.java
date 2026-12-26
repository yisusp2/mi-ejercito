package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import com.miejercito.reino.Genome;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Predicate;

/** Ciudadano: tiene oficio, produce para el reino y forma familia. */
public class CitizenEntity extends PathfinderMob implements Identified {
    public enum Job {
        NONE("Sin oficio", "ciudadano", null), FARMER("Campesino", "campesino", Kingdom.Good.FOOD),
        LUMBERJACK("Leñador", "lenador", Kingdom.Good.WOOD), MINER("Minero", "minero", Kingdom.Good.STONE),
        SMELTER("Fundidor", "herrero", Kingdom.Good.IRON), SMITH("Armero", "herrero", Kingdom.Good.WEAPONS),
        MERCHANT("Mercader", "mercader", null);

        public final String label, outfit;
        @Nullable public final Kingdom.Good product;

        Job(String label, String outfit, @Nullable Kingdom.Good product) {
            this.label = label;
            this.outfit = outfit;
            this.product = product;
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

    public CitizenEntity(EntityType<? extends CitizenEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomNameVisible(true);
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.4D));
        goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 1.0D));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Monster.class, 8.0F, 1.0D, 1.3D));
        goalSelector.addGoal(3, new NpcGoals.HomeAtNight(this, () -> true));
        goalSelector.addGoal(4, new NpcGoals.Chat(this, () -> true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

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
        restrictTo(home, 24);
        refresh(person);
    }

    private void refresh(Person person) {
        entityData.set(GENOME, person.genome.pack());
        entityData.set(FULL_NAME, person.fullName());
        entityData.set(TITLE, person.title.label(person.genome.female()));
        entityData.set(CHILD, level() instanceof net.minecraft.server.level.ServerLevel server
                && !person.adult(Census.today(server.getServer())));
    }

    @Nullable
    public UUID getPersonId() { return personId; }

    @Nullable
    public UUID getRealmId() { return realmId; }

    public Job getJob() { return Job.values()[entityData.get(JOB)]; }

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
        super.aiStep();
        if (level().isClientSide || !isAlive() || personId == null) return;
        MinecraftServer server = level().getServer();
        if (tickCount % 100 == 0 || genes() == 0L) {
            Person person = Census.get(server).find(personId);
            if (person != null) refresh(person);
        }
        // Cuatro turnos de trabajo al dia
        if (tickCount % 6000 == 5999) work(server);
    }

    private void work(MinecraftServer server) {
        Realm realm = Realm.get(server);
        Kingdom kingdom = realm.byId(realmId);
        if (kingdom == null || isBaby() || !hasWorkplace()) return;
        Job job = getJob();
        if (job == Job.MERCHANT) {
            kingdom.treasury += 5;
        } else if (job == Job.SMITH) {
            if (kingdom.stock(Kingdom.Good.IRON) < 2 || kingdom.stock(Kingdom.Good.WOOD) < 1) return;
            kingdom.add(Kingdom.Good.IRON, -2);
            kingdom.add(Kingdom.Good.WOOD, -1);
            kingdom.add(Kingdom.Good.WEAPONS, 1);
        } else if (job.product != null) {
            kingdom.add(job.product, job == Job.FARMER ? 4 : job == Job.SMELTER ? 1 : 3);
        }
        realm.setDirty();
    }

    /** Cada oficio necesita su lugar de trabajo cerca. */
    private boolean hasWorkplace() {
        Predicate<BlockState> wanted = switch (getJob()) {
            case FARMER -> s -> s.is(Blocks.FARMLAND) || s.is(Blocks.COMPOSTER);
            case LUMBERJACK -> s -> s.is(BlockTags.LOGS);
            case MINER -> s -> s.is(Blocks.STONECUTTER);
            case SMELTER -> s -> s.is(Blocks.BLAST_FURNACE) || s.is(Blocks.FURNACE);
            case SMITH -> s -> s.is(BlockTags.ANVIL) || s.is(Blocks.SMITHING_TABLE);
            case MERCHANT -> s -> s.is(Blocks.BARREL);
            case NONE -> null;
        };
        if (wanted == null) return false;
        for (BlockPos pos : BlockPos.betweenClosed(blockPosition().offset(-12, -3, -12), blockPosition().offset(12, 4, 12))) {
            if (wanted.test(level().getBlockState(pos))) return true;
        }
        return false;
    }

    /** El oficio se asigna dandole (sin gastarla) su herramienta. */
    @Nullable
    private static Job jobFor(ItemStack stack) {
        if (stack.getItem() instanceof HoeItem) return Job.FARMER;
        if (stack.getItem() instanceof PickaxeItem) return Job.MINER;
        if (stack.getItem() instanceof AxeItem) return Job.LUMBERJACK;
        if (stack.is(Items.COAL)) return Job.SMELTER;
        if (stack.is(Items.IRON_INGOT)) return Job.SMITH;
        if (stack.is(Items.EMERALD)) return Job.MERCHANT;
        return null;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        Job job = jobFor(player.getItemInHand(hand));
        if (job == null || isBaby()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            Kingdom kingdom = Realm.get(level().getServer()).of(player.getUUID());
            if (kingdom == null || !kingdom.id.equals(realmId)) return InteractionResult.CONSUME;
            entityData.set(JOB, job.ordinal());
            restrictTo(blockPosition(), 16);
            player.displayClientMessage(Component.literal(entityData.get(FULL_NAME) + " ahora es: " + job.label), true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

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
        if (tag.contains("Home")) restrictTo(BlockPos.of(tag.getLong("Home")), 24);
        setCustomNameVisible(true);
    }
}
