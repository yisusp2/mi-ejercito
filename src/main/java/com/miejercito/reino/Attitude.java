package com.miejercito.reino;

import java.util.Random;

/** Lo que un angel piensa de los demonios, o al reves, tres mil anios despues de la Gran Guerra. Depende de cada uno, no de su raza. */
public enum Attitude {
    HOSTILE("hostil", -9), RESENTFUL("resentido", -6), WARY("desconfia", -3), INDIFFERENT("indiferente", 0), CURIOUS("curioso", 2), RESPECTFUL("respeto", 3), TOLERANT("tolera", 2),
    FRIENDLY("amistad", 6), RECONCILING("reconcilia", 7);

    public final String tag;
    /** Lo que suma o resta a un encuentro con alguien del otro pueblo. */
    public final int warmth;

    Attitude(String tag, int warmth) {
        this.tag = tag;
        this.warmth = warmth;
    }

    /**
     * Parte de lo que se oyo en casa (se hereda a traves de los genes de la familia), lo matizan el caracter y la edad,
     * y lo cambian las amistades y enemistades que se hayan hecho con el otro pueblo.
     */
    public static Attitude of(Person p, long age) {
        // La educacion: hermanos criados juntos parten de un sitio parecido
        long home = p.mother != null ? p.mother.getLeastSignificantBits() : p.surname.hashCode() * 31L + p.id.getMostSignificantBits() % 7;
        double lean = new Random(home * 17 + 5).nextGaussian() * 2.0 + new Random(p.id.getLeastSignificantBits() * 13 + 3).nextGaussian() * 1.6 + 0.6;
        lean += switch (Persona.of(p).trait()) {
            case WISE -> 1.6;
            case CURIOUS -> 1.4;
            case CHEERFUL -> 1.0;
            case GRUMPY -> -1.4;
            case LOYAL -> -0.5;
            default -> 0;
        };
        lean += switch (Persona.manner(p.id)) {
            case KIND, SERENE -> 1.1;
            case ROMANTIC -> 0.6;
            case WARY -> -1.5;
            case PROUD -> -1.0;
            case STRICT -> -0.5;
            default -> 0;
        };
        // Los jovenes solo la conocen de oidas; quienes la vivieron estan hartos de ella, o no la han perdonado
        if (age < 30) lean += 0.8;
        if (age >= 900) lean *= 1.5;
        // Nadie mestizo de los dos pueblos odia a la mitad de si mismo
        Race other = p.genome.race() == Race.ANGEL ? Race.DEMON : Race.ANGEL;
        if (p.genome.traits().blood() == other) lean = Math.abs(lean) + 2;
        Mind.Memory lived = p.mind.recall("otro_pueblo", null);
        if (lived != null) lean += Integer.parseInt(lived.text()) / 10.0;
        boolean curious = Persona.of(p).trait() == Persona.Trait.CURIOUS || (p.id.getLeastSignificantBits() & 3) == 0;
        if (lean < -3.6) return HOSTILE;
        if (lean < -2.2) return RESENTFUL;
        if (lean < -0.8) return WARY;
        if (lean < 0.5) return INDIFFERENT;
        if (lean < 1.6) return curious ? CURIOUS : TOLERANT;
        if (lean < 2.8) return curious ? CURIOUS : RESPECTFUL;
        return lean < 4.2 ? FRIENDLY : RECONCILING;
    }

    public static boolean concerned(Race a, Race b) { return a == Race.ANGEL && b == Race.DEMON || a == Race.DEMON && b == Race.ANGEL; }

    /** Cada trato bueno o malo con alguien del otro pueblo deja huella. */
    public static void lived(Person p, int change, long today) {
        Mind.Memory before = p.mind.recall("otro_pueblo", null);
        int sum = (before == null ? 0 : Integer.parseInt(before.text())) + (change > 0 ? 1 : change < 0 ? -1 : 0);
        p.mind.forget("otro_pueblo", null);
        p.mind.remember("otro_pueblo", Integer.toString(Math.max(-60, Math.min(60, sum))), null, today);
    }
}
