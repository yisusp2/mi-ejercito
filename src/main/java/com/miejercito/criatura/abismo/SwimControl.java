package com.miejercito.criatura.abismo;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Natacion de un animal de treinta y tantos bloques: no va a un punto, se le da un rumbo y una velocidad. Vira poco a poco, acelera y
 * frena con inercia, mira por delante para no meterse en la roca y, si se queda encerrado, recula.
 */
public class SwimControl extends MoveControl {
    private final DevoradorAbisal beast;
    @Nullable
    private Vec3 goal;
    private double wanted, pace;
    private float turn = 1.6F;
    private Vec3 course = new Vec3(0, 0, 1);
    private int think, trapped, reverse;
    private boolean straight;

    SwimControl(DevoradorAbisal beast) {
        super(beast);
        this.beast = beast;
    }

    /** Nadar hacia un sitio a esa velocidad (bloques por tick), virando como mucho esos grados por tick. */
    void swim(Vec3 goal, double speed, float turn) {
        this.goal = goal;
        this.wanted = speed;
        this.turn = turn;
        straight = false;
    }

    /** Lo mismo, pero sin esquivar: es la carrera de una embestida. */
    void rush(Vec3 goal, double speed, float turn) {
        swim(goal, speed, turn);
        straight = true;
    }

    /** Dejarse llevar hasta pararse. */
    void drift() {
        goal = null;
        wanted = 0;
    }

    double pace() { return pace; }

    boolean trapped() { return trapped > 30 || reverse > 0; }

    @Override
    public boolean hasWanted() { return goal != null; }

    @Override
    public double getSpeedModifier() { return wanted; }

    @Override
    public void tick() {
        Vec3 centre = beast.centre(), facing = beast.forward();
        double target = wanted;
        if (goal != null) {
            Vec3 wish = goal.subtract(centre);
            double far = wish.length();
            wish = far < 0.5 ? facing : wish.scale(1 / far);
            if (straight) course = wish;
            else if (--think <= 0) {
                // Cuanto mas rapido va, mas lejos mira y mas a menudo
                think = pace > 0.3 ? 3 : 5;
                double need = Math.min(15 + pace * 34, Math.max(15, far + 11));
                course = Waters.course(beast.level(), centre, facing, wish, need, beast.ceiling());
            }
            double line = facing.dot(course);
            target *= Mth.clamp(0.35 + 0.65 * line, 0.25, 1);
        }
        boolean nose = beast.noseInRock();
        if (nose && !straight) {
            if (++trapped > 30 && reverse == 0) reverse = 26;
            target = 0;
        } else if (trapped > 0) trapped--;
        float push = 1;
        if (reverse > 0) {
            reverse--;
            target = -0.14;
            push = 2.4F;
            if (reverse == 0) trapped = 0;
        }
        float rate = turn * (nose ? 1.8F : 1);
        float yaw = (float) (Mth.atan2(course.z, course.x) * Mth.RAD_TO_DEG) - 90, pitch = (float) -(Mth.atan2(course.y, course.horizontalDistance()) * Mth.RAD_TO_DEG);
        if (goal == null) {
            yaw = beast.getYRot();
            pitch = beast.getXRot() * 0.5F;
        }
        // El viraje tambien tiene inercia: no arranca ni para de golpe
        beast.spin = Mth.lerp(0.16F, beast.spin, Mth.clamp(Mth.wrapDegrees(yaw - beast.getYRot()) * 0.22F, -rate, rate));
        beast.tilt = Mth.lerp(0.16F, beast.tilt, Mth.clamp((Mth.clamp(pitch, -58, 58) - beast.getXRot()) * 0.20F, -rate * 0.8F, rate * 0.8F));
        beast.setYRot(beast.getYRot() + beast.spin);
        beast.setXRot(Mth.clamp(beast.getXRot() + beast.tilt, -60, 60));
        beast.yBodyRot = beast.getYRot();
        double step = target > pace ? (straight ? 0.045 : 0.0055 + 0.012 * wanted) : 0.010 * push;
        pace += Mth.clamp(target - pace, -step, step);
        beast.setDeltaMovement(beast.forward().scale(pace).add(beast.shove()));
    }

    /** La cabeza y el cuerpo los lleva la natacion; el juego no tiene que enderezarlos. */
    static final class Look extends LookControl {
        private final DevoradorAbisal beast;

        Look(DevoradorAbisal beast) {
            super(beast);
            this.beast = beast;
        }

        @Override
        public void tick() {
            float want = 0;
            if (lookAtCooldown > 0) {
                lookAtCooldown--;
                want = Mth.clamp(Mth.wrapDegrees((float) (Mth.atan2(wantedZ - beast.getZ(), wantedX - beast.getX()) * Mth.RAD_TO_DEG) - 90 - beast.getYRot()), -26, 26);
            }
            float now = Mth.wrapDegrees(beast.yHeadRot - beast.getYRot());
            beast.yHeadRot = beast.getYRot() + now + Mth.clamp(want - now, -2.2F, 2.2F);
        }
    }

    static final class Body extends BodyRotationControl {
        Body(DevoradorAbisal beast) { super(beast); }

        @Override
        public void clientTick() {}
    }
}
