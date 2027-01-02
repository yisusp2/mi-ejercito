package com.miejercito.mundo.atlas;

/** Una comarca con nombre propio. */
public final class Region {
    public enum Env {
        PLAINS("Llanura"), MEADOW("Pradera"), FOREST("Bosque"), DENSE("Bosque denso"), JUNGLE("Jungla"), SWAMP("Pantano"), DESERT("Desierto"), BADLANDS("Tierras rojas"),
        SAVANNA("Sabana"), TUNDRA("Tundra"), TAIGA("Taiga"), MOUNTAINS("Montañas"), TITANS("Cordillera de los Titanes"), VOLCANO("Volcanes"), CHERRY("Cerezal"),
        SEA("Mar"), OCEAN("Océano"), ABYSS("Abismo Eterno"), ISLAND("Isla"), SKY("Islas celestes");

        public final String label;

        Env(String label) { this.label = label; }

        public boolean water() { return this == SEA || this == OCEAN || this == ABYSS; }
    }

    public final int index;
    public final Env env;
    public String name = "";
    public int sectors, danger = 1, realm = -1;
    /** Centro, en bloques. */
    public int x, z;

    Region(int index, Env env) {
        this.index = index;
        this.env = env;
    }
}
