package com.miejercito.mundo.terreno;

/** Ruido de gradiente sin tablas ni repeticion: depende solo de la semilla y de las coordenadas del mundo. */
final class Noise {
    private Noise() {}

    static int mix(int seed, int x, int z) {
        int h = seed ^ x * 0x1f123bb5 ^ z * 0x5f356495;
        h = (h ^ h >>> 15) * 0x2c1b3c6d;
        h = (h ^ h >>> 12) * 0x297a2d39;
        return h ^ h >>> 15;
    }

    /** Un numero de 0 a 1 fijo para esa celda. "n" da valores distintos de la misma celda. */
    static double rand(int seed, int x, int z, int n) {
        return (mix(seed + n * 0x3c6ef372, x, z) >>> 1) / (double) 0x7fffffff;
    }

    static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    static double smooth(double a, double b, double v) {
        double t = (v - a) / (b - a);
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return t * t * (3 - 2 * t);
    }

    static double lerp(double t, double a, double b) { return a + (b - a) * t; }

    static double clamp(double v, double a, double b) { return v < a ? a : Math.min(v, b); }

    private static final double UNIT = 1 / 1.45;
    private static final double[] GX = new double[16], GZ = new double[16];

    static {
        for (int i = 0; i < 16; i++) {
            GX[i] = Math.cos(Math.PI * (i + 0.5) / 8) * 1.45;
            GZ[i] = Math.sin(Math.PI * (i + 0.5) / 8) * 1.45;
        }
    }

    private static double grad(int hash, double x, double z) {
        int i = hash >>> 9 & 15;
        return GX[i] * x + GZ[i] * z;
    }

    /** Ruido plano, mas o menos entre -1 y 1, con el detalle en una unidad. */
    static double at(int seed, double px, double pz) {
        // Cada ruido con su giro: asi no se notan los ejes de la malla
        int turn = seed * 0x9E3779B1 >>> 28;
        double x = px * GX[turn] * UNIT - pz * GZ[turn] * UNIT, z = px * GZ[turn] * UNIT + pz * GX[turn] * UNIT;
        int xi = floor(x), zi = floor(z);
        double xf = x - xi, zf = z - zi;
        double u = xf * xf * xf * (xf * (xf * 6 - 15) + 10), v = zf * zf * zf * (zf * (zf * 6 - 15) + 10);
        double a = grad(mix(seed, xi, zi), xf, zf), b = grad(mix(seed, xi + 1, zi), xf - 1, zf);
        double c = grad(mix(seed, xi, zi + 1), xf, zf - 1), d = grad(mix(seed, xi + 1, zi + 1), xf - 1, zf - 1);
        double top = a + (b - a) * u;
        return top + (c + (d - c) * u - top) * v;
    }

    /** El mismo, con la longitud de onda en bloques. */
    static double wave(int seed, double x, double z, double length) { return at(seed, x / length, z / length); }

    static double fbm(int seed, double x, double z, double length, int octaves) {
        double sum = 0, amp = 1, norm = 0, f = 1 / length;
        for (int i = 0; i < octaves; i++) {
            sum += amp * at(seed + i * 1013, x * f, z * f);
            norm += amp;
            amp *= 0.5;
            f *= 2.03;
        }
        return sum / norm;
    }

    /** Crestas afiladas de 0 a 1; las octavas finas solo salen en lo alto, como en la roca erosionada. */
    static double ridged(int seed, double x, double z, double length, int octaves) {
        double sum = 0, amp = 0.55, weight = 1, norm = 0, f = 1 / length;
        for (int i = 0; i < octaves; i++) {
            double r = 1 - Math.min(1, Math.abs(at(seed + i * 1013, x * f, z * f)) * 1.7);
            r *= r * weight;
            sum += r * amp;
            norm += amp;
            weight = clamp(r * 1.8, 0, 1);
            amp *= 0.52;
            f *= 2.07;
        }
        return sum / norm;
    }

    private static double grad3(int hash, double x, double y, double z) {
        int h = hash >>> 9 & 15;
        double u = h < 8 ? x : y, v = h < 4 ? y : h == 12 || h == 14 ? x : z;
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    static double at3(int seed, double px, double py, double pz) {
        // Girado, para que los ejes de la malla no dibujen paredes rectas
        double x = 0.36 * px + 0.48 * py - 0.8 * pz, y = -0.8 * px + 0.6 * py, z = 0.48 * px + 0.64 * py + 0.6 * pz;
        int xi = floor(x), yi = floor(y), zi = floor(z);
        double xf = x - xi, yf = y - yi, zf = z - zi;
        double u = xf * xf * xf * (xf * (xf * 6 - 15) + 10), v = yf * yf * yf * (yf * (yf * 6 - 15) + 10),
                w = zf * zf * zf * (zf * (zf * 6 - 15) + 10);
        int s0 = seed + yi * 0x2545f491, s1 = s0 + 0x2545f491;
        double a = lerp(u, grad3(mix(s0, xi, zi), xf, yf, zf), grad3(mix(s0, xi + 1, zi), xf - 1, yf, zf));
        double b = lerp(u, grad3(mix(s1, xi, zi), xf, yf - 1, zf), grad3(mix(s1, xi + 1, zi), xf - 1, yf - 1, zf));
        double c = lerp(u, grad3(mix(s0, xi, zi + 1), xf, yf, zf - 1), grad3(mix(s0, xi + 1, zi + 1), xf - 1, yf, zf - 1));
        double d = lerp(u, grad3(mix(s1, xi, zi + 1), xf, yf - 1, zf - 1),
                grad3(mix(s1, xi + 1, zi + 1), xf - 1, yf - 1, zf - 1));
        return lerp(w, lerp(v, a, b), lerp(v, c, d));
    }
}
