package com.miejercito.cuerpo;

import com.miejercito.cuerpo.Stage.Skin;
import com.miejercito.reino.Genome;
import com.miejercito.reino.Race;
import com.miejercito.reino.Traits;

/**
 * Las piezas que cada raza lleva de mas: orejas, colas, cuernos, alas, barbas. Cada una es una cadena de cajas con sus propios giros.
 * La forma sale de los genes y la postura, de Motion. Sin dependencias del juego: las herramientas dibujan con este mismo codigo.
 */
public final class Anatomy {
    private Anatomy() {}

    private static final float PI = (float) Math.PI;

    // ---------------------------------------------------------------- Cabeza

    /** Desde el pivote de la cabeza: la cara mira a -z, la coronilla esta en y = -8. */
    public static void head(Stage s, Genome g, Looks l, Motion m, boolean child, boolean helmet) {
        Race race = g.race(), blood = g.traits().blood();
        switch (race) {
            case ELF -> pointed(s, g, l, m, 1);
            case DEMON -> pointed(s, g, l, m, 0.8F);
            case CAT -> cat(s, g, l, m);
            case DOG -> dog(s, g, l, m);
            case WOLF -> wolf(s, g, l, m, 1);
            case KITSUNE -> fox(s, g, l, m, 1);
            case DWARF -> {
                if (!child) beard(s, g, l, m);
            }
            default -> {}
        }
        if (race == Race.DEMON && !helmet) horns(s, g, l, child ? 0.45F : 1);
        if (race == Race.ANGEL && g.traits().glow() > 0.35F) tufts(s, g, l, m);
        if (blood == race || race.beast() || race == Race.KITSUNE) return;
        // Lo que asoma del otro lado de la familia: menudo y solo si no choca con lo propio
        boolean plain = race == Race.HUMAN || race == Race.DWARF || race == Race.ANGEL;
        if (plain && (blood == Race.ELF || blood == Race.DEMON)) pointed(s, g, l, m, 0.55F);
        if (plain && blood.beast() && g.traits().ears() > 0.4F && !helmet) {
            if (blood == Race.CAT) cat(s, g, l, m);
            else wolf(s, g, l, m, 0.75F);
        }
        if (plain && blood == Race.KITSUNE && g.traits().ears() > 0.4F && !helmet) fox(s, g, l, m, 0.75F);
        if (blood == Race.DEMON && g.traits().horns() > 0.3F && !helmet) horns(s, g, l, child ? 0.25F : 0.45F);
        if (blood == Race.ANGEL && g.traits().wings() > 0.3F) tufts(s, g, l, m);
    }

    /** Una caja en el lado derecho o izquierdo: x se cuenta hacia fuera. */
    private static void side(Stage s, int side, float x, float y, float z, float w, float h, float d, Skin skin, int color) {
        s.box(side > 0 ? x : -x - w, y, z, w, h, d, skin, color);
    }

    private static float swivel(Motion m, int side) { return side > 0 ? m.earLeft : m.earRight; }

    private static float twitch(Motion m, int side) { return (float) Math.sin(m.time() * 1.9) * (side > 0 ? m.twitchLeft : m.twitchRight) * 0.35F; }

    /** Orejas puntiagudas: salen del lado de la cara; con pena caen y con miedo se pegan. */
    private static void pointed(Stage s, Genome g, Looks l, Motion m, float size) {
        Traits t = g.traits();
        boolean demon = g.race() == Race.DEMON;
        float length = (0.75F + t.ears() * 0.75F) * size, up = 0.55F - t.tail() * 0.5F - m.earDroop * 0.7F - m.earBack * 0.25F + (demon ? 0.15F : 0);
        for (int k = 1; k >= -1; k -= 2) {
            s.push();
            s.move(k * 3.8F, -4.2F, -0.4F);
            s.turn(0, -k * (0.35F + m.earBack * 0.55F + swivel(m, k) * 0.3F * k), -k * (up + twitch(m, k)));
            side(s, k, 0, -1.5F, -0.5F, 1.8F * length, 2.6F, 1, Skin.SMOOTH, l.skin());
            s.move(k * 1.7F * length, -0.2F, 0);
            s.turn(0, -k * 0.12F, -k * 0.12F);
            side(s, k, 0, -1.1F, -0.4F, 1.7F * length, 1.8F, 0.8F, Skin.SMOOTH, l.skin());
            s.move(k * 1.6F * length, -0.2F, 0);
            s.turn(0, 0, -k * 0.18F);
            side(s, k, 0, -0.6F, -0.3F, 1.6F * length, 0.9F, 0.6F, Skin.SMOOTH, Looks.blend(l.skin(), 0xE08A80, 0.25F));
            s.pop();
        }
    }

