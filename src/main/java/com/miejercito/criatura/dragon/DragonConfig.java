package com.miejercito.criatura.dragon;

import net.minecraftforge.common.ForgeConfigSpec;

/** Ajustes del Dragon Sombrio. Archivo por mundo: mundo/serverconfig/miejercito-dragon-sombrio.toml. */
public final class DragonConfig {
    private DragonConfig() {}

    public static final String FILE = "miejercito-dragon-sombrio.toml";
    public static final ForgeConfigSpec SPEC;
    static final ForgeConfigSpec.BooleanValue NESTS, WILD_EGGS_HATCH, TAMED_FIGHT_PLAYERS, BREAKS_LEAVES, BREATH_HURTS_OWN;
    static final ForgeConfigSpec.DoubleValue NEST_CHANCE, FEMALES, EGG_IN_NEST, LAYING, HEALTH, DAMAGE, TERRITORY, INCUBATION_DAYS, WILD_INCUBATION, FEEDING, TRUST, FLIGHT,
            BREATH_DAMAGE, BREATH_RANGE, WAVE_DAMAGE, WAVE_RANGE, VEIL_SHIELD;
    static final ForgeConfigSpec.DoubleValue[] GROWTH = new ForgeConfigSpec.DoubleValue[4];
    static final ForgeConfigSpec.IntValue POISON_SECONDS, POISON_LEVEL, BREATH_SECONDS, BREATH_REST, WAVE_REST, WAVE_BLIND, ROAR_REST, ROAR_SECONDS, VEIL_REST, VEIL_SECONDS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Dragon Sombrio").push("nidos");
        NESTS = b.comment("Si se generan nidos (cada uno con su dragon) en los pantanos nuevos").define("aparecen", true);
        NEST_CHANCE = b.comment("De los sitios buenos para un nido, parte que se usa: 1 todos, 0.5 la mitad").defineInRange("frecuencia", 1.0, 0.0, 1.0);
        FEMALES = b.comment("Parte de los dragones que son hembras").defineInRange("hembras", 0.5, 0.0, 1.0);
        EGG_IN_NEST = b.comment("Probabilidad de que el nido de una hembra tenga ya un huevo").defineInRange("huevoEnNido", 0.08, 0.0, 1.0);
        LAYING = b.comment("Probabilidad, cada dia de juego, de que una hembra adulta que duerme en su nido ponga un huevo si no lo tiene").defineInRange("puestaDiaria", 0.01, 0.0, 1.0);
        b.pop().push("adulto");
        HEALTH = b.comment("Multiplicador de vida, a todas las edades").defineInRange("vida", 1.0, 0.1, 2.8);
        DAMAGE = b.comment("Multiplicador de danio cuerpo a cuerpo").defineInRange("danio", 1.0, 0.0, 10.0);
        TERRITORY = b.comment("Radio de su territorio alrededor del nido, en bloques").defineInRange("territorio", 44.0, 12.0, 96.0);
        BREAKS_LEAVES = b.comment("Se abre paso entre hojas y enredaderas (ademas hace falta mobGriefing)").define("rompeHojas", true);
        b.pop().push("huevo");
        INCUBATION_DAYS = b.comment("Dias de juego que tarda en abrirse con todas las condiciones a favor (un dia son 20 minutos)").defineInRange("diasDeIncubacion", 4.0, 0.01, 200.0);
        WILD_EGGS_HATCH = b.comment("Si los huevos de un nido con su madre tambien llegan a abrirse").define("seAbrenEnElNido", true);
        WILD_INCUBATION = b.comment("Lo deprisa que va un huevo en su nido salvaje, respecto al que cuida un jugador").defineInRange("ritmoEnElNido", 0.25, 0.0, 10.0);
        b.pop().push("crecimiento");
        GROWTH[0] = b.comment("Dias de juego de cada edad").defineInRange("diasDeCria", 2.0, 0.01, 200.0);
        GROWTH[1] = b.defineInRange("diasDeJoven", 3.0, 0.01, 200.0);
        GROWTH[2] = b.defineInRange("diasDeSubadulto", 4.0, 0.01, 200.0);
        GROWTH[3] = b.comment("Dias que tarda un adulto recien hecho en llegar a su tamanio final").defineInRange("diasHastaTamanioFinal", 3.0, 0.01, 200.0);
        FEEDING = b.comment("Lo que adelanta cada comida, en minutos de juego").defineInRange("minutosPorComida", 1.5, 0.0, 60.0);
        TRUST = b.comment("Lo deprisa que se gana su confianza").defineInRange("confianza", 1.0, 0.05, 50.0);
        b.pop().push("montura");
        FLIGHT = b.comment("Multiplicador de la velocidad de vuelo").defineInRange("velocidadDeVuelo", 1.0, 0.3, 2.5);
        TAMED_FIGHT_PLAYERS = b.comment("Si un dragon criado puede atacar a otros jugadores (cuando atacan a su cuidador o a el)").define("atacaJugadores", true);
        b.pop().push("aliento");
        BREATH_DAMAGE = b.comment("Danio de cada golpe de veneno; da cinco por segundo").defineInRange("danio", 1.5, 0.0, 100.0);
        BREATH_RANGE = b.comment("Alcance en bloques de un adulto").defineInRange("alcance", 15.0, 3.0, 40.0);
        BREATH_SECONDS = b.comment("Duracion maxima de un soplido, en segundos").defineInRange("duracion", 4, 1, 9);
        BREATH_REST = b.comment("Descanso entre soplidos, en segundos").defineInRange("descanso", 7, 0, 600);
        POISON_SECONDS = b.comment("Segundos de veneno que deja").defineInRange("veneno", 8, 0, 600);
        POISON_LEVEL = b.comment("Nivel del veneno").defineInRange("nivelDeVeneno", 2, 1, 10);
        BREATH_HURTS_OWN = b.comment("Si el aliento alcanza a las mascotas y soldados de su cuidador. A su jinete no le afecta nunca").define("afectaALosSuyos", false);
        b.pop().push("oscuridad");
        WAVE_DAMAGE = b.comment("Danio de la onda de oscuridad").defineInRange("danio", 14.0, 0.0, 200.0);
        WAVE_RANGE = b.comment("Alcance en bloques").defineInRange("alcance", 24.0, 4.0, 48.0);
        WAVE_BLIND = b.comment("Segundos de oscuridad que deja").defineInRange("ceguera", 5, 0, 600);
        WAVE_REST = b.comment("Descanso en segundos").defineInRange("descanso", 9, 0, 600);
        b.pop().push("rugido");
        ROAR_SECONDS = b.comment("Segundos que acobarda").defineInRange("duracion", 7, 0, 600);
        ROAR_REST = b.comment("Descanso en segundos").defineInRange("descanso", 16, 0, 600);
        b.pop().push("manto_de_sombras");
        VEIL_SECONDS = b.comment("Segundos que dura").defineInRange("duracion", 8, 1, 600);
        VEIL_SHIELD = b.comment("Parte del danio que absorbe").defineInRange("proteccion", 0.4, 0.0, 1.0);
        VEIL_REST = b.comment("Descanso en segundos").defineInRange("descanso", 35, 0, 3600);
        b.pop();
        SPEC = b.build();
    }

    static <T> T get(ForgeConfigSpec.ConfigValue<T> value) { return SPEC.isLoaded() ? value.get() : value.getDefault(); }
}
