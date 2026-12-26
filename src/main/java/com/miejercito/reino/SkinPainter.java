package com.miejercito.reino;

/** Pinta una piel 64x64 (ARGB) a partir de los genes y la ropa. Sin dependencias del juego. */
public final class SkinPainter {
    private SkinPainter() {}

    public static int[] paint(Genome g, int[] clothes) {
        int[] img = new int[64 * 64];
        // Piel: melanina (claro-oscuro) y hemoglobina (palido-rosado)
        int skin = mix(mix(0xF7DCC8, 0xF0B9A0, g.hemoglobin()), mix(0x5A3A28, 0x6E3426, g.hemoglobin()),
                g.melanin());
        // Pelo: eumelanina (rubio-negro) y feomelanina (pelirrojo)
        int hair = mix(mix(0xE6C578, 0x1C1512, (float) Math.sqrt(g.eumelanin())),
                mix(0xC4562A, 0x4A1F14, g.eumelanin()), g.pheomelanin());
        int[] eyeColors = {0x5A3418, 0x7A5A22, 0x3E7A4A, 0x3A74A8, 0x7E8C99};
        int eye = eyeColors[Math.min(4, (int) (g.eyes() * 5))];

        // Cuerpo: cabeza, torso, brazos y piernas
        box(img, 0, 0, 8, 8, 8, skin);
        box(img, 16, 16, 8, 12, 4, skin);
        box(img, 40, 16, 4, 12, 4, skin);
        box(img, 32, 48, 4, 12, 4, skin);
        box(img, 0, 16, 4, 12, 4, skin);
        box(img, 16, 48, 4, 12, 4, skin);

        face(img, g, skin, hair, eye);
        hair(img, g, hair);

        for (int i = 0; i < img.length; i++) {
            if ((clothes[i] >>> 24) != 0) img[i] = clothes[i];
        }
        if (g.female()) longHair(img, g, hair);
        return img;
    }

    private static void face(int[] img, Genome g, int skin, int hair, int eye) {
        int variant = Math.min(2, (int) (g.face() * 3));
        int brow = mix(hair, 0x000000, 0.2F);
        // Ojos: blanco por fuera e iris por dentro
        set(img, 9, 12, 0xF4F1EC);
        set(img, 10, 12, eye);
        set(img, 13, 12, eye);
        set(img, 14, 12, 0xF4F1EC);
        int browRow = variant == 2 ? 10 : 11;
        fill(img, 9, browRow, 2, 1, brow);
        fill(img, 13, browRow, 2, 1, brow);
        if (g.female()) {
            set(img, 9, 11, mix(skin, 0x1A1010, 0.75F));
            set(img, 14, 11, mix(skin, 0x1A1010, 0.75F));
        }
        // Nariz y mejillas
        fill(img, 11, 13, 2, 1, mix(skin, 0x7A3A28, 0.18F));
        set(img, 9, 13, mix(skin, 0xE0605A, g.female() ? 0.28F : 0.12F));
        set(img, 14, 13, mix(skin, 0xE0605A, g.female() ? 0.28F : 0.12F));
        if (g.female()) {
            fill(img, 11, 14, 2, 1, mix(skin, 0xC0303A, 0.6F));
        } else {
            fill(img, variant == 1 ? 10 : 11, 14, variant == 1 ? 4 : 2, 1, mix(skin, 0x6A2A20, 0.5F));
            if (g.face() > 0.66F) {            // barba
                fill(img, 8, 13, 1, 3, hair);
                fill(img, 15, 13, 1, 3, hair);
                fill(img, 9, 15, 6, 1, hair);
                fill(img, 10, 14, 1, 1, hair);
                fill(img, 13, 14, 1, 1, hair);
            } else if (g.face() > 0.45F) {     // barba de tres dias
                fill(img, 9, 15, 6, 1, mix(skin, hair, 0.35F));
            }
        }
    }

