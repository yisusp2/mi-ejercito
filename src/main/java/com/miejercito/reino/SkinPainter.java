package com.miejercito.reino;

import com.miejercito.cuerpo.Looks;

/**
 * Compone la piel de un NPC con las capas de Minecraft Comes Alive (GPL-3.0):
 * piel tintada, cara, ropa y peinado tintado. Imagenes 64x64 ARGB; sin dependencias del juego.
 */
public final class SkinPainter {
    private SkinPainter() {}

    /** @param grown si ya es adulto: los ninios no llevan barba ni cicatrices */
    public static int[] paint(int[] skin, int[] face, int[] clothes, int[] hair, int[] hairOverlay, Genome g, Looks l, boolean grown) {
        int[] img = new int[64 * 64];
        for (int i = 0; i < img.length; i++) img[i] = over(img[i], tint(skin[i], l.skin()));
        marks(img, g, l, grown);
        for (int i = 0; i < img.length; i++) {
            int eye = eye(face[i], l.eyes());
            // Lo blanco del ojo, oscuro en algunos demonios
            if (l.white() != 0 && eye >>> 24 != 0 && white(face[i])) eye = 0xFF000000 | l.white();
            img[i] = over(img[i], eye);
            img[i] = over(img[i], clothes[i]);
            img[i] = over(img[i], tint(hair[i], l.hair()));
            img[i] = over(img[i], hairOverlay[i]);
        }
        return img;
    }

    private static boolean white(int pixel) {
        int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
        return Math.max(r, Math.max(g, b)) >= 160 && Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 32;
    }

    /** Un punto de la cara (0..7 de izquierda a derecha y de la frente a la barbilla), con transparencia. */
    private static void dot(int[] img, int x, int y, int color, int alpha) { img[(8 + y) * 64 + 8 + x] = over(img[(8 + y) * 64 + 8 + x], alpha << 24 | color); }

    private static void both(int[] img, int x, int y, int color, int alpha) {
        dot(img, x, y, color, alpha);
        dot(img, 7 - x, y, color, alpha);
    }

    /** Lo que hace distinta a cada cara: pecas, lunares, barba de dias, cicatrices, y las marcas propias de cada pueblo. */
    private static void marks(int[] img, Genome g, Looks l, boolean grown) {
        Traits t = g.traits();
        int c = l.mark(), m = t.marks();
        switch (g.race()) {
            case DEMON -> {
                switch (m % 6) {
                    case 0 -> {
                        for (int y = 1; y < 7; y++) both(img, 2, y, c, y > 3 && y < 6 ? 90 : 220);
                    }
                    case 1 -> {
                        both(img, 0, 5, c, 230);
                        both(img, 1, 6, c, 230);
                        both(img, 0, 7, c, 160);
                    }
                    case 2 -> {
                        for (int[] p : new int[][] {{3, 0}, {3, 1}, {3, 2}, {2, 1}}) both(img, p[0], p[1], c, 230);
                    }
                    case 3 -> {
                        both(img, 0, 2, c, 220);
                        both(img, 1, 3, c, 220);
                        both(img, 2, 3, c, 180);
                        both(img, 3, 7, c, 200);
                    }
                    case 4 -> {
                        for (int y = 0; y < 8; y++) for (int x = 0; x < (y % 3 == 0 ? 3 : 2); x++) dot(img, x, y, c, 190);
                    }
                    default -> {
                        both(img, 1, 1, c, 230);
                        both(img, 3, 2, c, 230);
                        both(img, 0, 6, c, 230);
                    }
                }
                // Las manos y los brazos llevan el mismo dibujo
                for (int[] arm : new int[][] {{40, 16}, {32, 48}}) {
                    for (int y = 4; y < 16; y++) for (int x = 0; x < 16; x++) {
                        boolean line = switch (m % 3) {
                            case 0 -> y == 12 || y == 14 && x % 4 < 3;
                            case 1 -> x % 4 == (y / 2 + 1) % 4;
                            default -> y >= 13 && (x + y) % 2 == 0;
                        };
                        int i = (arm[1] + y) * 64 + arm[0] + x;
                        if (line && img[i] >>> 24 != 0) img[i] = over(img[i], 170 << 24 | c);
                    }
                }
            }
            case ANGEL -> {
                switch (m % 5) {
                    case 1 -> both(img, 3, 1, c, 210);
                    case 2 -> {
                        both(img, 1, 6, c, 190);
                        both(img, 2, 6, c, 110);
                    }
                    case 3 -> {
                        both(img, 3, 0, c, 200);
                        both(img, 3, 1, c, 200);
                        both(img, 2, 1, c, 130);
                    }
                    case 4 -> {
                        both(img, 1, 5, c, 110);
                        both(img, 0, 6, c, 110);
                        both(img, 2, 6, c, 110);
                    }
                    default -> {}
                }
                both(img, 1, 6, 0xF2A79A, 50);
            }
            case KITSUNE -> {
                switch (m % 4) {
                    case 0 -> {
                        both(img, 0, 5, c, 210);
                        both(img, 0, 7, c, 210);
                        both(img, 1, 6, c, 120);
                    }
                    case 1 -> {
                        both(img, 3, 0, c, 220);
                        both(img, 3, 1, c, 170);
                        both(img, 1, 3, c, 150);
                    }
                    case 2 -> {
                        both(img, 0, 3, c, 210);
                        both(img, 1, 3, c, 150);
                        both(img, 0, 6, c, 180);
                    }
                    default -> both(img, 1, 3, c, 190);
                }
            }
            case ELF -> {
                if (m % 4 == 0) {
                    both(img, 0, 5, c, 170);
                    both(img, 1, 6, c, 170);
                    both(img, 0, 6, c, 90);
                } else if (m % 4 == 1) both(img, 3, 1, c, 170);
                freckles(img, t, 0xC98F68, 70);
            }
            case DOG, CAT, WOLF -> {
                // Hocico claro y nariz oscura
                for (int x = 2; x < 6; x++) for (int y = 6; y < 8; y++) dot(img, x, y, Looks.blend(l.skin(), 0xFFF4E6, 0.5F), 110);
                both(img, 3, 6, m % 2 == 0 ? 0x4A2C2C : 0xC4777A, 200);
                if (m % 4 == 0) both(img, 0, 6, l.fur(), 150);
                if (m % 4 == 1) {
                    both(img, 0, 5, l.fur(), 170);
                    both(img, 0, 7, l.fur(), 170);
                }
                if (m % 5 == 2) for (int x = 0; x < 3; x++) for (int y = 2; y < 6; y++) dot(img, x, y, l.fur(), 120);
            }
            default -> {
                if (m == 1 || m == 2 || m == 11) freckles(img, t, 0xA9603A, 120);
                if (m == 7) dot(img, t.pattern() < 0.5F ? 1 : 6, 6, 0x4A2A1E, 210);
                if (m == 10 || m == 12) {
                    both(img, 1, 6, 0xE07A6A, 80);
                    both(img, 0, 6, 0xE07A6A, 50);
                }
                if (grown && m == 3) for (int y = 2; y < 7; y++) dot(img, 5 + (y > 4 ? 1 : 0), y, Looks.blend(l.skin(), 0xF3C6BC, 0.6F), 200);
                if (grown && !g.female() && g.race() == Race.HUMAN && (m >= 4 && m <= 6 || m == 8 || m == 9 || m == 13)) {
                    // De la barba de tres dias a la barba entera
                    boolean full = m >= 8;
                    for (int x = 0; x < 8; x++) {
                        dot(img, x, 7, l.hair(), full ? 235 : 90);
                        if (x < 2 || x > 5) dot(img, x, 6, l.hair(), full ? 220 : 75);
                        if (full && m == 9 && (x == 0 || x == 7)) dot(img, x, 5, l.hair(), 220);
                    }
                    if (full) for (int x = 2; x < 6; x++) dot(img, x, 5, l.hair(), m == 13 ? 220 : 60);
                }
            }
        }
    }

