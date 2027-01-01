package com.miejercito.criatura.dragon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.UUID;

/** El huevo puesto en el suelo: lo que lleva dentro, lo que le falta y como esta. Todo viaja con el al recogerlo. */
public class ShadowEgg extends BlockEntity implements GeoBlockEntity {
    /** Ticks de la animacion final. */
    static final int HATCHING = 104;
    private static final RawAnimation STILL = RawAnimation.begin().thenLoop("reposo"), BEATING = RawAnimation.begin().thenLoop("incubando"), RESTLESS = RawAnimation.begin().thenLoop("inquieto"),
            OPENING = RawAnimation.begin().thenPlayAndHold("eclosion");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    /** Identidad del huevo y, a la vez, la de la cria que saldra: asi no puede nacer dos veces. */
    @Nullable
    private UUID id;
    private boolean female;
    private double progress;
    /** De 0 a 100: cuanto aguanta. Debilitado, avanza mas despacio. */
    private double vigour = 100;
    /** Ticks de veneno que le quedan por absorber. */
    private int venom;
    @Nullable
    private UUID mother, caretaker;
    private int hatching;
    private Incubation.State state = Incubation.State.SLOW_VENOM;
    private double rate;

    public ShadowEgg(BlockPos pos, BlockState block) { super(DragonContent.EGG_ENTITY.get(), pos, block); }

    /** Lo acaba de poner una hembra. */
    void laidBy(UUID mother, @Nullable UUID caretaker, float roll) {
        id = UUID.randomUUID();
        this.mother = mother;
        this.caretaker = caretaker;
        female = roll < DragonConfig.get(DragonConfig.FEMALES);
        setChanged();
    }

    /** Lo coloca un jugador: desde ahora es cosa suya. */
    void adoptedBy(Player player) {
        mother = null;
        caretaker = player.getUUID();
        setChanged();
    }

    boolean guardedBy(DragonSombrio d) { return d.getUUID().equals(mother) || mother == null && caretaker != null && caretaker.equals(d.getOwnerUUID()) && d.isFemale(); }

    public double getProgress() { return progress; }

    public void setProgress(double progress) { this.progress = progress; }

    public Incubation.State getState() { return state; }

    public double getRate() { return rate; }

    public boolean isHatching() { return hatching > 0; }

    @Nullable
    public UUID getEggId() { return id; }

    /** Le da veneno: cada dosis dura medio dia. */
    boolean soak(int ticks) {
        if (venom > 30000 || hatching > 0) return false;
        venom = Math.min(36000, venom + ticks);
        setChanged();
        return true;
    }

    public static void tick(Level world, BlockPos pos, BlockState block, ShadowEgg egg) { egg.tick((ServerLevel) world, pos, block); }

    private void tick(ServerLevel level, BlockPos pos, BlockState block) {
        RandomSource random = level.random;
        if (hatching > 0) {
            hatch(level, pos);
            return;
        }
        long time = level.getGameTime() + pos.asLong();
        if (Math.floorMod(time, 20L) != 0) return;
        if (id == null) {
            id = UUID.randomUUID();
            female = random.nextDouble() < DragonConfig.get(DragonConfig.FEMALES);
            setChanged();
        }
        boolean wild = mother != null && level.getEntity(mother) instanceof DragonSombrio m && m.isAlive() && m.distanceToSqr(Vec3.atCenterOf(pos)) < 60 * 60;
        Incubation now = Incubation.at(level, pos, venom > 0 || wild);
        // En su nido, el cuerpo de la madre le da calor, sombra y veneno
        rate = wild ? DragonConfig.get(DragonConfig.WILD_EGGS_HATCH) ? DragonConfig.get(DragonConfig.WILD_INCUBATION) : 0 : now.rate();
        Incubation.State before = state;
        state = wild ? Incubation.State.THRIVING : now.state();
        if (venom > 0 && !wild) venom = Math.max(0, venom - 20);
        vigour = Mth.clamp(vigour + (now.harsh() && !wild ? -0.5 : rate > 0 ? 0.25 : 0), 0, 100);
        progress = Math.min(1, progress + rate * (0.35 + 0.65 * vigour / 100) * 20 / (DragonConfig.get(DragonConfig.INCUBATION_DAYS) * 24000));
        setChanged();
        int cracks = progress < 0.80 ? 0 : progress < 0.87 ? 1 : progress < 0.94 ? 2 : 3;
        if (cracks != block.getValue(ShadowEggBlock.CRACKS)) {
            level.setBlock(pos, block.setValue(ShadowEggBlock.CRACKS, cracks), 3);
            if (cracks > 0) level.playSound(null, pos, DragonContent.EGG_CRACK.get(), SoundSource.BLOCKS, 1, 0.9F + random.nextFloat() * 0.2F);
        }
        if (before != state || Math.floorMod(time, 200L) == 0) share();
        signs(level, pos, random);
        if (progress >= 1) {
            hatching = 1;
            level.playSound(null, pos, DragonContent.EGG_CRACK.get(), SoundSource.BLOCKS, 1.2F, 0.8F);
            share();
        }
    }

