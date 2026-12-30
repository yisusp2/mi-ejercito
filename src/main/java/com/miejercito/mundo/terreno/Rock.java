package com.miejercito.mundo.terreno;

import static com.miejercito.mundo.terreno.Noise.*;

/** La roca partida en columnas: lo que da a los acantilados su aspecto de tubos y escalones. */
public final class Rock {
    private Rock() {}

    /** Gris, blanca, terracota y caliza con musgo. */
    public static final int GREY = 0, WHITE = 1, CLAY = 2, MOSSY = 3;

    /** La columna a la que pertenece un punto: centro y dos sorteos de 0 a 1. */
    static final class Joint {
        double x, z, a, b;
    }

    static void joint(int seed, double x, double z, double size, Joint out) {
        int ci = floor(x / size), cj = floor(z / size), bi = 0, bj = 0;
        double best = 1e9;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                double px = (i + rand(seed, i, j, 0)) * size, pz = (j + rand(seed, i, j, 1)) * size;
                double d = (px - x) * (px - x) + (pz - z) * (pz - z);
                if (d >= best) continue;
                best = d;
                bi = i;
                bj = j;
                out.x = px;
                out.z = pz;
            }
        }
        out.a = rand(seed, bi, bj, 2);
        out.b = rand(seed, bi, bj, 3);
    }

    /** Que variante de roca (0 a 7) toca en una pared: la misma en tramos verticales de cada columna. */
    public static int face(int x, int y, int z) {
        Joint j = new Joint();
        joint(977, x, z, 3.2, j);
        int cell = mix(31, (int) Math.round(j.x * 8), (int) Math.round(j.z * 8));
        int part = Math.floorDiv(y + (cell >>> 4 & 15), 6 + (cell >>> 9 & 7));
        return mix(cell, part, 7) >>> 6 & 7;
    }
}
