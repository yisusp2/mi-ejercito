package com.miejercito.mundo.atlas;

import com.miejercito.mundo.terreno.Geography;


/** Lo que el atlas necesita saber del mundo que ya existe. Solo pregunta: nunca cambia el terreno. */
public interface Land {
    /** La comarca de paisaje a la que pertenece un punto de tierra. */
    enum Kind {
        PLAINS, MEADOW, FOREST, DENSE, JUNGLE, SWAMP, DESERT, BADLANDS, SAVANNA, TUNDRA, TAIGA, MOUNTAINS, TITANS, VOLCANO, CHERRY
    }

    /**
     * Un punto visto de lejos.
     *
     * @param coast    bloques hasta la costa; negativo en el mar
     * @param mountain altura de la cordillera
     * @param river    si pasa un rio a menos de medio sector, y lake si es un lago
     * @param abyss    de 0 a 1, lo dentro que esta del Abismo Eterno
     */
    record Spot(double coast, double height, double mountain, boolean river, boolean lake, double abyss) {
        public boolean dry() { return coast > 0; }
    }

    long seed();

    Spot spot(int x, int z);

    Kind kind(int x, int z);

    /** Altura exacta del suelo. Mas cara que {@link #spot}. */
    int ground(int x, int z);

    /** El tipo de lugar segun las constantes de {@link Geography}. */
    int setting(int x, int z);

    /** El sitio de la ciudad de esa casilla de 640 bloques; null si no cabe ninguna. */
    Geography.Site site(int i, int j);

    /** Separacion entre los centros de los continentes. */
    double cell();

    /** Centro {x, z} y radio aproximado del continente de esa casilla; radio 0 si ahi solo hay mar e islas. */
    double[] continent(int i, int j);
}
