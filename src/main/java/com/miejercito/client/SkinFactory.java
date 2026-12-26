package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.reino.Genome;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Pinta la piel de cada NPC: genetica (piel, pelo, ojos) mas la ropa de su oficio. */
public final class SkinFactory {
    private SkinFactory() {}

    private static final int[] SKIN = {0xF3D2B8, 0xE8BC98, 0xD6A27A, 0xC68E6A, 0xA8714E, 0x7F5136, 0x563624};
    private static final int[] HAIR = {0x17120F, 0x3B2A1E, 0x6E3B1C, 0x9A5A28, 0xD8B25A, 0xB0432A, 0xB9B9B4};
    private static final int[] EYES = {0x4A2F1D, 0x3F6B8A, 0x2F6D45, 0x6B6F73, 0x8A6A20};
    private static final Map<String, ResourceLocation> CACHE = new HashMap<>();

    public static ResourceLocation get(int genomeBits, String outfit) {
        return CACHE.computeIfAbsent(genomeBits + ":" + outfit, key -> create(Genome.unpack(genomeBits), outfit));
    }

    private static ResourceLocation create(Genome genome, String outfit) {
        NativeImage image = new NativeImage(64, 64, true);
        int skin = SKIN[genome.skin() % SKIN.length];
        int hair = HAIR[genome.hair() % HAIR.length];

        // Cuerpo desnudo: cabeza, torso, brazos y piernas
        box(image, 0, 0, 8, 8, 8, skin);
        box(image, 16, 16, 8, 12, 4, skin);
        box(image, 40, 16, 4, 12, 4, skin);
        box(image, 32, 48, 4, 12, 4, skin);
        box(image, 0, 16, 4, 12, 4, skin);
        box(image, 16, 48, 4, 12, 4, skin);

        // Cara
        for (int x : new int[]{9, 13}) fill(image, x, 12, 2, 1, 0xF2F0EA);
        fill(image, 10, 12, 1, 1, EYES[genome.eyes() % EYES.length]);
        fill(image, 13, 12, 1, 1, EYES[genome.eyes() % EYES.length]);
        fill(image, 9, 11, 2, 1, hair);
        fill(image, 13, 11, 2, 1, hair);
        fill(image, 11, 13, 2, 1, shade(skin, 0.82F));
        fill(image, genome.female() ? 11 : 10, 14, genome.female() ? 2 : 4, 1, genome.female() ? 0xB0524E : 0x7A4636);

        overlay(image, outfit);

        // Pelo por encima de la ropa: 0 corto, 1 largo, 2 rapado, 3 recogido
        if (genome.style() == 2) {
            fill(image, 8, 0, 8, 8, shade(hair, 1.1F));
        } else {
            fill(image, 8, 0, 8, 8, hair);
            fill(image, 8, 8, 8, 2, hair);
            fill(image, 0, 8, 8, 3, hair);
            fill(image, 16, 8, 8, 3, hair);
            fill(image, 24, 8, 8, 7, hair);
            if (genome.style() == 1) {
                fill(image, 0, 11, 4, 5, hair);
                fill(image, 20, 11, 4, 5, hair);
                fill(image, 24, 15, 8, 1, hair);
                fill(image, 32, 20, 8, 5, hair);
            } else if (genome.style() == 3) {
                fill(image, 27, 15, 2, 1, hair);
                fill(image, 35, 20, 2, 6, hair);
            }
        }
        return Minecraft.getInstance().getTextureManager().register("miejercito_npc", new DynamicTexture(image));
    }

    private static void overlay(NativeImage image, String outfit) {
        ResourceLocation file = new ResourceLocation(MiEjercito.ID, "textures/entity/ropa_" + outfit + ".png");
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(file);
             NativeImage clothes = NativeImage.read(in)) {
            for (int x = 0; x < 64; x++) {
                for (int y = 0; y < 64; y++) {
                    int pixel = clothes.getPixelRGBA(x, y);
                    if ((pixel >>> 24) != 0) image.setPixelRGBA(x, y, pixel);
                }
            }
        } catch (IOException e) {
            LogUtils.getLogger().warn("Falta la ropa {}", file, e);
        }
    }

    private static void box(NativeImage image, int u, int v, int w, int h, int d, int rgb) {
        fill(image, u + d, v, w, d, rgb);
        fill(image, u + d + w, v, w, d, rgb);
        fill(image, u, v + d, 2 * d + 2 * w, h, rgb);
    }

    /** Rellena con un ligero grano; NativeImage usa el orden ABGR. */
    private static void fill(NativeImage image, int x, int y, int w, int h, int rgb) {
        for (int i = x; i < x + w; i++) {
            for (int j = y; j < y + h; j++) {
                int c = shade(rgb, 0.97F + ((i * 31 + j * 17) % 7) / 100.0F);
                image.setPixelRGBA(i, j, 0xFF000000 | (c & 0xFF) << 16 | (c & 0xFF00) | (c >> 16 & 0xFF));
            }
        }
    }

    private static int shade(int rgb, float factor) {
        int r = Math.min(255, (int) ((rgb >> 16 & 0xFF) * factor));
        int g = Math.min(255, (int) ((rgb >> 8 & 0xFF) * factor));
        int b = Math.min(255, (int) ((rgb & 0xFF) * factor));
        return r << 16 | g << 8 | b;
    }
}
