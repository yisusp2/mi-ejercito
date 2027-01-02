package com.miejercito.mundo.atlas;

/** Una familia noble. */
public final class House {
    public enum Title {
        EMPEROR("Emperador", "Emperatriz", "Imperio"), KING("Rey", "Reina", "Dominio real"), DUKE("Duque", "Duquesa", "Ducado"),
        MARQUIS("Marqués", "Marquesa", "Marquesado"), COUNT("Conde", "Condesa", "Condado"), VISCOUNT("Vizconde", "Vizcondesa", "Vizcondado"),
        BARON("Barón", "Baronesa", "Baronía"), LORD("Señor", "Señora", "Señorío"), CROWN("Corregidor", "Corregidora", "Realengo");

        public final String male, female, land;

        Title(String male, String female, String land) {
            this.male = male;
            this.female = female;
            this.land = land;
        }

        public String of(boolean isFemale) { return isFemale ? female : male; }
    }

    public final int index, realm, race;
    public final String name, motto;
    /** Anios de linaje. */
    public final int age;
    /** Cabeza de la casa al empezar el mundo. */
    public final String head;
    public final boolean female;
    /** Escudo: particion del campo, figura y tres colores (numeros de tinte del juego). */
    public final int field, charge, color1, color2, color3;
    public Title title = Title.LORD;
    public int seat = -1;

    House(int index, int realm, int race, long seed, int a, int b, boolean sky) {
        this.index = index;
        this.realm = realm;
        this.race = race;
        int n = b * 1000 + index;
        name = Lexicon.surname(race, seed, a, n, 200);
        motto = Lexicon.motto(seed, a, n);
        double r = Dice.roll(seed, a, n, 210);
        age = (int) (40 + 760 * r * r) * (race == Peoples.ELF || race == Peoples.ANGEL || race == Peoples.DEMON ? 3 : 1);
        female = Dice.roll(seed, a, n, 211) < 0.45;
        head = Lexicon.given(race, female, seed, a, n, 212);
        field = Dice.pick(seed, a, n, 213, FIELDS.length);
        charge = Dice.pick(seed, a, n, 214, CHARGES.length);
        // Metal sobre color, como manda la heraldica
        int[] metals = {0, 4, 8}, tones = {1, 3, 5, 9, 10, 11, 12, 13, 14, 15};
        color1 = tones[Dice.pick(seed, a, n, 215, tones.length)];
        color2 = metals[Dice.pick(seed, a, n, 216, metals.length)];
        int c = tones[Dice.pick(seed, a, n, 217, tones.length)];
        color3 = c == color1 ? tones[(Dice.pick(seed, a, n, 217, tones.length) + 1) % tones.length] : c;
    }

    /** Dibujos de estandarte del juego: la particion y la figura de encima. */
    public static final String[] FIELDS = {"hh", "vh", "ld", "rs", "ls", "drs", "dls", "ms", "cs", "bo", "cbo", "ss", "cr", "sc", "mr", "gra", "bri"};
    public static final String[] CHARGES = {"mc", "flo", "cre", "sku", "glb", "mr", "sc", "pig", "", ""};
    static final String[] TINT = {"plata", "naranja", "magenta", "azur claro", "oro", "sinople claro", "rosa", "pizarra", "ceniza", "turquesa", "púrpura", "azur", "marrón", "sinople", "gules", "sable"};

    public String arms() { return "de " + TINT[color1] + " y " + TINT[color2] + ", con figura de " + TINT[color3]; }

    public String ruler() { return title.of(female) + " " + head + " de " + name; }
}
