package com.miejercito.reino;

/** Titulos nobiliarios: cuestan dinero y suben los impuestos recaudados. */
public enum Title {
    NONE("", "", 0, 0), KNIGHT("Sir", "Dama", 100, 2), BARON("Barón", "Baronesa", 250, 4),
    COUNT("Conde", "Condesa", 500, 7), DUKE("Duque", "Duquesa", 1000, 12),
    /** Solo en los reinos del mundo. */
    CACIQUE("Cacique", "Cacica", 0, 0), KING("Rey", "Reina", 0, 0),
    EMPEROR("Emperador", "Emperatriz", 0, 0), MARQUIS("Marqués", "Marquesa", 0, 0), VISCOUNT("Vizconde", "Vizcondesa", 0, 0), LORD("Señor", "Señora", 0, 0);

    private final String male, female;
    public final int cost;
    /** Porcentaje extra de impuestos. */
    public final int bonus;

    Title(String male, String female, int cost, int bonus) {
        this.male = male;
        this.female = female;
        this.cost = cost;
        this.bonus = bonus;
    }

    /** Por dignidad, no por el orden en que se fueron aniadiendo. */
    public int rank() {
        return switch (this) {
            case NONE -> 0;
            case KNIGHT -> 1;
            case LORD -> 2;
            case BARON -> 3;
            case VISCOUNT -> 4;
            case COUNT -> 5;
            case MARQUIS -> 6;
            case CACIQUE -> 7;
            case DUKE -> 8;
            case KING -> 9;
            case EMPEROR -> 10;
        };
    }

    public boolean crowned() { return this == KING || this == EMPEROR; }

    public String label(boolean isFemale) { return isFemale ? female : male; }
}
