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
 * @param titans             la Cordillera de los Titanes
 */
public record GeoConfig(double continentScale, double continentSize, double continentChance, double islandChance,
                        double mountainHeight, double mountainChance, double oceanDepth, double cavernSize,
                        double cavernChance, int deepest, double roughness, Titans titans) {
    /**
     * La Cordillera de los Titanes y sus esqueletos.
     *
     * @param frequency proporcion de huecos (de unos 8000 bloques) que tienen una
     * @param size      tamano de sus regiones
     * @param average   altura media de las cordilleras sobre los valles
     * @param highest   altura (y) de la que no pasa ninguna cumbre
     * @param width     distancia entre una cordillera y la siguiente
     * @param density   cantidad de montanas
     * @param valleys   cuanto se hunden los valles
     * @param remains   frecuencia de esqueletos
     * @param smallest  largo del titan mas pequeno, y largest el del mayor
     * @param buried    proporcion de restos medio enterrados
     * @param whole     proporcion de esqueletos casi completos
     * @param erosion   desgaste de los huesos
     */
    public record Titans(double frequency, double size, double average, double highest, double width, double density,
                         double valleys, double remains, double smallest, double largest, double buried, double whole,
                         double erosion) {
        public static final Titans DEFAULT = new Titans(0.8, 1, 385, 700, 1100, 1, 45, 0.75, 80, 430, 0.45, 0.25, 0.45);
    }

    public static final GeoConfig DEFAULT = new GeoConfig(1.0, 1.0, 0.78, 1.0, 290, 0.5, 95, 1.0, 1.0, -248, 1.0, Titans.DEFAULT);

    /** El agua llena hasta este bloque incluido; el nivel del mar del juego es el siguiente. */
    public static final int WATER = 62;
    public static final int MIN_Y = -256, HEIGHT = 1024, MAX_Y = MIN_Y + HEIGHT;
    /** Nada natural pasa de aqui, salvo en la Cordillera de los Titanes. */
    public static final int TOP = 470;
}
