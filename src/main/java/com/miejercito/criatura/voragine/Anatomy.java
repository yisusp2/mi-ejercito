package com.miejercito.criatura.voragine;

import net.minecraft.util.Mth;

/** Las medidas del animal, en bloques. Las comparten el servidor (golpes, empujones) y el cliente (modelo, arena). */
public final class Anatomy {
    private Anatomy() {}

    /** Entre anillo y anillo, y lo que hay de la articulacion de la cabeza al primero. */
    public static final double GAP = 6.05, NECK = 3;
    /** Lo que sobresale la cabeza por delante de su articulacion, y la punta de la cola por detras del ultimo anillo. */
    public static final double SKULL = 25, TAIL = 20;
    /** Radio de la cabeza y el mayor del cuerpo. */
    public static final double HEAD_RADIUS = 10, GIRTH = 9;
    public static final int FEWEST = 33, MOST = 42;
    private static final float[] AT = {0, 0.06F, 0.16F, 0.40F, 0.62F, 0.80F, 1}, RADIUS = {7.3F, 7.9F, 8.8F, 9, 7.4F, 5.2F, 3};

    public enum Kind {
        NECK("cuello", 7.9F), TRUNK("torso", 8.7F), SCARRED("torso_viejo", 8.7F), TAIL("cola", 5.6F), TIP("punta", 3.2F);

        public final String file;
        /** Radio con el que esta hecho el modelo. */
        public final float radius;

        Kind(String file, float radius) {
            this.file = file;
            this.radius = radius;
        }
    }

    /** Radio a esa parte del cuerpo: 0 en la nuca, 1 en la punta. */
    public static float radius(double u) {
        float f = (float) Mth.clamp(u, 0, 1);
        int i = 1;
        while (i < AT.length - 1 && f > AT[i]) i++;
        return Mth.lerp((f - AT[i - 1]) / (AT[i] - AT[i - 1]), RADIUS[i - 1], RADIUS[i]);
    }

    public static Kind kind(int ring, int rings) {
        float u = ring / (rings - 1F);
        return ring < 3 ? Kind.NECK : ring == rings - 1 ? Kind.TIP : u > 0.66F ? Kind.TAIL : ring % 4 == 2 ? Kind.SCARRED : Kind.TRUNK;
    }

    /** Distancia de la articulacion de la cabeza al centro de ese anillo. */
    public static double behind(int ring) { return NECK + ring * GAP; }

    /** De la articulacion de la cabeza a la punta de la cola. */
    public static double body(int rings) { return behind(rings - 1) + TAIL; }

    public static double length(int rings) { return SKULL + body(rings); }

    /** Radio a esa distancia por detras de la articulacion (negativa, por delante: la cabeza). */
    public static double girth(double behind, int rings) {
        if (behind < 0) return behind < -SKULL ? 0 : HEAD_RADIUS * (behind < -14 ? 0.55 + 0.45 * (behind + SKULL) / 11 : 1);
        double u = (behind - NECK) / (GAP * (rings - 1));
        return u > 1 ? Math.max(0.5, 3 * (1 - (behind - behind(rings - 1)) / TAIL)) : radius(u);
    }
}
