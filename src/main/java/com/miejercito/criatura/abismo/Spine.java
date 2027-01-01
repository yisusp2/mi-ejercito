package com.miejercito.criatura.abismo;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * La espalda: una cadena que pasa por donde ha pasado la cabeza, como una cuerda de la que se tira. La usan el servidor para colocar las
 * cajas de la cola y el cliente para curvar el modelo, asi que se golpea lo que se ve.
 */
public final class Spine {
    /** Distancia entre articulaciones, desde el pecho hasta la punta de la aleta caudal. */
    private static final double[] LENGTH = {3, 3, 3, 2.5, 2.5, 2.3, 2, 1.5, 3.4};
    public static final int JOINTS = 8;
    private static final double MAX_BEND = Math.cos(Math.toRadians(15));

    private final Vec3[] at = new Vec3[LENGTH.length + 1];
    private final float[] yaw = new float[JOINTS], pitch = new float[JOINTS], yawO = new float[JOINTS], pitchO = new float[JOINTS];
    private boolean ready;

    public void reset() { ready = false; }

    public void tick(Vec3 centre, Vec3 forward) {
        at[0] = centre.add(forward.scale(0.5));
        Vec3 back = forward.scale(-1);
        if (ready && at[1].distanceToSqr(at[0].add(back.scale(3))) > 64) ready = false;
        if (!ready) {
            for (int i = 1; i < at.length; i++) at[i] = at[i - 1].add(back.scale(LENGTH[i - 1]));
        } else {
            at[1] = at[0].add(back.scale(LENGTH[0]));
            Vec3 before = back;
            for (int i = 2; i < at.length; i++) {
                Vec3 way = at[i].subtract(at[i - 1]).normalize().add(before.scale(0.04)).normalize();
                double cos = way.dot(before);
                if (cos < MAX_BEND) {
                    // No se dobla mas de lo que da una vertebra
                    Vec3 side = way.subtract(before.scale(cos));
                    double n = side.length();
                    way = n < 1e-4 ? before : before.scale(MAX_BEND).add(side.scale(Math.sqrt(1 - MAX_BEND * MAX_BEND) / n));
                }
                at[i] = at[i - 1].add(way.scale(LENGTH[i - 1]));
                before = way;
            }
        }
        float y0 = yawOf(back), p0 = pitchOf(back);
        for (int i = 0; i < JOINTS; i++) {
            Vec3 way = at[i + 2].subtract(at[i + 1]).normalize();
            float y = yawOf(way), p = pitchOf(way);
            yawO[i] = ready ? yaw[i] : 0;
            pitchO[i] = ready ? pitch[i] : 0;
            yaw[i] = Mth.wrapDegrees(y - y0);
            pitch[i] = p - p0;
            y0 = y;
            p0 = p;
        }
        ready = true;
    }

    /** Guiniada y cabeceo, al modo del juego, de un tramo cuya direccion hacia atras es esa. */
    private static float yawOf(Vec3 back) { return (float) (Mth.atan2(-back.z, -back.x) * Mth.RAD_TO_DEG) - 90; }

    private static float pitchOf(Vec3 back) { return (float) (Mth.atan2(back.y, back.horizontalDistance()) * Mth.RAD_TO_DEG); }

    public boolean ready() { return ready; }

    public Vec3 point(int i) { return at[i]; }

    public float yaw(int joint, float partial) { return Mth.lerp(partial, yawO[joint], yaw[joint]); }

    public float pitch(int joint, float partial) { return Mth.lerp(partial, pitchO[joint], pitch[joint]); }
}