    private static void root(Stage s, int k, float x, float y, float z, Motion m, float out, float lean) {
        s.move(k * x, y, z);
        // Hacia atras con miedo o rabia, hacia fuera con pena, y de lado hacia lo que suena
        s.turn(-m.earBack * 0.95F + lean, -swivel(m, k), k * (out + m.earDroop * 0.9F + m.earBack * 0.25F) + twitch(m, k));
    }

    private static void cat(Stage s, Genome g, Looks l, Motion m) {
        Traits t = g.traits();
        float h = 0.85F + t.ears() * 0.45F;
        boolean folded = t.ears() < 0.12F, lynx = t.ears() > 0.8F;
        int back = t.marks() % 3 == 1 ? Looks.blend(l.fur(), 0x2A2226, 0.55F) : l.fur();
        for (int k = 1; k >= -1; k -= 2) {
            s.push();
            root(s, k, 2.6F, -7.6F, -0.6F, m, 0.16F, 0);
            s.box(-1.5F, -1.7F * h, -0.6F, 3, 1.9F * h, 1.1F, Skin.FUR, back);
            s.box(-1, -1.5F * h, -0.85F, 2, 1.6F * h, 0.3F, Skin.DOWN, 0xE8A8AC);
            s.move(0, -1.6F * h, 0);
            if (folded) s.turn(1.9F, 0, 0);
            side(s, k, -0.9F, -1.1F * h, -0.5F, 2, 1.2F * h, 0.9F, Skin.FUR, back);
            side(s, k, -0.5F, -0.9F * h, -0.72F, 1.2F, 0.9F * h, 0.25F, Skin.DOWN, 0xE8A8AC);
            side(s, k, -0.2F, -1.9F * h, -0.4F, 1, 0.9F * h, 0.7F, Skin.FUR, back);
            if (lynx) side(s, k, 0, -3.3F * h, -0.2F, 0.5F, 1.6F * h, 0.4F, Skin.LONG_FUR, 0x2A2226);
            s.pop();
        }
    }

    private static void dog(Stage s, Genome g, Looks l, Motion m) {
        Traits t = g.traits();
        if (t.ears() > 0.72F) {
            wolf(s, g, l, m, 0.95F);
            return;
        }
        int color = t.marks() % 3 == 0 ? Looks.blend(l.fur(), 0x30241F, 0.5F) : l.fur();
        if (t.ears() > 0.45F) {
            // A medio levantar: la punta se dobla hacia delante
            for (int k = 1; k >= -1; k -= 2) {
                s.push();
                root(s, k, 2.9F, -7.5F, -0.4F, m, 0.30F, 0);
                s.box(-1.4F, -1.9F, -0.7F, 2.8F, 2.1F, 1.3F, Skin.FUR, color);
                s.move(0, -1.8F, -0.2F);
                s.turn(1.75F - m.earBack * 0.6F, 0, 0);
                s.box(-1.2F, -2.1F, -0.5F, 2.4F, 2.2F, 1, Skin.FUR, color);
                s.pop();
            }
            return;
        }
        // Caidas: se levantan un poco con la alegria y se pegan con el miedo
        float length = 3.6F + t.tail() * 2;
        for (int k = 1; k >= -1; k -= 2) {
            s.push();
            s.move(k * 3.5F, -7.9F, -0.5F);
            s.turn(-m.earBack * 0.35F + swivel(m, k) * 0.3F, -swivel(m, k) * 0.4F, -k * (0.32F - m.earDroop * 0.25F + Math.max(0, m.tailLift - 0.6F) * 0.5F) + twitch(m, k));
            side(s, k, -0.2F, -0.4F, -1.4F, 1.5F, 1.6F, 2.8F, Skin.FUR, color);
            side(s, k, 0.3F, 0.8F, -1.5F, 1.1F, length * 0.6F, 3, Skin.FUR, color);
            s.move(k * 0.3F, length * 0.55F + 0.7F, 0);
            s.turn(0, 0, k * 0.16F);
            side(s, k, 0, 0, -1.2F, 1, length * 0.45F, 2.4F, Skin.FUR, Looks.blend(color, 0x1E1816, 0.18F));
            s.pop();
        }
    }

