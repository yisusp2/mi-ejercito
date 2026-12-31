package com.miejercito.mundo.terreno;

import static com.miejercito.mundo.terreno.Noise.*;

/** La roca partida en columnas: lo que da a los acantilados su aspecto de tubos y escalones. */
public final class Rock {
    private Rock() {}

    /** Gris, blanca, terracota, caliza con musgo, arenisca a franjas, la montana de colores, los Titanes y el Abismo. */
    public static final int GREY = 0, WHITE = 1, CLAY = 2, MOSSY = 3, BANDS = 4, RAINBOW = 5, TITAN = 6, ABYSS = 7;

    /** De que esta hecha una comarca: la roca y, si va a franjas, desde que altura y cuanto miden. */
    public record Paint(int rock, int base, int tall) {}

    /** Donde acaba cada franja de la montana de colores (en milesimas de su altura). */
    private static final int[] RAINBOW_TOP = {70, 85, 170, 185, 270, 330, 345, 450, 470, 590, 635, 755, 795, 825, 880, 2000};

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

    /**
     * La franja que toca a esa altura: de 0 a 7 en la arenisca (y se repite) y de 0 a 15 en la montana de
     * colores. Ondulan un poco y cada columna las corta a su altura, como en una falla.
     */
    public static int band(Paint paint, int x, int y, int z) {
        if (paint.rock == TITAN) {
            // Cuatro pisos de roca segun la altura, con el limite muy quebrado, y cuatro variantes en cada uno
            double level = (y + 34 * wave(981, x, z, 420) + 11 * wave(982, x, z, 70) - 150) / 125;
            return (int) clamp(Math.floor(level) + 1, 0, 3) * 4 + (face(x, y, z) & 3);
        }
        if (paint.rock == ABYSS) {
            // Cuatro pisos segun la profundidad. Dentro de cada uno, estratos ondulados, y en cada columna algun bloque suelto
            double level = (-(y + 40 * wave(983, x, z, 380) + 12 * wave(984, x, z, 60)) - 95) / 205;
            double bed = y + 16 * wave(985, x, z, 300) + 4 * wave(986, x, z, 55);
            int face = face(x, y, z), layer = mix(987, floor(bed / 5.5), floor(bed / 23)) >>> 7 & 15;
            int kind = layer < 7 ? 0 : layer < 11 ? 1 : layer < 14 ? 2 : 3;
            return (int) clamp(Math.floor(level) + 1, 0, 3) * 4 + (face < 2 ? face + 1 & 3 : kind);
        }
        Joint j = new Joint();
        joint(977, x, z, 3.2, j);
        double at = y + 3.5 * wave(978, x, z, 60) + 2.4 * (j.a - 0.5);
        if (paint.rock == BANDS) return Math.floorMod(floor((at + 5 * wave(979, x, z, 340)) / 3.1), 8);
        int f = (int) ((at - paint.base) * 1000 / Math.max(1, paint.tall)), band = 0;
        while (f > RAINBOW_TOP[band]) band++;
        return band;
    }

    /** Que variante de roca (0 a 7) toca en una pared: la misma en tramos verticales de cada columna. */
    public static int face(int x, int y, int z) {
        Joint j = new Joint();
        joint(977, x, z, 3.2, j);
        int cell = mix(31, (int) Math.round(j.x * 8), (int) Math.round(j.z * 8));
        int part = Math.floorDiv(y + (cell >>> 4 & 15), 8 + (cell >>> 9 & 15));
        return mix(cell, part, 7) >>> 6 & 7;
    }
}
