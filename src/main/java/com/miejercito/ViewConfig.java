package com.miejercito;

import net.minecraftforge.common.ForgeConfigSpec;

/** Ajustes de imagen de cada jugador (config/miejercito-vista.toml). No cambian nada del mundo. */
public final class ViewConfig {
    private ViewConfig() {}

    static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.DoubleValue DARKNESS;
    private static final ForgeConfigSpec.BooleanValue RAYS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("abismo");
        DARKNESS = b.comment("Cuanto oscurece el Abismo Eterno al bajar: 1 como esta pensado, 0 nada").defineInRange("oscuridad", 1.0, 0.0, 1.0);
        RAYS = b.comment("Rayos de luz bajo la superficie del Abismo Eterno").define("rayos", true);
        b.pop();
        SPEC = b.build();
    }

    public static double darkness() { return SPEC.isLoaded() ? DARKNESS.get() : 1; }

    public static boolean rays() { return !SPEC.isLoaded() || RAYS.get(); }
}
