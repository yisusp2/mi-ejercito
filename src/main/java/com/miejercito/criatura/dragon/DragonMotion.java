package com.miejercito.criatura.dragon;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Como se mueve el cuerpo. En tierra gira con peso; en el aire se le da un rumbo y una velocidad, y vira, sube y frena con inercia
 * mirando por delante para no chocar. El jinete maneja el mismo vuelo con otros mandos.
 */
public final class DragonMotion extends MoveControl {
    private final DragonSombrio dragon;
    @Nullable
    private Vec3 goal;
    private double wanted;
    private boolean hover, straight;
    /** Velocidad de avance (bloques por tick) y giro, ya con inercia. */
    double pace;
    private float spin, tilt;
    private Vec3 course = new Vec3(0, 0, 1);
    private int think;

    DragonMotion(DragonSombrio dragon) {
        super(dragon);
        this.dragon = dragon;
    }

    /** Volar hacia un punto a esa velocidad. */
    void fly(Vec3 to, double speed) {
        goal = to;
        wanted = speed * DragonConfig.get(DragonConfig.FLIGHT);
        hover = straight = false;
    }

    /** Lo mismo sin esquivar nada: una pasada de ataque o los ultimos metros antes de posarse. */
    void dive(Vec3 to, double speed) {
        fly(to, speed);
        straight = true;
    }

    /** Quedarse en el aire junto a un punto. */
    void hold(Vec3 at) {
        goal = at;
        hover = true;
        straight = false;
    }

    void rest() {
        goal = null;
        operation = Operation.WAIT;
    }

    void kick(double speed) { pace = Math.max(pace, speed); }

    @Override
    public boolean hasWanted() { return dragon.isFlying() ? goal != null : super.hasWanted(); }

    @Override
    public void tick() {
        if (dragon.ridden()) {
            operation = Operation.WAIT;
            return;
        }
        if (dragon.isFlying()) air();
        else {
            pace = dragon.getDeltaMovement().horizontalDistance();
            ground();
        }
    }

    // ---------- Tierra ----------

    private void ground() {
        if (operation == Operation.JUMPING) {
            dragon.setSpeed((float) (speedModifier * dragon.getAttributeValue(Attributes.MOVEMENT_SPEED)));
            if (dragon.onGround()) operation = Operation.WAIT;
            return;
        }
        if (operation != Operation.MOVE_TO || dragon.getAct().planted()) {
            dragon.setZza(0);
            return;
        }
        operation = Operation.WAIT;
        double dx = wantedX - dragon.getX(), dy = wantedY - dragon.getY(), dz = wantedZ - dragon.getZ(), flat = dx * dx + dz * dz;
        if (flat + dy * dy < 2.5E-7) {
            dragon.setZza(0);
            return;
        }
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90, off = Math.abs(Mth.wrapDegrees(want - dragon.getYRot()));
        // Cuanto mas grande, mas le cuesta darse la vuelta
        float most = (dragon.getTarget() != null ? 11 : 7) + (1 - dragon.size()) * 16;
        turn(want, most);
        float speed = (float) (speedModifier * dragon.getAttributeValue(Attributes.MOVEMENT_SPEED));
        dragon.setSpeed(speed * (off > 80 ? 0.25F : 1 - off / 150));
        if (dy > dragon.maxUpStep() && flat < Math.max(1, dragon.getBbWidth()) * 1.6 || dragon.horizontalCollision && dy > 0.4) {
            dragon.getJumpControl().jump();
            operation = Operation.JUMPING;
        }
    }

    /** Gira el cuerpo hacia un rumbo sin pasar de esos grados por tick, entrando y saliendo del giro con suavidad. */
    void turn(float want, float most) {
        float off = Mth.wrapDegrees(want - dragon.getYRot());
        spin = Mth.lerp(0.45F, spin, Mth.clamp(off * 0.35F, -most, most));
        if (Math.abs(off) < 0.6F) spin = off;
        dragon.setYRot(Mth.wrapDegrees(dragon.getYRot() + spin));
        dragon.yBodyRot = dragon.getYRot();
    }

    /** Encara un punto desde donde esta. Dice si ya lo tiene delante. */
    boolean face(Vec3 at, float within) {
        double dx = at.x - dragon.getX(), dz = at.z - dragon.getZ();
        if (dx * dx + dz * dz < 0.5) return true;
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
        turn(want, 9 + (1 - dragon.size()) * 16);
        return Math.abs(Mth.wrapDegrees(want - dragon.getYRot())) < within;
    }

    // ---------- Aire ----------

