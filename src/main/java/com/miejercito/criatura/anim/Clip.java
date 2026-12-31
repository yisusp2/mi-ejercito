package com.miejercito.criatura.anim;

/** Un gesto: curvas suaves por canal, escritas como "HEAD 0:0 6:-20 14:5 20:0" (tick:valor), una linea por canal. */
public final class Clip {
    public final int length;
    final boolean loop;
    private final float[][] times = new float[Channel.COUNT][], values = new float[Channel.COUNT][];

    private Clip(int length, boolean loop) {
        this.length = length;
        this.loop = loop;
    }

    public static Clip of(int length, String... curves) { return parse(length, false, curves); }

    public static Clip loop(int length, String... curves) { return parse(length, true, curves); }

    private static Clip parse(int length, boolean loop, String[] curves) {
        Clip clip = new Clip(length, loop);
        for (String curve : curves) {
            String[] words = curve.trim().split("\\s+");
            int c = Channel.valueOf(words[0]).ordinal();
            float[] t = clip.times[c] = new float[words.length - 1], v = clip.values[c] = new float[words.length - 1];
            for (int i = 1; i < words.length; i++) {
                int cut = words[i].indexOf(':');
                t[i - 1] = Float.parseFloat(words[i].substring(0, cut));
                v[i - 1] = Float.parseFloat(words[i].substring(cut + 1));
            }
        }
        return clip;
    }

    boolean over(float time) { return !loop && time >= length; }

    /** Suma el gesto, con ese peso, a la postura. */
    void add(float time, float weight, float[] out) {
        if (weight <= 0) return;
        if (loop) time %= length;
        for (int c = 0; c < times.length; c++) if (times[c] != null) out[c] += weight * sample(times[c], values[c], time);
    }

    /** Curva cubica que pasa por las claves sin rebasarlas. */
    private static float sample(float[] t, float[] v, float x) {
        int n = t.length;
        if (x <= t[0]) return v[0];
        if (x >= t[n - 1]) return v[n - 1];
        int i = 0;
        while (x > t[i + 1]) i++;
        float h = t[i + 1] - t[i], u = (x - t[i]) / h, a = slope(t, v, i) * h, b = slope(t, v, i + 1) * h, w = u * u, q = w * u;
        return (2 * q - 3 * w + 1) * v[i] + (q - 2 * w + u) * a + (3 * w - 2 * q) * v[i + 1] + (q - w) * b;
    }

    private static float slope(float[] t, float[] v, int i) {
        if (i == 0 || i == t.length - 1) return 0;
        float a = (v[i] - v[i - 1]) / (t[i] - t[i - 1]), b = (v[i + 1] - v[i]) / (t[i + 1] - t[i]);
        if (a * b <= 0) return 0;
        float m = (a + b) / 2, limit = 2.5F * Math.min(Math.abs(a), Math.abs(b));
        return Math.max(-limit, Math.min(limit, m));
    }
}
