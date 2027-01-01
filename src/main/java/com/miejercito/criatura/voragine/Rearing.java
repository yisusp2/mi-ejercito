package com.miejercito.criatura.voragine;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * La parte del cuerpo que esta fuera de la tierra: nace de un punto fijo del suelo y se dobla segun una lista de inclinaciones, de la base a la
 * nuca. Cambiar de postura es pasar de una lista a otra; como el resto del camino no se toca, el cuerpo sigue entero.
 */
final class Rearing {
    /** Alzada con la cabeza colgando; golpe corto, medio y largo; tendida en el suelo; y el salto de la emergencia rapida. */
    static final float[] HIGH = {88, 87, 80, 58, 16, -30, -52}, COIL = {92, 94, 88, 64, 24, -20, -38}, NEAR = {91, 109, 94, 50, 6, -38, -82}, MIDDLE = {84, 82, 67, 40, 4, -35, -65}, LONG = {71, 55, 37, 18, -1, -19, -35},
            FLAT = {65, 40, 18, 3, -6, -8, -1}, LEAP = {84, 80, 66, 34, -6, -44, -68, -78};
    static final double LONG_NECK = 72, LONG_LEAP = 84;

    private final Individual me;
    final long base;
    final Vec3 foot, root;
    final double most;
    double yaw, goal, ext;
    private float[] from, to;
    private double bendFrom, bendTo;
    private int t, span = 1;

    Rearing(Individual me, float[] shape, double most) {
        this.me = me;
        this.most = most;
        base = me.track.last() - 1;
        foot = me.track.point(base * Track.STEP);
        root = me.track.way(base * Track.STEP - 3);
        yaw = goal = me.track.turn(base * Track.STEP);
        ext = me.track.head - base * Track.STEP;
        from = to = shape;
        t = span;
    }

    void pose(float[] shape, double bend, int ticks) {
        from = shape();
        bendFrom = bend();
        to = shape;
        bendTo = bend;
        t = 0;
        span = Math.max(1, ticks);
    }

    private double ease() {
        double x = Math.min(1, t / (double) span);
        return x * x * (3 - 2 * x);
    }

    private double bend() { return Mth.lerp(ease(), bendFrom, bendTo); }

    private float[] shape() {
        float[] out = new float[to.length];
        for (int i = 0; i < out.length; i++) out[i] = (float) Mth.lerp(ease(), from[i], to[i]);
        return out;
    }

    static float[] mix(float[] a, float[] b, double k) {
        float[] out = new float[a.length];
        for (int i = 0; i < out.length; i++) out[i] = (float) Mth.lerp(k, a[i], b[i]);
        return out;
    }

    private static Vec3 way(float[] shape, double yaw, double bend, double u) {
        double k = Mth.clamp(u, 0, 1) * (shape.length - 1);
        int i = Math.min(shape.length - 2, (int) k);
        double pitch = Math.toRadians(Mth.lerp(k - i, shape[i], shape[i + 1])), y = Math.toRadians(yaw + bend * u * u);
        return new Vec3(-Math.sin(y) * Math.cos(pitch), Math.sin(pitch), Math.cos(y) * Math.cos(pitch));
    }

    /** Al salir de la tierra sigue como viene por debajo, y de ahi pasa poco a poco a la postura: asi no se quiebra a ras de suelo. */
    private Vec3 lean(float[] shape, double bend, double s) {
        Vec3 d = way(shape, yaw, bend, s / most);
        double k = Mth.clamp(s / 18, 0, 1);
        return k >= 1 ? d : root.lerp(d, k * k * (3 - 2 * k)).normalize();
    }

    /** Donde quedaria el morro con esa postura, y hacia donde miraria. */
    Vec3[] snout(float[] shape, double bend) {
        Vec3 p = foot, d = Vec3.ZERO;
        for (double s = 1; s < most; s += 2) p = p.add((d = lean(shape, bend, s)).scale(2));
        return new Vec3[] {p.add(d.scale(Anatomy.SKULL * 0.75)), d};
    }

    /** De las posturas de golpe, la que lleva el morro mas cerca del blanco. */
    float[] strike(Vec3 target) {
        float[] best = MIDDLE;
        double least = 1e9;
        for (int i = 0; i <= 16; i++) {
            float[] s = i <= 8 ? mix(NEAR, MIDDLE, i / 8.0) : mix(MIDDLE, LONG, (i - 8) / 8.0);
            double gap = snout(s, 0)[0].distanceToSqr(target);
            if (gap < least) {
                least = gap;
                best = s;
            }
        }
        return best;
    }

    /** Ajusta una postura tendida a la altura del suelo que va a tocar. */
    float[] settle(net.minecraft.world.level.Level level, float[] shape, double bend) {
        float[] best = shape;
        double least = 1e9;
        for (int i = -4; i <= 4; i++) {
            float[] s = shape.clone();
            for (int k = 1; k < s.length; k++) s[k] += i * 3.5F;
            Vec3 p = snout(s, bend)[0];
            int y = Ground.top(level, p.x, p.z);
            double gap = y == Ground.NONE ? Math.abs(i) : Math.abs(p.y - (y + 6)) + Math.abs(i) * 0.3;
            if (gap < least) {
                least = gap;
                best = s;
            }
        }
        return best;
    }

    /** Un tick: 'grow' es lo que sale ahora de la tierra, y 'turn' los grados que puede girar la base. */
    void tick(double grow, double turn) {
        boolean still = grow == 0 && t >= span && Math.abs(Mth.wrapDegrees(goal - yaw)) < 0.05;
        ext = Math.min(most, ext + grow);
        yaw += Mth.clamp(Mth.wrapDegrees(goal - yaw), -turn, turn);
        if (t < span) t++;
        if (still) return;
        float[] shape = shape();
        double bend = bend();
        Vec3 p = foot, d = me.dir;
        int n = (int) Math.floor(ext / Track.STEP) + 1;
        for (int i = 1; i <= n; i++) {
            d = lean(shape, bend, (i - 0.5) * Track.STEP);
            p = p.add(d.scale(Track.STEP));
            me.track.set(base + i, p.x, p.y, p.z, yaw + bend * Math.pow(i * Track.STEP / most, 2));
        }
        me.track.cut(base + n);
        me.track.head = base * Track.STEP + Math.min(ext, n * Track.STEP - 1e-6);
        me.dir = d;
    }

    boolean posed() { return t >= span; }

    boolean out() { return ext >= most - 0.01; }
}
