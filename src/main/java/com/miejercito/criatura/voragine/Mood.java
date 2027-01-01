package com.miejercito.criatura.voragine;

/** En que anda. Cada estado dice la hondura a la que va (bloques de tierra sobre el lomo) y el paso, en bloques por tick. */
public enum Mood {
    /** Reposo profundo. */
    RESTING(46, 0),
    /** Desplazamiento subterraneo, a otra parte de su territorio. */
    TRAVELLING(30, 0.46),
    /** Exploracion territorial, mas cerca de la superficie. */
    EXPLORING(3.8, 0.34),
    /** Ha notado una vibracion y se para a escuchar. */
    SENSING(14, 0.06),
    /** Va a ver que ha sido. */
    INVESTIGATING(11, 0.5),
    /** Acecho, justo debajo de la presa. */
    STALKING(4.5, 0.5),
    /** Sube y sale a la superficie. */
    EMERGING(0, 0.5),
    /** Repta por encima. */
    SURFACING(-10, 0.56),
    /** Persecucion bajo la arena. */
    CHASING(3, 0.85),
    /** Ataque, alzada sobre la arena. */
    ATTACKING(0, 0),
    /** Retirada a lo hondo. */
    RETREATING(38, 0.8),
    /** Se hunde y da la vuelta para salir por otro lado. */
    REPOSITIONING(20, 0.75),
    DYING(0, 0);

    public final double cover, pace;

    Mood(double cover, double pace) {
        this.cover = cover;
        this.pace = pace;
    }

    public boolean fierce() { return this == CHASING || this == ATTACKING || this == EMERGING; }
}