    /** Lo que deja ver: late y suelta pavesas si va bien; humo si le falta algo; escarcha, chispas o temblores si se ha parado. */
    private void signs(ServerLevel level, BlockPos pos, RandomSource random) {
        double x = pos.getX() + 0.5, y = pos.getY() + 0.6, z = pos.getZ() + 0.5;
        if (rate > 0 && random.nextInt(progress > 0.8 ? 2 : 4) == 0) level.playSound(null, pos, DragonContent.EGG_BEAT.get(), SoundSource.BLOCKS, 0.5F, (float) (0.8 + rate * 0.3));
        if (random.nextInt(3) != 0) return;
        switch (state) {
            case THRIVING -> level.sendParticles(DragonContent.SPARK.get(), x, y, z, 3, 0.35, 0.35, 0.35, 0.005);
            case SLOW_VENOM, SLOW_BED, SLOW_DRY -> level.sendParticles(ParticleTypes.SMOKE, x, y + 0.3, z, 2, 0.25, 0.2, 0.25, 0.002);
            case COLD -> level.sendParticles(ParticleTypes.SNOWFLAKE, x, y + 0.3, z, 3, 0.3, 0.3, 0.3, 0.005);
            case HOT -> level.sendParticles(ParticleTypes.SMALL_FLAME, x, y, z, 2, 0.35, 0.3, 0.35, 0.002);
            case BRIGHT -> level.sendParticles(ParticleTypes.WHITE_ASH, x, y + 0.3, z, 5, 0.3, 0.3, 0.3, 0.01);
        }
    }

    private void hatch(ServerLevel level, BlockPos pos) {
        hatching++;
        setChanged();
        if (hatching % 18 == 0 && hatching < 80) level.playSound(null, pos, DragonContent.EGG_CRACK.get(), SoundSource.BLOCKS, 1, 0.9F + level.random.nextFloat() * 0.3F);
        if (hatching == 66) level.playSound(null, pos, DragonContent.EGG_HATCH.get(), SoundSource.BLOCKS, 1.4F, 1);
        if (hatching % 6 == 0) level.sendParticles(DragonContent.SPARK.get(), pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.02);
        if (hatching < HATCHING) return;
        born(level, pos);
    }

    /** Nace: una sola vez. La cria lleva la identidad del huevo, y esa identidad queda apuntada en el mundo. */
    @Nullable
    public DragonSombrio born(ServerLevel level, BlockPos pos) {
        UUID who = id;
        level.removeBlockEntity(pos);
        level.removeBlock(pos, false);
        level.sendParticles(DragonContent.SMOKE.get(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 24, 0.4, 0.4, 0.4, 0.02);
        if (who == null || !HatchLedger.get(level).claim(who) || level.getEntity(who) != null) return null;
        DragonSombrio cub = DragonContent.DRAGON.get().create(level);
        if (cub == null) return null;
        cub.setUUID(who);
        cub.setAge(Stage.HATCHLING, 0);
        cub.setFemale(female);
        cub.moveTo(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        cub.mother = mother;
        cub.settle(pos, false);
        LivingEntity near = mother != null ? null : caretaker != null ? level.getPlayerByUUID(caretaker) : level.getNearestPlayer(cub, 24);
        if (mother == null) {
            // Se queda con quien lo ha cuidado, o con el primero que ve
            UUID keeper = caretaker != null ? caretaker : near != null ? near.getUUID() : null;
            cub.setCaretaker(keeper);
            if (keeper != null) cub.setTrust(near != null && near.distanceToSqr(cub) < 24 * 24 ? 140 : 60);
        }
        cub.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.BREEDING, null, null);
        level.addFreshEntity(cub);
        cub.play(DragonAct.CALL);
        return cub;
    }

    /** Lo que se nota al tocarlo, sin contarlo todo. */
    String hint() {
        if (hatching > 0 || progress > 0.94) return "nace";
        if (vigour < 35) return "debil";
        return switch (state) {
            case THRIVING -> progress < 0.33 ? "bien_1" : progress < 0.8 ? "bien_2" : "bien_3";
            case SLOW_VENOM -> "veneno";
            case SLOW_BED -> "lecho";
            case SLOW_DRY -> "seco";
            case COLD -> "frio";
            case HOT -> "calor";
            case BRIGHT -> "luz";
        };
    }

    private void share() { if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS); }

    /** Lo que se lleva el objeto al recogerlo. */
    void write(CompoundTag tag) {
        if (id != null) tag.putUUID("Egg", id);
        tag.putBoolean("Female", female);
        tag.putDouble("Progress", progress);
        tag.putDouble("Vigour", vigour);
        tag.putInt("Venom", venom);
    }

    void read(CompoundTag tag) {
        if (tag.hasUUID("Egg")) id = tag.getUUID("Egg");
        female = tag.getBoolean("Female");
        progress = tag.getDouble("Progress");
        vigour = tag.contains("Vigour") ? tag.getDouble("Vigour") : 100;
        venom = tag.getInt("Venom");
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        write(tag);
        if (mother != null) tag.putUUID("Mother", mother);
        if (caretaker != null) tag.putUUID("Caretaker", caretaker);
        tag.putInt("Hatching", hatching);
        tag.putByte("State", (byte) state.ordinal());
        tag.putDouble("Rate", rate);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        read(tag);
        mother = tag.hasUUID("Mother") ? tag.getUUID("Mother") : null;
        caretaker = tag.hasUUID("Caretaker") ? tag.getUUID("Caretaker") : null;
        hatching = tag.getInt("Hatching");
        state = Incubation.State.values()[Mth.clamp(tag.getByte("State"), 0, 6)];
        rate = tag.getDouble("Rate");
    }

    @Override
    public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar out) {
        out.add(new AnimationController<>(this, "huevo", 5, s -> {
            if (hatching > 0) return s.setAndContinue(OPENING);
            s.getController().setAnimationSpeed(rate > 0 ? 0.6 + 0.6 * Math.min(1.5, rate) : 1);
            return s.setAndContinue(rate <= 0 ? STILL : progress > 0.8 ? RESTLESS : BEATING);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