    private static void wolf(Stage s, Genome g, Looks l, Motion m, float size) {
        float h = (0.9F + g.traits().ears() * 0.3F) * size;
        int fur = g.race() == Race.WOLF || g.race() == Race.DOG ? l.fur() : l.hair();
        for (int k = 1; k >= -1; k -= 2) {
            s.push();
            root(s, k, 2.5F, -7.6F, -0.5F, m, 0.12F, 0.08F);
            s.box(-1.6F * size, -2.2F * h, -0.7F, 3.2F * size, 2.4F * h, 1.4F, Skin.FUR, fur);
            s.box(-1 * size, -1.9F * h, -0.95F, 2 * size, 2 * h, 0.3F, Skin.DOWN, Looks.blend(fur, 0xF0E0D4, 0.6F));
            side(s, k, -1 * size, -3.7F * h, -0.6F, 2.2F * size, 1.6F * h, 1.2F, Skin.FUR, fur);
            side(s, k, -0.6F * size, -3.2F * h, -0.82F, 1.3F * size, 1.4F * h, 0.25F, Skin.DOWN, Looks.blend(fur, 0xF0E0D4, 0.6F));
            side(s, k, -0.4F * size, -4.9F * h, -0.5F, 1.2F * size, 1.3F * h, 1, Skin.FUR, Looks.blend(fur, 0x1E1A1C, 0.45F));
            s.pop();
        }
    }

    /** Las del kitsune: altas, anchas en la base, de punta oscura y con pelusa clara dentro. */
    private static void fox(Stage s, Genome g, Looks l, Motion m, float size) {
        float h = (0.84F + g.traits().ears() * 0.30F) * size, w = size * (1.14F - g.traits().ears() * 0.12F);
        int fur = g.race() == Race.KITSUNE ? l.fur() : l.hair(), tip = Looks.lum(fur) < 0.3F ? Looks.blend(fur, 0xF2ECE4, 0.75F) : 0x2B2024, down = Looks.blend(fur, 0xFFF6EA, 0.82F);
        for (int k = 1; k >= -1; k -= 2) {
            s.push();
            root(s, k, 2.6F, -7.4F, -0.5F, m, 0.20F, 0.05F);
            s.box(-1.9F * w, -2 * h, -0.8F, 3.8F * w, 2.3F * h, 1.5F, Skin.FUR, fur);
            s.box(-1.2F * w, -1.9F * h, -1.1F, 2.4F * w, 2 * h, 0.4F, Skin.LONG_FUR, down);
            s.move(k * 0.15F, -1.9F * h, 0);
            s.turn(-m.earBack * 0.15F, 0, k * 0.05F);
            s.box(-1.4F * w, -1.7F * h, -0.7F, 2.8F * w, 1.8F * h, 1.3F, Skin.FUR, fur);
            s.box(-0.8F * w, -1.5F * h, -0.95F, 1.6F * w, 1.6F * h, 0.3F, Skin.LONG_FUR, down);
            s.move(k * 0.1F, -1.6F * h, 0);
            s.box(-0.9F * w, -1.4F * h, -0.6F, 1.8F * w, 1.5F * h, 1.1F, Skin.FUR, tip);
            s.box(-0.45F * w, -2.3F * h, -0.5F, 0.9F * w, h, 0.9F, Skin.FUR, tip);
            s.pop();
        }
    }

