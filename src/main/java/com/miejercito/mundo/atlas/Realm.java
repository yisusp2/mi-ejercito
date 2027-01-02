package com.miejercito.mundo.atlas;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Un reino tal como nacio. Lo que cambie despues (conquistas, guerras, sucesiones) lo lleva la partida, no el atlas. */
public final class Realm {
    /** Por el lado de un cuadrado de su misma superficie. */
    public enum Size {
        TINY("Reino diminuto", 1000), SMALL("Reino pequeño", 2000), MEDIUM("Reino mediano", 4000), LARGE("Reino grande", 8000),
        HUGE("Reino enorme", 15000), GREAT("Gran imperio", 25000), COLOSSAL("Imperio colosal", 40000);

        public final String label;
        public final int side;

        Size(String label, int side) {
            this.label = label;
            this.side = side;
        }

        static Size of(double side) {
            Size best = TINY;
            for (Size s : values()) if (side >= s.side * 0.72) best = s;
            return best;
        }
    }

    /** Casilla de su continente y numero dentro de el. Los celestes van aparte. */
    public final int ci, cj, index;
    public final boolean sky;
    public String name = "", government = "", customs = "";
    public Size size = Size.TINY;
    /** Sectores de tierra. */
    public int sectors;
    public int[] percent = new int[Peoples.COUNT];
    /** Raza de la casa reinante, que no tiene por que ser la de la mayoria. */
    public int rulerRace;
    public int capital = -1, house = -1, wealth = 5;
    public double danger;
    public boolean empire;
    /** El imperio al que rinde vasallaje, o null. */
    public String suzerain;
    /** Color con el que sale en los mapas (rgb). */
    public int color;
    public final List<Integer> domains = new ArrayList<>(), houses = new ArrayList<>(), regions = new ArrayList<>();
    /** Reinos con los que linda y cuantos sectores de frontera comparten. */
    public final java.util.Map<Integer, Integer> neighbours = new java.util.TreeMap<>();
    /** Variante de la arquitectura de su raza: dos reinos de la misma raza no construyen igual. */
    public int style;

    Realm(int ci, int cj, int index, boolean sky) {
        this.ci = ci;
        this.cj = cj;
        this.index = index;
        this.sky = sky;
    }

    public String key() { return key(ci, cj, index, sky); }

    public static String key(int ci, int cj, int index, boolean sky) { return (sky ? "c" : "t") + ci + ":" + cj + ":" + index; }

    public UUID uuid() { return uuid(key()); }

    public static UUID uuid(String key) { return UUID.nameUUIDFromBytes(("miejercito:reino:" + key).getBytes(StandardCharsets.UTF_8)); }

    public int people() { return Peoples.main(percent); }

    /** Lado del cuadrado de su superficie, en bloques. */
    public double side() { return Math.sqrt(sectors) * Atlas.SECTOR; }
}