    private void air() {
        dragon.setZza(0);
        DragonAct act = dragon.getAct();
        if (act == DragonAct.LAND || act == DragonAct.TAKEOFF && dragon.getActTime() < 8) return;
        Vec3 at = dragon.centre();
        if (goal == null) {
            goal = at.add(dragon.forward().scale(4));
            hover = true;
        }
        Vec3 wish = goal.subtract(at);
        double far = wish.length();
        if (hover && far < 5 || far < 0.6) {
            // Parado en el aire: corrige el sitio sin girar
            pace *= 0.88;
            Vec3 to = wish.scale(0.06);
            if (to.length() > 0.28) to = to.normalize().scale(0.28);
            dragon.setDeltaMovement(dragon.getDeltaMovement().scale(0.86).add(to.scale(0.45)));
            level(0);
            if (dragon.getTarget() != null) face(dragon.getTarget().position(), 5);
            return;
        }
        wish = wish.scale(1 / far);
        if (straight) course = wish;
        else if (--think <= 0) {
            think = pace > 0.5 ? 3 : 5;
            course = course(at, wish, Math.min(far, 10 + pace * 20));
        }
        float want = (float) (Mth.atan2(course.z, course.x) * Mth.RAD_TO_DEG) - 90, off = Mth.wrapDegrees(want - dragon.getYRot());
        float most = (float) Mth.clamp(7.5 - pace * 4, 3, 7.5) * (straight ? 1.5F : 1);
        turn(want, most);
        level((float) (-Mth.atan2(course.y, course.horizontalDistance()) * Mth.RAD_TO_DEG));
        // Si tiene que dar la vuelta, primero frena
        double target = wanted * Mth.clamp(1 - Math.abs(off) / 130, 0.28, 1);
        if (!straight && far < 12) target = Math.min(target, 0.12 + far * 0.05);
        pace = Mth.clamp(target, pace - 0.035, pace + 0.022);
        push(course, 0.16);
    }

    private void level(float pitch) {
        tilt = Mth.lerp(0.25F, tilt, Mth.clamp((Mth.clamp(pitch, -50, 55) - dragon.getXRot()) * 0.3F, -4, 4));
        dragon.setXRot(Mth.clamp(dragon.getXRot() + tilt, -50, 60));
    }

    /** La velocidad va detras del cuerpo: al virar, derrapa un poco. */
    private void push(Vec3 to, double grip) {
        Vec3 ahead = dragon.forward();
        // En horizontal manda el cuerpo; en vertical, el rumbo, para no tener que encabritarse al subir
        double flat = Math.sqrt(Math.max(0.05, 1 - to.y * to.y));
        Vec3 want = new Vec3(ahead.x, 0, ahead.z).normalize().scale(pace * flat).add(0, pace * to.y, 0), now = dragon.getDeltaMovement();
        dragon.setDeltaMovement(now.add(want.subtract(now).scale(grip)));
    }

    /** El rumbo libre mas parecido al que quiere: prueba por encima, por los lados y, si no hay mas remedio, da la vuelta. */
    private Vec3 course(Vec3 at, Vec3 wish, double reach) {
        reach = Math.max(6, reach);
        if (clear(at, wish, reach)) return wish;
        Vec3 best = null;
        double score = -9;
        for (int up = 0; up <= 75; up += 25) {
            for (int side = 0; side <= 120; side += 30) {
                if (up + side == 0) continue;
                for (int s = -1; s <= 1; s += 2) {
                    if (side == 0 && s > 0) continue;
                    Vec3 flat = new Vec3(wish.x, 0, wish.z);
                    if (flat.lengthSqr() < 1e-4) flat = dragon.forward();
                    Vec3 to = flat.normalize().yRot(side * s * Mth.DEG_TO_RAD);
                    double a = up * Mth.DEG_TO_RAD;
                    to = new Vec3(to.x * Math.cos(a), Math.sin(a), to.z * Math.cos(a));
                    double value = to.dot(wish) + course.dot(to) * 0.35;
                    if (value > score && clear(at, to, reach)) {
                        score = value;
                        best = to;
                    }
                }
            }
        }
        // Encerrado entre ramas: hacia arriba, apartandolas
        if (best == null) dragon.squeeze = Math.max(dragon.squeeze, 30);
        return best == null ? new Vec3(0, 1, 0) : best;
    }

    private boolean clear(Vec3 at, Vec3 to, double reach) {
        Vec3 side = new Vec3(-to.z, 0, to.x).scale(dragon.getBbWidth() * 0.75), end = at.add(to.scale(reach));
        return open(at, end) && open(at.add(side), end.add(side)) && open(at.subtract(side), end.subtract(side)) && open(at.add(0, -dragon.getBbHeight() * 0.5, 0), end.add(0, -dragon.getBbHeight() * 0.4, 0));
    }

