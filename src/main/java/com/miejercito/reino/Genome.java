package com.miejercito.reino;

import java.util.Random;

/** Rasgos heredables empaquetados en un int. */
public record Genome(boolean female, int skin, int hair, int eyes, int style) {
    public static final int SKINS = 7, HAIRS = 7, EYES = 5, STYLES = 4;

    public static Genome random(Random random) {
        boolean female = random.nextBoolean();
        return new Genome(female, random.nextInt(SKINS), random.nextInt(HAIRS), random.nextInt(EYES),
                randomStyle(female, random));
    }

    private static int randomStyle(boolean female, Random random) {
        // 0 corto, 1 largo, 2 rapado, 3 recogido
        int[] options = female ? new int[]{1, 1, 3, 0} : new int[]{0, 0, 2, 1};
        return options[random.nextInt(options.length)];
    }

    /** La piel mezcla la de ambos padres; pelo y ojos vienen de uno, con alguna mutacion. */
    public static Genome child(Genome mother, Genome father, Random random) {
        boolean female = random.nextBoolean();
        int low = Math.min(mother.skin, father.skin), high = Math.max(mother.skin, father.skin);
        int skin = low + random.nextInt(high - low + 1);
        int hair = random.nextInt(20) == 0 ? random.nextInt(HAIRS) : (random.nextBoolean() ? mother.hair : father.hair);
        int eyes = random.nextInt(20) == 0 ? random.nextInt(EYES) : (random.nextBoolean() ? mother.eyes : father.eyes);
        return new Genome(female, skin, hair, eyes, randomStyle(female, random));
    }

    public Genome withSex(boolean newFemale) {
        return new Genome(newFemale, skin, hair, eyes, newFemale == female ? style : (newFemale ? 1 : 0));
    }

    public int pack() {
        return (female ? 1 : 0) | skin << 1 | hair << 5 | eyes << 9 | style << 13;
    }

    public static Genome unpack(int bits) {
        return new Genome((bits & 1) != 0, (bits >> 1) & 15, (bits >> 5) & 15, (bits >> 9) & 15, (bits >> 13) & 3);
    }
}
