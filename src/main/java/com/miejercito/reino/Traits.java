package com.miejercito.reino;

import java.util.Random;

/**
 * Lo que distingue a cualquiera dentro de su raza: orejas, cola, cuernos, alas, plumaje, dibujo de la piel, ojos y numero de colas.
 * Todos llevan todos los genes aunque no los muestren: asi un nieto puede sacar lo de un abuelo de otra raza.
 */
public record Traits(float ears, float tail, float horns, float wings, float plume, float pattern, float glow, int tails, int marks, Race blood) {
    /** De cada mil kitsune, cuantos nacen con una, dos... ocho colas. Se cambia en la configuracion. */
    public static volatile int[] tailOdds = {620, 160, 110, 50, 30, 16, 10, 4};

    static Traits random(Race race, Random r) {
        return new Traits(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), tails(r), r.nextInt(16), race);
    }

    static int tails(Random r) {
        int total = 0;
        for (int w : tailOdds) total += Math.max(0, w);
        int roll = total <= 0 ? 0 : r.nextInt(total);
        for (int i = 0; i < tailOdds.length; i++) {
            roll -= Math.max(0, tailOdds[i]);
            if (roll < 0) return i + 1;
        }
        return 1;
    }

    /** Cada rasgo sale de la madre, del padre o de la mezcla de ambos, con una pequenia variacion. */
    static Traits child(Traits m, Traits f, Race race, Race other, Random r) {
        Race blood = other != race ? other : m.blood != race && r.nextBoolean() ? m.blood : f.blood != race && r.nextBoolean() ? f.blood : race;
        int few = Math.min(m.tails, f.tails), many = Math.max(m.tails, f.tails), roll = r.nextInt(100);
        // El numero de colas no se dispara: lo normal es parecerse a uno de los dos, y a veces pierde una
        int tails = roll < 45 ? few : roll < 75 ? many : few + r.nextInt(many - few + 1);
        int luck = r.nextInt(100);
        if (luck < 12) tails--;
        else if (luck < 18) tails++;
        return new Traits(gene(m.ears, f.ears, r), gene(m.tail, f.tail, r), gene(m.horns, f.horns, r), gene(m.wings, f.wings, r), gene(m.plume, f.plume, r),
                gene(m.pattern, f.pattern, r), gene(m.glow, f.glow, r), Math.max(1, Math.min(8, tails)), r.nextInt(5) == 0 ? r.nextInt(16) : r.nextBoolean() ? m.marks : f.marks, blood);
    }

    private static float gene(float a, float b, Random r) {
        int roll = r.nextInt(100);
        float v = roll < 35 ? a : roll < 70 ? b : a + (b - a) * r.nextFloat();
        return Math.max(0, Math.min(1, v + (r.nextFloat() - 0.5F) * 0.14F));
    }

    /** La raza va tambien aqui: en los genes antiguos solo cabian ocho. */
    long pack(Race race) {
        float[] genes = {ears, tail, horns, wings, plume, pattern, glow};
        long bits = Long.MIN_VALUE | race.ordinal() | (long) blood.ordinal() << 4 | (long) (tails - 1) << 50 | (long) marks << 53;
        for (int i = 0; i < genes.length; i++) bits |= (long) Math.round(genes[i] * 63) << (8 + i * 6);
        return bits;
    }

    static Race race(long bits) { return at((int) (bits & 15)); }

    private static Race at(int i) { return i < Race.values().length ? Race.values()[i] : Race.HUMAN; }

    static Traits unpack(long bits) {
        float[] g = new float[7];
        for (int i = 0; i < g.length; i++) g[i] = ((bits >> (8 + i * 6)) & 63) / 63.0F;
        return new Traits(g[0], g[1], g[2], g[3], g[4], g[5], g[6], (int) (bits >> 50 & 7) + 1, (int) (bits >> 53 & 15), at((int) (bits >> 4 & 15)));
    }
}
