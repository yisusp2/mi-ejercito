package com.miejercito.reino;

/** La raza va en los genes y se hereda de uno de los dos padres. El orden se guarda. */
public enum Race {
    HUMAN("Humano", "Humana", 1.0F, 1.0F, 55),
    ELF("Elfo", "Elfa", 1.06F, 0.93F, 15),
    DWARF("Enano", "Enana", 0.74F, 1.12F, 15),
    DOG("Bestia (perro)", "Bestia (perro)", 1.0F, 1.0F, 5),
    CAT("Bestia (gato)", "Bestia (gata)", 0.95F, 0.95F, 5),
    WOLF("Bestia (lobo)", "Bestia (loba)", 1.04F, 1.05F, 5);

    private final String male, female;
    public final float height, width;
    private final int weight;

    Race(String male, String female, float height, float width, int weight) {
        this.male = male;
        this.female = female;
        this.height = height;
        this.width = width;
        this.weight = weight;
    }

    public String label(boolean isFemale) { return isFemale ? female : male; }

    static Race random(java.util.Random r) {
        int roll = r.nextInt(100);
        for (Race race : values()) {
            roll -= race.weight;
            if (roll < 0) return race;
        }
        return HUMAN;
    }
}
