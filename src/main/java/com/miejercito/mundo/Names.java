package com.miejercito.mundo;

import java.util.Random;

/** Nombres de reinos, casas reales y ciudades segun la cultura. */
public final class Names {
    private Names() {}

    private static final String[][] STARTS = {
            {"Val", "Monte", "Alda", "Castel", "Bren", "Ro", "Lor", "Est"},
            {"Ael", "Lúth", "Sil", "Ithil", "Cele", "Nim", "Elen", "Faël"},
            {"Khaz", "Dur", "Thor", "Bal", "Grim", "Kar", "Mor", "Dwal"},
            {"Ca", "Lad", "Bra", "Husk", "Ter", "Mas", "Pod", "Gal"},
            {"Mia", "Fel", "Sha", "Nek", "Bas", "Lyn", "Saf", "Min"},
            {"Fen", "Ulf", "Lup", "Var", "Hro", "Rag", "Skar", "Vol"}};
    private static final String[][] ENDS = {
            {"doria", "mira", "verde", "mar", "gard", "aria", "ence", "fort"},
            {"ondë", "dorei", "lian", "wen", "rion", "thas", "miriel", "lórien"},
            {"dûm", "gard", "bur", "heim", "grund", "dal", "forja", "karak"},
            {"nia", "donia", "via", "land", "ria", "mont", "enco", "burgo"},
            {"mar", "ira", "set", "ubis", "tet", "ari", "mún", "zahra"},
            {"rir", "gar", "mark", "holm", "vik", "dal", "heim", "fang"}};

    private static String word(int culture, Random r) {
        return STARTS[culture][r.nextInt(8)] + ENDS[culture][r.nextInt(8)];
    }

    public static String kingdom(int culture, Random r) {
        String[] kinds = {"Reino de ", "Reino de ", "Imperio de ", "Corona de "};
        return kinds[r.nextInt(kinds.length)] + word(culture, r);
    }

    public static String city(int culture, Random r) { return word(culture, r); }

    public static String house(int culture, Random r) {
        String[] tails = {"án", "ez", "or", "ath", "son", "eri", "ard", "is"};
        return STARTS[culture][r.nextInt(8)] + tails[r.nextInt(8)];
    }
}