    /** Cinco familias de cuernos; el gen decide el tamanio y las marcas, la forma. */
    private static void horns(Stage s, Genome g, Looks l, float grown) {
        Traits t = g.traits();
        int shape = t.marks() % 5, n = new int[] {5, 8, 4, 2, 6}[shape];
        float size = (0.75F + t.horns() * 0.55F) * grown, wide = 1.9F * size, step = new float[] {1.5F, 1.35F, 1.7F, 1.3F, 1.4F}[shape] * size;
        boolean broken = t.pattern() > 0.94F;
        for (int k = 1; k >= -1; k -= 2) {
            s.push();
            s.move(k * (shape == 1 ? 3.1F : 2.3F), -7.3F, shape == 1 ? -1.2F : -2.1F);
            switch (shape) {
                case 0 -> s.turn(0.25F, 0, k * 0.35F);
                case 1 -> s.turn(0.1F, 0, k * 0.85F);
                case 2 -> s.turn(0.15F, 0, k * 0.18F);
                case 3 -> s.turn(0.1F, 0, k * 0.3F);
                default -> s.turn(0, 0, k * 0.95F);
            }
            int count = broken && k > 0 ? Math.max(1, n / 2) : n;
            for (int i = 0; i < count; i++) {
                float w = wide * (1 - i / (float) n * 0.72F);
                // Anillos: un tramo claro y otro oscuro
                int color = i % 2 == 0 ? l.horn() : Looks.blend(l.horn(), 0xFFF2DC, 0.16F);
                s.box(-w / 2, -step, -w / 2, w, step + 0.35F, w, Skin.HORN, i >= n - 1 ? Looks.blend(l.horn(), 0xFFF2DC, 0.35F) : color);
                s.move(0, -step, 0);
                switch (shape) {
                    case 0 -> s.turn(-0.38F, 0, -k * 0.05F);
                    case 1 -> s.turn(-0.62F, 0, k * 0.06F);
                    case 2 -> s.turn(i == 0 ? 0.1F : -0.06F, 0, 0);
                    case 3 -> s.turn(-0.15F, 0, 0);
                    default -> s.turn(-0.04F, 0, -k * 0.30F);
                }
            }
            s.pop();
        }
    }

    /** Plumitas en las sienes: se levantan con la alegria y se pegan con el miedo. */
    private static void tufts(Stage s, Genome g, Looks l, Motion m) {
        float length = 2.6F + g.traits().wings() * 2;
        for (int k = 1; k >= -1; k -= 2) {
            for (int i = 0; i < 3; i++) {
                s.push();
                s.move(k * 4.05F, -5.6F + i * 1.1F, -0.6F + i * 0.4F);
                s.turn(0, -k * (1.15F + m.earBack * 0.3F), -k * (0.75F - i * 0.42F - m.earBack * 0.5F - m.earDroop * 0.8F + m.wingOpen * 0.35F));
                side(s, k, 0, -0.6F, -0.15F, length * (1 - i * 0.18F), 1.2F, 0.3F, Skin.FEATHER, i == 0 ? l.feather() : l.featherTip());
                s.pop();
            }
        }
    }

