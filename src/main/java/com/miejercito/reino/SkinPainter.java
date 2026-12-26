package com.miejercito.reino;

/**
 * Compone la piel de un NPC con las capas de Minecraft Comes Alive (GPL-3.0):
 * piel tintada, cara, ropa y peinado tintado. Imagenes 64x64 ARGB; sin dependencias del juego.
 */
public final class SkinPainter {
    private SkinPainter() {}

    public static int[] paint(int[] skin, int[] face, int[] clothes, int[] hair, int[] hairOverlay,
                              int skinColor, int hairColor, int eyeColor) {
        int[] img = new int[64 * 64];
        for (int i = 0; i < img.length; i++) {
            img[i] = over(img[i], tint(skin[i], skinColor));
            img[i] = over(img[i], eye(face[i], eyeColor));
            img[i] = over(img[i], clothes[i]);
            img[i] = over(img[i], tint(hair[i], hairColor));
            img[i] = over(img[i], hairOverlay[i]);
        }
        return img;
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

    public static int eyeColor(Genome g) {
        int[] colors = {0x8A5A30, 0xC29B35, 0x4CB346, 0x3A98E8, 0x9AB0C0};
        return colors[Math.min(4, (int) (g.eyes() * 5))];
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
