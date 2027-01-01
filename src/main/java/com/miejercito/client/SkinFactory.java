package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.cuerpo.Looks;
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
import java.util.List;
import java.util.Map;

/** Elige las capas segun los genes y el oficio y crea la textura. */
public final class SkinFactory {
    private SkinFactory() {}

    private record Key(long genes, long traits, String outfit) {}

    private static final int KEPT = 400;
    /** Las pieles de quien hace mas que no se ve se liberan: antes se quedaban en memoria para siempre. */
    private static final Map<Key, ResourceLocation> CACHE = new java.util.LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, ResourceLocation> old) {
            if (size() <= KEPT) return false;
            Minecraft.getInstance().getTextureManager().release(old.getValue());
            return true;
        }
    };
    private static final Map<String, List<ResourceLocation>> FOLDERS = new HashMap<>();

    public static ResourceLocation get(long genes, long traits, String outfit) {
        Key key = new Key(genes, traits, outfit);
        ResourceLocation ready = CACHE.get(key);
        if (ready == null) CACHE.put(key, ready = create(genes, traits, outfit));
        return ready;
    }

    private static ResourceLocation create(long genes, long traits, String outfit) {
        Genome g = Genome.unpack(genes, traits);
        String sex = g.female() ? "female" : "male";
        List<ResourceLocation> hairs = list("hair/" + sex);
        int[] hair = new int[64 * 64];
        int[] hairOverlay = new int[64 * 64];
        if (!hairs.isEmpty()) {
            ResourceLocation style = hairs.get(Math.round(g.style() * 63) % hairs.size());
            hair = read(style);
            ResourceLocation extra = new ResourceLocation(style.getNamespace(),
                    style.getPath().replace("/hair/", "/hairover/"));
            if (list("hairover/" + sex).contains(extra)) hairOverlay = read(extra);
        }
        int[] pixels = SkinPainter.paint(
                read(file("skin/" + sex + "/" + SkinPainter.pick(genes, 1, 5) + ".png")),
                pick("face", genes, 2),
                pick("clothing/" + sex + "/" + outfit, genes, 3 + outfit.hashCode()),
                hair, hairOverlay, g, looks(g), !outfit.equals("child"));
        NativeImage image = new NativeImage(64, 64, true);
        for (int i = 0; i < pixels.length; i++) image.setPixelRGBA(i % 64, i / 64, swapRedBlue(pixels[i]));
        return Minecraft.getInstance().getTextureManager().register("miejercito_npc", new DynamicTexture(image));
    }

    private static final Map<Long, Looks> LOOKS = new java.util.LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Looks> old) { return size() > 600; }
    };

    /** Los colores de alguien; se calculan una vez y se guardan. */
    static Looks looks(Genome g) {
        long key = g.pack() * 31 + g.packTraits();
        Looks ready = LOOKS.get(key);
        if (ready == null) LOOKS.put(key, ready = Looks.of(g, palette("color_skin.png", SkinPainter.skinTone(g), SkinPainter.skinRedness(g)), palette("color_hair.png", g.eumelanin(), g.pheomelanin())));
        return ready;
    }

    private static ResourceLocation file(String path) {
        return new ResourceLocation(MiEjercito.ID, "textures/npc/" + path);
    }

    private static List<ResourceLocation> list(String folder) {
        return FOLDERS.computeIfAbsent(folder, f -> Minecraft.getInstance().getResourceManager()
                .listResources("textures/npc/" + f, p -> p.getPath().endsWith(".png")).keySet().stream()
                .filter(p -> p.getNamespace().equals(MiEjercito.ID)).sorted().toList());
    }

    private static int[] pick(String folder, long genes, int salt) {
        List<ResourceLocation> options = list(folder);
        return options.isEmpty() ? new int[64 * 64] : read(options.get(SkinPainter.pick(genes, salt, options.size())));
    }

    /** NativeImage usa el orden ABGR; el pintor, ARGB. */
    private static int swapRedBlue(int c) {
        return c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
    }

    private static int palette(String name, float down, float across) {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(file(name));
             NativeImage image = NativeImage.read(in)) {
            int x = (int) (across * (image.getWidth() - 1)), y = (int) (down * (image.getHeight() - 1));
            return swapRedBlue(image.getPixelRGBA(x, y)) & 0xFFFFFF;
        } catch (IOException e) {
            LogUtils.getLogger().warn("Falta la paleta {}", name, e);
            return 0xFFFFFF;
        }
    }

    private static int[] read(ResourceLocation file) {
        int[] pixels = new int[64 * 64];
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(file);
             NativeImage image = NativeImage.read(in)) {
            for (int i = 0; i < pixels.length; i++) pixels[i] = swapRedBlue(image.getPixelRGBA(i % 64, i / 64));
        } catch (IOException e) {
            LogUtils.getLogger().warn("Falta la textura {}", file, e);
        }
        return pixels;
    }
}