    private boolean open(Vec3 a, Vec3 b) { return dragon.level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, dragon)).getType() == HitResult.Type.MISS; }

    /** Altura del terreno (o de las copas) mas alta entre aqui y alli. */
    static double ridge(Level level, Vec3 from, Vec3 to) {
        double top = level.getMinBuildHeight();
        for (int i = 0; i <= 4; i++) {
            Vec3 p = from.lerp(to, i / 4.0);
            BlockPos at = BlockPos.containing(p);
            if (level.hasChunkAt(at)) top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()));
        }
        return top;
    }

    // ---------- Con jinete (en el ordenador del jugador) ----------

    /** Mandos del jinete: subir, bajar y apretar el paso. */
    public boolean up, down, fast;
    private double rideSpeed;
    private Vec3 drift = Vec3.ZERO;
    private int grace;

    /** Recien despegado: el primer impulso. */
    void launch() {
        Vec3 f = Vec3.directionFromRotation(0, dragon.getYRot());
        rideSpeed = 0.34;
        drift = f.scale(0.34).add(0, 0.58, 0);
        grace = 14;
    }

    double rideSpeed() { return rideSpeed; }

    /**
     * Vuelo con jinete. Se dirige con la mirada y el cuerpo la sigue a su ritmo; batir las alas acelera, en picado gana velocidad y al subir
     * la pierde, y sin tocar nada planea. Dice si ha tocado tierra.
     */
    boolean ride(Player rider) {
        double power = DragonConfig.get(DragonConfig.FLIGHT), top = (fast ? 1.08 : 0.82) * power;
        float ahead = rider.zza, look = Mth.clamp(rider.getXRot(), -62, 68);
        boolean moving = rideSpeed > 0.16 || ahead > 0;
        float want = rider.getYRot() - rider.xxa * 28, most = (float) Mth.clamp(6.5 - rideSpeed * 2.6, 2.6, 6.5), off = Mth.wrapDegrees(want - dragon.getYRot());
        spin = Mth.lerp(0.22F, spin, Mth.clamp(off * 0.16F, -most, most));
        dragon.setYRot(Mth.wrapDegrees(dragon.getYRot() + spin));
        dragon.yBodyRot = dragon.yHeadRot = dragon.getYRot();
        float nose = moving ? look - (up ? 26 : 0) + (down ? 30 : 0) : 0;
        tilt = Mth.lerp(0.2F, tilt, Mth.clamp((Mth.clamp(nose, -58, 70) - dragon.getXRot()) * 0.16F, -4.2F, 4.2F));
        dragon.setXRot(dragon.getXRot() + tilt);
        double fall = Math.sin(dragon.getXRot() * Mth.DEG_TO_RAD);
        // El peso: cuesta abajo acelera, cuesta arriba frena
        rideSpeed += fall > 0 ? fall * 0.021 : fall * 0.010;
        if (ahead > 0 && rideSpeed < top) rideSpeed = Math.min(top, rideSpeed + 0.017 * power);
        else if (ahead < 0) rideSpeed -= 0.030;
        else if (rideSpeed > 0.34) rideSpeed -= 0.0032;
        if (ahead > 0) rideSpeed = Math.max(rideSpeed, 0.30);
        if (rideSpeed > top) rideSpeed -= (rideSpeed - top) * 0.02;
        rideSpeed = Mth.clamp(rideSpeed, 0, 1.6 * power);
        Vec3 to = dragon.forward().scale(rideSpeed);
        if (!moving || rideSpeed < 0.24) to = to.add(0, up ? 0.30 : down ? -0.34 : 0, 0);
        else to = to.add(0, up ? 0.10 : down ? -0.12 : 0, 0);
        drift = drift.add(to.subtract(drift).scale(grace > 0 ? 0.07 : 0.15));
        dragon.setDeltaMovement(drift);
        if (grace > 0) grace--;
        return false;
    }

    /** Despues de moverse: lo que ha frenado el suelo o una pared. */
    boolean touched(Vec3 before) {
        Vec3 real = dragon.position().subtract(before);
        if (dragon.horizontalCollision) {
            rideSpeed *= 0.55;
            drift = new Vec3(real.x, drift.y, real.z);
        }
        if (dragon.verticalCollision) drift = new Vec3(drift.x, Math.max(-0.05, Math.min(real.y, 0.05)), drift.z);
        return grace == 0 && dragon.verticalCollisionBelow && (rideSpeed < 0.62 || down);
    }

    float spin() { return spin; }

    /** La cabeza mira donde le digan; el cuerpo ya lo llevan los de arriba. */
    static final class Look extends LookControl {
        private final DragonSombrio dragon;

        Look(DragonSombrio dragon) {
            super(dragon);
            this.dragon = dragon;
        }

        @Override
        public void tick() {
            if (dragon.ridden()) return;
            float yaw = dragon.getYRot(), pitch = 0;
            if (lookAtCooldown > 0) {
                lookAtCooldown--;
                double dx = wantedX - dragon.getX(), dz = wantedZ - dragon.getZ(), dy = wantedY - (dragon.getY() + dragon.getStage().back * 0.75 * dragon.size());
                if (dx * dx + dz * dz > 0.3) {
                    yaw += Mth.clamp(Mth.wrapDegrees((float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90 - yaw), -65, 65);
                    pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
                }
            }
            dragon.yHeadRot = rotateTowards(dragon.yHeadRot, yaw, dragon.getTarget() != null ? 14 : 7);
            dragon.setAim(Mth.approachDegrees(dragon.aim(), Mth.clamp(pitch, -45, 50), dragon.getTarget() != null ? 9 : 4));
        }
    }

    /** El cuerpo no gira por su cuenta detras de la cabeza. */
    static final class Body extends BodyRotationControl {
        private final DragonSombrio dragon;

        Body(DragonSombrio dragon) {
            super(dragon);
            this.dragon = dragon;
        }

        @Override
        public void clientTick() { dragon.yBodyRot = dragon.getYRot(); }
    }
}
