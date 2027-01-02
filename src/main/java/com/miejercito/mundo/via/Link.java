package com.miejercito.mundo.via;

import com.miejercito.mundo.atlas.Settlement;

/** Un tramo de la red: une dos poblaciones sin pasar por ninguna otra. */
public final class Link {
    public enum Mode {
        ROAD("Por tierra"), SEA("Por mar"), SKY("Por el aire");

        public final String label;

        Mode(String label) { this.label = label; }
    }

    /** Continente y numero dentro de el; no cambia nunca, asi que sirve para guardarlo. */
    public final String key;
    public final Mode mode;
    public final Settlement a, b;
    public Grade grade = Grade.RURAL;
    /** Si une plazas fuertes, y si es ruta de mercaderes. */
    public boolean military, trade;
    public String name = "";
    /** Bloques, a ojo, mientras no se ha trazado. */
    public final double guess;
    /** Lo que cuesta cruzar ese terreno comparado con un llano. */
    final double effort;

    Link(String key, Mode mode, Settlement a, Settlement b, double guess, double effort) {
        this.key = key;
        this.mode = mode;
        this.a = a;
        this.b = b;
        this.guess = guess;
        this.effort = effort;
    }

    public Settlement other(Settlement s) { return s == a ? b : a; }

    public boolean has(Settlement s) { return s == a || s == b; }

    @Override
    public String toString() { return key; }
}
