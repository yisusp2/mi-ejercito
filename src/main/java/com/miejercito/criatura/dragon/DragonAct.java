package com.miejercito.criatura.dragon;

/** Gestos. El servidor decide cual toca y el cliente reproduce su animacion; el golpe cae entre los ticks marcados. */
public enum DragonAct {
    NONE("", 0, 0, 0), ROAR("rugido", 64, 20, 48), THREAT("amenaza", 56, 0, 0), BITE("mordisco", 18, 7, 10), CLAW("zarpazo", 22, 8, 12), TAIL("coletazo", 26, 9, 16),
    BREATH_IN("aliento_prepara", 15, 0, 0), BREATH("aliento", 200, 0, 0), BREATH_OUT("aliento_fin", 12, 0, 0), WAVE("onda_sombria", 30, 16, 28), VEIL("manto", 36, 0, 0),
    HURT("dano", 11, 0, 0), DEATH("muerte", 110, 0, 0), ALERT("sobresalto", 28, 0, 0), SNIFF("olfatear", 60, 0, 0), NUZZLE("mimar", 72, 0, 0), FEED("alimentar", 68, 0, 0), EAT("comer", 44, 0, 0),
    PET("caricia", 48, 0, 0), CURIOUS("curiosear", 56, 0, 0), PLAY("jugar", 52, 0, 0), MOUNT("montar", 32, 0, 0), SHAKE("sacudida", 30, 0, 0), YAWN("bostezo", 52, 0, 0), CALL("piar", 26, 0, 0),
    CROUCH("prepara_despegue", 14, 0, 0), TAKEOFF("despegue", 30, 0, 0), LAND("aterrizaje", 30, 0, 0), BRAKE("frenar", 18, 0, 0);

    public final String animation;
    public final int length, from, to;

    DragonAct(String animation, int length, int from, int to) {
        this.animation = animation;
        this.length = length;
        this.from = from;
        this.to = to;
    }

    boolean breath() { return this == BREATH_IN || this == BREATH || this == BREATH_OUT; }

    /** Los que mueven el cuerpo entero sustituyen al andar o al vuelo; los demas se suman encima. */
    boolean body() { return this == CROUCH || this == TAKEOFF || this == LAND || this == BRAKE; }

    /** No se puede andar mientras tanto. */
    boolean planted() {
        return switch (this) {
            case ROAR, THREAT, CLAW, TAIL, WAVE, VEIL, SNIFF, NUZZLE, FEED, EAT, PET, PLAY, MOUNT, SHAKE, YAWN, CROUCH, BREATH_IN, BREATH -> true;
            default -> false;
        };
    }

    /** Un gesto de estar tranquilo: cualquier cosa urgente lo corta. */
    boolean idle() {
        return switch (this) {
            case NONE, MOUNT, HURT, ALERT, SNIFF, NUZZLE, FEED, EAT, PET, CURIOUS, PLAY, SHAKE, YAWN, CALL, BRAKE -> true;
            default -> false;
        };
    }
}