    /** Barbas de enano, y trenzas de enana. */
    private static void beard(Stage s, Genome g, Looks l, Motion m) {
        int style = g.traits().marks() % 4, color = l.hair(), dark = Looks.blend(color, 0x20140E, 0.22F), ring = new int[] {0xC9A24A, 0xA9ADB5, 0x8C5A3A}[g.traits().marks() % 3];
        float swing = m.tailLag * 0.4F + (float) Math.sin(m.time() * 0.08 + m.seed()) * 0.04F + (float) Math.sin(m.time() * 0.9) * 0.04F * m.nod, length = 0.8F + g.traits().tail() * 0.7F;
        if (g.female()) {
            for (int k = 1; k >= -1; k -= 2) {
                s.push();
                s.move(k * 3.9F, -2.4F, 0.6F);
                s.turn(-0.1F, 0, -k * 0.10F + swing);
                int n = 3 + Math.round(length * 2);
                for (int i = 0; i < n; i++) {
                    s.box(-0.95F, 0, -0.95F, 1.9F, 1.7F, 1.9F, Skin.BRAID, i % 2 == 0 ? color : dark);
                    s.move(0, 1.6F, 0);
                    s.turn(0.05F, 0, swing * 0.35F);
                }
                s.box(-0.7F, 0, -0.7F, 1.4F, 0.6F, 1.4F, Skin.SMOOTH, ring);
                s.box(-0.8F, 0.6F, -0.6F, 1.6F, 1.2F, 1.2F, Skin.LONG_FUR, color);
                s.pop();
            }
            return;
        }
        // Bigote y mejillas
        s.box(-3, -2.0F, -4.8F, 6, 1, 0.9F, Skin.LONG_FUR, dark);
        for (int k = 1; k >= -1; k -= 2) side(s, k, 2.9F, -2.3F, -4.4F, 1.4F, 2.9F, 2.6F, Skin.LONG_FUR, color);
        s.push();
        s.move(0, -1.2F, -3.7F);
        s.turn(-0.12F - m.nod * (float) Math.abs(Math.sin(m.time() * 0.55)) * 0.09F, 0, swing * 0.4F);
        float w = style == 3 ? 5.4F : 6.6F, h = style == 3 ? 2.2F : 3.4F * length + 1.2F;
        s.box(-w / 2, 0, -1.3F, w, h, 1.9F, Skin.LONG_FUR, color);
        s.move(0, h - 0.3F, 0);
        switch (style) {
            case 0 -> {
                s.turn(-0.04F, 0, swing * 0.5F);
                s.box(-2.4F, 0, -1.1F, 4.8F, 2.2F * length, 1.6F, Skin.LONG_FUR, color);
                s.box(-1.3F, 2 * length, -0.9F, 2.6F, 1.4F, 1.3F, Skin.LONG_FUR, dark);
            }
            case 1 -> {
                s.turn(0, 0, swing * 0.6F);
                for (int i = 0; i < 3; i++) {
                    s.box(-1.1F, 0, -1.1F, 2.2F, 1.6F, 1.7F, Skin.BRAID, i % 2 == 0 ? color : dark);
                    s.move(0, 1.5F, 0);
                    s.turn(0, 0, swing * 0.4F);
                }
                s.box(-0.8F, 0, -0.9F, 1.6F, 0.7F, 1.3F, Skin.SMOOTH, ring);
            }
            case 2 -> {
                for (int k = 1; k >= -1; k -= 2) {
                    s.push();
                    s.move(k * 1.9F, 0, 0);
                    s.turn(0, 0, -k * 0.12F + swing * 0.6F);
                    s.box(-0.9F, 0, -1, 1.8F, 1.6F, 1.5F, Skin.BRAID, color);
                    s.box(-0.8F, 1.5F, -0.9F, 1.6F, 1.5F, 1.3F, Skin.BRAID, dark);
                    s.box(-0.6F, 2.9F, -0.8F, 1.2F, 0.6F, 1.1F, Skin.SMOOTH, ring);
                    s.pop();
                }
            }
            default -> {}
        }
        s.pop();
    }

    // ---------------------------------------------------------------- Cuerpo

    /** Desde el pivote del torso: la espalda esta en z = 2 y la cintura en y = 12. */
    public static void body(Stage s, Genome g, Looks l, Motion m, boolean child, boolean far) {
        switch (g.race()) {
            case DOG, CAT, WOLF -> furTail(s, g, l, m);
            case DEMON -> demonTail(s, g, l, m);
            case KITSUNE -> foxTails(s, g, l, m);
            case ANGEL -> wings(s, g, l, m, child ? 0.72F : 1, far);
            default -> {}
        }
    }

    /** El balanceo de un tramo: una onda que nace en la base y llega tarde a la punta. */
    private static float wave(Motion m, int link, float phase, float pace) { return m.tailAmp * (float) Math.sin(m.tailPhase * pace * 2 - link * 0.55F + phase); }

