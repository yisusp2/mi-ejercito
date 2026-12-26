package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.reino.Genome;
import com.miejercito.reino.SkinPainter;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Convierte lo que pinta SkinPainter en una textura del juego. */
public final class SkinFactory {
    private SkinFactory() {}

    private static final Map<String, ResourceLocation> CACHE = new HashMap<>();

    public static ResourceLocation get(long genes, String outfit) {
        return CACHE.computeIfAbsent(genes + ":" + outfit, key -> create(Genome.unpack(genes), outfit));
    }

    private static ResourceLocation create(Genome genome, String outfit) {
        int[] pixels = SkinPainter.paint(genome, clothes(genome.female() ? outfit + "_f" : outfit));
        NativeImage image = new NativeImage(64, 64, true);
        for (int i = 0; i < pixels.length; i++) image.setPixelRGBA(i % 64, i / 64, swapRedBlue(pixels[i]));
        return Minecraft.getInstance().getTextureManager().register("miejercito_npc", new DynamicTexture(image));
    }

    /** NativeImage usa el orden ABGR; el pintor, ARGB. */
    private static int swapRedBlue(int c) {
        return c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
    }

    private static int[] clothes(String name) {
        int[] pixels = new int[64 * 64];
        ResourceLocation file = new ResourceLocation(MiEjercito.ID, "textures/entity/ropa_" + name + ".png");
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(file);
             NativeImage image = NativeImage.read(in)) {
            for (int i = 0; i < pixels.length; i++) pixels[i] = swapRedBlue(image.getPixelRGBA(i % 64, i / 64));
        } catch (IOException e) {
            LogUtils.getLogger().warn("Falta la ropa {}", file, e);
        }
        return pixels;
    }
}