    private static void hair(int[] img, Genome g, int hair) {
        int style = Math.min(3, (int) (g.style() * 4));
        boolean cropped = !g.female() && style == 3;
        int base = cropped ? mix(hair, 0x8A6A55, 0.45F) : hair;
        fill(img, 8, 0, 8, 8, base);                       // coronilla
        fill(img, 0, 8, 8, cropped ? 2 : 3, base);         // lados
        fill(img, 16, 8, 8, cropped ? 2 : 3, base);
        fill(img, 24, 8, 8, cropped ? 4 : 7, base);        // nuca
        fill(img, 8, 8, 8, cropped ? 1 : 2, base);         // flequillo
        if (cropped) return;
        // Volumen en la capa exterior
        int light = mix(hair, 0xFFFFFF, 0.12F);
        fill(img, 40, 0, 8, 8, hair);
        fill(img, 32, 8, 8, 2, hair);
        fill(img, 48, 8, 8, 2, hair);
        fill(img, 56, 8, 8, 4, hair);
        if (style == 0) {
            fill(img, 40, 8, 8, 1, hair);
        } else if (style == 1) {                           // raya al lado
            fill(img, 40, 8, 5, 2, hair);
            set(img, 40, 10, hair);
            fill(img, 43, 0, 1, 8, light);
        } else {                                           // revuelto
            for (int x = 40; x < 48; x++) fill(img, x, 8, 1, 1 + (x * 7 + 3) % 2, x % 3 == 0 ? light : hair);
        }
    }

    /** 0 melena, 1 melena larga, 2 moño, 3 trenza. */
    private static void longHair(int[] img, Genome g, int hair) {
        int style = Math.min(3, (int) (g.style() * 4));
        // Mechones que enmarcan la cara (capa exterior)
        fill(img, 40, 11, 1, style <= 1 ? 5 : 3, hair);
        fill(img, 47, 11, 1, style <= 1 ? 5 : 3, hair);
        if (style <= 1) {                                  // melena sobre los hombros
            int length = style == 1 ? 5 : 2;
            fill(img, 20, 36, 2, length, hair);
            fill(img, 26, 36, 2, length, hair);
        }
        if (style <= 1) {
            fill(img, 0, 11, 5, 5, hair);                  // lados de la cabeza
            fill(img, 19, 11, 5, 5, hair);
            fill(img, 24, 15, 8, 1, hair);
            fill(img, 32, 11, 4, 5, hair);
            fill(img, 52, 11, 4, 5, hair);
            fill(img, 56, 12, 8, 4, hair);
            fill(img, 32, 36, 8, style == 1 ? 9 : 4, hair); // espalda (capa de la chaqueta)
        } else if (style == 2) {
            fill(img, 27, 8, 2, 1, mix(hair, 0xFFFFFF, 0.15F));
            fill(img, 58, 9, 4, 4, mix(hair, 0x000000, 0.15F));
        } else {
            fill(img, 27, 15, 2, 1, hair);
            for (int y = 36; y < 46; y++) fill(img, 35, y, 2, 1, mix(hair, 0x000000, y % 2 * 0.25F));
            fill(img, 35, 46, 2, 1, 0xB03040);
        }
    }

    private static void box(int[] img, int u, int v, int w, int h, int d, int rgb) {
        fill(img, u + d, v, w, d, mix(rgb, 0xFFFFFF, 0.06F));
        fill(img, u + d + w, v, w, d, mix(rgb, 0x000000, 0.15F));
        for (int y = 0; y < h; y++) {                      // sombreado vertical
            fill(img, u, v + d + y, 2 * d + 2 * w, 1, mix(rgb, 0x000000, 0.09F * y / h));
        }
    }

    private static void set(int[] img, int x, int y, int rgb) {
        img[y * 64 + x] = 0xFF000000 | rgb;
    }

    private static void fill(int[] img, int x, int y, int w, int h, int rgb) {
        for (int i = x; i < x + w; i++) {
            for (int j = y; j < y + h; j++) {
                float grain = ((i * 31 + j * 17) % 7 - 3) / 100.0F;
                set(img, i, j, grain > 0 ? mix(rgb, 0xFFFFFF, grain) : mix(rgb, 0x000000, -grain));
            }
        }
    }

    static int mix(int a, int b, float t) {
        int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }
}
