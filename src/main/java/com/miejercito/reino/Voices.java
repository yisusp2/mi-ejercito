package com.miejercito.reino;

import com.miejercito.voz.Voice;

import java.util.Random;
import java.util.UUID;

/**
 * La voz de cada cual. Sale de su identidad, sus genes y su edad, que se guardan: por eso no cambia al recargar,
 * los hijos se parecen a sus padres y la voz madura al crecer.
 */
public final class Voices {
    private Voices() {}

    public static Voice of(UUID id, Genome g, Persona.Trait trait, long age) {
        Random r = new Random((id.getMostSignificantBits() ^ id.getLeastSignificantBits()) * 31 + 17);
        int pick = r.nextInt(100);
        float a = r.nextFloat(), b = r.nextFloat(), c = r.nextFloat();
        boolean child = age < 13, female = g.female();
        // La segunda voz de mujer se entiende algo peor: se oye menos
        int bank = female || child ? (pick < 20 ? 3 : 2) : pick < 45 ? 1 : 0;
        // Los cuerpos grandes suenan graves; lo demas es de cada uno
        float pitch = 0.86F + a * 0.30F - (g.width() - 0.5F) * 0.14F, throat = 1.05F - (g.size() - 0.5F) * 0.12F - (g.width() - 0.5F) * 0.06F + (b - 0.5F) * 0.07F;
        float speed = 0.94F + c * 0.14F, range = 0.85F + r.nextFloat() * 0.35F, breath = r.nextFloat() * 0.05F, old = 0, loud = 1;
        switch (g.race()) {
            case ELF -> {
                throat *= 1.04F;
                speed *= 0.96F;
                breath += 0.04F;
            }
            case DWARF -> {
                throat *= 0.90F;
                pitch *= 0.86F;
                loud *= 1.1F;
            }
            case DOG -> {
                speed *= 1.06F;
                range *= 1.25F;
            }
            case CAT -> {
                throat *= 1.05F;
                pitch *= 1.06F;
                range *= 1.2F;
            }
            case WOLF -> {
                throat *= 0.94F;
                pitch *= 0.90F;
            }
            case ANGEL -> {
                pitch *= 1.03F;
                speed *= 0.95F;
                breath += 0.07F;
            }
            case DEMON -> {
                throat *= 0.92F;
                pitch *= 0.84F;
            }
            case KITSUNE -> {
                throat *= 1.07F;
                pitch *= 1.08F;
                range *= 1.3F;
            }
            default -> {}
        }
        switch (trait) {
            case BRAVE -> loud *= 1.1F;
            case SHY -> loud *= 0.86F;
            case CHEERFUL -> range *= 1.2F;
            case GRUMPY -> {
                pitch *= 0.94F;
                range *= 0.8F;
            }
            case WISE -> speed *= 0.92F;
            case CURIOUS -> range *= 1.15F;
            default -> {}
        }
        if (child) {
            // De la cuna a los trece: la garganta crece y la voz baja poco a poco
            float young = (13 - Math.max(0, age)) / 13.0F;
            pitch *= 1.12F + young * 0.62F;
            throat *= 1.10F + young * 0.26F;
            speed *= 1 - young * 0.12F;
            range *= 1.15F;
        } else if (age < 18) {
            float young = (18 - age) / 5.0F;
            pitch *= 1 + young * (female ? 0.10F : 0.22F);
            throat *= 1 + young * 0.07F;
        } else if (age >= 50) {
            old = Math.min(1, (Math.min(age, 90) - 45) / 45.0F);
            speed *= 1 - old * 0.12F;
            pitch *= female ? 1 - old * 0.08F : 1 + old * 0.08F;
            breath += old * 0.06F;
        }
        return new Voice(bank, pitch, throat, speed, range, breath, old, loud);
    }

    public static Voice of(Person p, long today) { return of(p.id, p.genome, Persona.of(p).trait(), p.age(today)); }
}
