package com.miejercito.reino;

/** La raza va en los genes y se hereda de uno de los dos padres. El orden se guarda: las nuevas, siempre al final. */
public enum Race {
    HUMAN("Humano", "Humana", 1.0F, 1.0F, 46),
    ELF("Elfo", "Elfa", 1.06F, 0.93F, 12),
    DWARF("Enano", "Enana", 0.74F, 1.12F, 12),
    DOG("Bestia (perro)", "Bestia (perro)", 1.0F, 1.0F, 5),
    CAT("Bestia (gato)", "Bestia (gata)", 0.95F, 0.95F, 5),
    WOLF("Bestia (lobo)", "Bestia (loba)", 1.04F, 1.05F, 5),
    ANGEL("Ángel", "Ángel", 1.05F, 0.96F, 5),
    DEMON("Demonio", "Demonia", 1.03F, 1.02F, 5),
    KITSUNE("Kitsune", "Kitsune", 0.98F, 0.94F, 5);

    private final String male, female;
    public final float height, width;
    /** Cuantos hay de cada cien entre quienes llegan de fuera; se cambia en la configuracion. */
    public volatile int weight;

    Race(String male, String female, float height, float width, int weight) {
        this.male = male;
        this.female = female;
        this.height = height;
        this.width = width;
        this.weight = weight;
    }

    public String label(boolean isFemale) { return isFemale ? female : male; }

    public boolean beast() { return this == DOG || this == CAT || this == WOLF; }

    /** Orejas que se mueven solas. */
    public boolean listens() { return beast() || this == KITSUNE || this == ELF || this == DEMON; }

    public boolean tailed() { return beast() || this == KITSUNE || this == DEMON; }

    /** Estas razas viven miles de anios, y unos pocos recuerdan la Gran Guerra. */
    public boolean ancient() { return this == ANGEL || this == DEMON; }

    static Race random(java.util.Random r) {
        int total = 0;
        for (Race race : values()) total += race.weight;
        int roll = total <= 0 ? 0 : r.nextInt(total);
        for (Race race : values()) {
            roll -= race.weight;
            if (roll < 0) return race;
        }
        return HUMAN;
    }
}
