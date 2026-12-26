package com.miejercito.reino;

import java.util.Random;

/**
 * Genetica al estilo de Minecraft Comes Alive: cada gen va de 0 a 1 y el hijo
 * mezcla los de sus padres con una pequenia mutacion.
 */
public record Genome(boolean female, float size, float width, float breast, float melanin, float hemoglobin,
                     float eumelanin, float pheomelanin, float eyes, float face, float style) {

    public static Genome random(Random r) {
        return new Genome(r.nextBoolean(), centered(r), centered(r), r.nextFloat(), r.nextFloat(), r.nextFloat(),
                r.nextFloat(), r.nextFloat() * r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat());
    }

    /** Altura y anchura tienden al centro. */
    private static float centered(Random r) {
        return clamp((r.nextFloat() - 0.5F) * (r.nextFloat() - 0.5F) + 0.5F);
    }

    public static Genome child(Genome m, Genome f, Random r) {
        return new Genome(r.nextBoolean(), mix(m.size, f.size, r), mix(m.width, f.width, r),
                mix(m.breast, f.breast, r), mix(m.melanin, f.melanin, r), mix(m.hemoglobin, f.hemoglobin, r),
                mix(m.eumelanin, f.eumelanin, r), mix(m.pheomelanin, f.pheomelanin, r), mix(m.eyes, f.eyes, r),
                mix(m.face, f.face, r), r.nextFloat());
    }

    private static float mix(float mother, float father, Random r) {
        float t = r.nextFloat();
        return clamp(mother * t + father * (1.0F - t) + (r.nextFloat() - 0.5F) * 0.2F);
    }

    private static float clamp(float v) { return Math.max(0.0F, Math.min(1.0F, v)); }

    public Genome withSex(boolean newFemale) {
        return new Genome(newFemale, size, width, breast, melanin, hemoglobin, eumelanin, pheomelanin, eyes, face, style);
    }

    public float heightScale() { return 0.75F + size / 2.0F; }

    public float widthScale() { return 0.75F + width / 2.0F; }

    /** 1 bit de sexo y 6 bits por gen. */
    public long pack() {
        float[] genes = {size, width, breast, melanin, hemoglobin, eumelanin, pheomelanin, eyes, face, style};
        long bits = female ? 1L : 0L;
        for (int i = 0; i < genes.length; i++) bits |= (long) Math.round(genes[i] * 63) << (1 + i * 6);
        return bits;
    }

    public static Genome unpack(long bits) {
        float[] g = new float[10];
        for (int i = 0; i < g.length; i++) g[i] = ((bits >> (1 + i * 6)) & 63) / 63.0F;
        return new Genome((bits & 1L) != 0, g[0], g[1], g[2], g[3], g[4], g[5], g[6], g[7], g[8], g[9]);
    }
}
