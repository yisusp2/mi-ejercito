package com.miejercito;

import com.miejercito.mundo.via.Link;
import com.miejercito.mundo.via.Path;
import com.miejercito.mundo.via.Rig;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Un vehiculo en marcha por una ruta ya trazada: no busca caminos, avanza por ella. No se guarda con el mundo; quien viaja esta
 * apuntado en {@link Transit}, que lo vuelve a poner donde iba.
 */
public class VehicleEntity extends Entity {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> LOAD = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> PACE = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);

    @Nullable private Rig rig;
    /** Recorrido y punto en el que va; sin recorrido esta parado en su estacion. */
    @Nullable Path path;
    double along, pace, cruise = 0.5;
    /** Hasta donde llega: un poco antes del final si alli ya hay otro. */
    double until;
    /** Lo que se aparta del eje, a su derecha. */
    private double lane;
    private double slipX, slipY, slipZ;
    private int stuck;
    /** Si espera a que vuelva a subir su pasajero. */
    boolean held;
    /** Quien lo lleva: el numero del viaje, o el billete de un jugador. Si nadie responde por el, desaparece. */
    int trip;
    @Nullable java.util.UUID ticket;
    /** El tiempo en que alguien respondio por el. */
    long claimed;
    private float turned;
    /** Veces que algo solido le ha cortado el paso; para las pruebas. */
    static int walls;

    public VehicleEntity(EntityType<? extends VehicleEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    void build(Rig.Kind kind, int people, int style, int seed, String load) {
        entityData.set(KIND, kind.ordinal());
        entityData.set(LOOK, people | (style & 63) << 4 | (seed & 0xfff) << 10);
        entityData.set(LOAD, load);
        rig = null;
        refreshDimensions();
    }

    public Rig.Kind kind() { return Rig.Kind.values()[entityData.get(KIND)]; }

    public Rig rig() {
        if (rig == null) {
            int look = entityData.get(LOOK);
            rig = Rig.of(kind(), look & 15, look >> 4 & 63, look >> 10 & 0xfff, entityData.get(LOAD));
        }
        return rig;
    }

    /** Igual en dos vehiculos que se dibujan igual. */
    public String look() { return entityData.get(KIND) + ":" + entityData.get(LOOK) + ":" + entityData.get(LOAD); }

    /** Bloques por tick, para ruedas, patas y ruidos. */
    public float speed() { return entityData.get(PACE); }

    public static BlockState block(String name) { return CityPiece.state(name); }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, 0);
        entityData.define(LOOK, 0);
        entityData.define(LOAD, "");
        entityData.define(PACE, 0F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key) || LOOK.equals(key) || LOAD.equals(key)) {
            rig = null;
            refreshDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        Rig r = rig();
        return EntityDimensions.fixed((float) Mth.clamp(Math.max(r.width, r.length * 0.55), 1.4, 7), (float) Math.min(5, r.height));
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        Rig r = rig();
        double m = Math.max(r.length, r.width) * 0.75 + 4;
        return new AABB(getX() - m, getY() - 4, getZ() - m, getX() + m, getY() + Math.max(8, r.height * 4), getZ() + m);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) { return d < 220 * 220; }

    // ---------- Marcha ----------

    /** Lo pone en camino. Si estaba parado, arranca desde donde estaba sin saltos. */
    void drive(Path path, double along, double until, double cruise, double lane) {
        boolean stood = tickCount > 0 || this.path != null;
        Vec3 old = position();
        this.path = path;
        this.along = along;
        this.until = Math.min(until, path.length());
        this.cruise = cruise;
        this.lane = lane;
        slipX = slipY = slipZ = 0;
        double[] q = spot();
        if (stood && old.distanceToSqr(q[0], q[1], q[2]) < 30 * 30) {
            slipX = old.x - q[0];
            slipY = old.y - q[1];
            slipZ = old.z - q[2];
        } else {
            setYRot(path.yaw(along, 2));
            yRotO = getYRot();
            pace = along > 20 ? cruise : 0;
        }
        setPos(q[0] + slipX, q[1] + slipY, q[2] + slipZ);
    }

    void park(double x, double y, double z, float yaw) {
        path = null;
        pace = 0;
        moveTo(x, y, z, yaw, 0);
    }

    private double[] spot() {
        double[] p = path.at(along);
        double yaw = Math.toRadians(path.yaw(along, kind().mode == Link.Mode.ROAD ? 2.5 : 8));
        // A su derecha, para dejar sitio a quien viene; en el aire se vuelve al centro al despegar y al posarse
        double off = lane;
        if (kind().mode != Link.Mode.ROAD) off *= Mth.clamp(Math.min(along, path.length() - along) / 60 - 0.4, 0, 1);
        return new double[] {p[0] - Math.cos(yaw) * off, p[1], p[2] - Math.sin(yaw) * off};
    }

    boolean arrived() { return path != null && along >= until - 0.05; }

    double left() { return path == null ? 0 : until - along; }

    @Override
    public void tick() {
        super.tick();
        turned = 0;
        float yaw = getYRot();
        if (level().isClientSide) glide();
        else {
            if (path != null) advance((ServerLevel) level());
            else pace = 0;
            if (Math.abs(pace - speed()) > 0.01 || pace == 0 && speed() != 0) entityData.set(PACE, (float) pace);
            if (level().getGameTime() - claimed > 100 && claimed > 0) retire();
        }
        turned = Mth.wrapDegrees(getYRot() - yaw);
        if (level().isClientSide) noise();
    }

    /** Se va con toda su gente, menos los jugadores, que se quedan donde estan. */
    void retire() {
        for (Entity e : List.copyOf(getPassengers())) {
            e.stopRiding();
            if (!(e instanceof Player)) e.discard();
        }
        discard();
    }

    private void advance(ServerLevel level) {
        Link.Mode mode = kind().mode;
        double want = cruise;
        // En las curvas cerradas y al llegar se afloja
        double reach = mode == Link.Mode.ROAD ? 5 : 26;
        double bend = Math.abs(Mth.wrapDegrees(path.yaw(along + reach, 2) - getYRot()));
        if (mode == Link.Mode.ROAD && bend > 24) want *= Math.max(0.35, 1 - (bend - 24) / 70);
        want = Math.min(want, 0.06 + Math.max(0, until - along) * (mode == Link.Mode.ROAD ? 0.06 : 0.025));
        if (mode != Link.Mode.ROAD) want = Math.min(want, 0.12 + along * 0.02);
        if (tickCount % 4 == 0 && stuck < 400) stuck = obstacle(level) ? stuck + 4 : Math.max(0, stuck - 8);
        // Espera a que se aparten; si no hay manera, pasa despacio entre la gente
        if (stuck > 0 && stuck < 160) want = 0;
        else if (stuck >= 160) {
            want = Math.min(want, 0.12);
            if (stuck >= 260) stuck = 0;
        }
        pace += Mth.clamp(want - pace, -0.06, mode == Link.Mode.ROAD ? 0.018 : 0.012);
        if (held) pace = Math.max(0, pace - 0.05);
        if (pace < 0) pace = 0;
        double[] next = path.at(along + 24);
        // Sin terreno delante no se sigue
        if (!level.isLoaded(BlockPos.containing(next[0], next[1], next[2]))) pace = 0;
        along = Math.min(until, along + pace);
        slipX *= 0.94;
        slipY *= 0.94;
        slipZ *= 0.94;
        double[] q = spot();
        double y = q[1];
        if (mode == Link.Mode.ROAD) y = getY() + (floor(level, q[0], q[1], q[2]) - getY()) * 0.3;
        else if (mode == Link.Mode.SEA) y = q[1] - 0.12;
        else y += slipY;
        float yaw = path.yaw(along, mode == Link.Mode.ROAD ? 2.5 : 8), turn = Mth.clamp(Mth.wrapDegrees(yaw - getYRot()), -6, 6);
        setYRot(getYRot() + turn * 0.5F);
        setXRot(mode == Link.Mode.SEA ? 0 : Mth.clamp(path.pitch(along, mode == Link.Mode.ROAD ? 2 : 10), -14, 14));
        setPos(q[0] + slipX, y, q[2] + slipZ);
    }

    /** El suelo de verdad bajo las ruedas, si esta a mano; si no, el de la ruta. */
    private double floor(ServerLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 1; k >= -2; k--) {
            p.set(Mth.floor(x), Mth.floor(y + 0.01) + k, Mth.floor(z));
            BlockState s = level.getBlockState(p);
            if (s.isAir() || s.is(net.minecraft.tags.BlockTags.LEAVES)) continue;
            VoxelShape shape = s.getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            double top = p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            return top > y + 1.3 ? y : top;
        }
        return y;
    }

    private boolean obstacle(ServerLevel level) {
        Rig r = rig();
        double front = r.length / 2 + (r.drafts.isEmpty() ? 1 : 3.4);
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot()), at = position().add(ahead.scale(front + 1.2));
        if (kind().mode == Link.Mode.ROAD) {
            BlockPos p = BlockPos.containing(at.x, at.y + 1.5, at.z);
            BlockState s = level.getBlockState(p);
            if (!s.getCollisionShape(level, p).isEmpty() && !s.is(net.minecraft.tags.BlockTags.LEAVES) && level.getBlockState(p.above()).isSuffocating(level, p.above())) {
                if (stuck == 0) {
                    walls++;
                    com.mojang.logging.LogUtils.getLogger().debug("Un {} se topa con {} en {}", kind().label, s, p);
                }
                return true;
            }
        }
        for (Entity e : level.getEntities(this, new AABB(at, at).inflate(1.6 + Math.min(6, pace * 4), 1.5, 1.6 + Math.min(6, pace * 4)).move(0, 1, 0), e -> e.isAlive() && e.getRootVehicle() != this && !e.isSpectator())) {
            if (e instanceof VehicleEntity v) {
                // A quien viene de frente se le deja su lado; detras de quien va delante, se espera
                if (v.kind().mode == kind().mode && Math.abs(Mth.wrapDegrees(v.getYRot() - getYRot())) < 60 && ahead.dot(v.position().subtract(position())) > 1) return true;
            } else if (e instanceof LivingEntity && e.getVehicle() == null) {
                Vec3 d = e.position().subtract(position());
                if (ahead.dot(d) > 0 && Math.abs(ahead.x * d.z - ahead.z * d.x) < r.width / 2 + 0.5) return true;
            }
        }
        return false;
    }

    // ---------- En el cliente ----------

    private int steps;
    private double toX, toY, toZ;
    private float toYaw, toPitch;

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int n, boolean teleport) {
        toX = x;
        toY = y;
        toZ = z;
        toYaw = yaw;
        toPitch = pitch;
        steps = 4;
    }

    private void glide() {
        if (steps <= 0) return;
        setPos(getX() + (toX - getX()) / steps, getY() + (toY - getY()) / steps, getZ() + (toZ - getZ()) / steps);
        setYRot(getYRot() + Mth.wrapDegrees(toYaw - getYRot()) / steps);
        setXRot(getXRot() + (toPitch - getXRot()) / steps);
        steps--;
    }

    private void noise() {
        float v = speed();
        if (v < 0.05F) return;
        Link.Mode mode = kind().mode;
        if (mode == Link.Mode.ROAD) {
            if (tickCount % Math.max(4, (int) (3.2F / v)) == 0) level().playLocalSound(getX(), getY(), getZ(), SoundEvents.HORSE_STEP, SoundSource.NEUTRAL, 0.5F, 0.9F + random.nextFloat() * 0.2F, false);
            if (!rig().wheels.isEmpty() && tickCount % 26 == 0) level().playLocalSound(getX(), getY(), getZ(), SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.NEUTRAL, 0.12F, 0.5F + random.nextFloat() * 0.2F, false);
        } else if (mode == Link.Mode.SEA) {
            if (tickCount % 34 == 0) level().playLocalSound(getX(), getY(), getZ(), SoundEvents.PLAYER_SWIM, SoundSource.NEUTRAL, 0.3F, 0.6F, false);
        } else if (tickCount % 50 == 0) level().playLocalSound(getX(), getY(), getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.NEUTRAL, 0.3F, 0.5F, false);
    }

    // ---------- Pasajeros ----------

    /** La tripulacion ocupa los primeros asientos; los jugadores, los que siguen. */
    private int seat(Entity who) {
        int crew = 0, players = 0, mine = -1;
        boolean player = who instanceof Player;
        for (Entity e : getPassengers()) {
            if (e == who) mine = e instanceof Player ? players : crew;
            if (e instanceof Player) players++;
            else crew++;
        }
        return player ? crew + Math.max(0, mine) : Math.max(0, mine);
    }

    /** Donde queda un asiento, ya girado. */
    Vec3 place(int n) {
        Rig r = rig();
        Rig.Seat s = r.seats.get(Math.min(n, r.seats.size() - 1));
        return new Vec3(s.x(), s.y(), s.z()).xRot(getXRot() * Mth.DEG_TO_RAD).yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        if (!hasPassenger(rider)) return;
        int n = seat(rider);
        Vec3 at = place(n);
        move.accept(rider, getX() + at.x, getY() + at.y, getZ() + at.z);
        if (rider instanceof Player) {
            rider.setYRot(rider.getYRot() + turned);
            rider.setYHeadRot(rider.getYHeadRot() + turned);
        } else {
            float yaw = getYRot() + rig().seats.get(Math.min(n, rig().seats.size() - 1)).turn();
            rider.setYRot(yaw);
            rider.setYHeadRot(yaw);
            rider.setYBodyRot(yaw);
        }
    }

    @Override
    public void onPassengerTurned(Entity rider) {
        if (rider instanceof Player p) p.setYBodyRot(getYRot());
    }

    @Override
    protected boolean canAddPassenger(Entity e) { return getPassengers().size() < rig().seats.size(); }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity who) {
        Vec3 side = Voyages.landing(this, who);
        if (side != null) return side;
        Vec3 right = Vec3.directionFromRotation(0, getYRot() + 90).scale(rig().width / 2 + 0.9);
        for (int k = 1; k >= -1; k -= 2) {
            Vec3 at = position().add(right.scale(k));
            BlockPos p = BlockPos.containing(at);
            for (int y = 1; y >= -2; y--) {
                BlockPos q = p.above(y);
                if (level().getBlockState(q).getCollisionShape(level(), q).isEmpty() && level().getBlockState(q.above()).getCollisionShape(level(), q.above()).isEmpty() && level().getBlockState(q.below()).isFaceSturdy(level(), q.below(), net.minecraft.core.Direction.UP))
                    return new Vec3(at.x, q.getY(), at.z);
            }
        }
        return position().add(0, kind().mode == Link.Mode.ROAD ? 0.2 : 1.2, 0);
    }

    @Override
    public boolean isPickable() { return !isRemoved(); }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean displayFireAnimation() { return false; }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isPassenger()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) Voyages.touch(p, this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public net.minecraft.network.chat.Component getName() { return net.minecraft.network.chat.Component.literal(kind().label); }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
