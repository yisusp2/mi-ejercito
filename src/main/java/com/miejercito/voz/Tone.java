package com.miejercito.voz;

/** El estado de animo que se oye: cuanto sube, cuanto corre y como tiembla la voz. El orden se envia por la red. */
public enum Tone {
    //       tono  juego rapidez fuerza aire temblor tension
    CALM(    0.0F, 1.00F, 1.00F, 1.00F, 0.02F, 0.00F, 0.0F),
    HAPPY(   1.8F, 1.55F, 1.08F, 1.08F, 0.02F, 0.00F, 0.1F),
    SAD(    -1.6F, 0.50F, 0.84F, 0.74F, 0.10F, 0.12F, 0.0F),
    ANGRY(   1.0F, 1.35F, 1.13F, 1.28F, 0.00F, 0.00F, 0.9F),
    AFRAID(  2.6F, 0.95F, 1.20F, 0.85F, 0.09F, 0.55F, 0.1F),
    SHY(     0.9F, 0.65F, 0.90F, 0.66F, 0.12F, 0.15F, 0.0F),
    FIRM(   -0.8F, 0.75F, 1.00F, 1.22F, 0.00F, 0.00F, 0.5F),
    FORMAL( -0.3F, 0.90F, 0.91F, 1.02F, 0.01F, 0.00F, 0.0F),
    TENDER(  0.6F, 1.10F, 0.89F, 0.76F, 0.09F, 0.03F, 0.0F),
    AMUSED(  1.4F, 1.75F, 1.05F, 1.05F, 0.03F, 0.00F, 0.0F),
    SECRET( -0.5F, 0.60F, 0.96F, 0.60F, 0.85F, 0.00F, 0.0F),
    SURPRISED(3.0F, 1.80F, 1.10F, 1.12F, 0.03F, 0.05F, 0.2F),
    KEEN(    0.9F, 1.30F, 1.04F, 1.03F, 0.02F, 0.00F, 0.0F);

    /** Semitonos de subida, amplitud de la melodia, velocidad, volumen, aire en la voz, temblor y aspereza. */
    final float pitch, range, speed, loud, breath, tremor, tense;

    Tone(float pitch, float range, float speed, float loud, float breath, float tremor, float tense) {
        this.pitch = pitch;
        this.range = range;
        this.speed = speed;
        this.loud = loud;
        this.breath = breath;
        this.tremor = tremor;
        this.tense = tense;
    }

    public static Tone at(int i) { return i >= 0 && i < values().length ? values()[i] : CALM; }
}
