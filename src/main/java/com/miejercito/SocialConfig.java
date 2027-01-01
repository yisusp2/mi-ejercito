package com.miejercito;

import com.miejercito.reino.Race;
import com.miejercito.reino.Traits;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Razas, familias y charlas de cada mundo (serverconfig/miejercito-sociedad.toml). */
@Mod.EventBusSubscriber(modid = MiEjercito.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SocialConfig {
    private SocialConfig() {}

    static final ForgeConfigSpec SPEC;
    static final String FILE = "miejercito-sociedad.toml";
    private static final Map<Race, ForgeConfigSpec.IntValue> WEIGHTS = new EnumMap<>(Race.class);
    private static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> TAILS;
    private static final ForgeConfigSpec.DoubleValue GIFTS;
    private static final ForgeConfigSpec.BooleanValue ROMANCE;
    private static final ForgeConfigSpec.IntValue BIRTHS, CHILDREN, CROWD, TALKS, CHATTY;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Cuantos hay de cada raza entre quienes llegan de fuera; son proporciones, no tienen que sumar cien").push("razas");
        for (Race race : Race.values()) WEIGHTS.put(race, b.defineInRange(name(race), race.weight, 0, 1000));
        TAILS = b.comment("De cada mil kitsune, cuantos nacen con 1, 2, 3, 4, 5, 6, 7 y 8 colas")
                .defineList("colas_kitsune", List.of(620, 160, 110, 50, 30, 16, 10, 4), v -> v instanceof Integer i && i >= 0);
        GIFTS = b.comment("Fuerza de las ventajas de cada raza: 1 como estan pensadas, 0 ninguna").defineInRange("ventajas", 1.0, 0.0, 3.0);
        b.pop().push("familias");
        ROMANCE = b.comment("Los vecinos se enamoran, se casan y tienen hijos").define("amores", true);
        BIRTHS = b.comment("Probabilidad (%) de tener un hijo cada vez que un matrimonio charla").defineInRange("nacimientos", 6, 0, 100);
        CHILDREN = b.comment("Hijos por pareja, como mucho").defineInRange("hijos", 3, 0, 20);
        CROWD = b.comment("Sin nacimientos si ya hay tantos ciudadanos cerca").defineInRange("vecinos_maximos", 70, 1, 1000);
        b.pop().push("conversaciones");
        TALKS = b.comment("Charlas entre vecinos que pueden oirse a la vez cerca de un jugador").defineInRange("charlas_a_la_vez", 2, 0, 20);
        CHATTY = b.comment("Lo habladores que son: 100 lo normal, 0 no charlan entre ellos").defineInRange("frecuencia", 100, 0, 500);
        b.pop();
        SPEC = b.build();
    }

    private static String name(Race race) {
        return switch (race) {
            case HUMAN -> "humanos";
            case ELF -> "elfos";
            case DWARF -> "enanos";
            case DOG -> "gente_perro";
            case CAT -> "gente_gato";
            case WOLF -> "gente_lobo";
            case ANGEL -> "angeles";
            case DEMON -> "demonios";
            case KITSUNE -> "kitsune";
        };
    }

    @SubscribeEvent
    public static void loaded(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC || event instanceof ModConfigEvent.Unloading) return;
        WEIGHTS.forEach((race, value) -> race.weight = value.get());
        int[] odds = new int[8];
        List<? extends Integer> list = TAILS.get();
        for (int i = 0; i < 8 && i < list.size(); i++) odds[i] = list.get(i);
        Traits.tailOdds = odds;
    }

    static double gifts() { return SPEC.isLoaded() ? GIFTS.get() : 1; }

    static boolean romance() { return !SPEC.isLoaded() || ROMANCE.get(); }

    static int births() { return SPEC.isLoaded() ? BIRTHS.get() : 6; }

    static int children() { return SPEC.isLoaded() ? CHILDREN.get() : 3; }

    static int crowd() { return SPEC.isLoaded() ? CROWD.get() : 70; }

    static int talks() { return SPEC.isLoaded() ? TALKS.get() : 2; }

    static int chatty() { return SPEC.isLoaded() ? CHATTY.get() : 100; }
}
