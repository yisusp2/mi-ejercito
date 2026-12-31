package com.miejercito;

import com.miejercito.mundo.terreno.GeoConfig;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Los ajustes del terreno. Van en un archivo por mundo (mundo/serverconfig/miejercito-terreno.toml), porque
 * cambiarlos con el mundo empezado dejaria cortes entre lo explorado y lo nuevo.
 */
final class TerrainConfig {
    private TerrainConfig() {}

    static final String FILE = "miejercito-terreno.toml";
    static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.DoubleValue SCALE, SIZE, CONTINENTS, ISLANDS, MOUNTAIN_HEIGHT, MOUNTAINS, OCEAN,
            CAVERN_SIZE, CAVERNS, ROUGHNESS, T_FREQUENCY, T_SIZE, T_AVERAGE, T_HIGHEST, T_WIDTH, T_DENSITY, T_VALLEYS, T_REMAINS,
            T_SMALLEST, T_LARGEST, T_BURIED, T_WHOLE, T_EROSION, A_FREQUENCY, A_SIZE, A_PLAIN, A_DEEPEST, A_TRENCHES, A_RANGES, A_HEIGHT, A_CAVERNS;
    private static final ForgeConfigSpec.IntValue DEEPEST;

    static {
        GeoConfig d = GeoConfig.DEFAULT;
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Terreno de los mundos nuevos de Mi Ejercito y Reinos.",
                "Cambialo ANTES de explorar: en un mundo ya empezado quedarian cortes en el terreno.",
                "Para que valga en todos los mundos nuevos, copia este archivo a la carpeta defaultconfigs.");
        b.push("planeta");
        SCALE = b.comment("Escala de continentes y oceanos a la vez (1 = continentes de unos 8000 a 12000 bloques)")
                .defineInRange("escalaContinental", d.continentScale(), 0.25, 4.0);
        SIZE = b.comment("Tamano de los continentes sin tocar la escala; menos = oceanos mas anchos")
                .defineInRange("tamanoContinentes", d.continentSize(), 0.4, 1.5);
        CONTINENTS = b.comment("Cantidad de masas continentales (proporcion de huecos ocupados)")
                .defineInRange("masasContinentales", d.continentChance(), 0.0, 1.0);
        ISLANDS = b.comment("Frecuencia de islas y archipielagos").defineInRange("frecuenciaIslas", d.islandChance(), 0.0, 2.0);
        OCEAN = b.comment("Profundidad de las llanuras del fondo del mar; las fosas bajan bastante mas")
                .defineInRange("profundidadOceano", d.oceanDepth(), 30.0, 130.0);
        b.pop().push("relieve");
        MOUNTAIN_HEIGHT = b.comment("Altura de las cordilleras sobre su base; nada natural pasa de y=470")
                .defineInRange("alturaMontanas", d.mountainHeight(), 60.0, 380.0);
        MOUNTAINS = b.comment("Frecuencia de cordilleras (proporcion de choques entre placas)")
                .defineInRange("frecuenciaCordilleras", d.mountainChance(), 0.0, 0.8);
        ROUGHNESS = b.comment("Intensidad de colinas, crestas e irregularidades")
                .defineInRange("irregularidad", d.roughness(), 0.2, 2.0);
        b.pop().push("subsuelo");
        CAVERN_SIZE = b.comment("Altura de las grandes cavernas").defineInRange("tamanoCavernas", d.cavernSize(), 0.3, 1.4);
        CAVERNS = b.comment("Frecuencia de grandes cavernas y pozos").defineInRange("frecuenciaCavernas", d.cavernChance(), 0.0, 1.8);
        DEEPEST = b.comment("Altura mas baja a la que llegan las cavernas (el mundo acaba en y=-256)")
                .defineInRange("fondoCavernas", d.deepest(), GeoConfig.MIN_Y + 6, 0);
        b.pop().comment("La Cordillera de los Titanes y los esqueletos que guarda").push("titanes");
        GeoConfig.Titans t = d.titans();
        T_FREQUENCY = b.comment("Frecuencia del bioma: proporcion de huecos de unos 8000 bloques que intentan tener una cordillera")
                .defineInRange("frecuencia", t.frequency(), 0.0, 1.0);
        T_SIZE = b.comment("Tamano de sus regiones (1 = de 5000 a 8000 bloques de largo)").defineInRange("tamano", t.size(), 0.5, 2.5);
        T_AVERAGE = b.comment("Altura media de las cordilleras sobre los valles").defineInRange("alturaMedia", t.average(), 120.0, 520.0);
        T_HIGHEST = b.comment("Altura (y) de la que no pasa ninguna cumbre; el techo del mundo es y=767")
                .defineInRange("alturaMaxima", t.highest(), 350.0, 740.0);
        T_WIDTH = b.comment("Anchura de cada cordillera con su valle, en bloques").defineInRange("anchuraCordilleras", t.width(), 500.0, 2500.0);
        T_DENSITY = b.comment("Densidad de montanas").defineInRange("densidad", t.density(), 0.4, 2.5);
        T_VALLEYS = b.comment("Profundidad de los valles").defineInRange("profundidadValles", t.valleys(), 0.0, 120.0);
        T_REMAINS = b.comment("Frecuencia de esqueletos: proporcion de cuadros de 880 bloques que intentan tener uno")
                .defineInRange("frecuenciaEsqueletos", t.remains(), 0.0, 1.0);
        T_SMALLEST = b.comment("Largo del titan mas pequeno, en bloques").defineInRange("esqueletoMinimo", t.smallest(), 40.0, 400.0);
        T_LARGEST = b.comment("Largo del titan mas grande").defineInRange("esqueletoMaximo", t.largest(), 60.0, 600.0);
        T_BURIED = b.comment("Probabilidad de que esten medio enterrados").defineInRange("enterrados", t.buried(), 0.0, 1.0);
        T_WHOLE = b.comment("Probabilidad de que esten casi completos").defineInRange("completos", t.whole(), 0.0, 1.0);
        T_EROSION = b.comment("Desgaste de los huesos: 0 bien conservados, 1 muy erosionados").defineInRange("erosion", t.erosion(), 0.0, 1.0);
        b.pop().comment("El Abismo Eterno, el oceano sin fondo. Solo existe en mundos creados con la version 7.0 o posterior").push("abismo");
        GeoConfig.Abyss a = d.abyss();
        A_FREQUENCY = b.comment("Frecuencia: proporcion de huecos de unos 10500 bloques que intentan tener uno (0 = ninguno)")
                .defineInRange("frecuencia", a.frequency(), 0.0, 1.0);
        A_SIZE = b.comment("Tamano de sus regiones (1 = de 5000 a 10000 bloques de largo)").defineInRange("tamano", a.size(), 0.5, 2.5);
        A_PLAIN = b.comment("Profundidad de las llanuras abisales, en bloques bajo y=0").defineInRange("profundidadLlanuras", a.plain(), 200.0, 700.0);
        A_DEEPEST = b.comment("Profundidad de las fosas, en bloques bajo y=0; el mundo acaba en y=-1024").defineInRange("profundidadFosas", a.deepest(), 300.0, 1000.0);
        A_TRENCHES = b.comment("Cantidad de fosas").defineInRange("fosas", a.trenches(), 0.2, 3.0);
        A_RANGES = b.comment("Cantidad de cordilleras sumergidas").defineInRange("cordilleras", a.ranges(), 0.0, 1.0);
        A_HEIGHT = b.comment("Altura de las cordilleras sumergidas").defineInRange("alturaCordilleras", a.rangeHeight(), 80.0, 700.0);
        A_CAVERNS = b.comment("Cantidad de cavernas y tuneles inundados").defineInRange("cavernas", a.caverns(), 0.0, 1.6);
        b.pop();
        SPEC = b.build();
    }

    static GeoConfig read() {
        if (!SPEC.isLoaded()) return GeoConfig.DEFAULT;
        return new GeoConfig(SCALE.get(), SIZE.get(), CONTINENTS.get(), ISLANDS.get(), MOUNTAIN_HEIGHT.get(),
                MOUNTAINS.get(), OCEAN.get(), CAVERN_SIZE.get(), CAVERNS.get(), DEEPEST.get(), ROUGHNESS.get(),
                new GeoConfig.Titans(T_FREQUENCY.get(), T_SIZE.get(), T_AVERAGE.get(), T_HIGHEST.get(), T_WIDTH.get(), T_DENSITY.get(),
                        T_VALLEYS.get(), T_REMAINS.get(), T_SMALLEST.get(), T_LARGEST.get(), T_BURIED.get(), T_WHOLE.get(), T_EROSION.get()),
                new GeoConfig.Abyss(true, A_FREQUENCY.get(), A_SIZE.get(), A_PLAIN.get(), A_DEEPEST.get(), A_TRENCHES.get(), A_RANGES.get(), A_HEIGHT.get(), A_CAVERNS.get()));
    }
}
