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
            CAVERN_SIZE, CAVERNS, ROUGHNESS;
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
        b.pop();
        SPEC = b.build();
    }

    static GeoConfig read() {
        if (!SPEC.isLoaded()) return GeoConfig.DEFAULT;
        return new GeoConfig(SCALE.get(), SIZE.get(), CONTINENTS.get(), ISLANDS.get(), MOUNTAIN_HEIGHT.get(),
                MOUNTAINS.get(), OCEAN.get(), CAVERN_SIZE.get(), CAVERNS.get(), DEEPEST.get(), ROUGHNESS.get());
    }
}
