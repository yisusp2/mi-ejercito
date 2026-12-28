package com.miejercito.reino;

/** Titulos nobiliarios: cuestan dinero y suben los impuestos recaudados. */
public enum Title {
    NONE("", "", 0, 0), KNIGHT("Sir", "Dama", 100, 2), BARON("Barón", "Baronesa", 250, 4),
    COUNT("Conde", "Condesa", 500, 7), DUKE("Duque", "Duquesa", 1000, 12),
    /** Solo en los reinos del mundo. */
    CACIQUE("Cacique", "Cacica", 0, 0), KING("Rey", "Reina", 0, 0);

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

    public String label(boolean isFemale) { return isFemale ? female : male; }
}
