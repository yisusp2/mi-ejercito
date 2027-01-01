package com.miejercito.reino;

import com.miejercito.voz.Tone;

/** Como se siente alguien ahora mismo. Lo usan la conversacion, la voz, las orejas, las colas y las alas. El orden se envia por la red. */
public enum Mood {
    CALM("tranquilo", Tone.CALM), HAPPY("feliz", Tone.HAPPY), SAD("triste", Tone.SAD), ANGRY("enfadado", Tone.ANGRY), AFRAID("asustado", Tone.AFRAID),
    SHY("cohibido", Tone.SHY), CURIOUS("intrigado", Tone.SURPRISED), LOVING("carinioso", Tone.TENDER), PROUD("orgulloso", Tone.FIRM), SURPRISED("sorprendido", Tone.SURPRISED);

    /** La etiqueta con la que la piden los textos. */
    public final String tag;
    public final Tone tone;

    Mood(String tag, Tone tone) {
        this.tag = tag;
        this.tone = tone;
    }

    public String label(boolean female) {
        return switch (this) {
            case LOVING -> female ? "cariñosa" : "cariñoso";
            case CALM -> female ? "tranquila" : "tranquilo";
            default -> female && tag.endsWith("o") ? tag.substring(0, tag.length() - 1) + "a" : tag;
        };
    }

    public static Mood at(int i) { return i >= 0 && i < values().length ? values()[i] : CALM; }

    public static Mood byTag(String tag) {
        for (Mood m : values()) if (m.tag.equals(tag)) return m;
        return CALM;
    }
}
