package com.miejercito.voz;

import java.util.HashMap;
import java.util.Map;

/** Las grabaciones de una voz: trozos que van de la mitad de un sonido a la mitad del siguiente, todos a tono constante. */
public final class VoiceBank {
    /** Donde empieza, cuanto dura y donde cambia de sonido, en periodos. */
    record Unit(int start, int length, float turn) {}

    final short[] pcm;
    final int rate, period;
    private final Map<String, Unit> units = new HashMap<>();

    public VoiceBank(short[] pcm, int rate, int period) {
        this.pcm = pcm;
        this.rate = rate;
        this.period = period;
    }

    public void add(String pair, int start, int length, float turn) { units.put(pair, new Unit(start, length, turn)); }

    public int size() { return units.size(); }

    /** El trozo que une esos dos sonidos o, si no se grabo, el mas parecido. */
    Unit unit(char a, char b) {
        Unit u = units.get("" + a + b);
        if (u != null) return u;
        u = units.get("" + similar(a) + similar(b));
        if (u != null) return u;
        u = units.get("" + similar(a) + '_');
        return u != null ? u : units.get("a_");
    }

    private static char similar(char c) {
        return switch (c) {
            case 'B' -> 'b';
            case 'D' -> 'd';
            case 'G' -> 'g';
            case 'C' -> 't';
            case 'N', 'J', 'm' -> 'n';
            case 'Y', 'I', 'j' -> 'i';
            case 'U', 'w' -> 'u';
            case 'R' -> 'r';
            default -> c;
        };
    }
}