    private static void furTail(Stage s, Genome g, Looks l, Motion m) {
        Traits t = g.traits();
        Race race = g.race();
        int n = race == Race.CAT ? 7 : 5;
        float length = (race == Race.CAT ? 11.5F : race == Race.WOLF ? 11 : 8.5F) * (0.72F + t.tail() * 0.5F), step = length / n;
        // Hay perros de cola enroscada, recta y de plumero, y gatos de cola corta o esponjosa
        boolean curly = race == Race.DOG && t.pattern() > 0.66F, plume = race == Race.DOG && t.pattern() < 0.33F, bob = race == Race.CAT && t.tail() < 0.10F, fluffy = race == Race.CAT && t.tail() > 0.70F;
        if (bob) n = 2;
        int rings = t.marks() % 4, dark = Looks.blend(l.fur(), 0x241C1E, 0.55F);
        s.push();
        s.move(0, 10.6F, 1.6F);
        s.turn(m.tailLift * 1.15F - 0.42F + m.tremble(1), m.tailSide + wave(m, 0, 0, 1) * 0.8F - m.tailLag * 0.5F, 0);
        for (int i = 0; i < n; i++) {
            float v = (i + 0.5F) / n, w = switch (race) {
                case CAT -> (fluffy ? 1.5F + 1.3F * (float) Math.sin(v * PI * 0.85F) : 1.45F - v * 0.25F);
                case WOLF -> 1.9F + 2.1F * (float) Math.sin(Math.min(1, v * 1.12F) * PI * 0.85F);
                default -> plume ? 1.5F + 1.7F * v : 2.1F - v * 0.9F;
            };
            w *= 1 + m.tailPuff * (race == Race.CAT ? 0.9F : 0.45F);
            boolean tip = i == n - 1;
            int color = race == Race.WOLF ? tip ? l.furLight() : i == 0 ? l.fur() : Looks.blend(l.fur(), dark, 0.25F)
                    : rings == 1 && i % 2 == 1 ? dark : rings == 2 && tip ? l.furLight() : rings == 3 && v > 0.55F ? dark : l.fur();
            s.box(-w / 2, -w / 2, -0.2F, w, w, step + 0.5F, w > 2.2F ? Skin.LONG_FUR : Skin.FUR, color);
            s.move(0, 0, step);
            float bend = curly ? 0.55F : race == Race.CAT ? m.tailCurl * (i < 2 ? -0.28F : 0.42F) : m.tailCurl * 0.16F;
            s.turn(bend, wave(m, i + 1, 0, 1) * 0.62F - m.tailLag * 0.16F, 0);
        }
        s.pop();
    }

    private static void demonTail(Stage s, Genome g, Looks l, Motion m) {
        Traits t = g.traits();
        int n = 9, tipShape = t.marks() % 3, color = Looks.blend(l.skin(), 0x1E1216, 0.22F);
        float step = (1.55F + t.tail() * 0.6F);
        s.push();
        s.move(0, 10.8F, 1.7F);
        s.turn(m.tailLift * 0.9F - 0.75F + m.tremble(2), m.tailSide + wave(m, 0, 0, 1) * 0.5F - m.tailLag * 0.45F, 0);
        for (int i = 0; i < n; i++) {
            float w = 1.7F - i * 0.11F;
            s.box(-w / 2, -w / 2, -0.15F, w, w, step + 0.35F, Skin.SMOOTH, i % 2 == 0 ? color : Looks.blend(color, 0x120A0E, 0.16F));
            s.move(0, 0, step);
            // Primero cae y luego remonta, como un anzuelo
            s.turn((i < 3 ? -0.10F : 0.10F + m.tailCurl * 0.24F), wave(m, i + 1, 0, 1) * 0.42F - m.tailLag * 0.10F, 0);
        }
        int dark = Looks.blend(color, 0x120A0E, 0.5F);
        switch (tipShape) {
            case 0 -> {
                // Punta de pica
                s.box(-0.5F, -1.7F, 0, 1, 3.4F, 1.3F, Skin.SMOOTH, dark);
                s.box(-0.45F, -1.1F, 1.2F, 0.9F, 2.2F, 1.2F, Skin.SMOOTH, dark);
                s.box(-0.4F, -0.5F, 2.3F, 0.8F, 1, 1.2F, Skin.SMOOTH, dark);
            }
            case 1 -> {
                // Horquilla
                for (int k = 1; k >= -1; k -= 2) {
                    s.push();
                    s.turn(k * 0.5F, 0, 0);
                    s.box(-0.4F, -0.4F, 0, 0.8F, 0.8F, 3, Skin.HORN, dark);
                    s.pop();
                }
            }
            default -> {
                // Mechon de pelo
                s.box(-1, -1, -0.3F, 2, 2, 2.2F, Skin.LONG_FUR, l.hair());
                s.box(-0.6F, -0.6F, 1.8F, 1.2F, 1.2F, 1.4F, Skin.LONG_FUR, l.hair());
            }
        }
        s.pop();
    }

