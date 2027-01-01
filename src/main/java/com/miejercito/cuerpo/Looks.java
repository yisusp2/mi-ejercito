package com.miejercito.cuerpo;

import com.miejercito.reino.Genome;
import com.miejercito.reino.Race;
import com.miejercito.reino.Traits;

/**
 * Los colores de alguien, sacados de sus genes: piel, pelo, pelaje, ojos, cuernos, plumas y marcas.
 * Son continuos, asi que un hijo queda entre sus padres. Sin dependencias del juego.
 */
public record Looks(int skin, int hair, int fur, int furLight, int eyes, int white, int horn, int feather, int featherTip, int mark) {

    private static final int[] DEMON_SKIN = {0xB5483F, 0x8E3B52, 0x7A4A86, 0x56588F, 0x6D7488, 0x9A9490, 0xC77B62, 0x5A3A3A};
    private static final int[] DEMON_HAIR = {0x17131A, 0x3A1420, 0x6E1626, 0xD9D4DC, 0x3B2B55, 0x1D2233};
    private static final int[] ANGEL_HAIR = {0xF4E7C0, 0xE9C776, 0xF6F4F2, 0xB98A54, 0xE8BFB0, 0x6B4A35};
    private static final int[] KITSUNE_FUR = {0xC8652B, 0xE0913F, 0xF2EFEA, 0x2B2629, 0xA9AEB8, 0xE7C27A, 0x7C4630};
    private static final int[] FEATHERS = {0xFBFAF6, 0xF1E3C4, 0xD8DCE4, 0x9FA7B6, 0x6B5A50, 0x3A3A46, 0xE9CFCB, 0xB9CFE2};
    private static final int[] HORNS = {0x2A2326, 0x4B3A34, 0x8C7B66, 0xD8CBB0, 0x5C2A2C};
    private static final int[] PLAIN_EYES = {0x8A5A30, 0xC29B35, 0x4CB346, 0x3A98E8, 0x9AB0C0};
    private static final int[] ELF_EYES = {0x6FA84A, 0x3FB58C, 0x4C9BE8, 0x8F7BE0, 0xB0C4CC, 0xC9A93C};
    private static final int[] CAT_EYES = {0xE0B52E, 0xB7D03A, 0x5CC46A, 0x56B8E6, 0xE08A2E};
    private static final int[] WOLF_EYES = {0xD9A441, 0xC2702E, 0x8FB8D8, 0xA7A3A0};
    private static final int[] ANGEL_EYES = {0xFFD86B, 0x9FE0FF, 0xD9F3FF, 0xC7B4FF, 0xB8F0C8};
    private static final int[] DEMON_EYES = {0xFF5A3C, 0xFFB02E, 0xE84BC4, 0xA6FF4D, 0x7FD8FF, 0xFFE9A8};
    private static final int[] KITSUNE_EYES = {0xE8A22E, 0xD4532E, 0x4FB6A8, 0x8A6BE0, 0x6FB04A};

    /** `natural` y `naturalHair` son los tonos de las paletas de siempre. */
    public static Looks of(Genome g, int natural, int naturalHair) {
        Traits t = g.traits();
        Race race = g.race();
        int skin = switch (race) {
            // Uno de cada tres demonios tiene la piel de cualquiera; los demas, la de su pueblo
            case DEMON -> t.glow() < 0.3F ? blend(natural, along(DEMON_SKIN, g.hemoglobin()), 0.35F) : blend(along(DEMON_SKIN, g.hemoglobin()), 0x2A1E26, g.melanin() * 0.45F);
            case ANGEL -> blend(natural, 0xFFF2DC, 0.22F);
            case ELF -> blend(natural, 0xF2E6D2, 0.10F);
            case DWARF -> blend(natural, 0xC98A66, 0.16F);
            default -> natural;
        };
        int hair = switch (race) {
            case DEMON -> blend(along(DEMON_HAIR, g.eumelanin()), naturalHair, 0.12F);
            case ANGEL -> blend(along(ANGEL_HAIR, g.eumelanin()), naturalHair, 0.15F);
            case KITSUNE -> along(KITSUNE_FUR, t.plume());
            default -> naturalHair;
        };
        int fur = race == Race.KITSUNE ? hair : race.beast() ? blend(naturalHair, along(new int[] {0x8A6A4C, 0xB9956B, 0x54463E, 0x9A9896, 0xE4DACB, 0x35302F}, t.plume()), 0.35F) : naturalHair;
        boolean pale = lum(fur) > 0.72F;
        int light = pale ? blend(fur, t.pattern() < 0.5F ? 0x3A3236 : 0xC8743A, 0.55F) : blend(fur, 0xF6F1E8, 0.78F);
        int[] shades = switch (race) {
            case ELF -> ELF_EYES;
            case CAT -> CAT_EYES;
            case WOLF, DOG -> WOLF_EYES;
            case ANGEL -> ANGEL_EYES;
            case DEMON -> DEMON_EYES;
            case KITSUNE -> KITSUNE_EYES;
            default -> PLAIN_EYES;
        };
        int eyes = race == Race.HUMAN || race == Race.DWARF ? shades[Math.min(4, (int) (g.eyes() * 5))] : along(shades, g.eyes());
        // Algunos demonios tienen oscuro lo que los demas tenemos blanco
        int white = race == Race.DEMON && t.glow() > 0.45F ? 0x241A22 : 0;
        int feather = along(FEATHERS, t.plume()), tip = t.pattern() < 0.35F ? feather : t.pattern() < 0.6F ? blend(feather, 0xE3B85A, 0.6F) : t.pattern() < 0.8F ? blend(feather, 0x4A4653, 0.6F) : blend(feather, 0xFFFFFF, 0.6F);
        int mark = switch (race) {
            case DEMON -> lum(skin) > 0.42F ? blend(skin, 0x3A0F1C, 0.62F) : blend(skin, eyes, 0.6F);
            case ANGEL -> 0xF0C860;
            case KITSUNE -> pale ? 0xC8402E : 0xB8352A;
            case ELF -> blend(skin, 0x3F7A5A, 0.5F);
            default -> blend(skin, 0x5A3A2A, 0.4F);
        };
        return new Looks(skin, hair, fur, light, eyes, white, along(HORNS, t.horns()), feather, tip, mark);
    }

    /** El color que cae en ese punto de una tira, mezclando los dos vecinos a medias para que no salgan tonos sucios. */
    private static int along(int[] colors, float at) {
        float x = Math.max(0, Math.min(0.9999F, at)) * colors.length;
        int i = (int) x;
        float f = x - i;
        return f < 0.7F || i + 1 >= colors.length ? colors[i] : blend(colors[i], colors[i + 1], (f - 0.7F) * 1.6F);
    }

    public static int blend(int a, int b, float t) {
        int r = mix(a >> 16 & 255, b >> 16 & 255, t), g = mix(a >> 8 & 255, b >> 8 & 255, t), c = mix(a & 255, b & 255, t);
        return r << 16 | g << 8 | c;
    }

    private static int mix(int a, int b, float t) { return Math.round(a + (b - a) * Math.max(0, Math.min(1, t))); }

    public static float lum(int c) { return ((c >> 16 & 255) * 0.30F + (c >> 8 & 255) * 0.59F + (c & 255) * 0.11F) / 255; }
}
