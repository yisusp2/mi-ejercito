package com.miejercito.mundo.atlas;

/** Azar que depende solo de la semilla y de a quien se le pregunta: el mundo sale igual se mire en el orden que se mire. */
public final class Dice {
    private Dice() {}

    public static int mix(long seed, int a, int b) {
        int h = (int) (seed ^ seed >>> 32) ^ a * 0x1f123bb5 ^ b * 0x5f356495;
        h = (h ^ h >>> 15) * 0x2c1b3c6d;
        h = (h ^ h >>> 12) * 0x297a2d39;
        return h ^ h >>> 15;
    }

    /** De 0 a 1. "n" da valores distintos de la misma pareja. */
    public static double roll(long seed, int a, int b, int n) { return (mix(seed + n * 0x3c6ef372L, a, b) >>> 1) / 2147483648.0; }

    public static int pick(long seed, int a, int b, int n, int sides) { return (int) (roll(seed, a, b, n) * sides); }

    public static double smooth(double a, double b, double v) {
        double t = Math.max(0, Math.min(1, (v - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    /** Ruido suave entre -1 y 1 con el detalle en "size" bloques. */
    public static double wave(long seed, double x, double z, double size) {
        x /= size;
        z /= size;
        int i = (int) Math.floor(x), j = (int) Math.floor(z);
        double u = x - i, v = z - j;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        double a = roll(seed, i, j, 0), b = roll(seed, i + 1, j, 0), c = roll(seed, i, j + 1, 0), d = roll(seed, i + 1, j + 1, 0);
        return 2 * ((a + (b - a) * u) * (1 - v) + (c + (d - c) * u) * v) - 1;
    }
}