    /** De una a ocho colas: se abren en abanico, cada una con su ritmo, y juntas siguen al cuerpo. */
    private static void foxTails(Stage s, Genome g, Looks l, Motion m) {
        Traits t = g.traits();
        int count = t.tails(), n = count > 5 ? 6 : 7;
        float slim = 1 - (count - 1) * 0.048F, length = (15.5F + t.tail() * 5) * (1 - (count - 1) * 0.014F), step = length / n;
        boolean darkFur = Looks.lum(l.fur()) < 0.3F;
        int tip = l.furLight(), sock = t.marks() % 2 == 0 ? l.fur() : Looks.blend(l.fur(), darkFur ? 0xFFFFFF : 0x2A1E1E, 0.28F);
        for (int i = 0; i < count; i++) {
            float u = count == 1 ? 0 : i / (count - 1.0F) * 2 - 1, mid = 1 - Math.abs(u);
            float own = i * 1.37F + t.pattern() * 6, pace = 1 + (float) Math.sin(i * 2.4F + 1) * 0.13F, fan = (0.16F + count * 0.105F) * (0.35F + m.tailSpread);
            s.push();
            s.move(u * 1.5F, 10.3F - (i % 2) * 0.5F, 1.5F + (i % 2) * 0.35F);
            s.turn(m.tailLift * 1.05F - 0.45F + mid * (count > 2 ? 0.34F : 0) * (0.5F + m.tailSpread * 0.6F) + (float) Math.sin(m.tailPhase * pace + own) * m.tailAmp * 0.22F + m.tremble(i + 3),
                    u * fan * 1.35F + m.tailSide + wave(m, 0, own * 0.55F, pace) * 0.55F - m.tailLag * 0.5F, u * 0.2F);
            for (int j = 0; j < n; j++) {
                float v = (j + 0.5F) / n, w = (1.7F + 3.9F * (float) Math.pow(Math.sin(Math.min(1, v * 0.92F + 0.02F) * PI), 0.75F)) * slim * (1 + m.tailPuff * 0.5F);
                int color = j == n - 1 ? tip : j == n - 2 ? Looks.blend(sock, tip, 0.45F) : j == 0 ? l.fur() : sock;
                s.box(-w / 2, -w / 2, -0.25F, w, w, step + 0.55F, j == 0 ? Skin.FUR : Skin.LONG_FUR, color);
                s.move(0, 0, step);
                s.turn(m.tailCurl * (j < 2 ? 0.02F : 0.24F) + (float) Math.sin(m.tailPhase * pace * 1.4F - j * 0.5F + own) * m.tailAmp * 0.12F,
                        wave(m, j + 1, own * 0.55F, pace) * 0.5F - m.tailLag * 0.15F + u * 0.02F, 0);
            }
            s.box(-0.9F * slim, -0.9F * slim, -0.9F, 1.8F * slim, 1.8F * slim, 2.1F, Skin.LONG_FUR, tip);
            s.pop();
        }
    }

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    /** Alas con hombro, codo y mano, y cada pluma larga con su propio giro. */
    private static void wings(Stage s, Genome g, Looks l, Motion m, float grown, boolean far) {
        Traits t = g.traits();
        float size = (0.86F + t.wings() * 0.42F) * grown, o = m.wingOpen, flap = m.wingFlap;
        // Tres siluetas: larga de gaviota, ancha de aguila y redonda de buho
        int shape = t.marks() % 3, longs = far ? 4 : 6, shorts = far ? 3 : 5;
        float reach = shape == 0 ? 1.18F : shape == 1 ? 1 : 0.86F, wide = (shape == 0 ? 2.0F : shape == 1 ? 2.4F : 2.7F) * (far ? 1.5F : 1);
        float arm = 5.2F * size, fore = 6.4F * size, hand = 4.2F * size;
        // Angulos dentro del plano del ala: cero es hacia fuera y positivo, hacia arriba
        float a1 = mix(0.98F, 0.62F, o) + m.wingRaise * 0.45F + flap * 0.9F, a2 = mix(-1.08F, -0.02F, o) + m.wingRaise * 0.2F + flap * 0.5F, a3 = mix(-1.42F, -0.34F, o) + flap * 0.25F - m.wingRaise * 0.05F;
        float sweep = mix(0.24F, 0.34F, o) - flap * 0.35F;
        for (int k = 1; k >= -1; k -= 2) {
            s.push();
            s.move(k * 1.5F, 2.4F, 1.9F);
            s.turn(0.06F + m.tremble(k + 7), -k * sweep, 0);
            // Hombro
            s.push();
            s.turn(0, 0, -k * a1);
            side(s, k, -0.5F, -1.1F * size, -0.8F, arm + 0.9F, 2.2F * size, 1.6F, Skin.DOWN, l.feather());
            s.move(k * arm, 0, 0);
            s.turn(0, 0, -k * (a2 - a1));
            // Antebrazo, con las plumas secundarias
            side(s, k, -0.5F, -0.9F * size, -0.7F, fore + 0.8F, 1.8F * size, 1.4F, Skin.DOWN, l.feather());
            for (int i = 0; i < shorts; i++) {
                float v = i / (float) shorts, angle = mix(-1.92F + v * 0.26F, -1.50F + v * 0.42F, o) + (float) Math.sin(m.time() * 0.09 + i * 0.7 + k) * 0.015F;
                feather(s, k, (v * 0.96F) * fore, 0.15F + i * 0.10F, angle - a2, mix(7.4F, 9.0F, v) * size * mix(0.94F, 1, o) * (shape == 1 ? 1.08F : 1), wide * size, l, false);
            }
            if (!far) for (int i = 0; i < 4; i++) cover(s, k, (i / 4.0F) * fore, mix(-1.86F + i * 0.06F, -1.45F + i * 0.10F, o) - a2, (3.6F + i * 0.2F) * size, wide * 1.15F * size, l);
            s.move(k * fore, 0, 0);
            s.turn(0, 0, -k * (a3 - a2));
            // Mano, con las primarias abiertas como dedos
            side(s, k, -0.4F, -0.7F * size, -0.6F, hand, 1.4F * size, 1.2F, Skin.DOWN, l.feather());
            for (int i = 0; i < longs; i++) {
                float v = i / (longs - 1.0F), angle = mix(-1.66F + v * 0.14F, mix(-1.02F, -0.10F, v), o) + flap * v * 0.3F + (float) Math.sin(m.time() * 0.09 + i * 0.7 + 2 + k) * 0.015F;
                feather(s, k, v * hand * 0.92F, 0.65F + i * 0.10F, angle - a3, mix(9.6F, 12.4F, (float) Math.sin(mix(0.35F, 1, v) * 1.7F)) * size * reach, wide * 0.92F * size, l, true);
            }
            if (!far) for (int i = 0; i < 3; i++) cover(s, k, (i / 3.0F) * hand, mix(-1.57F, -1.0F + i * 0.26F, o) - a3, (4 + i * 0.3F) * size, wide * 1.1F * size, l);
            s.pop();
            // Plumon que une el ala a la espalda
            side(s, k, -1.2F, -1.5F, -0.9F, 2.6F, 4.2F, 1.6F, Skin.DOWN, l.feather());
            s.pop();
        }
    }