    private static void freckles(int[] img, Traits t, int color, int alpha) {
        if (t.pattern() < 0.35F) return;
        for (int[] p : new int[][] {{1, 5}, {2, 6}, {0, 6}}) both(img, p[0], p[1], color, alpha);
    }

    /** Eleccion estable entre varias opciones a partir de los genes. */
    public static int pick(long genes, int salt, int count) {
        long mixed = (genes + salt) * 0x9E3779B97F4A7C15L;
        return count <= 0 ? 0 : (int) Math.floorMod(mixed >>> 24, (long) count);
    }

    /** Fila del mapa de color de piel: reparte los tonos para que el rostro siga legible. */
    public static float skinTone(Genome g) {
        return (float) Math.pow(g.melanin(), 1.8) * 0.75f;
    }

    /** Columna del mapa de color de piel, sin llegar a los rojos mas intensos. */
    public static float skinRedness(Genome g) {
        return g.hemoglobin() * 0.6f;
    }

    /** El blanco del ojo no se toca, el iris toma el color y los detalles se oscurecen. */
    private static int eye(int pixel, int color) {
        int a = pixel >>> 24;
        if (a == 0) return 0;
        int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        if (a == 1 || (a == 255 && max >= 160 && max - min <= 32)) return 0xFF000000 | pixel;
        return tint(pixel, max >= 32 ? color : 0x808080);
    }

    private static int tint(int pixel, int color) {
        int a = pixel >>> 24;
        int r = (pixel >> 16 & 255) * (color >> 16 & 255) / 255;
        int g = (pixel >> 8 & 255) * (color >> 8 & 255) / 255;
        int b = (pixel & 255) * (color & 255) / 255;
        return a << 24 | r << 16 | g << 8 | b;
    }

    private static int over(int below, int above) {
        int a = above >>> 24;
        if (a == 0) return below;
        if (a == 255 || (below >>> 24) == 0) return above;
        int r = ((above >> 16 & 255) * a + (below >> 16 & 255) * (255 - a)) / 255;
        int g = ((above >> 8 & 255) * a + (below >> 8 & 255) * (255 - a)) / 255;
        int b = ((above & 255) * a + (below & 255) * (255 - a)) / 255;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}
