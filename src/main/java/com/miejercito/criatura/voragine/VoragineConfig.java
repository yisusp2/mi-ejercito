package com.miejercito.criatura.voragine;

import net.minecraftforge.common.ForgeConfigSpec;

/** Ajustes de la Gran Voragine. Archivo por mundo: mundo/serverconfig/miejercito-gran-voragine.toml. */
public final class VoragineConfig {
    private VoragineConfig() {}

    public static final String FILE = "miejercito-gran-voragine.toml";
    public static final ForgeConfigSpec SPEC;
    static final ForgeConfigSpec.BooleanValue APPEARS;
    static final ForgeConfigSpec.DoubleValue CHANCE, TERRITORY, HEALTH, BITE, EMERGE, SWEEP, AGGRESSION;
    static final ForgeConfigSpec.IntValue REGION, RETURN_DAYS, BITE_REST, SWEEP_REST, BREACH_REST, CALM;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("La Gran Voragine").push("aparicion");
        APPEARS = b.comment("Si hay ejemplares en los desiertos").define("aparece", true);
        REGION = b.comment("Lado de la region del mundo en la que puede vivir como mucho un ejemplar, en bloques").defineInRange("region", 2048, 1024, 16384);
        CHANCE = b.comment("De las regiones con desierto suficiente, parte que tiene el suyo").defineInRange("frecuencia", 0.55, 0.0, 1.0);
        RETURN_DAYS = b.comment("Dias de juego que tarda otro en ocupar la region de uno muerto; 0, nunca").defineInRange("diasHastaOtro", 60, 0, 100000);
        b.pop().push("animal");
        TERRITORY = b.comment("Radio de su territorio, en bloques").defineInRange("territorio", 640.0, 200.0, 4000.0);
        HEALTH = b.comment("Vida").defineInRange("vida", 1000.0, 50.0, 1024.0);
        AGGRESSION = b.comment("Lo facil que es que una vibracion le interese: 0 nunca ataca, 1 normal").defineInRange("agresividad", 1.0, 0.0, 5.0);
        CALM = b.comment("Segundos que pasa en lo hondo despues de cada encuentro").defineInRange("calma", 210, 0, 7200);
        b.pop().push("habilidades");
        EMERGE = b.comment("Danio de la emergencia colosal en el centro").defineInRange("danioEmergencia", 18.0, 0.0, 400.0);
        BREACH_REST = b.comment("Segundos entre dos emergencias rapidas").defineInRange("descansoEmergencia", 18, 0, 600);
        BITE = b.comment("Danio del mordisco").defineInRange("danioMordisco", 26.0, 0.0, 400.0);
        BITE_REST = b.comment("Segundos entre mordiscos").defineInRange("descansoMordisco", 3, 0, 600);
        SWEEP = b.comment("Danio del barrido").defineInRange("danioBarrido", 12.0, 0.0, 400.0);
        SWEEP_REST = b.comment("Segundos entre barridos").defineInRange("descansoBarrido", 11, 0, 600);
        b.pop();
        SPEC = b.build();
    }

    static <T> T get(ForgeConfigSpec.ConfigValue<T> value) { return SPEC.isLoaded() ? value.get() : value.getDefault(); }
}
