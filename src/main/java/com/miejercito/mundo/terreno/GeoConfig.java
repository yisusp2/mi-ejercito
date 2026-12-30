package com.miejercito.mundo.terreno;

/**
 * Todos los valores que se pueden tocar del terreno, en un solo sitio. En el juego se leen de
 * serverconfig/miejercito-terreno.toml, que se guarda con cada mundo.
 *
 * @param continentScale     tamano de todo lo planetario (continentes y oceanos a la vez)
 * @param continentSize      cuanto ocupa cada continente dentro de su hueco: menos = oceanos mayores
 * @param continentChance    proporcion de huecos que tienen continente
 * @param islandChance       frecuencia de islas y archipielagos
 * @param mountainHeight     altura de las cordilleras mas altas sobre su base
 * @param mountainChance     proporcion de limites entre placas que levantan cordillera
 * @param oceanDepth         profundidad de las llanuras abisales
 * @param cavernSize         altura de las grandes cavernas
 * @param cavernChance       cuanto mundo ocupan las grandes cavernas
 * @param deepest            hasta donde llegan las cavernas (y)
 * @param roughness          intensidad de colinas, crestas y demas irregularidades
 */
public record GeoConfig(double continentScale, double continentSize, double continentChance, double islandChance,
                        double mountainHeight, double mountainChance, double oceanDepth, double cavernSize,
                        double cavernChance, int deepest, double roughness) {
    public static final GeoConfig DEFAULT = new GeoConfig(1.0, 1.0, 0.78, 1.0, 290, 0.5, 95, 1.0, 1.0, -248, 1.0);

    /** El agua llena hasta este bloque incluido; el nivel del mar del juego es el siguiente. */
    public static final int WATER = 62;
    public static final int MIN_Y = -256, HEIGHT = 768, MAX_Y = MIN_Y + HEIGHT;
    /** Nada natural pasa de aqui: queda sitio para construir encima. */
    public static final int TOP = 470;
}
