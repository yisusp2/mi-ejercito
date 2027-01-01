package com.miejercito;

import net.minecraftforge.common.ForgeConfigSpec;

/** Ajustes de imagen y sonido de cada jugador (config/miejercito-vista.toml). No cambian nada del mundo. */
public final class ViewConfig {
    private ViewConfig() {}

    /** Que pasa cuando hablan varios a la vez. */
    public enum Crowd {
        /** Se oye una charla; las demas, solo escritas. */
        UNA,
        /** Se oye siempre la mas cercana, aunque corte a otra. */
        CERCANA,
        /** Se oyen todas, hasta el maximo. */
        TODAS
    }

    static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.DoubleValue DARKNESS, VOLUME, DIRECT, AMBIENT, DISTANCE;
    private static final ForgeConfigSpec.BooleanValue RAYS, VOICES, MOTION;
    private static final ForgeConfigSpec.IntValue OFTEN, AT_ONCE, MOTION_DISTANCE;
    private static final ForgeConfigSpec.EnumValue<Crowd> CROWD;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("abismo");
        DARKNESS = b.comment("Cuanto oscurece el Abismo Eterno al bajar: 1 como esta pensado, 0 nada").defineInRange("oscuridad", 1.0, 0.0, 1.0);
        RAYS = b.comment("Rayos de luz bajo la superficie del Abismo Eterno").define("rayos", true);
        b.pop().push("voces");
        VOICES = b.comment("Los NPC hablan de viva voz. Sin voces, las conversaciones escritas siguen igual").define("activadas", true);
        VOLUME = b.comment("Volumen de todas las voces").defineInRange("volumen", 1.0, 0.0, 2.0);
        DIRECT = b.comment("Volumen de quien habla contigo").defineInRange("volumen_conversacion", 1.0, 0.0, 2.0);
        AMBIENT = b.comment("Volumen de las charlas entre vecinos").defineInRange("volumen_ambiente", 0.7, 0.0, 2.0);
        OFTEN = b.comment("De cada cien charlas entre vecinos, cuantas se oyen; el resto solo se leen").defineInRange("frecuencia", 100, 0, 100);
        DISTANCE = b.comment("A cuantos bloques se dejan de oir").defineInRange("distancia", 18.0, 4.0, 48.0);
        CROWD = b.comment("Si hablan varios a la vez: UNA (solo una charla), CERCANA (la mas cercana manda) o TODAS").defineEnum("a_la_vez", Crowd.CERCANA);
        AT_ONCE = b.comment("Voces a la vez como mucho, con TODAS").defineInRange("maximo", 3, 1, 6);
        b.pop().push("razas");
        MOTION = b.comment("Movimiento de orejas, colas y alas").define("movimiento", true);
        MOTION_DISTANCE = b.comment("A partir de cuantos bloques dejan de moverse").defineInRange("distancia", 40, 8, 128);
        b.pop();
        SPEC = b.build();
    }

    public static double darkness() { return SPEC.isLoaded() ? DARKNESS.get() : 1; }

    public static boolean rays() { return !SPEC.isLoaded() || RAYS.get(); }

    public static boolean voices() { return !SPEC.isLoaded() || VOICES.get(); }

    /** El boton de la ventana de conversacion. */
    public static void voices(boolean on) {
        VOICES.set(on);
        VOICES.save();
    }

    public static float volume(boolean direct) { return (float) (SPEC.isLoaded() ? VOLUME.get() * (direct ? DIRECT.get() : AMBIENT.get()) : 1); }

    public static int often() { return SPEC.isLoaded() ? OFTEN.get() : 100; }

    public static double distance() { return SPEC.isLoaded() ? DISTANCE.get() : 18; }

    public static Crowd crowd() { return SPEC.isLoaded() ? CROWD.get() : Crowd.CERCANA; }

    public static int atOnce() { return SPEC.isLoaded() ? AT_ONCE.get() : 3; }

    public static boolean motion() { return !SPEC.isLoaded() || MOTION.get(); }

    public static int motionDistance() { return SPEC.isLoaded() ? MOTION_DISTANCE.get() : 40; }
}
