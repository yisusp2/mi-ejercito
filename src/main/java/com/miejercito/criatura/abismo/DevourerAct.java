package com.miejercito.criatura.abismo;

/** Gestos del Devorador Abisal. El servidor decide cual toca; el cliente reproduce su animacion, y el golpe cae en los ticks marcados. */
public enum DevourerAct {
    NONE("", 0, 0, 0),
    ALERT("alerta", 52, 0, 0),
    CALL("vocalizacion", 80, 0, 0),
    BRACE("preparacion", 24, 0, 0),
    BITE("mordisco", 28, 9, 11),
    /** Dura lo que dure la carrera; la corta quien la empezo. */
    RAM("embestida", 44, 1, 44),
    RECOVER("recuperacion", 36, 0, 0),
    TAIL_LEFT("barrido_izquierda", 34, 17, 23),
    TAIL_RIGHT("barrido_derecha", 34, 17, 23),
    HURT("dano", 14, 0, 0),
    DEATH("muerte", 140, 0, 0);

    public final String animation;
    public final int length, from, to;

    DevourerAct(String animation, int length, int from, int to) {
        this.animation = animation;
        this.length = length;
        this.from = from;
        this.to = to;
    }

    public boolean attack() { return this == BRACE || this == BITE || this == RAM || this == TAIL_LEFT || this == TAIL_RIGHT; }
}