    /** Una pluma larga: canon claro, vaina ancha y punta de otro color. */
    private static void feather(Stage s, int k, float x, float z, float angle, float length, float width, Looks l, boolean outer) {
        s.push();
        s.move(k * x, 0, z);
        s.turn(0, 0, -k * angle);
        side(s, k, 0, -width / 2, 0, length * 0.72F, width, 0.35F, Skin.FEATHER, l.feather());
        side(s, k, length * 0.70F, -width * 0.44F, 0.02F, length * 0.24F, width * 0.88F, 0.31F, Skin.FEATHER, outer ? l.featherTip() : Looks.blend(l.feather(), l.featherTip(), 0.6F));
        side(s, k, length * 0.92F, -width * 0.28F, 0.04F, length * 0.10F, width * 0.56F, 0.27F, Skin.FEATHER, l.featherTip());
        s.pop();
    }

    private static void cover(Stage s, int k, float x, float angle, float length, float width, Looks l) {
        s.push();
        s.move(k * x, -0.3F, 1.28F);
        s.turn(0, 0, -k * angle);
        side(s, k, 0, -width / 2, 0, length, width, 0.4F, Skin.DOWN, Looks.blend(l.feather(), 0xFFFFFF, 0.18F));
        side(s, k, length * 0.9F, -width * 0.36F, 0.04F, length * 0.22F, width * 0.72F, 0.32F, Skin.DOWN, Looks.blend(l.feather(), 0xFFFFFF, 0.10F));
        s.pop();
    }
}
