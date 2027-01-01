package com.miejercito.criatura.abismo;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/** Ajustes del Devorador Abisal. Archivo por mundo: mundo/serverconfig/miejercito-criaturas.toml. */
public final class DevourerConfig {
    private DevourerConfig() {}

    public static final String FILE = "miejercito-criaturas.toml";
    public static final ForgeConfigSpec SPEC;
    static final ForgeConfigSpec.BooleanValue APPEARS, HUNTS_PLAYERS;
    static final ForgeConfigSpec.IntValue RARITY, DEPTH, FROM_PLAYERS, APART;
    static final ForgeConfigSpec.DoubleValue HEALTH, DAMAGE;
    static final ForgeConfigSpec.ConfigValue<List<? extends String>> PREY, SPARED;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Criaturas de Mi Ejercito y Reinos").push("devorador_abisal");
        APPEARS = b.comment("Si aparece por si solo en el Abismo Eterno").define("aparece", true);
        RARITY = b.comment("Rareza: sale adelante uno de cada tantos intentos del juego en un sitio valido. Mas alto = mas raro.",
                        "900000 es, de media, uno cada doce horas de juego dentro del Abismo y a menos de 128 bloques; 75000, uno cada hora")
                .defineInRange("rareza", 900_000, 1, 100_000_000);
        DEPTH = b.comment("Profundidad minima bajo la superficie a la que aparece, en bloques").defineInRange("profundidadMinima", 250, 60, 900);
        FROM_PLAYERS = b.comment("Distancia minima a cualquier jugador al aparecer: nunca se le ve surgir").defineInRange("distanciaJugadores", 88, 32, 128);
        APART = b.comment("Distancia minima entre dos ejemplares; es solitario").defineInRange("separacion", 400, 64, 2000);
        HEALTH = b.comment("Multiplicador de vida").defineInRange("vida", 1.0, 0.1, 2.2);
        DAMAGE = b.comment("Multiplicador de danio").defineInRange("danio", 1.0, 0.1, 10.0);
        HUNTS_PLAYERS = b.comment("Si puede tomar a los jugadores por presas. Aunque no, se defiende si le atacan").define("cazaJugadores", true);
        PREY = b.comment("Otras presas: entidades (\"mod:bicho\") o etiquetas (\"#mod:etiqueta\"). Se suman a las de la etiqueta miejercito:criaturas/presas_abisales")
                .defineListAllowEmpty(List.of("presas"), List::of, o -> o instanceof String);
        SPARED = b.comment("Entidades o etiquetas que nunca caza, aunque esten entre las presas").defineListAllowEmpty(List.of("respeta"), List::of, o -> o instanceof String);
        b.pop();
        SPEC = b.build();
    }

    static <T> T get(ForgeConfigSpec.ConfigValue<T> value) { return SPEC.isLoaded() ? value.get() : value.getDefault(); }
}
